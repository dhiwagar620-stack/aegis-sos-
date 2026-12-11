package com.example.security

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.securityDataStore by preferencesDataStore(name = "aegis_security_prefs")

data class LocalSecuritySettings(
    val biometricRequired: Boolean = true,
    val hasCustomPin: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null
)

class SecurityPreferences(private val context: Context) {
    private val biometricKey = booleanPreferencesKey("biometric_required")
    private val pinHashKey = stringPreferencesKey("vault_pin_hash")
    private val pinSaltKey = stringPreferencesKey("vault_pin_salt")

    val settingsFlow: Flow<LocalSecuritySettings> = context.securityDataStore.data.map { prefs ->
        val hash = prefs[pinHashKey]
        val salt = prefs[pinSaltKey]
        LocalSecuritySettings(
            biometricRequired = prefs[biometricKey] ?: true,
            hasCustomPin = !hash.isNullOrBlank() && !salt.isNullOrBlank(),
            pinHash = hash,
            pinSalt = salt
        )
    }

    suspend fun setBiometricRequired(enabled: Boolean) {
        context.securityDataStore.edit { it[biometricKey] = enabled }
    }

    suspend fun saveCustomPin(pin: String) {
        val salt = VaultCryptoManager.generateSaltBase64()
        val hash = VaultCryptoManager.hashPinWithSalt(pin, salt)
        context.securityDataStore.edit {
            it[pinSaltKey] = salt
            it[pinHashKey] = hash
        }
    }

    suspend fun clearCustomPin() {
        context.securityDataStore.edit {
            it.remove(pinSaltKey)
            it.remove(pinHashKey)
        }
    }
}

enum class BiometricCapability {
    HARDWARE_READY,
    DEVICE_CREDENTIAL_ONLY,
    NONE_ENROLLED,
    UNAVAILABLE
}

data class BiometricSensorStatus(
    val capability: BiometricCapability,
    val hasHardwareSensor: Boolean,
    val isEnrolled: Boolean,
    val canPromptSystemAuth: Boolean,
    val statusLabel: String,
    val detailMessage: String
)

object BiometricAuthHelper {

    private const val HARDWARE_BIOMETRICS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK

    private fun combinedAuthenticators(): Int {
        // API 30+ supports BIOMETRIC_STRONG | BIOMETRIC_WEAK | DEVICE_CREDENTIAL.
        // API 24-29 does NOT support BIOMETRIC_STRONG combined with DEVICE_CREDENTIAL.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    fun inspectSensorStatus(context: Context): BiometricSensorStatus {
        val manager = BiometricManager.from(context)
        val hardwareCode = manager.canAuthenticate(HARDWARE_BIOMETRICS)
        val combinedCode = manager.canAuthenticate(combinedAuthenticators())

        return when (hardwareCode) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricSensorStatus(
                capability = BiometricCapability.HARDWARE_READY,
                hasHardwareSensor = true,
                isEnrolled = true,
                canPromptSystemAuth = true,
                statusLabel = "BIOMETRIC SENSOR ARMED",
                detailMessage = "Phone fingerprint / face biometric sensor is active and ready."
            )

            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                val deviceCredReady = combinedCode == BiometricManager.BIOMETRIC_SUCCESS
                BiometricSensorStatus(
                    capability = if (deviceCredReady) {
                        BiometricCapability.DEVICE_CREDENTIAL_ONLY
                    } else {
                        BiometricCapability.NONE_ENROLLED
                    },
                    hasHardwareSensor = true,
                    isEnrolled = false,
                    canPromptSystemAuth = deviceCredReady,
                    statusLabel = if (deviceCredReady) "DEVICE LOCK ACTIVE" else "SENSOR NOT ENROLLED",
                    detailMessage = if (deviceCredReady) {
                        "Biometric hardware detected. Enroll a fingerprint or face in Settings, or unlock with device PIN."
                    } else {
                        "Biometric sensor detected on device, but no fingerprint or face is enrolled yet."
                    }
                )
            }

            else -> {
                val deviceCredReady = combinedCode == BiometricManager.BIOMETRIC_SUCCESS
                BiometricSensorStatus(
                    capability = if (deviceCredReady) {
                        BiometricCapability.DEVICE_CREDENTIAL_ONLY
                    } else {
                        BiometricCapability.UNAVAILABLE
                    },
                    hasHardwareSensor = false,
                    isEnrolled = false,
                    canPromptSystemAuth = deviceCredReady,
                    statusLabel = if (deviceCredReady) "DEVICE CREDENTIAL LOCK" else "SENSOR UNAVAILABLE",
                    detailMessage = if (deviceCredReady) {
                        "Using system screen lock credential to protect Aegis SOS."
                    } else {
                        "No biometric sensor or screen lock is configured on this device."
                    }
                )
            }
        }
    }

    fun createBiometricEnrollIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    /**
     * Launches Android's native BiometricPrompt targeting the phone's hardware fingerprint / face
     * sensor (with automatic device-credential fallback when available).
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        description: String = "Touch the phone biometric sensor or look at the camera to verify your identity.",
        preferHardwareOnlyWithNegativeButton: Boolean = false,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val status = inspectSensorStatus(activity)
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onError("Biometric sensor did not recognize your fingerprint/face. Try again.")
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setDescription(description)

        if (preferHardwareOnlyWithNegativeButton && status.capability == BiometricCapability.HARDWARE_READY) {
            builder
                .setAllowedAuthenticators(HARDWARE_BIOMETRICS)
                .setNegativeButtonText("Cancel")
        } else {
            builder.setAllowedAuthenticators(combinedAuthenticators())
        }

        try {
            prompt.authenticate(builder.build())
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Unable to launch phone biometric sensor prompt.")
        }
    }
}
