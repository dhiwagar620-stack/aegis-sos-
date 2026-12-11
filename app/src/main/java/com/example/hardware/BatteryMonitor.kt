package com.example.hardware

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class BatteryUrgency {
    CHARGING,
    HEALTHY,
    MODERATE,
    LOW,
    CRITICAL
}

data class BatteryStatusSnapshot(
    val levelPercent: Int,
    val isCharging: Boolean,
    val isFull: Boolean,
    val chargeSource: String,
    val isPowerSaveMode: Boolean,
    val temperatureCelsius: Float?,
    val voltageMv: Int?,
    val estimatedMinutesRemaining: Int?,
    val chargeMinutesToFull: Int?,
    val isHardwareMeasuredRate: Boolean,
    val capturedAtMillis: Long = System.currentTimeMillis()
) {
    val urgency: BatteryUrgency
        get() = when {
            isCharging || isFull -> BatteryUrgency.CHARGING
            levelPercent <= 10 -> BatteryUrgency.CRITICAL
            levelPercent <= 20 -> BatteryUrgency.LOW
            levelPercent <= 40 -> BatteryUrgency.MODERATE
            else -> BatteryUrgency.HEALTHY
        }

    val statusLabel: String
        get() = when {
            isFull -> "FULL"
            isCharging -> "CHARGING"
            urgency == BatteryUrgency.CRITICAL -> "CRITICAL"
            urgency == BatteryUrgency.LOW -> "LOW POWER"
            isPowerSaveMode -> "POWER SAVER"
            urgency == BatteryUrgency.MODERATE -> "MODERATE"
            else -> "OPTIMAL"
        }

    fun formattedActiveEndurance(): String {
        if (isFull) return "Fully charged ($chargeSource)"
        if (isCharging) {
            return if (chargeMinutesToFull != null && chargeMinutesToFull > 0) {
                "Charging via $chargeSource • Full in ${formatDuration(chargeMinutesToFull)}"
            } else {
                "Charging via $chargeSource • Active indefinitely"
            }
        }
        val mins = estimatedMinutesRemaining ?: return "Estimating runtime..."
        return when {
            mins < 10 -> "< 10m active left"
            else -> "~${formatDuration(mins)} active left"
        }
    }

    /**
     * Responder-ready status line automatically embedded into SOS SMS and MMS photo dispatches.
     */
    fun toSmsStatusLine(): String {
        val powerModeNote = if (isPowerSaveMode) ", Power Saver ON" else ""
        return when {
            isFull -> "Battery: $levelPercent% (Fully charged via $chargeSource — device powered)"
            isCharging -> {
                val fullEta = chargeMinutesToFull?.takeIf { it > 0 }?.let { ", full in ~${formatDuration(it)}" } ?: ""
                "Battery: $levelPercent% (Charging via $chargeSource$fullEta — device powered)"
            }
            urgency == BatteryUrgency.CRITICAL -> {
                val eta = estimatedMinutesRemaining?.let {
                    if (it < 10) "<10m" else "~${formatDuration(it)}"
                } ?: "minutes"
                "Battery: $levelPercent% (CRITICAL — $eta left before shutdown!$powerModeNote)"
            }
            urgency == BatteryUrgency.LOW -> {
                val eta = estimatedMinutesRemaining?.let { "~${formatDuration(it)}" } ?: "limited time"
                "Battery: $levelPercent% (LOW POWER — $eta active left$powerModeNote)"
            }
            else -> {
                val eta = estimatedMinutesRemaining?.let { "~${formatDuration(it)}" } ?: "active"
                "Battery: $levelPercent% (On battery, $eta active left$powerModeNote)"
            }
        }
    }

    /**
     * Compact telemetry tag for Nearby 100m emergency beacons (strictly bounded character budget).
     */
    fun toCompactTag(): String {
        return when {
            isCharging || isFull -> "[Bat $levelPercent% CHG]"
            estimatedMinutesRemaining != null -> "[Bat $levelPercent% ~${formatDuration(estimatedMinutesRemaining)}]"
            else -> "[Bat $levelPercent%]"
        }
    }

    /**
     * Structured telemetry block sealed inside AES-256-GCM encrypted Cloud Vault records.
     */
    fun toVaultTelemetryBlock(): String = buildString {
        append("BATTERY_PCT=").append(levelPercent).append("\n")
        append("BATTERY_STATE=").append(statusLabel).append("\n")
        append("CHARGE_SOURCE=").append(chargeSource).append("\n")
        append("POWER_SAVER=").append(isPowerSaveMode).append("\n")
        append("EST_ACTIVE_TIME=").append(formattedActiveEndurance())
        temperatureCelsius?.let {
            append("\nBATTERY_TEMP_C=").append("%.1f".format(it))
        }
    }

    companion object {
        fun formatDuration(totalMinutes: Int): String {
            val safe = totalMinutes.coerceAtLeast(1)
            val hours = safe / 60
            val mins = safe % 60
            return when {
                hours > 0 && mins > 0 -> "${hours}h ${mins}m"
                hours > 0 -> "${hours}h"
                else -> "${mins}m"
            }
        }
    }
}

class BatteryMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val batteryManager =
        appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val powerManager =
        appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

    // Observed session drain tracking for adaptive runtime calibration
    @Volatile
    private var baselineDischargePercent: Int? = null

    @Volatile
    private var baselineDischargeTimeMillis: Long = 0L

    fun getCurrentSnapshot(): BatteryStatusSnapshot {
        val stickyIntent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        return parseSnapshot(stickyIntent)
    }

    fun observeBatteryStatus(): Flow<BatteryStatusSnapshot> = callbackFlow {
        trySend(getCurrentSnapshot())

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val batteryIntent = if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                    intent
                } else {
                    runCatching {
                        appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    }.getOrNull()
                }
                trySend(parseSnapshot(batteryIntent))
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }

        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        awaitClose {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }.distinctUntilChanged { old, new ->
        old.levelPercent == new.levelPercent &&
            old.isCharging == new.isCharging &&
            old.isFull == new.isFull &&
            old.chargeSource == new.chargeSource &&
            old.isPowerSaveMode == new.isPowerSaveMode &&
            old.estimatedMinutesRemaining == new.estimatedMinutesRemaining &&
            old.chargeMinutesToFull == new.chargeMinutesToFull
    }

    private fun parseSnapshot(intent: Intent?): BatteryStatusSnapshot {
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1

        val levelPercent = when {
            rawLevel >= 0 && rawScale > 0 -> ((rawLevel * 100f) / rawScale).roundToInt().coerceIn(0, 100)
            else -> {
                val propCap = runCatching {
                    batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                }.getOrNull() ?: -1
                if (propCap in 0..100) propCap else 100
            }
        }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isFull = status == BatteryManager.BATTERY_STATUS_FULL
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || isFull

        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargeSource = when {
            (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> "AC Charger"
            (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> "USB"
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> "Wireless"
            isCharging -> "External Power"
            else -> "Battery"
        }

        val isPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val temperatureCelsius = if (tempTenths > 0) tempTenths / 10f else null

        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val voltageMv = if (voltage > 0) voltage else null

        val chargeMinutesToFull = if (isCharging && !isFull && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ms = runCatching { batteryManager?.computeChargeTimeRemaining() ?: -1L }.getOrDefault(-1L)
            if (ms > 0L) (ms / 60_000L).toInt().coerceAtLeast(1) else null
        } else {
            null
        }

        if (isCharging) {
            baselineDischargePercent = null
            baselineDischargeTimeMillis = 0L
        } else {
            val now = System.currentTimeMillis()
            val prevPct = baselineDischargePercent
            if (prevPct == null || levelPercent > prevPct) {
                baselineDischargePercent = levelPercent
                baselineDischargeTimeMillis = now
            }
        }

        val (estimatedMinutes, hardwareMeasured) = if (isCharging) {
            null to false
        } else {
            estimateActiveSosMinutes(
                levelPercent = levelPercent,
                isPowerSaveMode = isPowerSave
            )
        }

        return BatteryStatusSnapshot(
            levelPercent = levelPercent,
            isCharging = isCharging,
            isFull = isFull,
            chargeSource = chargeSource,
            isPowerSaveMode = isPowerSave,
            temperatureCelsius = temperatureCelsius,
            voltageMv = voltageMv,
            estimatedMinutesRemaining = estimatedMinutes,
            chargeMinutesToFull = chargeMinutesToFull,
            isHardwareMeasuredRate = hardwareMeasured
        )
    }

    /**
     * Computes remaining active SOS runtime using real Android BatteryManager charge counter
     * & current draw when supported by device hardware, seamlessly blended/backed by an
     * active-GPS + cellular radio endurance model so emergency contacts always receive a reliable estimate.
     */
    private fun estimateActiveSosMinutes(
        levelPercent: Int,
        isPowerSaveMode: Boolean
    ): Pair<Int, Boolean> {
        if (levelPercent <= 0) return 1 to false

        // 1. Hardware-measured microampere-hour / current draw calculation
        val chargeCounterUah = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        }.getOrNull() ?: Integer.MIN_VALUE

        val currentAvgUa = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        }.getOrNull() ?: Integer.MIN_VALUE

        val currentNowUa = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull() ?: Integer.MIN_VALUE

        val rawCurrent = when {
            currentAvgUa != Integer.MIN_VALUE && currentAvgUa != 0 -> abs(currentAvgUa)
            currentNowUa != Integer.MIN_VALUE && currentNowUa != 0 -> abs(currentNowUa)
            else -> 0
        }

        // Validate standard Android microamp units (15mA..4.5A and 50mAh..15000mAh)
        if (chargeCounterUah in 50_000..15_000_000 && rawCurrent in 15_000..4_500_000) {
            val hoursRemaining = chargeCounterUah.toDouble() / rawCurrent.toDouble()
            // Apply modest 0.85 active-SOS GPS/radio reserve factor when not in power-save mode
            val sosFactor = if (isPowerSaveMode) 1.0 else 0.85
            val minutes = (hoursRemaining * 60.0 * sosFactor).roundToInt().coerceIn(5, 24 * 60)
            return minutes to true
        }

        // 2. Fallback active-SOS beacon model (~3.8 min/% normal GPS+radio draw, ~5.8 min/% power saver)
        val modelMinutesPerPercent = if (isPowerSaveMode) 5.8 else 3.8
        val modelEstimate = (levelPercent * modelMinutesPerPercent).roundToInt().coerceAtLeast(3)

        // Blend with observed real session drain if at least 2% drop occurred over >= 2 minutes
        val basePct = baselineDischargePercent
        val elapsedMins = (System.currentTimeMillis() - baselineDischargeTimeMillis) / 60_000.0
        if (basePct != null && basePct - levelPercent >= 2 && elapsedMins >= 2.0) {
            val observedMinsPerPct = (elapsedMins / (basePct - levelPercent)).coerceIn(1.2, 18.0)
            val observedEstimate = (levelPercent * observedMinsPerPct).roundToInt()
            val blended = ((observedEstimate + modelEstimate) / 2.0).roundToInt().coerceIn(3, 24 * 60)
            return blended to true
        }

        return modelEstimate.coerceIn(3, 24 * 60) to false
    }
}
