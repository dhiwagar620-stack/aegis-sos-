package com.example.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mms
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.local.CachedContactEntity
import com.example.data.remote.GeoUtils
import com.example.data.remote.InAppSosAlert
import com.example.data.remote.SosTriggerMethod
import com.example.hardware.BatteryStatusSnapshot
import com.example.hardware.EmergencyCameraController
import com.example.hardware.EmergencySmsDispatcher
import com.example.hardware.LiveGpsFix
import com.example.security.BiometricCapability
import com.example.security.BiometricSensorStatus
import com.example.ui.ActiveSosSession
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SosBeaconScreen(
    currentUserId: String,
    isOnline: Boolean,
    pendingSyncCount: Int,
    liveGpsFix: LiveGpsFix?,
    batteryStatus: BatteryStatusSnapshot,
    activeSos: ActiveSosSession?,
    contacts: List<CachedContactEntity>,
    linkedPhonesCount: Int,
    incomingActiveAlerts: List<InAppSosAlert>,
    nearbyWithinRangeCount: Int,
    cameraReady: Boolean,
    hasLocationPermission: Boolean,
    hasCameraPermission: Boolean,
    hasSmsPermission: Boolean,
    biometricSensorStatus: BiometricSensorStatus,
    pendingBiometricSosTrigger: Boolean,
    onConsumePendingBiometricSos: () -> Unit,
    onRequestPermissions: () -> Unit,
    onCameraReadyChanged: (Boolean) -> Unit,
    onTriggerSos: (EmergencyCameraController, String, String) -> Unit,
    onTriggerBiometricSensorSos: (EmergencyCameraController, String) -> Unit,
    onSendInAppInfo: (String) -> Unit,
    onSendBatteryStatusUpdate: () -> Unit,
    onAcknowledgeInAppAlert: (String) -> Unit,
    onRequestDisarmSos: () -> Unit,
    onOpenBiometricEnroll: () -> Unit,
    onOpenAppShare: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSyncNow: () -> Unit,
    onNavigateToContacts: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val cameraController = remember(context) { EmergencyCameraController(context) }
    var quickInfoDraft by remember { mutableStateOf("") }
    var isSnappingPhotoSms by remember { mutableStateOf(false) }
    var lastAutoOpenedMmsIncidentId by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker for sending any emergency photo via SMS/MMS
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = EmergencySmsDispatcher.copyPickedPhotoForMmsShare(context, uri)
                if (copied != null) {
                    val smsBody = EmergencySmsDispatcher.buildEmergencySmsBody(
                        customMessage = quickInfoDraft.ifBlank { "EMERGENCY SOS PHOTO ALERT! Urgent help needed." },
                        latitude = liveGpsFix?.latitude,
                        longitude = liveGpsFix?.longitude,
                        accuracyMeters = liveGpsFix?.accuracyMeters?.toDouble(),
                        vaultRecordHash = null,
                        hasPhoto = true,
                        batteryStatus = batteryStatus
                    )
                    val launched = EmergencySmsDispatcher.launchSmsPhotoComposer(
                        context = context,
                        photoFilePath = copied.absolutePath,
                        contacts = contacts,
                        messageBody = smsBody
                    )
                    if (!launched) {
                        onShowMessage("No SMS/MMS messaging app available on this device.")
                    }
                } else {
                    onShowMessage("Could not prepare selected photo for SMS/MMS.")
                }
            }
        }
    }

    // Automatically open SMS/MMS composer with captured spot photo when an active SOS finishes capturing
    LaunchedEffect(activeSos?.incidentId, activeSos?.mmsPhotoPath, activeSos?.isDispatching) {
        val sos = activeSos
        if (sos != null && !sos.isDispatching && !sos.mmsPhotoPath.isNullOrBlank() &&
            lastAutoOpenedMmsIncidentId != sos.incidentId
        ) {
            lastAutoOpenedMmsIncidentId = sos.incidentId
            EmergencySmsDispatcher.launchSmsPhotoComposer(
                context = context,
                photoFilePath = sos.mmsPhotoPath,
                contacts = contacts,
                messageBody = sos.lastSmsBody
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose { cameraController.unbind() }
    }

    // If user triggered Biometric Sensor Instant SOS from the lock screen, fire immediately once unlocked
    LaunchedEffect(pendingBiometricSosTrigger) {
        if (pendingBiometricSosTrigger) {
            onConsumePendingBiometricSos()
            onTriggerSos(cameraController, SosTriggerMethod.BIOMETRIC_SENSOR, quickInfoDraft)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Tactical Status Strip (responsive 2-row header to prevent crowding on compact phones)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AEGIS BEACON",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Share App (Link & QR Code) Quick Action (48dp touch target)
                        Surface(
                            onClick = onOpenAppShare,
                            color = ObsidianSurfaceHigh,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, EmeraldSecondary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .testTag("beacon_share_app_qr_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.QrCode2,
                                    contentDescription = "Share app via link and QR code",
                                    tint = EmeraldSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Online / Offline & Pending Sync Chip
                        Surface(
                            onClick = onSyncNow,
                            color = if (isOnline) EmeraldContainer else AmberContainer,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (isOnline) EmeraldSecondary.copy(alpha = 0.5f)
                                    else AmberTertiary.copy(alpha = 0.6f),
                                    RoundedCornerShape(20.dp)
                                )
                                .testTag("connectivity_sync_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                    contentDescription = if (isOnline) "Online" else "Offline mode",
                                    tint = if (isOnline) EmeraldSecondary else AmberTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = when {
                                        !isOnline && pendingSyncCount > 0 -> "OFFLINE ($pendingSyncCount)"
                                        !isOnline -> "OFFLINE"
                                        pendingSyncCount > 0 -> "SYNC ($pendingSyncCount)"
                                        else -> "ONLINE"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOnline) EmeraldSecondary else AmberTertiary
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Biometric SOS • 100m Radar • Multi-Phone Sync",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    BatteryMiniChip(battery = batteryStatus)
                }
            }

            // Live Incoming In-App SOS Alert Banner from another linked phone
            val externalActiveAlert = incomingActiveAlerts.firstOrNull {
                it.status == "ACTIVE" && it.id != activeSos?.inAppAlertId
            }
            if (externalActiveAlert != null) {
                IncomingInAppAlertBanner(
                    alert = externalActiveAlert,
                    currentUserId = currentUserId,
                    onAcknowledge = { onAcknowledgeInAppAlert(externalActiveAlert.id) },
                    onOpenMap = {
                        val uri = Uri.parse(
                            "geo:${externalActiveAlert.latitude},${externalActiveAlert.longitude}?q=${externalActiveAlert.latitude},${externalActiveAlert.longitude}(Aegis+SOS+${Uri.encode(externalActiveAlert.senderName)})"
                        )
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    }
                )
            }

            // Permissions Readiness Banner
            val missingPerms = !hasLocationPermission || !hasCameraPermission || !hasSmsPermission
            AnimatedVisibility(visible = missingPerms) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmberTertiary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = AmberTertiary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Activate Full Auto-SOS Sensors",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = buildString {
                                    val needed = mutableListOf<String>()
                                    if (!hasLocationPermission) needed.add("GPS")
                                    if (!hasCameraPermission) needed.add("Camera")
                                    if (!hasSmsPermission) needed.add("SMS")
                                    append("Enable ${needed.joinToString(", ")} for automatic alerts & evidence capture.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onRequestPermissions,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberTertiary,
                                contentColor = Color(0xFF1F1300)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("grant_permissions_button")
                        ) {
                            Text("Enable", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Active SOS Alert Control Panel OR Long-Press + Biometric Sensor SOS Triggers
            if (activeSos != null) {
                ActiveSosControlCard(
                    sos = activeSos,
                    batteryStatus = batteryStatus,
                    contacts = contacts,
                    onSendLiveInfo = { note ->
                        onSendInAppInfo(note)
                    },
                    onSendMmsPhoto = { path ->
                        val launched = EmergencySmsDispatcher.launchSmsPhotoComposer(
                            context = context,
                            photoFilePath = path,
                            contacts = contacts,
                            messageBody = activeSos.lastSmsBody
                        )
                        if (!launched) {
                            onShowMessage("No SMS/MMS messaging app available on this device.")
                        }
                    },
                    onRequestDisarm = onRequestDisarmSos
                )
            } else {
                Spacer(Modifier.height(2.dp))
                LongPressSosButton(
                    isArmed = true,
                    onActivated = {
                        onTriggerSos(cameraController, SosTriggerMethod.LONG_PRESS, quickInfoDraft)
                        quickInfoDraft = ""
                    }
                )

                // Dedicated Biometric Sensor Instant SOS Trigger Card
                val bioHardwareReady = biometricSensorStatus.capability == BiometricCapability.HARDWARE_READY
                Surface(
                    color = CrimsonContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, CrimsonPrimary.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
                        .testTag("biometric_sos_trigger_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = CrimsonPrimary.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Fingerprint,
                                        contentDescription = "Biometric sensor SOS trigger",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Biometric Sensor -> Instant SOS",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = if (biometricSensorStatus.canPromptSystemAuth) {
                                        "Press your phone's biometric sensor to immediately send SOS, photo, GPS & in-app alerts to linked phones."
                                    } else {
                                        biometricSensorStatus.detailMessage
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        if (biometricSensorStatus.canPromptSystemAuth) {
                            Button(
                                onClick = {
                                    onTriggerBiometricSensorSos(cameraController, quickInfoDraft)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonPrimary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("biometric_sensor_send_sos_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fingerprint,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (bioHardwareReady) {
                                        "Touch Biometric Sensor to Send SOS"
                                    } else {
                                        "Authenticate Device Sensor to Send SOS"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        } else {
                            Button(
                                onClick = onOpenBiometricEnroll,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberTertiary,
                                    contentColor = Color(0xFF1F1300)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("beacon_enroll_biometric_button")
                            ) {
                                Text("Enroll Phone Biometric Sensor", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Send Emergency Info Directly via App to Linked Phones
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, RoundedCornerShape(20.dp))
                    .testTag("in_app_info_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Devices,
                                contentDescription = null,
                                tint = EmeraldSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "SEND EMERGENCY INFO VIA APP",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            onClick = onNavigateToContacts,
                            color = EmeraldContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("linked_phones_chip")
                        ) {
                            Text(
                                text = "$linkedPhonesCount linked",
                                style = MonoTelemetryStyle,
                                color = EmeraldSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = quickInfoDraft,
                        onValueChange = { quickInfoDraft = it.take(500) },
                        placeholder = { Text("Add floor, landmark, medical note, or info to send via app...") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("emergency_info_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (quickInfoDraft.isNotBlank()) {
                                    onSendInAppInfo(quickInfoDraft)
                                    quickInfoDraft = ""
                                }
                            },
                            enabled = quickInfoDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSecondary,
                                contentColor = Color(0xFF042F2E)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("send_in_app_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Send Info via App", style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = onNavigateToContacts,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("pair_phones_shortcut_button")
                        ) {
                            Text("Pair Phone", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Live High-Precision GPS Telemetry Card
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, RoundedCornerShape(20.dp))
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
                            Icon(
                                imageVector = if (liveGpsFix != null) Icons.Filled.GpsFixed else Icons.Filled.GpsNotFixed,
                                contentDescription = null,
                                tint = if (liveGpsFix != null) EmeraldSecondary else AmberTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "HIGH-PRECISION GPS TELEMETRY",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            color = if (liveGpsFix != null) EmeraldContainer else AmberContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = liveGpsFix?.let { "±%.1fm".format(it.accuracyMeters) } ?: "LOCKING",
                                style = MonoTelemetryStyle,
                                color = if (liveGpsFix != null) EmeraldSecondary else AmberTertiary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LATITUDE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = liveGpsFix?.let { GeoUtils.formatCoord(it.latitude, true) }
                                    ?: "Awaiting GPS...",
                                style = MonoCoordinateStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LONGITUDE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = liveGpsFix?.let { GeoUtils.formatCoord(it.longitude, false) }
                                    ?: "Awaiting GPS...",
                                style = MonoCoordinateStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryMiniPill(
                            icon = Icons.Filled.Radar,
                            label = "100m Zone: $nearbyWithinRangeCount active",
                            tint = if (nearbyWithinRangeCount > 0) CrimsonBright else EmeraldSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMiniPill(
                            icon = Icons.Filled.People,
                            label = "${contacts.count { it.autoSmsEnabled }} SMS • $linkedPhonesCount App",
                            tint = if (contacts.isEmpty() && linkedPhonesCount == 0) AmberTertiary else EmeraldSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Live Battery Level & Active Endurance Monitor Card
            BatteryMonitorCard(
                battery = batteryStatus,
                isSosActive = activeSos != null,
                lowBatteryWarningsSent = activeSos?.lowBatteryWarningsSent ?: 0,
                hasContacts = contacts.any { it.autoSmsEnabled },
                onSendBatterySmsUpdate = {
                    if (contacts.any { it.autoSmsEnabled }) {
                        onSendBatteryStatusUpdate()
                    } else {
                        onNavigateToContacts()
                    }
                }
            )

            // Automatic CameraX Evidence Sensor Strip + Direct Photo-via-SMS Actions
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasCameraPermission) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, EmeraldSecondary.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        PreviewView(ctx).apply {
                                            scaleType = PreviewView.ScaleType.FILL_CENTER
                                            cameraController.bindCamera(
                                                lifecycleOwner = lifecycleOwner,
                                                previewView = this,
                                                onReadyChanged = onCameraReadyChanged
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Surface(
                                color = ObsidianSurfaceHigh,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = "Camera permission needed",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (cameraReady) "Auto-Camera & Photo SMS Armed" else "Auto-Camera & Photo SMS",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (cameraReady) {
                                    "Auto-captures a spot photo on SOS and opens SMS/MMS pre-addressed to your contacts."
                                } else {
                                    "Grant Camera permission for automatic capture, or pick a photo to send via SMS/MMS."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!cameraReady) {
                                    onRequestPermissions()
                                    return@Button
                                }
                                if (isSnappingPhotoSms) return@Button
                                isSnappingPhotoSms = true
                                scope.launch {
                                    val captured = cameraController
                                        .captureEmergencyPhoto("snap_${System.currentTimeMillis()}")
                                        .getOrNull()
                                    isSnappingPhotoSms = false
                                    if (captured != null) {
                                        val smsBody = EmergencySmsDispatcher.buildEmergencySmsBody(
                                            customMessage = quickInfoDraft.ifBlank { "EMERGENCY SPOT PHOTO ALERT! Need urgent help." },
                                            latitude = liveGpsFix?.latitude,
                                            longitude = liveGpsFix?.longitude,
                                            accuracyMeters = liveGpsFix?.accuracyMeters?.toDouble(),
                                            vaultRecordHash = null,
                                            hasPhoto = true,
                                            batteryStatus = batteryStatus
                                        )
                                        val launched = EmergencySmsDispatcher.launchSmsPhotoComposer(
                                            context = context,
                                            photoFilePath = captured.mmsShareFilePath,
                                            contacts = contacts,
                                            messageBody = smsBody
                                        )
                                        if (!launched) {
                                            onShowMessage("No SMS/MMS app available on this device.")
                                        }
                                    } else {
                                        onShowMessage("Unable to capture camera photo right now.")
                                    }
                                }
                            },
                            enabled = !isSnappingPhotoSms,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("snap_send_photo_sms_button")
                        ) {
                            Icon(Icons.Filled.Mms, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isSnappingPhotoSms) "Capturing..." else "Snap & SMS Photo",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_send_photo_sms_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Photo -> SMS", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun IncomingInAppAlertBanner(
    alert: InAppSosAlert,
    currentUserId: String,
    onAcknowledge: () -> Unit,
    onOpenMap: () -> Unit
) {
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
        color = CrimsonContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, CrimsonBright, RoundedCornerShape(20.dp))
            .testTag("incoming_in_app_alert_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = "Incoming emergency alert",
                    tint = CrimsonBright,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE IN-APP SOS • ${alert.senderName.uppercase()}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = "${alert.senderDevice} • Trigger: ${alert.triggerMethod.replace("_", " ")}",
                        style = MonoTelemetryStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = alert.alertMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )

            if (alert.extraInfo.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Info: ${alert.extraInfo}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (decodedPhoto != null) {
                Image(
                    bitmap = decodedPhoto,
                    contentDescription = "Captured emergency spot photo from ${alert.senderName}",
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
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenMap,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = CrimsonDeep
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Locate GPS", style = MaterialTheme.typography.labelMedium)
                }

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
                        .testTag("ack_incoming_alert_button")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (alreadyAcked) "Responding" else "Acknowledge",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun LongPressSosButton(
    isArmed: Boolean,
    onActivated: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var isPressing by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "sos_pulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(226.dp)
                .semantics {
                    contentDescription = "Emergency SOS button. Press and hold for 2 seconds to trigger alerts, camera capture, and nearby beacon."
                }
                .testTag("sos_long_press_button")
                .pointerInput(isArmed) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isPressing = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                        val holdJob = scope.launch {
                            val totalDurationMs = 1800L
                            val stepMs = 25L
                            var elapsed = 0L
                            var midPulseDone = false
                            while (elapsed < totalDurationMs && isPressing) {
                                delay(stepMs)
                                elapsed += stepMs
                                holdProgress = (elapsed.toFloat() / totalDurationMs).coerceIn(0f, 1f)
                                if (!midPulseDone && holdProgress >= 0.5f) {
                                    midPulseDone = true
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            if (isPressing && holdProgress >= 1f) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isPressing = false
                                holdProgress = 0f
                                onActivated()
                            }
                        }

                        waitForUpOrCancellation()
                        isPressing = false
                        holdJob.cancel()
                        holdProgress = 0f
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f

                drawCircle(
                    color = CrimsonPrimary.copy(alpha = pulseAlpha),
                    radius = maxR * pulseRadius,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = CrimsonPrimary.copy(alpha = 0.14f),
                    radius = maxR * 0.84f,
                    center = center
                )

                val ringRadius = maxR * 0.82f
                drawCircle(
                    color = ObsidianOutline,
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 8.dp.toPx())
                )

                if (holdProgress > 0f) {
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = 360f * holdProgress,
                        useCenter = false,
                        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                        size = Size(ringRadius * 2f, ringRadius * 2f),
                        style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                val coreRadius = maxR * (if (isPressing) 0.68f else 0.72f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(CrimsonBright, CrimsonPrimary, CrimsonDeep),
                        center = Offset(center.x, center.y - coreRadius * 0.25f),
                        radius = coreRadius * 1.3f
                    ),
                    radius = coreRadius,
                    center = center
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isPressing) "${((1f - holdProgress) * 1.8f + 0.1f).toInt().coerceAtLeast(1)}s" else "SOS",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color.White
                )
                Text(
                    text = if (isPressing) "KEEP HOLDING" else "PRESS & HOLD",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.sos_hold_instruction),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ActiveSosControlCard(
    sos: ActiveSosSession,
    batteryStatus: BatteryStatusSnapshot,
    contacts: List<CachedContactEntity>,
    onSendLiveInfo: (String) -> Unit,
    onSendMmsPhoto: (String) -> Unit,
    onRequestDisarm: () -> Unit
) {
    var liveNote by remember { mutableStateOf("") }

    Surface(
        color = CrimsonContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, CrimsonPrimary, RoundedCornerShape(24.dp))
            .testTag("active_sos_panel")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = CrimsonBright,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (sos.triggerMethod == SosTriggerMethod.BIOMETRIC_SENSOR) {
                                "BIOMETRIC SOS ACTIVE"
                            } else {
                                stringResource(R.string.sos_active_banner)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "ID: ${sos.incidentId.uppercase()} • ${sos.gpsTrailPointsCount} GPS Pings",
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                if (sos.isDispatching || sos.isDisarming) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            // Dispatch Checklist Summary
            Surface(
                color = Color.Black.copy(alpha = 0.3f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val smsText = sos.smsSummary?.let {
                        if (!it.permissionGranted) "SMS permission required (use MMS button below)"
                        else if (it.attemptedCount == 0) "No pre-registered SMS contacts configured"
                        else "Auto-SMS sent to ${it.sentCount}/${it.attemptedCount} emergency contacts"
                    } ?: "Dispatching automatic SMS alerts..."
                    StatusCheckLine(Icons.Filled.Sms, smsText)
                    StatusCheckLine(
                        Icons.Filled.Devices,
                        if (sos.inAppRecipientsCount > 0) {
                            "In-app alert streaming live to ${sos.inAppRecipientsCount} phone(s)"
                        } else if (sos.cachedOffline) {
                            "Offline mode: vault & SMS cached locally for auto-sync"
                        } else {
                            "In-app multi-phone dispatch initializing..."
                        }
                    )
                    StatusCheckLine(
                        Icons.Filled.Lock,
                        if (sos.photoCaptured) {
                            "Spot photo captured & AES-256 encrypted (${sos.photoHashPreview ?: ""})"
                        } else {
                            "SOS telemetry encrypted & sealed in Cloud Vault"
                        }
                    )
                    StatusCheckLine(
                        Icons.Filled.Radar,
                        if (sos.nearbyBroadcasted) {
                            "100m nearby emergency beacon broadcasting live GPS"
                        } else if (sos.cachedOffline) {
                            "Offline mode: queued locally — will broadcast on reconnect"
                        } else {
                            "Waiting for GPS lock to broadcast 100m nearby beacon"
                        }
                    )
                    val liveBat = sos.latestBatteryStatus ?: batteryStatus
                    StatusCheckLine(
                        batteryIconFor(liveBat),
                        buildString {
                            append("Battery ${liveBat.levelPercent}% (${liveBat.formattedActiveEndurance()}) sent to contacts")
                            if (sos.lowBatteryWarningsSent > 0) {
                                append(" • ${sos.lowBatteryWarningsSent} low-power alert sent")
                            }
                        }
                    )
                }
            }

            // Live In-App Emergency Info Push during active SOS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = liveNote,
                    onValueChange = { liveNote = it.take(500) },
                    placeholder = { Text("Send live update to linked phones...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (liveNote.isNotBlank()) {
                            onSendLiveInfo(liveNote)
                            liveNote = ""
                        }
                    },
                    enabled = liveNote.isNotBlank() && !sos.isDispatching,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = Color(0xFF042F2E)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send live update")
                }
            }

            // One-tap MMS Emergency Photo Attachment Dispatcher
            if (!sos.mmsPhotoPath.isNullOrBlank()) {
                Button(
                    onClick = { onSendMmsPhoto(sos.mmsPhotoPath) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = CrimsonDeep
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("send_mms_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mms,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (contacts.isNotEmpty()) {
                            "Attach & Send Spot Photo via MMS/SMS"
                        } else {
                            "Share Captured Spot Photo via MMS/SMS"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Biometric-Protected Disarm Button (disabled while initial dispatch or disarm is in flight)
            OutlinedButton(
                onClick = onRequestDisarm,
                enabled = !sos.isDispatching && !sos.isDisarming,
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("disarm_sos_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Fingerprint,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        sos.isDispatching -> "Dispatching SOS..."
                        sos.isDisarming -> "Disarming & Sealing Vault..."
                        else -> "Verify Biometrics to Disarm SOS"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun StatusCheckLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = EmeraldSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White
        )
    }
}

@Composable
private fun TelemetryMiniPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
