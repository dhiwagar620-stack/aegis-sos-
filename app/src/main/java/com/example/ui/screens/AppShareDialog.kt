package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.example.data.local.CachedContactEntity
import com.example.hardware.EmergencySmsDispatcher
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object AppShareConfig {
    const val DEFAULT_APP_SHARE_URL =
        "https://ais-pre-axy6cassp6qsfyqeaaj2wd-105542745582.asia-east1.run.app"

    fun buildInviteUrl(baseUrl: String, pairingCode: String): String {
        val trimmed = baseUrl.trim().ifBlank { DEFAULT_APP_SHARE_URL }
        val separator = if ('?' in trimmed) "&" else "?"
        return "$trimmed${separator}pair=$pairingCode"
    }
}

object QrCodeGenerator {
    fun generateQrBitmap(content: String, sizePx: Int = 640): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                sizePx,
                sizePx,
                hints
            )
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}

private enum class ShareQrMode(val label: String) {
    APP_LINK("App Link QR"),
    PAIRING_CODE("Pairing Code QR")
}

@Composable
fun AppShareDialog(
    personalPairingCode: String,
    contacts: List<CachedContactEntity>,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var qrMode by remember { mutableStateOf(ShareQrMode.APP_LINK) }
    var customBaseUrl by remember { mutableStateOf(AppShareConfig.DEFAULT_APP_SHARE_URL) }

    val fullShareUrl = remember(customBaseUrl, personalPairingCode) {
        AppShareConfig.buildInviteUrl(customBaseUrl, personalPairingCode)
    }

    val qrPayload = remember(qrMode, fullShareUrl, personalPairingCode) {
        when (qrMode) {
            ShareQrMode.APP_LINK -> fullShareUrl
            ShareQrMode.PAIRING_CODE -> personalPairingCode
        }
    }

    val qrBitmap = remember(qrPayload) {
        QrCodeGenerator.generateQrBitmap(qrPayload, sizePx = 640)
    }

    val shareTextBody = remember(fullShareUrl, personalPairingCode) {
        buildString {
            append("Join me on Aegis SOS for live biometric emergency alerts, real-time GPS & spot photos.\n\n")
            append("App Link: $fullShareUrl\n")
            append("My Phone Pairing Code: $personalPairingCode\n\n")
            append("Open Aegis SOS -> Contacts -> Link Another Phone -> enter $personalPairingCode")
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EmeraldSecondary.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                .testTag("app_share_qr_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.QrCode2,
                            contentDescription = null,
                            tint = EmeraldSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Share Aegis SOS",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_app_share_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close share dialog",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Mode selector: App Link QR vs Pairing Code QR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShareQrMode.entries.forEach { mode ->
                        val selected = qrMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { qrMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                // High-contrast scannable QR code on pure white backing
                Box(
                    modifier = Modifier
                        .size(224.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .border(2.dp, EmeraldSecondary, RoundedCornerShape(18.dp))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Scannable QR code for Aegis SOS app link and pairing code",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(204.dp)
                                .testTag("app_share_qr_image")
                        )
                    }
                }

                Text(
                    text = if (qrMode == ShareQrMode.APP_LINK) {
                        "Scan with any phone camera to open the Aegis SOS link & pair with $personalPairingCode"
                    } else {
                        "Scan to read your Pairing Code: $personalPairingCode"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                // Shareable Link Box (editable if user wants to plug in a custom APK/Store URL)
                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "SHAREABLE APP LINK",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSecondary
                        )
                        OutlinedTextField(
                            value = customBaseUrl,
                            onValueChange = { customBaseUrl = it.take(300) },
                            singleLine = true,
                            label = { Text("App Link URL") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    tint = EmeraldSecondary
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_share_link_input")
                        )
                        Text(
                            text = fullShareUrl,
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("app_share_full_url_text")
                        )
                    }
                }

                // Primary Actions Row: Copy Link + Share Link
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Aegis SOS Link", fullShareUrl))
                            onShowMessage("App share link copied to clipboard.")
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("copy_app_link_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Link", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Aegis SOS — Emergency Safety App")
                                putExtra(Intent.EXTRA_TEXT, shareTextBody)
                            }
                            context.startActivity(
                                Intent.createChooser(sendIntent, "Share Aegis SOS Link")
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldSecondary,
                            contentColor = Color(0xFF042F2E)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_app_link_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Link", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Secondary Actions Row: Share QR Code Image + Send Link & QR via SMS/MMS
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val bmp = qrBitmap ?: return@OutlinedButton
                            val qrFile = EmergencySmsDispatcher.saveBitmapForMmsShare(
                                context = context,
                                bitmap = bmp,
                                fileName = "aegis_sos_qr_${personalPairingCode}.png",
                                asPng = true
                            )
                            if (qrFile != null) {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    qrFile
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, shareTextBody)
                                    clipData = ClipData.newRawUri("Aegis SOS QR Code", uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(
                                    Intent.createChooser(intent, "Share Aegis SOS QR Code")
                                )
                            } else {
                                onShowMessage("Unable to prepare QR code image.")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_qr_image_button")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share QR", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = {
                            val bmp = qrBitmap ?: return@Button
                            val qrFile = EmergencySmsDispatcher.saveBitmapForMmsShare(
                                context = context,
                                bitmap = bmp,
                                fileName = "aegis_sos_qr_${personalPairingCode}.png",
                                asPng = true
                            )
                            if (qrFile != null) {
                                val launched = EmergencySmsDispatcher.launchSmsPhotoComposer(
                                    context = context,
                                    photoFilePath = qrFile.absolutePath,
                                    contacts = contacts,
                                    messageBody = shareTextBody,
                                    mimeType = "image/png"
                                )
                                if (!launched) {
                                    onShowMessage("No SMS app available to attach the QR image.")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("send_qr_sms_button")
                    ) {
                        Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SMS Link & QR", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
