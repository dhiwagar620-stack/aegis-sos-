package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import com.example.data.remote.GeoUtils
import com.example.data.remote.InAppSosAlert
import com.example.data.remote.LinkedPhone
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoCoordinateStyle
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh

@Composable
fun MultiPhonePairingCard(
    personalPairingCode: String,
    linkedPhones: List<LinkedPhone>,
    onLinkPhoneByCode: (String) -> Unit,
    onUnlinkPhone: (String) -> Unit,
    onOpenAppShare: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var peerCodeInput by remember { mutableStateOf("") }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EmeraldSecondary.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .testTag("multi_phone_pairing_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = EmeraldContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Devices,
                            contentDescription = "Multi-phone network",
                            tint = EmeraldSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MULTI-PHONE IN-APP NETWORK",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Install Aegis SOS on multiple phones and pair codes to share live SOS, GPS, emergency info & spot photos directly inside the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // This Phone's Personal Pairing Code + Copy & Share to Another Phone
            Surface(
                color = ObsidianSurfaceHigh,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "THIS PHONE'S PAIRING CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = personalPairingCode,
                                style = MonoCoordinateStyle,
                                color = EmeraldSecondary,
                                modifier = Modifier.testTag("personal_pairing_code_text")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Aegis Pairing Code", personalPairingCode))
                                    onShowMessage("Pairing code $personalPairingCode copied.")
                                },
                                modifier = Modifier.testTag("copy_pairing_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy pairing code",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = {
                                    val shareBody = buildString {
                                        append("Connect your phone with me on Aegis SOS for instant in-app emergency alerts, live GPS & spot photos.\n\n")
                                        append("1. Install Aegis SOS on your Android phone (export APK via Settings or share install package).\n")
                                        append("2. Sign in with Google.\n")
                                        append("3. Open Contacts -> Link Another Phone and enter my Pairing Code: $personalPairingCode")
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Aegis SOS Multi-Phone Pairing Code")
                                        putExtra(Intent.EXTRA_TEXT, shareBody)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(intent, "Share Pairing Code to Another Phone")
                                    )
                                },
                                modifier = Modifier.testTag("share_pairing_invite_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share multi-phone pairing invite",
                                    tint = EmeraldSecondary
                                )
                            }
                        }
                    }
                    Text(
                        text = "Tip: Sign into the same Google account on multiple phones for automatic sync, OR pair different family phones using their code below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenAppShare,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldSecondary,
                            contentColor = Color(0xFF042F2E)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_app_share_qr_button")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share App via Link & QR Code", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Enter another phone's Pairing Code
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = peerCodeInput,
                    onValueChange = { peerCodeInput = it.uppercase().take(16) },
                    label = { Text("Other Phone's Code (AEG-XXXXXX)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pair_phone_code_input")
                )
                Button(
                    onClick = {
                        if (peerCodeInput.isNotBlank()) {
                            onLinkPhoneByCode(peerCodeInput)
                            peerCodeInput = ""
                        }
                    },
                    enabled = peerCodeInput.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = Color(0xFF042F2E)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("pair_phone_submit_button")
                ) {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Link", style = MaterialTheme.typography.labelMedium)
                }
            }

            // Paired Phones List
            if (linkedPhones.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "LINKED PHONES (${linkedPhones.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSecondary
                    )
                    linkedPhones.forEach { phone ->
                        Surface(
                            color = ObsidianSurfaceHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("linked_phone_${phone.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhoneAndroid,
                                    contentDescription = null,
                                    tint = EmeraldSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = phone.peerName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${phone.peerDeviceLabel} • ${phone.pairingCode}",
                                        style = MonoTelemetryStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onUnlinkPhone(phone.id) },
                                    modifier = Modifier.testTag("unlink_phone_${phone.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Unlink ${phone.peerName}",
                                        tint = CrimsonPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InAppAlertFeedCard(
    alert: InAppSosAlert,
    currentUserId: String,
    onAcknowledge: () -> Unit,
    onResolve: () -> Unit
) {
    val context = LocalContext.current
    val isActive = alert.status == "ACTIVE"
    val isSender = alert.senderUid == currentUserId
    val alreadyAcked = currentUserId in alert.acknowledgedByUids

    val decodedPhoto = remember(alert.photoBase64) {
        if (alert.hasPhoto && alert.photoBase64.isNotBlank()) {
            runCatching {
                val bytes = Base64.decode(alert.photoBase64, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    Surface(
        color = if (isActive) CrimsonContainer.copy(alpha = 0.85f) else ObsidianSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isActive) CrimsonPrimary else ObsidianOutline,
                RoundedCornerShape(18.dp)
            )
            .testTag("in_app_alert_card_${alert.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = if (isActive) CrimsonBright else EmeraldSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${alert.senderName} (${alert.senderDevice})",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = "${alert.triggerMethod.replace("_", " ")} • ${alert.acknowledgedByUids.size} ack(s)",
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = if (isActive) CrimsonPrimary else EmeraldContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = alert.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) Color.White else EmeraldSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = alert.alertMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (alert.extraInfo.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = alert.extraInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (decodedPhoto != null) {
                Image(
                    bitmap = decodedPhoto,
                    contentDescription = "Emergency spot photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            Text(
                text = "GPS: ${GeoUtils.formatCoord(alert.latitude, true)}, ${GeoUtils.formatCoord(alert.longitude, false)} (±${"%.0f".format(alert.accuracyMeters)}m)",
                style = MonoTelemetryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val uri = Uri.parse(
                            "geo:${alert.latitude},${alert.longitude}?q=${alert.latitude},${alert.longitude}(Aegis+SOS)"
                        )
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Map", style = MaterialTheme.typography.labelMedium)
                }

                if (isActive && !isSender) {
                    Button(
                        onClick = onAcknowledge,
                        enabled = !alreadyAcked,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldSecondary,
                            contentColor = Color(0xFF042F2E)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (alreadyAcked) "Responded" else "Acknowledge", style = MaterialTheme.typography.labelMedium)
                    }
                } else if (isActive && isSender) {
                    Button(
                        onClick = onResolve,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = CrimsonDeep
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Resolve Alert", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
