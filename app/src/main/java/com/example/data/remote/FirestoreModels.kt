package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserSecurityProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Aegis User",
    val biometricLockEnabled: Boolean = true,
    val autoCameraEnabled: Boolean = true,
    val nearbyRadiusMeters: Double = 100.0,
    val customSosMessage: String = "EMERGENCY SOS! I need urgent help at my live GPS location.",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmergencyContact(
    @DocumentId val id: String = "",
    val name: String = "",
    val phoneNumber: String = "",
    val relationship: String = "Trusted Contact",
    val autoSmsEnabled: Boolean = true,
    val priorityOrder: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedVaultRecord(
    @DocumentId val id: String = "",
    val incidentId: String = "",
    val cipherTextBase64: String = "",
    val ivBase64: String = "",
    val sha256Hash: String = "",
    val encryptionAlgo: String = "AES-256-GCM",
    val hasPhotoEvidence: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val smsRecipientsCount: Long = 0L,
    val nearbyAlertSent: Boolean = false,
    val capturedOffline: Boolean = false,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LocationTrailPoint(
    @DocumentId val id: String = "",
    val incidentId: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val speedMps: Double = 0.0,
    @ServerTimestamp val recordedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NearbySosBeacon(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderAlias: String = "Nearby Person",
    val gridCell: String = "0_0",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val radiusMeters: Double = 100.0,
    val alertMessage: String = "Emergency SOS triggered nearby!",
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class NearbyBeaconWithDistance(
    val beacon: NearbySosBeacon,
    val distanceMeters: Double,
    val bearingDegrees: Double,
    val withinRange: Boolean
)

object SosTriggerMethod {
    const val BIOMETRIC_SENSOR = "BIOMETRIC_SENSOR"
    const val LONG_PRESS = "LONG_PRESS"
    const val IN_APP_INFO = "IN_APP_INFO"
}

@Keep
@IgnoreExtraProperties
data class DevicePairingCode(
    @DocumentId val code: String = "",
    val ownerUid: String = "",
    val displayName: String = "Aegis User",
    val deviceLabel: String = "Android Phone",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LinkedPhone(
    @DocumentId val id: String = "",
    val peerUid: String = "",
    val peerName: String = "Trusted Phone",
    val peerDeviceLabel: String = "Android Phone",
    val pairingCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InAppSosAlert(
    @DocumentId val id: String = "",
    val incidentId: String = "",
    val senderUid: String = "",
    val senderName: String = "Aegis User",
    val senderDevice: String = "Android Phone",
    val triggerMethod: String = SosTriggerMethod.LONG_PRESS,
    val alertMessage: String = "Emergency SOS triggered!",
    val extraInfo: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val hasPhoto: Boolean = false,
    val photoBase64: String = "",
    val recipientUids: List<String> = emptyList(),
    val acknowledgedByUids: List<String> = emptyList(),
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

