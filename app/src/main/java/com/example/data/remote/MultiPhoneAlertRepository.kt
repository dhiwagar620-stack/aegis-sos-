package com.example.data.remote

import android.os.Build
import android.util.Base64
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Manages multi-phone pairing codes and real-time in-app SOS alert delivery across
 * multiple phones running Aegis SOS, strictly aligned with firestore.rules.
 */
class MultiPhoneAlertRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    private fun currentDeviceLabel(): String {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        val combined = when {
            model.isBlank() -> "Android Phone"
            manufacturer.isNotBlank() && !model.startsWith(manufacturer, ignoreCase = true) ->
                "$manufacturer $model"
            else -> model
        }
        return combined.take(60).ifBlank { "Android Phone" }
    }

    /**
     * Generates a stable, human-readable 6-character pairing code (e.g., AEG-7K9M2P)
     * derived from the user's UID so it stays consistent across app restarts and installs.
     */
    fun derivePersonalPairingCode(uid: String): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val digest = MessageDigest.getInstance("SHA-256").digest("aegis_pair:$uid".toByteArray())
        val suffix = buildString {
            for (i in 0 until 6) {
                val idx = (digest[i].toInt() and 0xFF) % alphabet.length
                append(alphabet[idx])
            }
        }
        return "AEG-$suffix"
    }

    suspend fun ensurePersonalPairingCode(displayName: String): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = derivePersonalPairingCode(uid)
        val path = "pairing_codes/$code"
        val safeName = displayName.trim().ifBlank { "Aegis User" }.take(60)
        val deviceLabel = currentDeviceLabel()
        return try {
            val docRef = db.collection("pairing_codes").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "displayName" to safeName,
                        "deviceLabel" to deviceLabel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (snap.getString("ownerUid") == uid) {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "deviceLabel" to deviceLabel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            // Return derived code even if offline so UI still displays it cleanly
            Result.success(code)
        }
    }

    fun observeLinkedPhones(userId: String): Flow<List<LinkedPhone>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User ID mismatch while observing linked phones" }
        val path = "users/$uid/linked_phones"
        emitAll(
            db.collection("users").document(uid).collection("linked_phones")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LinkedPhone::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.peerName.lowercase() }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: (error as Exception), OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun linkPhoneByPairingCode(rawCode: String): Result<LinkedPhone> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val normalized = rawCode.trim().uppercase().replace(" ", "")
        val formatted = if (!normalized.startsWith("AEG-") && normalized.length == 6) {
            "AEG-$normalized"
        } else {
            normalized
        }
        if (!Regex("^[A-Z0-9_-]{4,24}$").matches(formatted)) {
            return Result.failure(IllegalArgumentException("Enter a valid pairing code (e.g. AEG-7K9M2P)."))
        }

        val lookupPath = "pairing_codes/$formatted"
        return try {
            val codeSnap = db.collection("pairing_codes").document(formatted).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(
                    IllegalArgumentException("No Aegis phone found for code $formatted. Make sure the other phone is signed in.")
                )
            }
            val peerUid = codeSnap.getString("ownerUid").orEmpty()
            val peerName = codeSnap.getString("displayName").orEmpty().ifBlank { "Trusted Phone" }.take(60)
            val peerDevice = codeSnap.getString("deviceLabel").orEmpty().ifBlank { "Android Phone" }.take(60)
            if (peerUid.isBlank()) {
                return Result.failure(IllegalStateException("Invalid pairing code record."))
            }

            val linkRef = db.collection("users").document(uid)
                .collection("linked_phones").document(peerUid)
            val existingLink = linkRef.get().await()
            if (existingLink.exists()) {
                linkRef.update(
                    mapOf(
                        "peerName" to peerName,
                        "peerDeviceLabel" to peerDevice,
                        "pairingCode" to formatted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                linkRef.set(
                    mapOf(
                        "peerUid" to peerUid,
                        "peerName" to peerName,
                        "peerDeviceLabel" to peerDevice,
                        "pairingCode" to formatted,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(
                LinkedPhone(
                    id = peerUid,
                    peerUid = peerUid,
                    peerName = peerName,
                    peerDeviceLabel = peerDevice,
                    pairingCode = formatted
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, lookupPath)
            Result.failure(e)
        }
    }

    suspend fun unlinkPhone(linkId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "users/$uid/linked_phones/$linkId"
        return try {
            db.collection("users").document(uid)
                .collection("linked_phones").document(linkId)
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

    /**
     * Real-time stream of in-app SOS alerts addressed to this phone's UID
     * (works both across linked family phones AND across multiple phones on the same Google account).
     */
    fun observeIncomingInAppAlerts(userId: String): Flow<List<InAppSosAlert>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User ID mismatch while observing in-app alerts" }
        val path = "in_app_alerts"
        emitAll(
            db.collection("in_app_alerts")
                .whereArrayContains("recipientUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        InAppSosAlert::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: (error as Exception), OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendInAppSosAlert(
        incidentId: String,
        senderName: String,
        triggerMethod: String,
        alertMessage: String,
        extraInfo: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        photoJpegBytes: ByteArray?,
        linkedPeerUids: List<String>
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val alertId = "alert_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "in_app_alerts/$alertId"

        val recipients = (linkedPeerUids + uid)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(20)

        val encodedPhoto = if (photoJpegBytes != null && photoJpegBytes.isNotEmpty()) {
            val b64 = Base64.encodeToString(photoJpegBytes, Base64.NO_WRAP)
            if (b64.length <= 255_000) b64 else ""
        } else {
            ""
        }

        val safeMethod = when (triggerMethod) {
            SosTriggerMethod.BIOMETRIC_SENSOR,
            SosTriggerMethod.LONG_PRESS,
            SosTriggerMethod.IN_APP_INFO -> triggerMethod
            else -> SosTriggerMethod.LONG_PRESS
        }

        val payload = mapOf(
            "incidentId" to incidentId.take(128).ifBlank { alertId },
            "senderUid" to uid,
            "senderName" to senderName.trim().ifBlank { "Aegis User" }.take(60),
            "senderDevice" to currentDeviceLabel(),
            "triggerMethod" to safeMethod,
            "alertMessage" to alertMessage.trim().ifBlank { "EMERGENCY SOS! Need urgent help." }.take(300),
            "extraInfo" to extraInfo.trim().take(500),
            "latitude" to (latitude.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: 0.0),
            "longitude" to (longitude.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: 0.0),
            "accuracyMeters" to (accuracyMeters.takeIf { it.isFinite() }?.coerceIn(0.0, 50_000.0) ?: 0.0),
            "hasPhoto" to encodedPhoto.isNotEmpty(),
            "photoBase64" to encodedPhoto,
            "recipientUids" to recipients,
            "acknowledgedByUids" to emptyList<String>(),
            "status" to "ACTIVE",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection("in_app_alerts").document(alertId).set(payload).await()
            Result.success(alertId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateInAppSosAlertLive(
        alertId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        extraInfo: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "in_app_alerts/$alertId"
        return try {
            val docRef = db.collection("in_app_alerts").document(alertId)
            val snap = docRef.get().await()
            if (!snap.exists() || snap.getString("status") != "ACTIVE" || snap.getString("senderUid") != uid) {
                return Result.success(Unit)
            }
            val updates = mutableMapOf<String, Any>(
                "latitude" to (latitude.takeIf { it.isFinite() }?.coerceIn(-90.0, 90.0) ?: 0.0),
                "longitude" to (longitude.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: 0.0),
                "accuracyMeters" to (accuracyMeters.takeIf { it.isFinite() }?.coerceIn(0.0, 50_000.0) ?: 0.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (extraInfo != null) {
                updates["extraInfo"] = extraInfo.trim().take(500)
            }
            docRef.update(updates).await()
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

    suspend fun acknowledgeInAppAlert(alertId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "in_app_alerts/$alertId"
        return try {
            val docRef = db.collection("in_app_alerts").document(alertId)
            val snap = docRef.get().await()
            if (!snap.exists() || snap.getString("status") != "ACTIVE") {
                return Result.success(Unit)
            }
            val existingAcks = (snap.get("acknowledgedByUids") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()
            if (uid in existingAcks) {
                return Result.success(Unit)
            }
            val updatedAcks = (existingAcks + uid).distinct().take(20)
            docRef.update(
                mapOf(
                    "acknowledgedByUids" to updatedAcks,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveInAppSosAlert(alertId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val path = "in_app_alerts/$alertId"
        return try {
            val docRef = db.collection("in_app_alerts").document(alertId)
            val snap = docRef.get().await()
            if (snap.exists() && snap.getString("status") != "RESOLVED" && snap.getString("senderUid") == uid) {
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
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }
}
