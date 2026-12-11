package com.example

import com.example.hardware.BatteryStatusSnapshot
import com.example.hardware.BatteryUrgency
import com.example.hardware.EmergencySmsDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStatusSnapshotTest {

    @Test
    fun criticalBattery_formatsUrgentSmsLineAndShutdownWarning() {
        val snapshot = BatteryStatusSnapshot(
            levelPercent = 5,
            isCharging = false,
            isFull = false,
            chargeSource = "Battery",
            isPowerSaveMode = false,
            temperatureCelsius = 34.5f,
            voltageMv = 3650,
            estimatedMinutesRemaining = 19,
            chargeMinutesToFull = null,
            isHardwareMeasuredRate = false
        )

        assertEquals(BatteryUrgency.CRITICAL, snapshot.urgency)
        assertTrue(snapshot.toSmsStatusLine().contains("5%"))
        assertTrue(snapshot.toSmsStatusLine().contains("CRITICAL"))
        assertTrue(snapshot.toSmsStatusLine().contains("~19m"))

        val sosSms = EmergencySmsDispatcher.buildEmergencySmsBody(
            customMessage = "Need urgent help",
            latitude = 37.422,
            longitude = -122.084,
            accuracyMeters = 6.0,
            vaultRecordHash = "abcdef1234567890",
            hasPhoto = true,
            batteryStatus = snapshot
        )
        assertTrue(sosSms.contains("Battery: 5%"))
        assertTrue(sosSms.contains("Live GPS"))

        val warningSms = EmergencySmsDispatcher.buildBatteryStatusUpdateSmsBody(
            batteryStatus = snapshot,
            latitude = 37.422,
            longitude = -122.084,
            accuracyMeters = 6.0,
            isCriticalAutoWarning = true
        )
        assertTrue(warningSms.contains("SHUTDOWN IMMINENT"))
        assertTrue(warningSms.contains("Battery: 5%"))
    }

    @Test
    fun chargingBattery_reportsPoweredStatus() {
        val snapshot = BatteryStatusSnapshot(
            levelPercent = 78,
            isCharging = true,
            isFull = false,
            chargeSource = "AC Charger",
            isPowerSaveMode = false,
            temperatureCelsius = 31.0f,
            voltageMv = 4200,
            estimatedMinutesRemaining = null,
            chargeMinutesToFull = 35,
            isHardwareMeasuredRate = true
        )

        assertEquals(BatteryUrgency.CHARGING, snapshot.urgency)
        assertEquals("[Bat 78% CHG]", snapshot.toCompactTag())
        assertTrue(snapshot.toSmsStatusLine().contains("Charging via AC Charger"))
        assertTrue(snapshot.toSmsStatusLine().contains("35m"))
    }
}
