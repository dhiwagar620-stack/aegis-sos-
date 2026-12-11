package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.BiometricCapability
import com.example.security.BiometricSensorStatus
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface

@Composable
fun BiometricAppLockScreen(
    userDisplayName: String,
    sensorStatus: BiometricSensorStatus,
    hasCustomPin: Boolean,
    authErrorMessage: String?,
    onLaunchBiometricSensor: () -> Unit,
    onTriggerBiometricSos: () -> Unit,
    onOpenBiometricEnrollment: () -> Unit,
    onVerifyPin: (String) -> Boolean,
    onContinueWithoutBiometricHardware: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    // Automatically invoke the phone's biometric sensor prompt as soon as the app launches
    LaunchedEffect(sensorStatus.canPromptSystemAuth) {
        if (sensorStatus.canPromptSystemAuth) {
            onLaunchBiometricSensor()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "bio_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bio_scale"
    )

    val sensorReady = sensorStatus.capability == BiometricCapability.HARDWARE_READY

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(ObsidianBg, Color(0xFF101624), ObsidianBg))
            )
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner with Pulsing Biometric Emblem
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .border(1.dp, ObsidianOutline, RoundedCornerShape(26.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_vault_banner),
                    contentDescription = "Aegis SOS biometric security shield",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(ObsidianBg.copy(alpha = 0.25f), ObsidianBg.copy(alpha = 0.9f))
                            )
                        )
                )
                Surface(
                    color = if (sensorReady) EmeraldContainer else AmberContainer,
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(76.dp)
                        .scale(pulseScale)
                        .border(
                            2.dp,
                            if (sensorReady) EmeraldSecondary else AmberTertiary,
                            CircleShape
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = "Phone biometric sensor",
                            tint = if (sensorReady) EmeraldSecondary else AmberTertiary,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }
            }

            // Live Hardware Biometric Sensor Status Pill
            Surface(
                color = if (sensorReady) EmeraldContainer else AmberContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.border(
                    1.dp,
                    if (sensorReady) EmeraldSecondary.copy(alpha = 0.6f) else AmberTertiary.copy(alpha = 0.6f),
                    RoundedCornerShape(20.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (sensorReady) Icons.Filled.VerifiedUser else Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (sensorReady) EmeraldSecondary else AmberTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = sensorStatus.statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sensorReady) EmeraldSecondary else AmberTertiary
                    )
                }
            }

            Text(
                text = "Biometric Verification Required",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Welcome back, $userDisplayName. ${sensorStatus.detailMessage}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (!authErrorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = authErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (sensorStatus.canPromptSystemAuth) {
                        Button(
                            onClick = onLaunchBiometricSensor,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSecondary,
                                contentColor = Color(0xFF042F2E)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("app_biometric_authenticate_button")
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (sensorReady) "Scan Fingerprint / Face ID" else "Unlock with Device Lock",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Button(
                            onClick = onTriggerBiometricSos,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("lock_screen_biometric_sos_button")
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Biometric Sensor -> Instant SOS",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    if (!sensorStatus.isEnrolled) {
                        OutlinedButton(
                            onClick = onOpenBiometricEnrollment,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("enroll_biometric_sensor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                tint = AmberTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Enroll Phone Biometric Sensor",
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberTertiary
                            )
                        }
                    }

                    if (hasCustomPin) {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { pinInput = it; pinError = null },
                            label = { Text("Or enter Aegis Security PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_lock_pin_input")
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
                                if (!onVerifyPin(pinInput)) {
                                    pinError = "Incorrect Security PIN."
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_lock_pin_button")
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Unlock with Security PIN")
                        }
                    }

                    if (!sensorStatus.canPromptSystemAuth && !hasCustomPin) {
                        Button(
                            onClick = onContinueWithoutBiometricHardware,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("continue_setup_biometric_button")
                        ) {
                            Text("Enter App & Configure Security PIN")
                        }
                    }
                }
            }

            if (sensorStatus.canPromptSystemAuth && !sensorStatus.isEnrolled) {
                TextButton(onClick = onOpenBiometricEnrollment) {
                    Text(
                        text = "Tip: Enroll a fingerprint in Android Settings to use the phone biometric sensor directly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
