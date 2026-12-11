package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AegisDao {

    // --- Contacts Cache ---
    @Query("SELECT * FROM cached_contacts WHERE userId = :userId AND syncStatus != 'PENDING_DELETE' ORDER BY priorityOrder ASC, name ASC")
    fun observeContacts(userId: String): Flow<List<CachedContactEntity>>

    @Query("SELECT * FROM cached_contacts WHERE userId = :userId AND syncStatus != 'PENDING_DELETE' ORDER BY priorityOrder ASC")
    suspend fun getContactsOnce(userId: String): List<CachedContactEntity>

    @Query("SELECT * FROM cached_contacts WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedContacts(userId: String): List<CachedContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContact(contact: CachedContactEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContacts(contacts: List<CachedContactEntity>)

    @Query("DELETE FROM cached_contacts WHERE id = :id")
    suspend fun deleteContactById(id: String)

    @Query("DELETE FROM cached_contacts WHERE userId = :userId AND syncStatus = 'SYNCED' AND id NOT IN (:remoteIds)")
    suspend fun pruneSyncedContactsNotIn(userId: String, remoteIds: List<String>)

    @Query("DELETE FROM cached_contacts WHERE userId = :userId AND syncStatus = 'SYNCED'")
    suspend fun clearSyncedContacts(userId: String)

    // --- Encrypted Vault Cache ---
    @Query("SELECT * FROM cached_vault_records WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun observeVaultRecords(userId: String): Flow<List<CachedVaultRecordEntity>>

    @Query("SELECT * FROM cached_vault_records WHERE recordId = :recordId LIMIT 1")
    suspend fun getVaultRecordById(recordId: String): CachedVaultRecordEntity?

    @Query("SELECT * FROM cached_vault_records WHERE userId = :userId AND syncStatus = 'PENDING_SYNC'")
    suspend fun getPendingVaultRecords(userId: String): List<CachedVaultRecordEntity>

    @Query("SELECT COUNT(*) FROM cached_vault_records WHERE userId = :userId AND syncStatus = 'PENDING_SYNC'")
    fun observePendingVaultCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaultRecord(record: CachedVaultRecordEntity)

    @Query("UPDATE cached_vault_records SET syncStatus = :syncStatus WHERE recordId = :recordId")
    suspend fun updateVaultSyncStatus(recordId: String, syncStatus: String)

    @Query("UPDATE cached_vault_records SET status = :status, syncStatus = :syncStatus WHERE recordId = :recordId")
    suspend fun updateVaultRecordStatus(recordId: String, status: String, syncStatus: String)

    @Query("DELETE FROM cached_vault_records WHERE recordId = :recordId")
    suspend fun deleteVaultRecord(recordId: String)

    // --- Pending Nearby Beacons ---
    @Query("SELECT * FROM pending_beacons WHERE beaconId = :beaconId LIMIT 1")
    suspend fun getPendingBeaconById(beaconId: String): PendingBeaconEntity?

    @Query("SELECT * FROM pending_beacons WHERE userId = :userId AND syncStatus = 'PENDING_SYNC'")
    suspend fun getPendingBeacons(userId: String): List<PendingBeaconEntity>

    @Query("SELECT COUNT(*) FROM pending_beacons WHERE userId = :userId AND syncStatus = 'PENDING_SYNC'")
    fun observePendingBeaconsCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingBeacon(beacon: PendingBeaconEntity)

    @Query("DELETE FROM pending_beacons WHERE beaconId = :beaconId")
    suspend fun deletePendingBeacon(beaconId: String)

    // --- Pending GPS Location Trail ---
    @Query("SELECT * FROM pending_location_points WHERE userId = :userId ORDER BY recordedAtMillis ASC")
    suspend fun getPendingLocationPoints(userId: String): List<PendingLocationPointEntity>

    @Query("SELECT COUNT(*) FROM pending_location_points WHERE userId = :userId")
    fun observePendingLocationCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingLocationPoint(point: PendingLocationPointEntity)

    @Query("DELETE FROM pending_location_points WHERE pointId = :pointId")
    suspend fun deletePendingLocationPoint(pointId: String)
}
