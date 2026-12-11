package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CachedContactEntity
import com.example.data.local.CachedVaultRecordEntity
import com.example.data.remote.AegisRepository
import com.example.data.remote.GeoUtils
import com.example.data.remote.InAppSosAlert
import com.example.data.remote.LinkedPhone
import com.example.data.remote.MultiPhoneAlertRepository
import com.example.data.remote.NearbyBeaconWithDistance
import com.example.data.remote.SosTriggerMethod
import com.example.data.remote.UserSecurityProfile
import com.example.hardware.BatteryMonitor
import com.example.hardware.BatteryStatusSnapshot
import com.example.hardware.ConnectivityMonitor
import com.example.hardware.EmergencyCameraController
import com.example.hardware.EmergencySmsDispatcher
import com.example.hardware.LiveGpsFix
import com.example.hardware.LocationTracker
import com.example.hardware.SmsDispatchSummary
import kotlin.math.abs
import com.example.security.LocalSecuritySettings
import com.example.security.SecurityPreferences
import com.example.security.VaultCryptoManager
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ActiveSosSession(
    val incidentId: String,
    val vaultRecordId: String? = null,
    val beaconId: String? = null,
    val inAppAlertId: String? = null,
    val triggerMethod: String = SosTriggerMethod.LONG_PRESS,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val isDispatching: Boolean = true,
    val isDisarming: Boolean = false,
    val smsSummary: SmsDispatchSummary? = null,
    val mmsPhotoPath: String? = null,
    val photoCaptured: Boolean = false,
    val photoHashPreview: String? = null,
    val nearbyBroadcasted: Boolean = false,
    val inAppRecipientsCount: Int = 0,
    val cachedOffline: Boolean = false,
    val gpsTrailPointsCount: Int = 0,
    val lastSmsBody: String = "",
    val lastExtraInfo: String = "",
    val initialBatteryStatus: BatteryStatusSnapshot? = null,
    val latestBatteryStatus: BatteryStatusSnapshot? = null,
    val lastLowBatteryAlertThreshold: Int = 100,
    val lowBatteryWarningsSent: Int = 0,
    val lastSyncedBatteryPercent: Int = -1,
    val lastSyncedChargingState: Boolean = false
)

data class DecryptedEvidencePreview(
    val record: CachedVaultRecordEntity,
    val bitmap: Bitmap?,
    val plainMetadataText: String?,
    val integrityVerified: Boolean,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class AegisViewModel(
    private val appContext: Context,
    private val repository: AegisRepository,
    private val multiPhoneRepository: MultiPhoneAlertRepository,
    private val locationTracker: LocationTracker,
    private val connectivityMonitor: ConnectivityMonitor,
    private val batteryMonitor: BatteryMonitor,
    private val securityPreferences: SecurityPreferences,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String
) : ViewModel() {

    private var locationJob: Job? = null
    private var lastTrailPushMillis: Long = 0L

    private val _liveGpsFix = MutableStateFlow<LiveGpsFix?>(null)
    val liveGpsFix: StateFlow<LiveGpsFix?> = _liveGpsFix.asStateFlow()

    private val _activeSos = MutableStateFlow<ActiveSosSession?>(null)
    val activeSos: StateFlow<ActiveSosSession?> = _activeSos.asStateFlow()

    private val _personalPairingCode = MutableStateFlow(
        multiPhoneRepository.derivePersonalPairingCode(currentUserId)
    )
    val personalPairingCode: StateFlow<String> = _personalPairingCode.asStateFlow()

    private val _pendingBiometricSosTrigger = MutableStateFlow(false)
    val pendingBiometricSosTrigger: StateFlow<Boolean> = _pendingBiometricSosTrigger.asStateFlow()

    private val _appUnlocked = MutableStateFlow(false)
    val appUnlocked: StateFlow<Boolean> = _appUnlocked.asStateFlow()

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private val _biometricAuthError = MutableStateFlow<String?>(null)
    val biometricAuthError: StateFlow<String?> = _biometricAuthError.asStateFlow()

    private val _cameraReady = MutableStateFlow(false)
    val cameraReady: StateFlow<Boolean> = _cameraReady.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _decryptedPreview = MutableStateFlow<DecryptedEvidencePreview?>(null)
    val decryptedPreview: StateFlow<DecryptedEvidencePreview?> = _decryptedPreview.asStateFlow()

    val isOnline: StateFlow<Boolean> = connectivityMonitor.observeOnlineStatus()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = connectivityMonitor.isCurrentlyOnline()
        )

    val batteryStatus: StateFlow<BatteryStatusSnapshot> = batteryMonitor.observeBatteryStatus()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = batteryMonitor.getCurrentSnapshot()
        )

    val localSecuritySettings: StateFlow<LocalSecuritySettings> = securityPreferences.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LocalSecuritySettings()
        )

    val securityProfileState: StateFlow<UiState<UserSecurityProfile>> =
        repository.observeSecurityProfile(currentUserId)
            .map<UserSecurityProfile?, UiState<UserSecurityProfile>> { profile ->
                UiState.Success(
                    profile ?: UserSecurityProfile(
                        id = currentUserId,
                        userId = currentUserId,
                        displayName = userDisplayName.ifBlank { "Aegis User" }
                    )
                )
            }
            .catch { error ->
                val root = unwrapOrRethrow(error)
                Log.w(TAG, "Profile listener error", root)
                emit(UiState.Error(root.message ?: "Unable to sync security profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    // Offline-first Room contacts stream (always available offline!)
    val contacts: StateFlow<List<CachedContactEntity>> = repository.observeCachedContacts(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    // Offline-first Room vault records stream (always available offline!)
    val vaultRecords: StateFlow<List<CachedVaultRecordEntity>> =
        repository.observeCachedVaultRecords(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    // Linked peer phones installed with Aegis SOS for real-time in-app SOS alerts
    val linkedPhones: StateFlow<List<LinkedPhone>> =
        multiPhoneRepository.observeLinkedPhones(currentUserId)
            .catch { error ->
                val root = unwrapOrRethrow(error)
                Log.w(TAG, "Linked phones listener paused: ${root.message}")
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    // Real-time incoming in-app SOS alerts across all linked phones & user's own devices
    val incomingInAppAlerts: StateFlow<List<InAppSosAlert>> =
        multiPhoneRepository.observeIncomingInAppAlerts(currentUserId)
            .catch { error ->
                val root = unwrapOrRethrow(error)
                Log.w(TAG, "Incoming in-app alerts listener paused: ${root.message}")
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    // Real-time 100m perimeter nearby beacons stream keyed by user's current spatial grid cell
    val nearbyBeaconsState: StateFlow<UiState<List<NearbyBeaconWithDistance>>> = _liveGpsFix
        .map { fix ->
            fix?.let { Triple(GeoUtils.gridCellFor(it.latitude, it.longitude), it.latitude, it.longitude) }
        }
        .distinctUntilChanged { old, new -> old?.first == new?.first }
        .flatMapLatest { cellInfo ->
            if (cellInfo == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                combine(
                    repository.observeNearbyActiveBeacons(cellInfo.second, cellInfo.third),
                    _liveGpsFix,
                    securityProfileState
                ) { beacons, currentFix, profileState ->
                    val fix = currentFix ?: return@combine emptyList()
                    val radiusLimit = (profileState as? UiState.Success)?.data?.nearbyRadiusMeters ?: 100.0
                    beacons.map { beacon ->
                        val dist = GeoUtils.distanceMeters(
                            fix.latitude,
                            fix.longitude,
                            beacon.latitude,
                            beacon.longitude
                        )
                        val bearing = GeoUtils.bearingDegrees(
                            fix.latitude,
                            fix.longitude,
                            beacon.latitude,
                            beacon.longitude
                        )
                        NearbyBeaconWithDistance(
                            beacon = beacon,
                            distanceMeters = dist,
                            bearingDegrees = bearing,
                            withinRange = dist <= radiusLimit
                        )
                    }.sortedBy { it.distanceMeters }
                }
                    .map<List<NearbyBeaconWithDistance>, UiState<List<NearbyBeaconWithDistance>>> {
                        UiState.Success(it)
                    }
                    .catch { error ->
                        val root = unwrapOrRethrow(error)
                        Log.w(TAG, "Nearby beacons listener error", root)
                        emit(UiState.Error(root.message ?: "Unable to observe nearby alerts"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            val safeName = userDisplayName.ifBlank { "Aegis User" }
            repository.ensureDefaultSecurityProfile(safeName)
            multiPhoneRepository.ensurePersonalPairingCode(safeName).onSuccess { code ->
                _personalPairingCode.value = code
            }
        }

        // Keep Firestore -> Room mirror listeners active while authenticated
        viewModelScope.launch {
            repository.observeRemoteContacts(currentUserId)
                .catch { error ->
                    val root = unwrapOrRethrow(error)
                    Log.w(TAG, "Remote contacts mirror paused: ${root.message}")
                }
                .collect { /* mirrored to Room inside repository */ }
        }

        viewModelScope.launch {
            repository.observeRemoteVaultRecords(currentUserId)
                .catch { error ->
                    val root = unwrapOrRethrow(error)
                    Log.w(TAG, "Remote vault mirror paused: ${root.message}")
                }
                .collect { /* mirrored to Room inside repository */ }
        }

        // Auto-sync offline cache queue whenever connectivity transitions back online
        viewModelScope.launch {
            isOnline.collect { online ->
                if (online) {
                    syncOfflineCacheNow(silent = true)
                }
            }
        }

        // Live Battery Monitor watchdog during an active SOS session:
        // automatically dispatches 15% & 5% low-battery warnings via SMS and syncs power updates in-app
        viewModelScope.launch {
            batteryStatus.collect { battery ->
                handleLiveBatteryTickDuringSos(battery)
            }
        }
    }

    private fun handleLiveBatteryTickDuringSos(battery: BatteryStatusSnapshot) {
        val sos = _activeSos.value ?: return
        if (sos.isDispatching || sos.isDisarming) return

        // Always keep live battery snapshot current in ActiveSosSession
        _activeSos.update { it?.copy(latestBatteryStatus = battery) }

        // 1. Automatic low-battery SMS threshold watchdog (15% Low Power & 5% Critical Shutdown)
        if (!battery.isCharging) {
            val crossedThreshold = when {
                battery.levelPercent <= 5 && sos.lastLowBatteryAlertThreshold > 5 -> 5
                battery.levelPercent <= 15 && sos.lastLowBatteryAlertThreshold > 15 -> 15
                else -> null
            }
            if (crossedThreshold != null) {
                _activeSos.update {
                    it?.copy(lastLowBatteryAlertThreshold = crossedThreshold)
                }
                viewModelScope.launch {
                    val contactList = repository.getEmergencyContactsOfflineSafe(currentUserId)
                    val fix = _liveGpsFix.value
                    val warningBody = EmergencySmsDispatcher.buildBatteryStatusUpdateSmsBody(
                        batteryStatus = battery,
                        latitude = fix?.latitude,
                        longitude = fix?.longitude,
                        accuracyMeters = fix?.accuracyMeters?.toDouble(),
                        isCriticalAutoWarning = true
                    )
                    val summary = withContext(Dispatchers.IO) {
                        EmergencySmsDispatcher.dispatchAutomaticSms(appContext, contactList, warningBody)
                    }
                    if (summary.sentCount > 0) {
                        _activeSos.update {
                            it?.copy(
                                lowBatteryWarningsSent = it.lowBatteryWarningsSent + 1,
                                lastSmsBody = warningBody
                            )
                        }
                        _statusBanner.value =
                            "Low battery (${battery.levelPercent}%): auto-warning SMS sent to ${summary.sentCount} contact(s)."
                    }
                }
            }
        }

        // 2. Live in-app multi-phone battery update on >= 5% drop or charging state change
        val shouldSyncInApp = isOnline.value &&
            !sos.inAppAlertId.isNullOrBlank() &&
            (sos.lastSyncedBatteryPercent < 0 ||
                abs(battery.levelPercent - sos.lastSyncedBatteryPercent) >= 5 ||
                battery.isCharging != sos.lastSyncedChargingState)

        if (shouldSyncInApp) {
            val alertId = sos.inAppAlertId ?: return
            _activeSos.update {
                it?.copy(
                    lastSyncedBatteryPercent = battery.levelPercent,
                    lastSyncedChargingState = battery.isCharging
                )
            }
            viewModelScope.launch {
                val fix = _liveGpsFix.value
                val updatedExtraInfo = composeInAppExtraInfo(sos.lastExtraInfo, battery)
                multiPhoneRepository.updateInAppSosAlertLive(
                    alertId = alertId,
                    latitude = fix?.latitude ?: 0.0,
                    longitude = fix?.longitude ?: 0.0,
                    accuracyMeters = fix?.accuracyMeters?.toDouble() ?: 0.0,
                    extraInfo = updatedExtraInfo
                )
            }
        }
    }

    private fun composeInAppExtraInfo(userNote: String, battery: BatteryStatusSnapshot): String {
        val batLine = battery.toSmsStatusLine()
        val combined = if (userNote.isNotBlank()) {
            "$batLine | $userNote"
        } else {
            batLine
        }
        return combined.take(500)
    }

    private fun composeBeaconMessageWithBattery(baseMessage: String, battery: BatteryStatusSnapshot): String {
        val tag = battery.toCompactTag()
        val maxBaseLen = (240 - tag.length - 1).coerceAtLeast(10)
        return "${baseMessage.take(maxBaseLen)} $tag".take(240)
    }

    fun startLocationTracking() {
        if (locationJob?.isActive == true) return
        locationJob = viewModelScope.launch {
            locationTracker.observeHighPrecisionLocation()
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Location stream stopped: ${e.message}")
                }
                .collect { fix ->
                    _liveGpsFix.value = fix
                    val sos = _activeSos.value
                    if (sos != null) {
                        val now = System.currentTimeMillis()
                        if (now - lastTrailPushMillis >= 5_000L) {
                            lastTrailPushMillis = now
                            pushLiveSosLocationUpdate(sos, fix)
                        }
                    }
                }
        }
    }

    private fun pushLiveSosLocationUpdate(sos: ActiveSosSession, fix: LiveGpsFix) {
        viewModelScope.launch {
            val online = isOnline.value
            repository.recordLocationBreadcrumb(
                incidentId = sos.incidentId,
                latitude = fix.latitude,
                longitude = fix.longitude,
                accuracyMeters = fix.accuracyMeters.toDouble(),
                speedMps = fix.speedMps.toDouble(),
                isOnline = online
            )
            if (online && !sos.beaconId.isNullOrBlank()) {
                repository.updateLiveBeaconPosition(
                    beaconId = sos.beaconId,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    accuracyMeters = fix.accuracyMeters.toDouble()
                )
            }
            if (online && !sos.inAppAlertId.isNullOrBlank()) {
                multiPhoneRepository.updateInAppSosAlertLive(
                    alertId = sos.inAppAlertId,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    accuracyMeters = fix.accuracyMeters.toDouble()
                )
            }
            _activeSos.update { current ->
                current?.copy(gpsTrailPointsCount = current.gpsTrailPointsCount + 1)
            }
        }
    }

    fun setCameraReady(ready: Boolean) {
        _cameraReady.value = ready
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun requestBiometricSosAfterUnlock() {
        _pendingBiometricSosTrigger.value = true
    }

    fun consumePendingBiometricSosTrigger() {
        _pendingBiometricSosTrigger.value = false
    }

    /**
     * Full end-to-end Emergency SOS pipeline triggered by either:
     * - Phone Biometric Sensor Instant Trigger (`SosTriggerMethod.BIOMETRIC_SENSOR`)
     * - Long-Press SOS Button (`SosTriggerMethod.LONG_PRESS`)
     * Dispatches: GPS lock, automatic CameraX spot photo, AES-256-GCM Cloud Vault encryption,
     * automatic SMS + MMS path, 100m nearby radar beacon, and real-time in-app alerts to all linked phones.
     */
    fun triggerEmergencySos(
        context: Context,
        cameraController: EmergencyCameraController,
        triggerMethod: String = SosTriggerMethod.LONG_PRESS,
        extraInfo: String = ""
    ) {
        if (_activeSos.value?.isDispatching == true) return
        val incidentId = "sos_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val online = isOnline.value
        val profile = (securityProfileState.value as? UiState.Success)?.data
            ?: UserSecurityProfile(userId = currentUserId, displayName = userDisplayName)
        val cleanExtraInfo = extraInfo.trim().take(500)

        val battery = batteryMonitor.getCurrentSnapshot()
        val initialThreshold = when {
            battery.levelPercent <= 5 -> 5
            battery.levelPercent <= 15 -> 15
            else -> 100
        }

        _activeSos.value = ActiveSosSession(
            incidentId = incidentId,
            triggerMethod = triggerMethod,
            startedAtMillis = System.currentTimeMillis(),
            isDispatching = true,
            cachedOffline = !online,
            lastExtraInfo = cleanExtraInfo,
            initialBatteryStatus = battery,
            latestBatteryStatus = battery,
            lastLowBatteryAlertThreshold = initialThreshold,
            lastSyncedBatteryPercent = battery.levelPercent,
            lastSyncedChargingState = battery.isCharging
        )
        lastTrailPushMillis = System.currentTimeMillis()

        viewModelScope.launch {
            // 1. Obtain highest-precision GPS fix available
            val fix = _liveGpsFix.value ?: locationTracker.getLastKnownFix()
            val lat = fix?.latitude ?: 0.0
            val lng = fix?.longitude ?: 0.0
            val accuracy = fix?.accuracyMeters?.toDouble() ?: 0.0

            // 2. Automatic CameraX capture from emergency spot
            val capturedPhoto = if (profile.autoCameraEnabled && cameraController.isReady()) {
                cameraController.captureEmergencyPhoto(incidentId).getOrNull()
            } else {
                null
            }

            // 3. Hardware-backed AES-256-GCM encryption (including battery endurance telemetry)
            val encrypted = withContext(Dispatchers.Default) {
                val rawBytes = capturedPhoto?.compressedJpegBytes
                    ?: buildString {
                        append("AEGIS_SOS_INCIDENT=").append(incidentId).append("\n")
                        append("TRIGGER=").append(triggerMethod).append("\n")
                        append("LAT=").append(lat).append("\n")
                        append("LNG=").append(lng).append("\n")
                        append("ACCURACY_M=").append(accuracy).append("\n")
                        append(battery.toVaultTelemetryBlock()).append("\n")
                        append("MESSAGE=").append(profile.customSosMessage)
                        if (cleanExtraInfo.isNotBlank()) {
                            append("\nINFO=").append(cleanExtraInfo)
                        }
                    }.toByteArray(Charsets.UTF_8)
                VaultCryptoManager.encryptBytes(rawBytes)
            }

            // 4. Automatic SMS dispatch to pre-registered contacts (with live battery status & endurance)
            val contactList = repository.getEmergencyContactsOfflineSafe(currentUserId)
            val combinedSmsPrompt = if (cleanExtraInfo.isNotBlank()) {
                "${profile.customSosMessage} Details: $cleanExtraInfo"
            } else {
                profile.customSosMessage
            }
            val smsBody = EmergencySmsDispatcher.buildEmergencySmsBody(
                customMessage = combinedSmsPrompt,
                latitude = fix?.latitude,
                longitude = fix?.longitude,
                accuracyMeters = fix?.accuracyMeters?.toDouble(),
                vaultRecordHash = encrypted.sha256Hash,
                hasPhoto = capturedPhoto != null,
                batteryStatus = battery
            )
            val smsSummary = withContext(Dispatchers.IO) {
                EmergencySmsDispatcher.dispatchAutomaticSms(context, contactList, smsBody)
            }

            // 5. Broadcast 100-meter Nearby Emergency Beacon (with compact battery status tag)
            val alias = profile.displayName.split(" ").firstOrNull().orEmpty()
                .ifBlank { "Aegis User" }
                .take(40)
            val beaconResult = if (fix != null) {
                repository.broadcastNearbyBeacon(
                    senderAlias = alias,
                    latitude = lat,
                    longitude = lng,
                    accuracyMeters = accuracy,
                    radiusMeters = profile.nearbyRadiusMeters,
                    alertMessage = composeBeaconMessageWithBattery(combinedSmsPrompt, battery),
                    isOnline = online
                )
            } else {
                Result.failure(IllegalStateException("GPS fix pending"))
            }

            // 6. Real-Time In-App SOS Dispatch to all linked phones (with live battery telemetry)
            val peerUids = linkedPhones.value.map { it.peerUid }
            val inAppExtraWithBattery = composeInAppExtraInfo(cleanExtraInfo, battery)
            val inAppAlertResult = if (online) {
                multiPhoneRepository.sendInAppSosAlert(
                    incidentId = incidentId,
                    senderName = profile.displayName.ifBlank { userDisplayName },
                    triggerMethod = triggerMethod,
                    alertMessage = profile.customSosMessage,
                    extraInfo = inAppExtraWithBattery,
                    latitude = lat,
                    longitude = lng,
                    accuracyMeters = accuracy,
                    photoJpegBytes = capturedPhoto?.compressedJpegBytes,
                    linkedPeerUids = peerUids
                )
            } else {
                Result.failure(IllegalStateException("Offline"))
            }

            // 7. Seal encrypted evidence into Cloud Vault (with instant Room offline cache)
            val vaultResult = repository.saveEncryptedVaultRecord(
                incidentId = incidentId,
                cipherTextBase64 = encrypted.cipherTextBase64,
                ivBase64 = encrypted.ivBase64,
                sha256Hash = encrypted.sha256Hash,
                hasPhotoEvidence = capturedPhoto != null,
                localMmsFilePath = capturedPhoto?.mmsShareFilePath,
                latitude = lat,
                longitude = lng,
                accuracyMeters = accuracy,
                smsRecipientsCount = smsSummary.sentCount,
                nearbyAlertSent = beaconResult.isSuccess,
                isOnline = online
            )

            // 8. Record initial GPS breadcrumb
            if (fix != null) {
                repository.recordLocationBreadcrumb(
                    incidentId = incidentId,
                    latitude = lat,
                    longitude = lng,
                    accuracyMeters = accuracy,
                    speedMps = fix.speedMps.toDouble(),
                    isOnline = online
                )
            }

            val totalInAppPhones = (peerUids + currentUserId).distinct().size
            _activeSos.value = ActiveSosSession(
                incidentId = incidentId,
                vaultRecordId = vaultResult.getOrNull(),
                beaconId = beaconResult.getOrNull(),
                inAppAlertId = inAppAlertResult.getOrNull(),
                triggerMethod = triggerMethod,
                startedAtMillis = System.currentTimeMillis(),
                isDispatching = false,
                isDisarming = false,
                smsSummary = smsSummary,
                mmsPhotoPath = capturedPhoto?.mmsShareFilePath,
                photoCaptured = capturedPhoto != null,
                photoHashPreview = encrypted.sha256Hash.take(16),
                nearbyBroadcasted = beaconResult.isSuccess,
                inAppRecipientsCount = if (inAppAlertResult.isSuccess) totalInAppPhones else 0,
                cachedOffline = !online,
                gpsTrailPointsCount = if (fix != null) 1 else 0,
                lastSmsBody = smsBody,
                lastExtraInfo = cleanExtraInfo,
                initialBatteryStatus = battery,
                latestBatteryStatus = batteryMonitor.getCurrentSnapshot(),
                lastLowBatteryAlertThreshold = initialThreshold,
                lowBatteryWarningsSent = 0,
                lastSyncedBatteryPercent = battery.levelPercent,
                lastSyncedChargingState = battery.isCharging
            )

            val triggerLabel = if (triggerMethod == SosTriggerMethod.BIOMETRIC_SENSOR) {
                "Biometric SOS sent"
            } else {
                "SOS triggered"
            }
            _statusBanner.value = buildString {
                append("$triggerLabel (Bat ${battery.levelPercent}%): ")
                if (capturedPhoto != null) append("Photo encrypted • ")
                if (inAppAlertResult.isSuccess) append("In-app alert live • ")
                append("SMS ${smsSummary.sentCount}/${smsSummary.attemptedCount} • ")
                if (online) append("Cloud Vault synced") else append("Cached offline")
            }
        }
    }

    /**
     * Dispatches a fresh live battery level, active runtime estimate, and GPS fix to all
     * pre-registered emergency contacts via SMS (and linked phones in-app if online).
     */
    fun sendLiveBatteryStatusUpdate() {
        val battery = batteryMonitor.getCurrentSnapshot()
        val fix = _liveGpsFix.value
        val active = _activeSos.value
        viewModelScope.launch {
            val contactList = repository.getEmergencyContactsOfflineSafe(currentUserId)
            val smsBody = EmergencySmsDispatcher.buildBatteryStatusUpdateSmsBody(
                batteryStatus = battery,
                latitude = fix?.latitude,
                longitude = fix?.longitude,
                accuracyMeters = fix?.accuracyMeters?.toDouble(),
                isCriticalAutoWarning = false
            )
            val smsSummary = withContext(Dispatchers.IO) {
                EmergencySmsDispatcher.dispatchAutomaticSms(appContext, contactList, smsBody)
            }
            if (isOnline.value && active != null && !active.inAppAlertId.isNullOrBlank()) {
                multiPhoneRepository.updateInAppSosAlertLive(
                    alertId = active.inAppAlertId,
                    latitude = fix?.latitude ?: 0.0,
                    longitude = fix?.longitude ?: 0.0,
                    accuracyMeters = fix?.accuracyMeters?.toDouble() ?: 0.0,
                    extraInfo = composeInAppExtraInfo(active.lastExtraInfo, battery)
                )
            }
            _statusBanner.value = when {
                !smsSummary.permissionGranted -> "Grant SMS permission to send battery updates automatically."
                smsSummary.attemptedCount == 0 -> "Add emergency contacts first to send battery status updates."
                smsSummary.sentCount > 0 ->
                    "Battery status (${battery.levelPercent}% • ${battery.formattedActiveEndurance()}) sent to ${smsSummary.sentCount} contact(s)."
                else -> "Unable to send battery status SMS right now."
            }
        }
    }

    /**
     * Sends custom emergency details directly via the app to all linked phones
     * (either updating an active SOS alert in real time or sending a standalone in-app info alert).
     */
    fun sendInAppEmergencyInfo(infoText: String) {
        val clean = infoText.trim().take(500)
        if (clean.isEmpty()) {
            _statusBanner.value = "Enter emergency info to send via the app."
            return
        }
        if (!isOnline.value) {
            _statusBanner.value = "Connect to the internet to send live in-app updates to linked phones."
            return
        }
        val active = _activeSos.value
        val fix = _liveGpsFix.value
        val profile = (securityProfileState.value as? UiState.Success)?.data
            ?: UserSecurityProfile(userId = currentUserId, displayName = userDisplayName)

        val battery = batteryMonitor.getCurrentSnapshot()
        val extraWithBattery = composeInAppExtraInfo(clean, battery)

        viewModelScope.launch {
            val result = if (active != null && !active.inAppAlertId.isNullOrBlank()) {
                multiPhoneRepository.updateInAppSosAlertLive(
                    alertId = active.inAppAlertId,
                    latitude = fix?.latitude ?: 0.0,
                    longitude = fix?.longitude ?: 0.0,
                    accuracyMeters = fix?.accuracyMeters?.toDouble() ?: 0.0,
                    extraInfo = extraWithBattery
                ).onSuccess {
                    _activeSos.update {
                        it?.copy(
                            lastExtraInfo = clean,
                            lastSyncedBatteryPercent = battery.levelPercent,
                            lastSyncedChargingState = battery.isCharging
                        )
                    }
                }
            } else {
                val peerUids = linkedPhones.value.map { it.peerUid }
                multiPhoneRepository.sendInAppSosAlert(
                    incidentId = "info_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    senderName = profile.displayName.ifBlank { userDisplayName },
                    triggerMethod = SosTriggerMethod.IN_APP_INFO,
                    alertMessage = "Emergency Info Update from ${profile.displayName.ifBlank { userDisplayName }}",
                    extraInfo = extraWithBattery,
                    latitude = fix?.latitude ?: 0.0,
                    longitude = fix?.longitude ?: 0.0,
                    accuracyMeters = fix?.accuracyMeters?.toDouble() ?: 0.0,
                    photoJpegBytes = null,
                    linkedPeerUids = peerUids
                ).map { Unit }
            }

            _statusBanner.value = result.fold(
                onSuccess = {
                    val count = linkedPhones.value.size
                    if (count > 0) "Emergency info sent in-app to $count linked phone(s) & your devices."
                    else "Emergency info synced in-app to your signed-in phones."
                },
                onFailure = { it.message ?: "Unable to send in-app emergency info." }
            )
        }
    }

    fun linkPhoneByCode(code: String) {
        viewModelScope.launch {
            val result = multiPhoneRepository.linkPhoneByPairingCode(code)
            _statusBanner.value = result.fold(
                onSuccess = { linked ->
                    "Linked ${linked.peerName} (${linked.peerDeviceLabel}) for live in-app SOS alerts."
                },
                onFailure = { it.message ?: "Unable to pair phone with that code." }
            )
        }
    }

    fun unlinkPhone(linkId: String) {
        viewModelScope.launch {
            val result = multiPhoneRepository.unlinkPhone(linkId)
            if (result.isSuccess) {
                _statusBanner.value = "Unlinked phone from in-app SOS delivery."
            } else {
                _statusBanner.value = result.exceptionOrNull()?.message ?: "Unable to unlink phone."
            }
        }
    }

    fun acknowledgeInAppAlert(alertId: String) {
        viewModelScope.launch {
            val result = multiPhoneRepository.acknowledgeInAppAlert(alertId)
            if (result.isSuccess) {
                _statusBanner.value = "Alert acknowledged — sender notified you are responding."
            }
        }
    }

    fun resolveSentInAppAlert(alertId: String) {
        viewModelScope.launch {
            val result = multiPhoneRepository.resolveInAppSosAlert(alertId)
            if (result.isSuccess) {
                _statusBanner.value = "In-app alert marked resolved."
            }
        }
    }

    fun disarmActiveSos() {
        val current = _activeSos.value ?: return
        if (current.isDisarming) return
        _activeSos.update { it?.copy(isDisarming = true) }
        val online = isOnline.value
        viewModelScope.launch {
            current.beaconId?.let { repository.resolveNearbyBeacon(it, online) }
            current.inAppAlertId?.let { if (online) multiPhoneRepository.resolveInAppSosAlert(it) }
            current.vaultRecordId?.let { repository.resolveVaultRecord(it, online) }
            _activeSos.value = null
            _statusBanner.value = "SOS disarmed & sealed in Encrypted Cloud Vault."
        }
    }

    // --- Contacts Management ---

    fun saveContact(
        contactId: String?,
        name: String,
        phoneNumber: String,
        relationship: String,
        autoSmsEnabled: Boolean,
        priorityOrder: Int
    ) {
        viewModelScope.launch {
            val result = repository.saveContact(
                contactId = contactId,
                name = name,
                phoneNumber = phoneNumber,
                relationship = relationship,
                autoSmsEnabled = autoSmsEnabled,
                priorityOrder = priorityOrder,
                isOnline = isOnline.value
            )
            _statusBanner.value = result.fold(
                onSuccess = {
                    if (isOnline.value) "Emergency contact saved & synced."
                    else "Contact saved offline — will sync when online."
                },
                onFailure = { it.message ?: "Failed to save contact." }
            )
        }
    }

    fun deleteContact(contactId: String) {
        viewModelScope.launch {
            val result = repository.deleteContact(contactId, isOnline.value)
            if (result.isFailure) {
                _statusBanner.value = result.exceptionOrNull()?.message ?: "Failed to delete contact."
            }
        }
    }

    // --- Encrypted Cloud Vault & Biometrics ---

    fun unlockAppSession() {
        _appUnlocked.value = true
        _biometricAuthError.value = null
    }

    fun lockAppSession() {
        _appUnlocked.value = false
        _vaultUnlocked.value = false
        _decryptedPreview.value = null
    }

    fun setBiometricAuthError(message: String?) {
        _biometricAuthError.value = message
    }

    fun postStatusBanner(message: String) {
        _statusBanner.value = message
    }

    fun unlockVault() {
        _vaultUnlocked.value = true
        _biometricAuthError.value = null
    }

    fun lockVault() {
        _vaultUnlocked.value = false
        _decryptedPreview.value = null
    }

    fun verifyCustomPin(pin: String): Boolean {
        val settings = localSecuritySettings.value
        val hash = settings.pinHash ?: return false
        val salt = settings.pinSalt ?: return false
        return VaultCryptoManager.verifyPin(pin, salt, hash)
    }

    fun saveCustomPin(pin: String) {
        if (pin.length < 4) {
            _statusBanner.value = "Security PIN must be at least 4 digits."
            return
        }
        viewModelScope.launch {
            securityPreferences.saveCustomPin(pin)
            _statusBanner.value = "Encrypted Security PIN updated."
        }
    }

    fun updateSecuritySettings(
        biometricLockEnabled: Boolean,
        autoCameraEnabled: Boolean,
        nearbyRadiusMeters: Double,
        customSosMessage: String
    ) {
        viewModelScope.launch {
            securityPreferences.setBiometricRequired(biometricLockEnabled)
            val currentName = (securityProfileState.value as? UiState.Success)?.data?.displayName
                ?: userDisplayName
            val result = repository.updateSecurityProfile(
                displayName = currentName,
                biometricLockEnabled = biometricLockEnabled,
                autoCameraEnabled = autoCameraEnabled,
                nearbyRadiusMeters = nearbyRadiusMeters,
                customSosMessage = customSosMessage
            )
            _statusBanner.value = result.fold(
                onSuccess = { "Security configuration updated." },
                onFailure = { it.message ?: "Saved locally; cloud sync pending." }
            )
        }
    }

    fun inspectEncryptedRecord(record: CachedVaultRecordEntity) {
        viewModelScope.launch {
            val preview = withContext(Dispatchers.Default) {
                val decrypted = VaultCryptoManager.decryptBytes(
                    cipherTextBase64 = record.cipherTextBase64,
                    ivBase64 = record.ivBase64
                )
                decrypted.fold(
                    onSuccess = { plainBytes ->
                        val computedHash = VaultCryptoManager.sha256Hex(plainBytes)
                        val verified = computedHash.equals(record.sha256Hash, ignoreCase = true)
                        if (record.hasPhotoEvidence) {
                            val bmp = BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size)
                            DecryptedEvidencePreview(
                                record = record,
                                bitmap = bmp,
                                plainMetadataText = null,
                                integrityVerified = verified
                            )
                        } else {
                            DecryptedEvidencePreview(
                                record = record,
                                bitmap = null,
                                plainMetadataText = plainBytes.toString(Charsets.UTF_8),
                                integrityVerified = verified
                            )
                        }
                    },
                    onFailure = { e ->
                        DecryptedEvidencePreview(
                            record = record,
                            bitmap = null,
                            plainMetadataText = null,
                            integrityVerified = false,
                            errorMessage = "Device hardware key required to decrypt this record (${e.message ?: "Keystore mismatch"})."
                        )
                    }
                )
            }
            _decryptedPreview.value = preview
        }
    }

    fun closeEvidencePreview() {
        _decryptedPreview.value = null
    }

    fun deleteVaultRecord(recordId: String) {
        viewModelScope.launch {
            repository.deleteVaultRecord(recordId, isOnline.value)
            if (_decryptedPreview.value?.record?.recordId == recordId) {
                _decryptedPreview.value = null
            }
            _statusBanner.value = "Vault record permanently removed."
        }
    }

    fun syncOfflineCacheNow(silent: Boolean = false) {
        if (!isOnline.value) {
            if (!silent) _statusBanner.value = "Device is offline. Evidence remains safely cached locally."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            val result = repository.syncOfflineQueue(currentUserId)
            _isSyncing.value = false
            result.onSuccess { summary ->
                if (summary.totalSynced > 0 || !silent) {
                    _statusBanner.value = if (summary.totalSynced > 0) {
                        "Synced ${summary.totalSynced} offline item(s) to Encrypted Cloud Vault."
                    } else {
                        "Cloud Vault is fully up to date."
                    }
                }
            }.onFailure { err ->
                if (!silent) {
                    _statusBanner.value = err.message ?: "Cloud sync interrupted; will retry automatically."
                }
            }
        }
    }

    private fun unwrapOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    override fun onCleared() {
        super.onCleared()
        locationJob?.cancel()
    }

    private companion object {
        const val TAG = "AegisViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
