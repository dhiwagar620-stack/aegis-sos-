package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hardware.BatteryStatusSnapshot
import com.example.hardware.BatteryUrgency
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoCoordinateStyle
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh

@Composable
fun BatteryMiniChip(
    battery: BatteryStatusSnapshot,
    modifier: Modifier = Modifier
) {
    val accent = batteryAccentColor(battery.urgency)
    val container = batteryContainerColor(battery.urgency)

    Surface(
        color = container,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .testTag("header_battery_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = batteryIconFor(battery),
                contentDescription = "Device battery ${battery.levelPercent} percent",
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "${battery.levelPercent}%",
                style = MonoTelemetryStyle.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
fun BatteryMonitorCard(
    battery: BatteryStatusSnapshot,
    isSosActive: Boolean,
    lowBatteryWarningsSent: Int,
    hasContacts: Boolean,
    onSendBatterySmsUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = batteryAccentColor(battery.urgency)
    val badgeContainer = batteryContainerColor(battery.urgency)
    val animatedFill by animateFloatAsState(
        targetValue = (battery.levelPercent / 100f).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "battery_fill"
    )

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (battery.urgency == BatteryUrgency.CRITICAL || battery.urgency == BatteryUrgency.LOW) 1.5.dp else 1.dp,
                color = if (battery.urgency == BatteryUrgency.CRITICAL || battery.urgency == BatteryUrgency.LOW) {
                    accent.copy(alpha = 0.7f)
                } else {
                    ObsidianOutline
                },
                shape = RoundedCornerShape(20.dp)
            )
            .testTag("battery_monitor_card")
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
                        imageVector = batteryIconFor(battery),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "BATTERY & ACTIVE ENDURANCE",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = badgeContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = battery.statusLabel,
                        style = MonoTelemetryStyle,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Percentage + Segmented Hardware Power Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${battery.levelPercent}%",
                    style = MonoCoordinateStyle.copy(fontWeight = FontWeight.ExtraBold),
                    color = accent
                )

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                ) {
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    // Track
                    drawRoundRect(
                        color = ObsidianSurfaceHigh,
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner
                    )
                    // Active fill
                    val fillWidth = (size.width * animatedFill).coerceAtLeast(if (battery.levelPercent > 0) 8.dp.toPx() else 0f)
                    if (fillWidth > 0f) {
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset.Zero,
                            size = Size(fillWidth, size.height),
                            cornerRadius = corner
                        )
                    }
                    // Subtle 20% & 50% threshold ticks for instant visual scanning
                    listOf(0.15f, 0.5f).forEach { tick ->
                        val x = size.width * tick
                        drawLine(
                            color = Color.Black.copy(alpha = 0.45f),
                            start = Offset(x, 2.dp.toPx()),
                            end = Offset(x, size.height - 2.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }
                }
            }

            // Estimated Runtime & Hardware Telemetry Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = battery.formattedActiveEndurance(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = if (battery.isCharging) EmeraldSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = buildString {
                                append(battery.chargeSource)
                                battery.temperatureCelsius?.let {
                                    append(" • %.0f°C".format(it))
                                }
                            },
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // Auto-dispatch & Low-Battery Watchdog Note
            Text(
                text = when {
                    isSosActive && lowBatteryWarningsSent > 0 ->
                        "Battery status sent with SOS • $lowBatteryWarningsSent automatic low-battery warning SMS dispatched."
                    isSosActive ->
                        "Live battery telemetry attached to SOS • Auto-SMS warning armed if battery drops to 15% or 5%."
                    else ->
                        "Automatically sends battery % & estimated active runtime to emergency contacts when SOS triggers (plus 15% / 5% low-power warnings)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Instant Battery Status SMS Update button when SOS is active or battery is low
            if (isSosActive || battery.urgency == BatteryUrgency.LOW || battery.urgency == BatteryUrgency.CRITICAL) {
                OutlinedButton(
                    onClick = onSendBatterySmsUpdate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("send_battery_status_sms_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sms,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasContacts) {
                            "Send Live Battery & GPS Update to Contacts"
                        } else {
                            "Add Emergency Contacts to Auto-Send Battery Status"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
            }
        }
    }
}

fun batteryAccentColor(urgency: BatteryUrgency): Color = when (urgency) {
    BatteryUrgency.CHARGING, BatteryUrgency.HEALTHY -> EmeraldSecondary
    BatteryUrgency.MODERATE -> AmberTertiary
    BatteryUrgency.LOW -> AmberTertiary
    BatteryUrgency.CRITICAL -> CrimsonBright
}

fun batteryContainerColor(urgency: BatteryUrgency): Color = when (urgency) {
    BatteryUrgency.CHARGING, BatteryUrgency.HEALTHY -> EmeraldContainer
    BatteryUrgency.MODERATE, BatteryUrgency.LOW -> AmberContainer
    BatteryUrgency.CRITICAL -> CrimsonContainer
}

fun batteryIconFor(battery: BatteryStatusSnapshot): ImageVector = when {
    battery.isCharging -> Icons.Filled.BatteryChargingFull
    battery.urgency == BatteryUrgency.CRITICAL || battery.urgency == BatteryUrgency.LOW -> Icons.Filled.BatteryAlert
    battery.levelPercent >= 85 -> Icons.Filled.BatteryFull
    else -> Icons.Filled.BatteryStd
}
