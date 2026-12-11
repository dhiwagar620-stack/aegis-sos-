package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AegisDao
import com.example.data.local.AegisDatabase
import com.example.data.local.CachedContactEntity
import com.example.data.local.CachedVaultRecordEntity
import com.example.data.local.PendingBeaconEntity
import com.example.data.local.PendingLocationPointEntity
import com.example.data.local.SyncStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class OfflineSyncSummary(
    val syncedContacts: Int = 0,
    val syncedVaultRecords: Int = 0,
    val syncedBeacons: Int = 0,
    val syncedLocationPoints: Int = 0
) {
    val totalSynced: Int
        get() = syncedContacts + syncedVaultRecords + syncedBeacons + syncedLocationPoints
}

class AegisRepository(
    private val db: FirebaseFirestore,
    private val dao: AegisDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        dao = AegisDatabase.getInstance(context.applicationContext).aegisDao()
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun generateSafeDocId(prefix: String): String {
        return "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    }

    // --- 1. User Security Profile ---

    fun observeSecurityProfile(userId: String): Flow<UserSecurityProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User ID mismatch while observing profile" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserSecurityProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    logIfSignedIn(uid, firestoreError ?: (error as? Exception), OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun ensureDefaultSecurityProfile(displayName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Aegis User" }.take(60)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "biometricLockEnabled" to true,
                    "autoCameraEnabled" to true,
                    "nearbyRadiusMeters" to 100.0,
                    "customSosMessage" to "EMERGENCY SOS! I need urgent help at my live GPS location.",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSecurityProfile(
        displayName: String,
        biometricLockEnabled: Boolean,
        autoCameraEnabled: Boolean,
        nearbyRadiusMeters: Double,
        customSosMessage: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val safeName = displayName.trim().ifBlank { "Aegis User" }.take(60)
            val safeMsg = customSosMessage.trim()
                .ifBlank { "EMERGENCY SOS! Urgent assistance required." }
                .take(240)
            val safeRadius = nearbyRadiusMeters.coerceIn(10.0, 500.0)

            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "biometricLockEnabled" to biometricLockEnabled,
                        "autoCameraEnabled" to autoCameraEnabled,
                        "nearbyRadiusMeters" to safeRadius,
                        "customSosMessage" to safeMsg,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "biometricLockEnabled" to biometricLockEnabled,
                        "autoCameraEnabled" to autoCameraEnabled,
                        "nearbyRadiusMeters" to safeRadius,
                        "customSosMessage" to safeMsg,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 2. Pre-Registered Emergency Contacts (Offline-First Room + Firestore Sync) ---

    fun observeCachedContacts(userId: String): Flow<List<CachedContactEntity>> =
        dao.observeContacts(userId)

    fun observeRemoteContacts(userId: String): Flow<List<EmergencyContact>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User ID mismatch while observing contacts" }
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        EmergencyContact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.priorityOrder }
                    // Mirror synced remote contacts into Room so offline SOS always has contacts ready
                    syncRemoteContactsToCache(uid, list)
                    list
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    logIfSignedIn(uid, firestoreError ?: (error as? Exception), OperationType.LIST, path)
                    throw error
                }
        )
    }

    private suspend fun syncRemoteContactsToCache(uid: String, remoteContacts: List<EmergencyContact>) {
        if (remoteContacts.isEmpty()) {
            dao.clearSyncedContacts(uid)
            return
        }
        val entities = remoteContacts.map { c ->
            CachedContactEntity(
                id = c.id,
                userId = uid,
                name = c.name,
                phoneNumber = c.phoneNumber,
                relationship = c.relationship,
                autoSmsEnabled = c.autoSmsEnabled,
                priorityOrder = c.priorityOrder.toInt().coerceIn(1, 20),
                syncStatus = SyncStatus.SYNCED,
                updatedAtMillis = (c.updatedAt ?: c.createdAt)?.toDate()?.time
                    ?: System.currentTimeMillis()
            )
        }
        dao.upsertContacts(entities)
        dao.pruneSyncedContactsNotIn(uid, remoteContacts.map { it.id })
    }

    suspend fun getEmergencyContactsOfflineSafe(userId: String): List<CachedContactEntity> =
        dao.getContactsOnce(userId)

    suspend fun saveContact(
        contactId: String?,
        name: String,
        phoneNumber: String,
        relationship: String,
        autoSmsEnabled: Boolean,
        priorityOrder: Int,
        isOnline: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val cleanName = name.trim().take(80)
        val cleanPhone = phoneNumber.trim().take(25)
        val cleanRel = relationship.trim().ifBlank { "Trusted Contact" }.take(40)
        val safePriority = priorityOrder.coerceIn(1, 20)

        if (cleanName.isEmpty() || cleanPhone.length < 5) {
            return Result.failure(IllegalArgumentException("Enter a valid name and phone number (min 5 digits)."))
        }

        val docId = contactId?.takeIf { it.isNotBlank() } ?: generateSafeDocId("ct")
        val isCreate = contactId.isNullOrBlank()
        val path = "users/$uid/contacts/$docId"

        // Always persist locally in Room first for immediate offline resilience
        dao.upsertContact(
            CachedContactEntity(
                id = docId,
                userId = uid,
                name = cleanName,
                phoneNumber = cleanPhone,
                relationship = cleanRel,
                autoSmsEnabled = autoSmsEnabled,
                priorityOrder = safePriority,
                syncStatus = if (isOnline) SyncStatus.SYNCED else SyncStatus.PENDING_CREATE,
                updatedAtMillis = System.currentTimeMillis()
            )
        )

        if (!isOnline) {
            return Result.success(Unit)
        }

        return try {
            val docRef = db.collection("users").document(uid).collection("contacts").document(docId)
            val remoteExists = if (isCreate) false else docRef.get().await().exists()
            if (isCreate || !remoteExists) {
                docRef.set(
                    mapOf(
                        "name" to cleanName,
                        "phoneNumber" to cleanPhone,
                        "relationship" to cleanRel,
                        "autoSmsEnabled" to autoSmsEnabled,
                        "priorityOrder" to safePriority.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "phoneNumber" to cleanPhone,
                        "relationship" to cleanRel,
                        "autoSmsEnabled" to autoSmsEnabled,
                        "priorityOrder" to safePriority.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep cached locally as pending sync so user never loses contacts offline
            dao.upsertContact(
                CachedContactEntity(
                    id = docId,
                    userId = uid,
                    name = cleanName,
                    phoneNumber = cleanPhone,
                    relationship = cleanRel,
                    autoSmsEnabled = autoSmsEnabled,
                    priorityOrder = safePriority,
                    syncStatus = SyncStatus.PENDING_CREATE,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contactId: String, isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "users/$uid/contacts/$contactId"

        if (!isOnline) {
            val existing = dao.getContactsOnce(uid).firstOrNull { it.id == contactId }
            if (existing != null) {
                dao.upsertContact(existing.copy(syncStatus = SyncStatus.PENDING_DELETE))
            }
            return Result.success(Unit)
        }

        return try {
            dao.deleteContactById(contactId)
            db.collection("users").document(uid)
                .collection("contacts").document(contactId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 3. Encrypted Cloud Vault Records (AES-256-GCM + Offline Room Cache) ---

    fun observeCachedVaultRecords(userId: String): Flow<List<CachedVaultRecordEntity>> =
        dao.observeVaultRecords(userId)

    fun observePendingSyncCount(userId: String): Flow<Int> =
        dao.observePendingVaultCount(userId)

    fun observeRemoteVaultRecords(userId: String): Flow<List<EncryptedVaultRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User ID mismatch while observing vault records" }
        val path = "users/$uid/vault_records"
        emitAll(
            db.collection("users").document(uid).collection("vault_records")
                .snapshots()
                .map { snapshot ->
                    val records = snapshot.toObjects(
                        EncryptedVaultRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }

                    records.forEach { remote ->
                        dao.upsertVaultRecord(
                            CachedVaultRecordEntity(
                                recordId = remote.id,
                                userId = uid,
                                incidentId = remote.incidentId,
                                cipherTextBase64 = remote.cipherTextBase64,
                                ivBase64 = remote.ivBase64,
                                sha256Hash = remote.sha256Hash,
                                encryptionAlgo = remote.encryptionAlgo,
                                hasPhotoEvidence = remote.hasPhotoEvidence,
                                localMmsFilePath = null,
                                latitude = remote.latitude,
                                longitude = remote.longitude,
                                accuracyMeters = remote.accuracyMeters,
                                smsRecipientsCount = remote.smsRecipientsCount.toInt(),
                                nearbyAlertSent = remote.nearbyAlertSent,
                                capturedOffline = remote.capturedOffline,
                                status = remote.status,
                                syncStatus = SyncStatus.SYNCED,
                                createdAtMillis = remote.createdAt?.toDate()?.time
                                    ?: System.currentTimeMillis()
                            )
                        )
                    }
                    records
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    logIfSignedIn(uid, firestoreError ?: (error as? Exception), OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveEncryptedVaultRecord(
        incidentId: String,
        cipherTextBase64: String,
        ivBase64: String,
        sha256Hash: String,
        hasPhotoEvidence: Boolean,
        localMmsFilePath: String?,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        smsRecipientsCount: Int,
        nearbyAlertSent: Boolean,
        isOnline: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val recordId = generateSafeDocId("vault")
        val path = "users/$uid/vault_records/$recordId"

        val safeCipher = cipherTextBase64.take(599_000).ifBlank { "RU1QVFlfUEFZTE9BRA==" }
        val safeIv = ivBase64.take(64).ifBlank { "MDEyMzQ1Njc4OTAx" }
        val safeHash = sha256Hash.take(128).ifBlank { "0" }
        val safeLat = latitude.coerceIn(-90.0, 90.0)
        val safeLng = longitude.coerceIn(-180.0, 180.0)
        val safeAcc = accuracyMeters.coerceIn(0.0, 50_000.0)
        val safeSms = smsRecipientsCount.coerceIn(0, 100)

        val localEntity = CachedVaultRecordEntity(
            recordId = recordId,
            userId = uid,
            incidentId = incidentId.take(128),
            cipherTextBase64 = safeCipher,
            ivBase64 = safeIv,
            sha256Hash = safeHash,
            encryptionAlgo = "AES-256-GCM",
            hasPhotoEvidence = hasPhotoEvidence,
            localMmsFilePath = localMmsFilePath,
            latitude = safeLat,
            longitude = safeLng,
            accuracyMeters = safeAcc,
            smsRecipientsCount = safeSms,
            nearbyAlertSent = nearbyAlertSent,
            capturedOffline = !isOnline,
            status = "ACTIVE",
            syncStatus = SyncStatus.PENDING_SYNC,
            createdAtMillis = System.currentTimeMillis()
        )
        // Always cache locally in Room immediately so offline evidence is never lost
        dao.upsertVaultRecord(localEntity)

        if (!isOnline) {
            return Result.success(recordId)
        }

        return try {
            uploadVaultRecordToFirestore(uid, localEntity)
            dao.updateVaultSyncStatus(recordId, SyncStatus.SYNCED)
            Result.success(recordId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            // Still return success with recordId because encrypted evidence is securely cached offline
            Result.success(recordId)
        }
    }

    private suspend fun uploadVaultRecordToFirestore(
        uid: String,
        entity: CachedVaultRecordEntity
    ) {
        val docRef = db.collection("users").document(uid)
            .collection("vault_records").document(entity.recordId)
        docRef.set(
            mapOf(
                "incidentId" to entity.incidentId,
                "cipherTextBase64" to entity.cipherTextBase64,
                "ivBase64" to entity.ivBase64,
                "sha256Hash" to entity.sha256Hash,
                "encryptionAlgo" to "AES-256-GCM",
                "hasPhotoEvidence" to entity.hasPhotoEvidence,
                "latitude" to entity.latitude,
                "longitude" to entity.longitude,
                "accuracyMeters" to entity.accuracyMeters,
                "smsRecipientsCount" to entity.smsRecipientsCount.toLong(),
                "nearbyAlertSent" to entity.nearbyAlertSent,
                "capturedOffline" to entity.capturedOffline,
                "status" to entity.status,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun resolveVaultRecord(recordId: String, isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "users/$uid/vault_records/$recordId"
        // Mark PENDING_SYNC first; only upgrade to SYNCED once Firestore confirms.
        dao.updateVaultRecordStatus(
            recordId = recordId,
            status = "RESOLVED",
            syncStatus = SyncStatus.PENDING_SYNC
        )
        if (!isOnline) return Result.success(Unit)
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("vault_records").document(recordId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                // Document was created offline or never reached Firestore; create directly as RESOLVED.
                val localRecord = dao.getVaultRecordById(recordId)
                if (localRecord != null) {
                    uploadVaultRecordToFirestore(uid, localRecord.copy(status = "RESOLVED"))
                }
            } else if (snap.getString("status") != "RESOLVED") {
                docRef.update(
                    mapOf(
                        "status" to "RESOLVED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            dao.updateVaultSyncStatus(recordId, SyncStatus.SYNCED)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVaultRecord(recordId: String, isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "users/$uid/vault_records/$recordId"
        dao.deleteVaultRecord(recordId)
        if (!isOnline) return Result.success(Unit)
        return try {
            db.collection("users").document(uid)
                .collection("vault_records").document(recordId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 4. Real-Time High-Precision GPS Breadcrumb Trail ---

    suspend fun recordLocationBreadcrumb(
        incidentId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        speedMps: Double,
        isOnline: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val pointId = generateSafeDocId("pt")
        val path = "users/$uid/location_trail/$pointId"
        val entity = PendingLocationPointEntity(
            pointId = pointId,
            userId = uid,
            incidentId = incidentId.take(128),
            latitude = latitude.coerceIn(-90.0, 90.0),
            longitude = longitude.coerceIn(-180.0, 180.0),
            accuracyMeters = accuracyMeters.coerceIn(0.0, 50_000.0),
            speedMps = speedMps.coerceIn(0.0, 500.0),
            recordedAtMillis = System.currentTimeMillis()
        )

        if (!isOnline) {
            dao.insertPendingLocationPoint(entity)
            return Result.success(Unit)
        }

        return try {
            uploadLocationPointToFirestore(uid, entity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dao.insertPendingLocationPoint(entity)
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun uploadLocationPointToFirestore(
        uid: String,
        point: PendingLocationPointEntity
    ) {
        db.collection("users").document(uid)
            .collection("location_trail").document(point.pointId)
            .set(
                mapOf(
                    "incidentId" to point.incidentId,
                    "latitude" to point.latitude,
                    "longitude" to point.longitude,
                    "accuracyMeters" to point.accuracyMeters,
                    "speedMps" to point.speedMps,
                    "recordedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    // --- 5. Real-Time 100m Nearby Emergency Beacons ---

    /**
     * Queries active nearby SOS beacons within the 3x3 spatial grid (~3km x 3km bounding cells),
     * strictly aligned with firestore.rules `resource.data.status == 'ACTIVE'`.
     * Caller computes exact Haversine distance to highlight alerts within the 100m perimeter.
     */
    fun observeNearbyActiveBeacons(
        latitude: Double,
        longitude: Double
    ): Flow<List<NearbySosBeacon>> = flow {
        val uid = requireUserId()
        val cells = GeoUtils.surroundingGridCells(latitude, longitude)
        val path = "nearby_beacons"
        emitAll(
            db.collection("nearby_beacons")
                .whereEqualTo("status", "ACTIVE")
                .whereIn("gridCell", cells)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        NearbySosBeacon::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    logIfSignedIn(uid, firestoreError ?: (error as? Exception), OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun broadcastNearbyBeacon(
        senderAlias: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        radiusMeters: Double,
        alertMessage: String,
        isOnline: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val beaconId = generateSafeDocId("bcn")
        val path = "nearby_beacons/$beaconId"

        val safeLat = latitude.coerceIn(-90.0, 90.0)
        val safeLng = longitude.coerceIn(-180.0, 180.0)
        val safeAcc = accuracyMeters.coerceIn(0.0, 50_000.0)
        val safeRadius = radiusMeters.coerceIn(10.0, 500.0)
        val safeAlias = senderAlias.trim().ifBlank { "Aegis User" }.take(40)
        val safeMsg = alertMessage.trim()
            .ifBlank { "Emergency SOS triggered within 100m!" }
            .take(240)
        val gridCell = GeoUtils.gridCellFor(safeLat, safeLng)

        val pending = PendingBeaconEntity(
            beaconId = beaconId,
            userId = uid,
            senderAlias = safeAlias,
            gridCell = gridCell,
            latitude = safeLat,
            longitude = safeLng,
            accuracyMeters = safeAcc,
            radiusMeters = safeRadius,
            alertMessage = safeMsg,
            status = "ACTIVE",
            syncStatus = SyncStatus.PENDING_SYNC,
            createdAtMillis = System.currentTimeMillis()
        )

        if (!isOnline) {
            dao.upsertPendingBeacon(pending)
            return Result.success(beaconId)
        }

        return try {
            uploadBeaconToFirestore(pending)
            Result.success(beaconId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dao.upsertPendingBeacon(pending)
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun uploadBeaconToFirestore(beacon: PendingBeaconEntity) {
        db.collection("nearby_beacons").document(beacon.beaconId)
            .set(
                mapOf(
                    "senderUid" to beacon.userId,
                    "senderAlias" to beacon.senderAlias,
                    "gridCell" to beacon.gridCell,
                    "latitude" to beacon.latitude,
                    "longitude" to beacon.longitude,
                    "accuracyMeters" to beacon.accuracyMeters,
                    "radiusMeters" to beacon.radiusMeters,
                    "alertMessage" to beacon.alertMessage,
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun updateLiveBeaconPosition(
        beaconId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        // If beacon is still queued offline in Room, update local pending record instead of Firestore update
        val pending = dao.getPendingBeaconById(beaconId)
        val safeLat = latitude.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: 0.0
        val safeLng = longitude.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: 0.0
        val safeAcc = accuracyMeters.takeIf { it.isFinite() }?.coerceIn(0.0, 50_000.0) ?: 0.0
        val gridCell = GeoUtils.gridCellFor(safeLat, safeLng)
        if (pending != null) {
            dao.upsertPendingBeacon(
                pending.copy(
                    latitude = safeLat,
                    longitude = safeLng,
                    accuracyMeters = safeAcc,
                    gridCell = gridCell
                )
            )
            return Result.success(Unit)
        }
        val path = "nearby_beacons/$beaconId"
        return try {
            val docRef = db.collection("nearby_beacons").document(beaconId)
            val snap = docRef.get().await()
            if (!snap.exists() || snap.getString("status") != "ACTIVE") {
                return Result.success(Unit)
            }
            docRef.update(
                mapOf(
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "accuracyMeters" to safeAcc,
                    "gridCell" to gridCell,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(e, OperationType.UPDATE, path)
            }
            Result.failure(e)
        }
    }

    suspend fun resolveNearbyBeacon(beaconId: String, isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "nearby_beacons/$beaconId"
        val wasPendingOffline = dao.getPendingBeaconById(beaconId) != null
        dao.deletePendingBeacon(beaconId)
        if (!isOnline || wasPendingOffline) return Result.success(Unit)
        return try {
            val docRef = db.collection("nearby_beacons").document(beaconId)
            val snap = docRef.get().await()
            if (snap.exists() && snap.getString("status") != "RESOLVED") {
                docRef.update(
                    mapOf(
                        "status" to "RESOLVED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(e, OperationType.UPDATE, path)
            }
            Result.failure(e)
        }
    }

    // --- 6. Automatic Offline Queue Synchronization ---

    suspend fun syncOfflineQueue(userId: String): Result<OfflineSyncSummary> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid != userId) return Result.failure(IllegalStateException("User mismatch"))

        var syncedContacts = 0
        var syncedVault = 0
        var syncedBeacons = 0
        var syncedPoints = 0

        return try {
            // 1. Sync pending contacts
            val unsyncedContacts = dao.getUnsyncedContacts(uid)
            for (c in unsyncedContacts) {
                val docRef = db.collection("users").document(uid)
                    .collection("contacts").document(c.id)
                if (c.syncStatus == SyncStatus.PENDING_DELETE) {
                    docRef.delete().await()
                    dao.deleteContactById(c.id)
                    syncedContacts++
                } else {
                    val exists = docRef.get().await().exists()
                    if (exists) {
                        docRef.update(
                            mapOf(
                                "name" to c.name,
                                "phoneNumber" to c.phoneNumber,
                                "relationship" to c.relationship,
                                "autoSmsEnabled" to c.autoSmsEnabled,
                                "priorityOrder" to c.priorityOrder.toLong(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        docRef.set(
                            mapOf(
                                "name" to c.name,
                                "phoneNumber" to c.phoneNumber,
                                "relationship" to c.relationship,
                                "autoSmsEnabled" to c.autoSmsEnabled,
                                "priorityOrder" to c.priorityOrder.toLong(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    dao.upsertContact(c.copy(syncStatus = SyncStatus.SYNCED))
                    syncedContacts++
                }
            }

            // 2. Sync pending encrypted vault records
            val pendingVault = dao.getPendingVaultRecords(uid)
            for (rec in pendingVault) {
                val docRef = db.collection("users").document(uid)
                    .collection("vault_records").document(rec.recordId)
                val snap = docRef.get().await()
                if (snap.exists()) {
                    if (rec.status == "RESOLVED" && snap.getString("status") != "RESOLVED") {
                        docRef.update(
                            mapOf(
                                "status" to "RESOLVED",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } else {
                    uploadVaultRecordToFirestore(uid, rec)
                }
                dao.updateVaultSyncStatus(rec.recordId, SyncStatus.SYNCED)
                syncedVault++
            }

            // 3. Sync pending nearby beacons
            val pendingBeacons = dao.getPendingBeacons(uid)
            for (b in pendingBeacons) {
                uploadBeaconToFirestore(b)
                dao.deletePendingBeacon(b.beaconId)
                syncedBeacons++
            }

            // 4. Sync pending GPS breadcrumb points
            val pendingPoints = dao.getPendingLocationPoints(uid)
            for (pt in pendingPoints) {
                uploadLocationPointToFirestore(uid, pt)
                dao.deletePendingLocationPoint(pt.pointId)
                syncedPoints++
            }

            Result.success(
                OfflineSyncSummary(
                    syncedContacts = syncedContacts,
                    syncedVaultRecords = syncedVault,
                    syncedBeacons = syncedBeacons,
                    syncedLocationPoints = syncedPoints
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Offline sync partially interrupted: ${e.message}")
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/offline_sync")
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    private fun logIfSignedIn(
        uid: String,
        exception: Exception?,
        op: OperationType,
        path: String
    ) {
        if (exception != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exception, op, path)
        }
    }

    private companion object {
        const val TAG = "AegisRepository"
    }
}
