package com.example.hardware

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class CapturedEmergencyPhoto(
    val compressedJpegBytes: ByteArray,
    val mmsShareFilePath: String,
    val capturedAtMillis: Long
)

/**
 * Real CameraX controller that binds to the active lifecycle and automatically captures
 * an emergency spot photo without manual shutter interaction when SOS triggers.
 */
class EmergencyCameraController(private val context: Context) {

    private val appContext = context.applicationContext
    private val captureExecutor = Executors.newSingleThreadExecutor()
    private var imageCapture: ImageCapture? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var isBound: Boolean = false

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView? = null,
        onReadyChanged: (Boolean) -> Unit = {}
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(appContext)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setJpegQuality(78)
                    .build()

                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        onReadyChanged(false)
                        return@addListener
                    }
                }

                provider.unbindAll()
                if (previewView != null) {
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                } else {
                    provider.bindToLifecycle(lifecycleOwner, selector, capture)
                }

                imageCapture = capture
                isBound = true
                onReadyChanged(true)
            } catch (e: Exception) {
                Log.w(TAG, "CameraX bind failed: ${e.message}", e)
                isBound = false
                onReadyChanged(false)
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun unbind() {
        runCatching { cameraProvider?.unbindAll() }
        imageCapture = null
        isBound = false
    }

    fun isReady(): Boolean = isBound && imageCapture != null

    suspend fun captureEmergencyPhoto(incidentId: String): Result<CapturedEmergencyPhoto> {
        val capture = imageCapture ?: return Result.failure(
            IllegalStateException("Camera is not bound or permission not granted.")
        )
        return suspendCancellableCoroutine { cont ->
            capture.takePicture(
                captureExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val rawBytes = imageProxyToJpegBytes(image)
                            val rotation = image.imageInfo.rotationDegrees
                            val compressed = compressForEncryptedVault(rawBytes, rotation)
                            val mmsFile = writeMmsShareFile(incidentId, compressed)
                            if (cont.isActive) {
                                cont.resume(
                                    Result.success(
                                        CapturedEmergencyPhoto(
                                            compressedJpegBytes = compressed,
                                            mmsShareFilePath = mmsFile.absolutePath,
                                            capturedAtMillis = System.currentTimeMillis()
                                        )
                                    )
                                )
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to process captured SOS photo", e)
                            if (cont.isActive) cont.resume(Result.failure(e))
                        } finally {
                            image.close()
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e(TAG, "CameraX capture failed: ${exception.message}", exception)
                        if (cont.isActive) cont.resume(Result.failure(exception))
                    }
                }
            )
        }
    }

    private fun imageProxyToJpegBytes(image: ImageProxy): ByteArray {
        val buffer: ByteBuffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return bytes
    }

    /**
     * Scales & compresses captured JPEG to keep encrypted AES-256-GCM Base64 safely under
     * Firestore document size bounds (~160KB max) while preserving crisp visual evidence.
     */
    private fun compressForEncryptedVault(rawBytes: ByteArray, rotationDegrees: Int): ByteArray {
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: return rawBytes

        val rotated = if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }

        val maxDim = 960
        val scale = minOf(
            1f,
            maxDim.toFloat() / maxOf(rotated.width, rotated.height).coerceAtLeast(1)
        )
        val finalBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                rotated,
                (rotated.width * scale).toInt().coerceAtLeast(1),
                (rotated.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== rotated) rotated.recycle() }
        } else {
            rotated
        }

        var quality = 76
        var outBytes: ByteArray
        do {
            val baos = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            outBytes = baos.toByteArray()
            quality -= 12
        } while (outBytes.size > 170_000 && quality >= 30)

        finalBitmap.recycle()
        return outBytes
    }

    private fun writeMmsShareFile(incidentId: String, jpegBytes: ByteArray): File {
        val shareDir = File(appContext.cacheDir, "mms_share").apply { mkdirs() }
        val safeName = incidentId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(shareDir, "sos_${safeName}.jpg")
        FileOutputStream(file).use { it.write(jpegBytes) }
        return file
    }

    private companion object {
        const val TAG = "EmergencyCamera"
    }
}
