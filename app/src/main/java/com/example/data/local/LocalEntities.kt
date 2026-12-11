package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_contacts")
data class CachedContactEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val phoneNumber: String,
    val relationship: String,
    val autoSmsEnabled: Boolean,
    val priorityOrder: Int,
    val syncStatus: String = SyncStatus.SYNCED, // PENDING_CREATE, PENDING_DELETE, SYNCED
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_vault_records")
data class CachedVaultRecordEntity(
    @PrimaryKey val recordId: String,
    val userId: String,
    val incidentId: String,
    val cipherTextBase64: String,
    val ivBase64: String,
    val sha256Hash: String,
    val encryptionAlgo: String = "AES-256-GCM",
    val hasPhotoEvidence: Boolean,
    val localMmsFilePath: String? = null,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val smsRecipientsCount: Int,
    val nearbyAlertSent: Boolean,
    val capturedOffline: Boolean,
    val status: String = "ACTIVE", // ACTIVE, RESOLVED
    val syncStatus: String = SyncStatus.PENDING_SYNC, // PENDING_SYNC, SYNCED
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_beacons")
data class PendingBeaconEntity(
    @PrimaryKey val beaconId: String,
    val userId: String,
    val senderAlias: String,
    val gridCell: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val radiusMeters: Double,
    val alertMessage: String,
    val status: String = "ACTIVE",
    val syncStatus: String = SyncStatus.PENDING_SYNC,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_location_points")
data class PendingLocationPointEntity(
    @PrimaryKey val pointId: String,
    val userId: String,
    val incidentId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val speedMps: Double,
    val recordedAtMillis: Long = System.currentTimeMillis()
)

object SyncStatus {
    const val SYNCED = "SYNCED"
    const val PENDING_SYNC = "PENDING_SYNC"
    const val PENDING_CREATE = "PENDING_CREATE"
    const val PENDING_DELETE = "PENDING_DELETE"
}
