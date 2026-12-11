package com.example.hardware

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.local.CachedContactEntity
import com.example.data.remote.GeoUtils
import java.io.File
import java.io.FileOutputStream

data class SmsDispatchSummary(
    val attemptedCount: Int,
    val sentCount: Int,
    val failedContacts: List<String>,
    val permissionGranted: Boolean,
    val messagePreview: String
)

object EmergencySmsDispatcher {

    private const val TAG = "EmergencySmsDispatcher"

    fun buildEmergencySmsBody(
        customMessage: String,
        latitude: Double?,
        longitude: Double?,
        accuracyMeters: Double?,
        vaultRecordHash: String?,
        hasPhoto: Boolean,
        batteryStatus: BatteryStatusSnapshot? = null
    ): String {
        val parts = mutableListOf<String>()
        parts.add("[AEGIS SOS ALERT] $customMessage")
        if (latitude != null && longitude != null) {
            val accLabel = accuracyMeters?.let { " (±%.0fm)".format(it) } ?: ""
            parts.add("Live GPS$accLabel: ${GeoUtils.mapsLink(latitude, longitude)}")
        } else {
            parts.add("GPS: Acquiring high-precision lock...")
        }
        if (batteryStatus != null) {
            parts.add(batteryStatus.toSmsStatusLine())
        }
        if (hasPhoto && !vaultRecordHash.isNullOrBlank()) {
            parts.add("Spot photo captured & AES-256 vaulted (SHA256: ${vaultRecordHash.take(12)})")
        }
        return parts.joinToString("\n")
    }

    /**
     * Builds an automatic critical/low-battery or live power endurance SMS update so
     * emergency contacts know how long the victim's phone may remain active.
     */
    fun buildBatteryStatusUpdateSmsBody(
        batteryStatus: BatteryStatusSnapshot,
        latitude: Double?,
        longitude: Double?,
        accuracyMeters: Double?,
        isCriticalAutoWarning: Boolean
    ): String {
        val parts = mutableListOf<String>()
        val header = when {
            isCriticalAutoWarning && batteryStatus.levelPercent <= 5 ->
                "[AEGIS CRITICAL BATTERY — SHUTDOWN IMMINENT] Phone battery critically low during active SOS!"
            isCriticalAutoWarning ->
                "[AEGIS LOW BATTERY WARNING] Active SOS device battery is running low."
            else ->
                "[AEGIS SOS POWER UPDATE] Live device battery & GPS status:"
        }
        parts.add(header)
        parts.add(batteryStatus.toSmsStatusLine())
        if (latitude != null && longitude != null) {
            val accLabel = accuracyMeters?.let { " (±%.0fm)".format(it) } ?: ""
            parts.add("Last GPS$accLabel: ${GeoUtils.mapsLink(latitude, longitude)}")
        }
        return parts.joinToString("\n")
    }

    /**
     * Automatically dispatches real SMS alerts via Android SmsManager to all pre-registered
     * contacts with autoSmsEnabled = true.
     */
    fun dispatchAutomaticSms(
        context: Context,
        contacts: List<CachedContactEntity>,
        messageBody: String
    ): SmsDispatchSummary {
        val eligible = contacts.filter { it.autoSmsEnabled && it.phoneNumber.isNotBlank() }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) {
            return SmsDispatchSummary(
                attemptedCount = eligible.size,
                sentCount = 0,
                failedContacts = eligible.map { it.name },
                permissionGranted = false,
                messagePreview = messageBody
            )
        }

        val smsManager = resolveSmsManager(context)
        if (smsManager == null) {
            return SmsDispatchSummary(
                attemptedCount = eligible.size,
                sentCount = 0,
                failedContacts = eligible.map { it.name },
                permissionGranted = true,
                messagePreview = messageBody
            )
        }

        var sent = 0
        val failed = mutableListOf<String>()
        for (contact in eligible) {
            try {
                val sanitizedPhone = contact.phoneNumber.trim()
                val messageParts = smsManager.divideMessage(messageBody)
                if (messageParts.size > 1) {
                    smsManager.sendMultipartTextMessage(
                        sanitizedPhone,
                        null,
                        messageParts,
                        null,
                        null
                    )
                } else {
                    smsManager.sendTextMessage(sanitizedPhone, null, messageBody, null, null)
                }
                sent++
            } catch (e: Exception) {
                Log.w(TAG, "SMS dispatch failed for ${contact.name}: ${e.message}")
                failed.add(contact.name)
            }
        }

        return SmsDispatchSummary(
            attemptedCount = eligible.size,
            sentCount = sent,
            failedContacts = failed,
            permissionGranted = true,
            messagePreview = messageBody
        )
    }

    /**
     * Writes any Bitmap (captured spot photo, decrypted vault photo, or QR code) to our
     * FileProvider-backed cache directory so it can be attached to SMS/MMS safely.
     */
    fun saveBitmapForMmsShare(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        asPng: Boolean = false
    ): File? {
        return runCatching {
            val shareDir = File(context.cacheDir, "mms_share").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
            val file = File(shareDir, safeName)
            FileOutputStream(file).use { out ->
                if (asPng) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } else {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
            }
            file
        }.onFailure { e ->
            Log.e(TAG, "Failed saving bitmap for SMS/MMS share: ${e.message}", e)
        }.getOrNull()
    }

    /**
     * Copies a user-picked Photo Picker Uri into our FileProvider cache directory so
     * SMS/MMS apps receive a reliable read-permitted attachment Uri.
     */
    fun copyPickedPhotoForMmsShare(context: Context, sourceUri: Uri): File? {
        return runCatching {
            val shareDir = File(context.cacheDir, "mms_share").apply { mkdirs() }
            val destFile = File(shareDir, "picked_sos_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            destFile
        }.onFailure { e ->
            Log.e(TAG, "Failed copying picked photo for SMS/MMS: ${e.message}", e)
        }.getOrNull()
    }

    /**
     * Launches the device's default SMS/MMS messaging app directly with the photo attached and
     * pre-addressed to pre-registered emergency contacts. Falls back to system chooser if no
     * dedicated default SMS app handles the MMS intent.
     */
    fun launchSmsPhotoComposer(
        context: Context,
        photoFilePath: String,
        contacts: List<CachedContactEntity>,
        messageBody: String,
        mimeType: String = "image/jpeg"
    ): Boolean {
        val baseIntent = createMmsPhotoShareIntent(
            context = context,
            photoFilePath = photoFilePath,
            contacts = contacts,
            messageBody = messageBody,
            mimeType = mimeType
        ) ?: return false

        val defaultSmsPkg = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        if (!defaultSmsPkg.isNullOrBlank()) {
            val directSmsIntent = Intent(baseIntent).apply {
                setPackage(defaultSmsPkg)
            }
            val resolved = context.packageManager.resolveActivity(directSmsIntent, 0)
            if (resolved != null) {
                return runCatching {
                    context.startActivity(directSmsIntent)
                    true
                }.getOrDefault(false)
            }
        }

        return runCatching {
            context.startActivity(
                Intent.createChooser(baseIntent, "Send Emergency Photo via SMS / MMS")
            )
            true
        }.getOrDefault(false)
    }

    /**
     * Creates a FileProvider-backed MMS/SMS Intent carrying the captured emergency spot photo
     * pre-addressed to the pre-registered emergency contacts.
     */
    fun createMmsPhotoShareIntent(
        context: Context,
        photoFilePath: String,
        contacts: List<CachedContactEntity>,
        messageBody: String,
        mimeType: String = "image/jpeg"
    ): Intent? {
        val file = File(photoFilePath)
        if (!file.exists()) return null

        val contentUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val recipientAddress = contacts
            .filter { it.autoSmsEnabled && it.phoneNumber.isNotBlank() }
            .joinToString(";") { it.phoneNumber.trim() }

        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra("sms_body", messageBody)
            putExtra(Intent.EXTRA_TEXT, messageBody)
            if (recipientAddress.isNotBlank()) {
                putExtra("address", recipientAddress)
            }
            clipData = ClipData.newRawUri("Emergency Photo", contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(context: Context): SmsManager? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }
        } catch (e: Exception) {
            Log.w(TAG, "SmsManager unavailable on this device: ${e.message}")
            null
        }
    }
}
