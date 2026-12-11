package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mms
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CachedContactEntity
import com.example.data.local.CachedVaultRecordEntity
import com.example.data.local.SyncStatus
import com.example.data.remote.GeoUtils
import com.example.data.remote.UserSecurityProfile
import com.example.hardware.EmergencySmsDispatcher
import com.example.security.LocalSecuritySettings
import com.example.ui.DecryptedEvidencePreview
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CloudVaultScreen(
    isOnline: Boolean,
    isSyncing: Boolean,
    pendingSyncCount: Int,
    vaultUnlocked: Boolean,
    securityProfile: UserSecurityProfile,
    localSecuritySettings: LocalSecuritySettings,
    vaultRecords: List<CachedVaultRecordEntity>,
    contacts: List<CachedContactEntity>,
    decryptedPreview: DecryptedEvidencePreview?,
    userEmail: String,
    onRequestBiometricUnlock: () -> Unit,
    onVerifyPinUnlock: (String) -> Boolean,
    onLockVault: () -> Unit,
    onSyncNow: () -> Unit,
    onInspectRecord: (CachedVaultRecordEntity) -> Unit,
    onClosePreview: () -> Unit,
    onDeleteRecord: (String) -> Unit,
    onSaveSecuritySettings: (Boolean, Boolean, Double, String) -> Unit,
    onSaveCustomPin: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showSettingsDialog by remember { mutableStateOf(false) }

    val mustUnlock = localSecuritySettings.biometricRequired && !vaultUnlocked

    if (mustUnlock) {
        VaultBiometricLockCurtain(
            hasCustomPin = localSecuritySettings.hasCustomPin,
            recordCount = vaultRecords.size,
            onRequestBiometricUnlock = onRequestBiometricUnlock,
            onVerifyPinUnlock = onVerifyPinUnlock
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ENCRYPTED VAULT",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Hardware Keystore AES-256-GCM • ${vaultRecords.size} Record(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.testTag("vault_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Security settings",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (localSecuritySettings.biometricRequired) {
                            IconButton(
                                onClick = onLockVault,
                                modifier = Modifier.testTag("lock_vault_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "Lock vault",
                                    tint = CrimsonPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Offline Queue & Cloud Sync Status Banner
            item {
                Surface(
                    color = if (pendingSyncCount > 0) AmberContainer else ObsidianSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (pendingSyncCount > 0) AmberTertiary.copy(alpha = 0.6f) else ObsidianOutline,
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (pendingSyncCount > 0) Icons.Filled.CloudUpload else Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = if (pendingSyncCount > 0) AmberTertiary else EmeraldSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    pendingSyncCount > 0 && !isOnline -> "$pendingSyncCount Item(s) Cached Offline"
                                    pendingSyncCount > 0 -> "$pendingSyncCount Item(s) Pending Cloud Sync"
                                    else -> "Cloud Vault Synced & Verified"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isOnline) {
                                    "Signed in as $userEmail"
                                } else {
                                    "Offline mode active — encrypted evidence syncs automatically on reconnect."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onSyncNow,
                            enabled = !isSyncing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSecondary,
                                contentColor = Color(0xFF042F2E)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("vault_sync_now_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF042F2E)
                                )
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sync", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            if (vaultRecords.isEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianOutline, RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EnhancedEncryption,
                                contentDescription = null,
                                tint = EmeraldSecondary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Vault Ready & Empty",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Every SOS incident photo and GPS snapshot is automatically encrypted with your hardware-backed AES-256-GCM key and preserved here — even offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(vaultRecords, key = { it.recordId }) { record ->
                    VaultEvidenceCard(
                        record = record,
                        onDecryptInspect = { onInspectRecord(record) },
                        onShareMms = { path ->
                            val smsBody = EmergencySmsDispatcher.buildEmergencySmsBody(
                                customMessage = securityProfile.customSosMessage,
                                latitude = record.latitude,
                                longitude = record.longitude,
                                accuracyMeters = record.accuracyMeters,
                                vaultRecordHash = record.sha256Hash,
                                hasPhoto = record.hasPhotoEvidence
                            )
                            EmergencySmsDispatcher.launchSmsPhotoComposer(
                                context = context,
                                photoFilePath = path,
                                contacts = contacts,
                                messageBody = smsBody
                            )
                        },
                        onDelete = { onDeleteRecord(record.recordId) }
                    )
                }
            }
        }
    }

    // Decrypted Evidence Inspection Modal
    if (decryptedPreview != null) {
        DecryptedEvidenceDialog(
            preview = decryptedPreview,
            onSendPhotoViaSms = { bitmap ->
                val file = EmergencySmsDispatcher.saveBitmapForMmsShare(
                    context = context,
                    bitmap = bitmap,
                    fileName = "vault_${decryptedPreview.record.recordId}.jpg"
                )
                if (file != null) {
                    val smsBody = EmergencySmsDispatcher.buildEmergencySmsBody(
                        customMessage = securityProfile.customSosMessage,
                        latitude = decryptedPreview.record.latitude,
                        longitude = decryptedPreview.record.longitude,
                        accuracyMeters = decryptedPreview.record.accuracyMeters,
                        vaultRecordHash = decryptedPreview.record.sha256Hash,
                        hasPhoto = true
                    )
                    EmergencySmsDispatcher.launchSmsPhotoComposer(
                        context = context,
                        photoFilePath = file.absolutePath,
                        contacts = contacts,
                        messageBody = smsBody
                    )
                }
            },
            onDismiss = onClosePreview
        )
    }

    // Security & SOS Configuration Dialog
    if (showSettingsDialog) {
        SecuritySettingsDialog(
            profile = securityProfile,
            localSettings = localSecuritySettings,
            userEmail = userEmail,
            onDismiss = { showSettingsDialog = false },
            onSaveSettings = { bio, cam, radius, msg ->
                onSaveSecuritySettings(bio, cam, radius, msg)
                showSettingsDialog = false
            },
            onSavePin = onSaveCustomPin,
            onSignOut = {
                showSettingsDialog = false
                onSignOut()
            }
        )
    }
}

@Composable
private fun VaultBiometricLockCurtain(
    hasCustomPin: Boolean,
    recordCount: Int,
    onRequestBiometricUnlock: () -> Unit,
    onVerifyPinUnlock: (String) -> Boolean
) {
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .border(1.dp, ObsidianOutline, RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_vault_banner),
                        contentDescription = "Locked encrypted cloud vault shield",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.85f))
                                )
                            )
                    )
                    Surface(
                        color = EmeraldContainer,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = EmeraldSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Biometric Vault Locked",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "$recordCount AES-256-GCM encrypted record(s) protected. Authenticate to inspect emergency photos or adjust security settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Button(
                    onClick = onRequestBiometricUnlock,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = Color(0xFF042F2E)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("unlock_vault_biometric_button")
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock with Biometrics / Device Lock", style = MaterialTheme.typography.labelLarge)
                }

                if (hasCustomPin) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it; pinError = null },
                        label = { Text("Or enter Vault Security PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_pin_input")
                    )
                    if (pinError != null) {
                        Text(
                            text = pinError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (!onVerifyPinUnlock(pinInput)) {
                                pinError = "Incorrect Security PIN."
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_pin_unlock_button")
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with Security PIN")
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultEvidenceCard(
    record: CachedVaultRecordEntity,
    onDecryptInspect: () -> Unit,
    onShareMms: (String) -> Unit,
    onDelete: () -> Unit
) {
    val isSynced = record.syncStatus == SyncStatus.SYNCED
    val timeLabel = remember(record.createdAtMillis) {
        SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault())
            .format(Date(record.createdAtMillis))
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, RoundedCornerShape(20.dp))
            .testTag("vault_record_card_${record.recordId}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (record.status == "ACTIVE") CrimsonContainer else EmeraldContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (record.hasPhotoEvidence) Icons.Filled.CameraAlt else Icons.Filled.EnhancedEncryption,
                                contentDescription = null,
                                tint = if (record.status == "ACTIVE") CrimsonPrimary else EmeraldSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (record.hasPhotoEvidence) "Encrypted Spot Photo" else "Encrypted SOS Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_vault_${record.recordId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete vault record",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (isSynced) EmeraldContainer else AmberContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSynced) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = if (isSynced) EmeraldSecondary else AmberTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isSynced) "CLOUD SYNCED" else "OFFLINE CACHED",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSynced) EmeraldSecondary else AmberTertiary
                        )
                    }
                }

                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${record.encryptionAlgo} • ${record.status}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "GPS: ${GeoUtils.formatCoord(record.latitude, true)}, ${GeoUtils.formatCoord(record.longitude, false)} (±${record.accuracyMeters.toInt()}m)\nSHA-256: ${record.sha256Hash.take(28)}…",
                style = MonoTelemetryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onDecryptInspect,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = Color(0xFF042F2E)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("decrypt_vault_${record.recordId}")
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Decrypt & View", style = MaterialTheme.typography.labelMedium)
                }

                if (!record.localMmsFilePath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onShareMms(record.localMmsFilePath) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("mms_vault_${record.recordId}")
                    ) {
                        Icon(Icons.Filled.Mms, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("MMS", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun DecryptedEvidenceDialog(
    preview: DecryptedEvidencePreview,
    onSendPhotoViaSms: (android.graphics.Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = null,
                    tint = EmeraldSecondary
                )
                Spacer(Modifier.width(8.dp))
                Text("Decrypted Vault Evidence", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (preview.integrityVerified) {
                    Surface(
                        color = EmeraldContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "AES-256-GCM Decrypted • SHA-256 Integrity Verified",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSecondary
                            )
                        }
                    }
                }

                if (preview.bitmap != null) {
                    Image(
                        bitmap = preview.bitmap.asImageBitmap(),
                        contentDescription = "Decrypted emergency spot photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, ObsidianOutline, RoundedCornerShape(16.dp))
                    )
                } else if (preview.plainMetadataText != null) {
                    Surface(
                        color = ObsidianSurfaceHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = preview.plainMetadataText,
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else if (preview.errorMessage != null) {
                    Text(
                        text = preview.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    text = "Coordinates: ${GeoUtils.formatCoord(preview.record.latitude, true)}, ${GeoUtils.formatCoord(preview.record.longitude, false)}\nSMS Sent: ${preview.record.smsRecipientsCount} recipient(s)",
                    style = MonoTelemetryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (preview.bitmap != null) {
                    Button(
                        onClick = { onSendPhotoViaSms(preview.bitmap) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("vault_send_decrypted_photo_sms_button")
                    ) {
                        Icon(Icons.Filled.Mms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SMS Photo")
                    }
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSecondary, contentColor = Color(0xFF042F2E))
                ) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
private fun SecuritySettingsDialog(
    profile: UserSecurityProfile,
    localSettings: LocalSecuritySettings,
    userEmail: String,
    onDismiss: () -> Unit,
    onSaveSettings: (Boolean, Boolean, Double, String) -> Unit,
    onSavePin: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var biometricEnabled by remember { mutableStateOf(localSettings.biometricRequired) }
    var autoCameraEnabled by remember { mutableStateOf(profile.autoCameraEnabled) }
    var customMessage by remember { mutableStateOf(profile.customSosMessage) }
    var newPin by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("Security & SOS Controls", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Account: $userEmail",
                    style = MonoTelemetryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Biometric Vault & Disarm Lock", style = MaterialTheme.typography.titleSmall)
                        Text("Require fingerprint/face/PIN to open vault or stop SOS", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = biometricEnabled,
                        onCheckedChange = { biometricEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldSecondary)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Capture Emergency Photo", style = MaterialTheme.typography.titleSmall)
                        Text("Automatically snap & encrypt spot photo on SOS", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = autoCameraEnabled,
                        onCheckedChange = { autoCameraEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldSecondary)
                    )
                }

                OutlinedTextField(
                    value = customMessage,
                    onValueChange = { customMessage = it.take(240) },
                    label = { Text("SOS Alert Message") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 8) newPin = it.filter { ch -> ch.isDigit() } },
                    label = { Text(if (localSettings.hasCustomPin) "Update Fallback PIN (4-8 digits)" else "Set Fallback Security PIN (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (newPin.length >= 4) {
                    OutlinedButton(
                        onClick = {
                            onSavePin(newPin)
                            newPin = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Encrypted Security PIN")
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSettings(
                        biometricEnabled,
                        autoCameraEnabled,
                        100.0,
                        customMessage
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSecondary, contentColor = Color(0xFF042F2E))
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
