package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.findActivity
import com.example.auth.signOut
import com.example.data.local.AegisDatabase
import com.example.data.remote.AegisRepository
import com.example.data.remote.MultiPhoneAlertRepository
import com.example.data.remote.SosTriggerMethod
import com.example.data.remote.UserSecurityProfile
import com.example.hardware.BatteryMonitor
import com.example.hardware.ConnectivityMonitor
import com.example.hardware.LocationTracker
import com.example.security.BiometricAuthHelper
import com.example.security.SecurityPreferences
import com.example.ui.AegisViewModel
import com.example.ui.UiState
import com.example.ui.screens.AppShareDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BiometricAppLockScreen
import com.example.ui.screens.CloudVaultScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.NearbyRadarScreen
import com.example.ui.screens.SosBeaconScreen
import com.example.ui.theme.AegisSosTheme
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AegisSosTheme(darkTheme = true) {
                AppContent()
            }
        }
    }
}

private enum class AegisDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    BEACON("beacon", "Beacon", Icons.Filled.Shield, Icons.Outlined.Shield),
    NEARBY("nearby", "Nearby 100m", Icons.Filled.Radar, Icons.Outlined.Radar),
    CONTACTS("contacts", "Contacts", Icons.Filled.People, Icons.Outlined.People),
    VAULT("vault", "Vault", Icons.Filled.EnhancedEncryption, Icons.Outlined.EnhancedEncryption)
}

@Composable
fun AppContent() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* authStateFlow updates automatically */ })
    } else {
        key(user.uid) {
            AuthenticatedAegisShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: "Aegis User",
                userEmail = user.email ?: ""
            )
        }
    }
}

@Composable
private fun AuthenticatedAegisShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: AegisViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val dao = AegisDatabase.getInstance(app).aegisDao()
                AegisViewModel(
                    appContext = app.applicationContext,
                    repository = AegisRepository(db = db, dao = dao),
                    multiPhoneRepository = MultiPhoneAlertRepository(db = db),
                    locationTracker = LocationTracker(app),
                    connectivityMonitor = ConnectivityMonitor(app),
                    batteryMonitor = BatteryMonitor(app),
                    securityPreferences = SecurityPreferences(app),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail
                )
            }
        }
    )

    // Live hardware biometric sensor status — automatically refreshes on ON_RESUME after system settings enrollment
    var biometricSensorStatus by remember {
        mutableStateOf(BiometricAuthHelper.inspectSensorStatus(context))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                biometricSensorStatus = BiometricAuthHelper.inspectSensorStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openBiometricEnrollment: () -> Unit = {
        runCatching {
            context.startActivity(BiometricAuthHelper.createBiometricEnrollIntent())
        }.onFailure {
            viewModel.postStatusBanner("Open Android Settings -> Security to enroll your phone's biometric sensor.")
        }
    }

    var currentTab by remember { mutableStateOf(AegisDestination.BEACON) }
    var showDisarmPinDialog by remember { mutableStateOf(false) }
    var showAppShareDialog by remember { mutableStateOf(false) }

    // Return to primary Beacon tab on system back press from secondary tabs
    BackHandler(enabled = currentTab != AegisDestination.BEACON) {
        currentTab = AegisDestination.BEACON
    }

    // Runtime permissions state (GPS, Camera, SMS)
    var hasLocationPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasSmsPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasLocationPerm = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        hasCameraPerm = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasSmsPerm = results[Manifest.permission.SEND_SMS] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED

        if (hasLocationPerm) {
            viewModel.startLocationTracking()
        }
    }

    LaunchedEffect(hasLocationPerm) {
        if (hasLocationPerm) {
            viewModel.startLocationTracking()
        }
    }

    val requestAllSosPermissions: () -> Unit = {
        permissionsLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.CAMERA,
                Manifest.permission.SEND_SMS
            )
        )
    }

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val liveGpsFix by viewModel.liveGpsFix.collectAsStateWithLifecycle()
    val batteryStatus by viewModel.batteryStatus.collectAsStateWithLifecycle()
    val activeSos by viewModel.activeSos.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val vaultRecords by viewModel.vaultRecords.collectAsStateWithLifecycle()
    val nearbyBeaconsState by viewModel.nearbyBeaconsState.collectAsStateWithLifecycle()
    val securityProfileState by viewModel.securityProfileState.collectAsStateWithLifecycle()
    val localSecuritySettings by viewModel.localSecuritySettings.collectAsStateWithLifecycle()
    val appUnlocked by viewModel.appUnlocked.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val biometricAuthError by viewModel.biometricAuthError.collectAsStateWithLifecycle()
    val cameraReady by viewModel.cameraReady.collectAsStateWithLifecycle()
    val decryptedPreview by viewModel.decryptedPreview.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val personalPairingCode by viewModel.personalPairingCode.collectAsStateWithLifecycle()
    val linkedPhones by viewModel.linkedPhones.collectAsStateWithLifecycle()
    val incomingInAppAlerts by viewModel.incomingInAppAlerts.collectAsStateWithLifecycle()
    val pendingBiometricSosTrigger by viewModel.pendingBiometricSosTrigger.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val securityProfile = (securityProfileState as? UiState.Success)?.data
        ?: UserSecurityProfile(userId = currentUserId, displayName = userDisplayName)

    val nearbyWithinRangeCount = (nearbyBeaconsState as? UiState.Success)?.data
        ?.count { it.withinRange } ?: 0
    val activeIncomingInAppCount = incomingInAppAlerts.count {
        it.status == "ACTIVE" && it.id != activeSos?.inAppAlertId
    }

    // Unified Phone Biometric Sensor challenge for App Unlock, Vault Access, and SOS Disarm
    val launchBiometricChallenge: (String, String, () -> Unit) -> Unit = { title, subtitle, onVerified ->
        val activity = context.findActivity() as? FragmentActivity
        val latestStatus = BiometricAuthHelper.inspectSensorStatus(context)
        biometricSensorStatus = latestStatus
        if (activity != null && latestStatus.canPromptSystemAuth) {
            BiometricAuthHelper.authenticate(
                activity = activity,
                title = title,
                subtitle = subtitle,
                onSuccess = {
                    viewModel.setBiometricAuthError(null)
                    onVerified()
                },
                onError = { errMsg ->
                    viewModel.setBiometricAuthError(errMsg)
                    viewModel.postStatusBanner(errMsg)
                }
            )
        } else if (localSecuritySettings.hasCustomPin) {
            showDisarmPinDialog = true
        } else {
            openBiometricEnrollment()
        }
    }

    // App-Launch Biometric Sensor Gate: prompts the phone's fingerprint/face sensor as soon as the app runs
    if (localSecuritySettings.biometricRequired && !appUnlocked) {
        BiometricAppLockScreen(
            userDisplayName = userDisplayName,
            sensorStatus = biometricSensorStatus,
            hasCustomPin = localSecuritySettings.hasCustomPin,
            authErrorMessage = biometricAuthError,
            onLaunchBiometricSensor = {
                launchBiometricChallenge(
                    "Unlock Aegis SOS",
                    "Use your phone biometric sensor to access your emergency controls"
                ) {
                    viewModel.unlockAppSession()
                }
            },
            onTriggerBiometricSos = {
                launchBiometricChallenge(
                    "Emergency Biometric SOS",
                    "Confirm biometric sensor to immediately send SOS, photo, GPS & in-app alerts"
                ) {
                    viewModel.requestBiometricSosAfterUnlock()
                    viewModel.unlockAppSession()
                }
            },
            onOpenBiometricEnrollment = openBiometricEnrollment,
            onVerifyPin = { pin ->
                val ok = viewModel.verifyCustomPin(pin)
                if (ok) viewModel.unlockAppSession()
                ok
            },
            onContinueWithoutBiometricHardware = {
                viewModel.unlockAppSession()
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AegisDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    DestinationBadgeIcon(
                                        dest = dest,
                                        selected = selected,
                                        nearbyCount = nearbyWithinRangeCount,
                                        incomingAlertsCount = activeIncomingInAppCount,
                                        pendingSyncCount = pendingSyncCount
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CrimsonPrimary,
                                    selectedTextColor = CrimsonPrimary,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Spacer(Modifier.height(12.dp))
                        AegisDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    DestinationBadgeIcon(
                                        dest = dest,
                                        selected = selected,
                                        nearbyCount = nearbyWithinRangeCount,
                                        incomingAlertsCount = activeIncomingInAppCount,
                                        pendingSyncCount = pendingSyncCount
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CrimsonPrimary,
                                    selectedTextColor = CrimsonPrimary,
                                    indicatorColor = CrimsonContainer
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        AegisDestination.BEACON -> SosBeaconScreen(
                            currentUserId = currentUserId,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            liveGpsFix = liveGpsFix,
                            batteryStatus = batteryStatus,
                            activeSos = activeSos,
                            contacts = contacts,
                            linkedPhonesCount = linkedPhones.size,
                            incomingActiveAlerts = incomingInAppAlerts,
                            nearbyWithinRangeCount = nearbyWithinRangeCount,
                            cameraReady = cameraReady,
                            hasLocationPermission = hasLocationPerm,
                            hasCameraPermission = hasCameraPerm,
                            hasSmsPermission = hasSmsPerm,
                            biometricSensorStatus = biometricSensorStatus,
                            pendingBiometricSosTrigger = pendingBiometricSosTrigger,
                            onConsumePendingBiometricSos = viewModel::consumePendingBiometricSosTrigger,
                            onRequestPermissions = requestAllSosPermissions,
                            onCameraReadyChanged = viewModel::setCameraReady,
                            onTriggerSos = { cameraController, method, extraInfo ->
                                viewModel.triggerEmergencySos(
                                    context = context,
                                    cameraController = cameraController,
                                    triggerMethod = method,
                                    extraInfo = extraInfo
                                )
                            },
                            onTriggerBiometricSensorSos = { cameraController, extraInfo ->
                                launchBiometricChallenge(
                                    "Touch Biometric Sensor to Send SOS",
                                    "Place your finger on the sensor to immediately send SOS, photo, GPS & in-app alerts"
                                ) {
                                    viewModel.triggerEmergencySos(
                                        context = context,
                                        cameraController = cameraController,
                                        triggerMethod = SosTriggerMethod.BIOMETRIC_SENSOR,
                                        extraInfo = extraInfo
                                    )
                                }
                            },
                            onSendInAppInfo = viewModel::sendInAppEmergencyInfo,
                            onSendBatteryStatusUpdate = viewModel::sendLiveBatteryStatusUpdate,
                            onAcknowledgeInAppAlert = viewModel::acknowledgeInAppAlert,
                            onRequestDisarmSos = {
                                if (localSecuritySettings.biometricRequired &&
                                    (biometricSensorStatus.canPromptSystemAuth || localSecuritySettings.hasCustomPin)
                                ) {
                                    launchBiometricChallenge(
                                        "Disarm Active Emergency SOS",
                                        "Biometric verification prevents unauthorized cancellation"
                                    ) {
                                        viewModel.disarmActiveSos()
                                    }
                                } else {
                                    viewModel.disarmActiveSos()
                                }
                            },
                            onOpenBiometricEnroll = openBiometricEnrollment,
                            onOpenAppShare = { showAppShareDialog = true },
                            onShowMessage = viewModel::postStatusBanner,
                            onSyncNow = { viewModel.syncOfflineCacheNow(silent = false) },
                            onNavigateToContacts = { currentTab = AegisDestination.CONTACTS }
                        )

                        AegisDestination.NEARBY -> NearbyRadarScreen(
                            currentUserId = currentUserId,
                            liveGpsFix = liveGpsFix,
                            nearbyRadiusMeters = securityProfile.nearbyRadiusMeters,
                            beaconsState = nearbyBeaconsState,
                            hasLocationPermission = hasLocationPerm,
                            onRequestLocationPermission = requestAllSosPermissions
                        )

                        AegisDestination.CONTACTS -> ContactsScreen(
                            currentUserId = currentUserId,
                            personalPairingCode = personalPairingCode,
                            linkedPhones = linkedPhones,
                            incomingInAppAlerts = incomingInAppAlerts,
                            contacts = contacts,
                            onLinkPhoneByCode = viewModel::linkPhoneByCode,
                            onUnlinkPhone = viewModel::unlinkPhone,
                            onAcknowledgeInAppAlert = viewModel::acknowledgeInAppAlert,
                            onResolveSentInAppAlert = viewModel::resolveSentInAppAlert,
                            onOpenAppShare = { showAppShareDialog = true },
                            onShowMessage = viewModel::postStatusBanner,
                            onSaveContact = viewModel::saveContact,
                            onDeleteContact = viewModel::deleteContact
                        )

                        AegisDestination.VAULT -> CloudVaultScreen(
                            isOnline = isOnline,
                            isSyncing = isSyncing,
                            pendingSyncCount = pendingSyncCount,
                            vaultUnlocked = vaultUnlocked,
                            securityProfile = securityProfile,
                            localSecuritySettings = localSecuritySettings,
                            vaultRecords = vaultRecords,
                            contacts = contacts,
                            decryptedPreview = decryptedPreview,
                            userEmail = userEmail,
                            onRequestBiometricUnlock = {
                                if (biometricSensorStatus.canPromptSystemAuth) {
                                    launchBiometricChallenge(
                                        context.getString(R.string.biometric_unlock_title),
                                        context.getString(R.string.biometric_unlock_subtitle)
                                    ) {
                                        viewModel.unlockVault()
                                    }
                                } else if (!localSecuritySettings.hasCustomPin) {
                                    openBiometricEnrollment()
                                }
                            },
                            onVerifyPinUnlock = { pin ->
                                val ok = viewModel.verifyCustomPin(pin)
                                if (ok) viewModel.unlockVault()
                                ok
                            },
                            onLockVault = viewModel::lockVault,
                            onSyncNow = { viewModel.syncOfflineCacheNow(silent = false) },
                            onInspectRecord = viewModel::inspectEncryptedRecord,
                            onClosePreview = viewModel::closeEvidencePreview,
                            onDeleteRecord = viewModel::deleteVaultRecord,
                            onSaveSecuritySettings = viewModel::updateSecuritySettings,
                            onSaveCustomPin = viewModel::saveCustomPin,
                            onSignOut = {
                                viewModel.lockAppSession()
                                signOut(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAppShareDialog) {
        AppShareDialog(
            personalPairingCode = personalPairingCode,
            contacts = contacts,
            onDismiss = { showAppShareDialog = false },
            onShowMessage = viewModel::postStatusBanner
        )
    }

    // Fallback PIN verification dialog when disarming SOS on devices without enrolled biometrics
    if (showDisarmPinDialog) {
        var pin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showDisarmPinDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Enter Security PIN") },
            text = {
                Column {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it; pinError = null },
                        label = { Text("Vault Security PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Text(
                            text = pinError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (viewModel.verifyCustomPin(pin)) {
                            showDisarmPinDialog = false
                            if (activeSos != null) viewModel.disarmActiveSos() else viewModel.unlockVault()
                        } else {
                            pinError = "Incorrect Security PIN."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSecondary, contentColor = Color(0xFF042F2E))
                ) {
                    Text("Verify")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisarmPinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DestinationBadgeIcon(
    dest: AegisDestination,
    selected: Boolean,
    nearbyCount: Int,
    incomingAlertsCount: Int,
    pendingSyncCount: Int
) {
    val count = when (dest) {
        AegisDestination.NEARBY -> nearbyCount
        AegisDestination.CONTACTS -> incomingAlertsCount
        AegisDestination.VAULT -> pendingSyncCount
        else -> 0
    }
    if (count > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = if (dest == AegisDestination.NEARBY || dest == AegisDestination.CONTACTS) {
                        CrimsonPrimary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                    contentColor = Color.White
                ) {
                    Text(count.coerceAtMost(99).toString())
                }
            }
        ) {
            Icon(
                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                contentDescription = dest.label
            )
        }
    } else {
        Icon(
            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
            contentDescription = dest.label
        )
    }
}
