package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.PerformanceEffectLibrary
import com.example.domain.TransmissionRenderer
import com.example.model.AlbumThemeStyle
import com.example.model.DeliveryStatus
import com.example.model.LiveStagePayload
import com.example.model.MagicEffect
import com.example.model.PairingMode
import com.example.model.PairingSession
import com.example.model.PlanTier
import com.example.model.ReceiverMode
import com.example.model.SessionStatus
import com.example.model.TransmissionEvent
import com.example.model.TransmitterType
import com.example.model.UserProfile
import com.example.model.WebAlbum
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.random.Random

class NexoraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : NexoraDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Signed-in user changed; refusing cross-user access." }
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun effectsCol(uid: String) = userDoc(uid).collection("effects")
    private fun sessionsCol(uid: String) = userDoc(uid).collection("sessions")
    private fun transmissionsCol(uid: String) = userDoc(uid).collection("transmissions")
    private fun albumsCol(uid: String) = userDoc(uid).collection("albums")
    private fun liveStageDoc(stageToken: String) = db.collection("liveStages").document(stageToken)

    // --- REALTIME STREAMS ---

    override fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    override fun observeEffects(userId: String): Flow<List<MagicEffect>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/effects"
        emitAll(
            effectsCol(userId)
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MagicEffect::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeSessions(userId: String): Flow<List<PairingSession>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/sessions"
        emitAll(
            sessionsCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PairingSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeTransmissions(userId: String): Flow<List<TransmissionEvent>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/transmissions"
        emitAll(
            transmissionsCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TransmissionEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeAlbums(userId: String): Flow<List<WebAlbum>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/albums"
        emitAll(
            albumsCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WebAlbum::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- PROFILE & INITIALIZATION ---

    override suspend fun ensureProfileAndSeedLibrary(
        userId: String,
        displayName: String?,
        email: String?
    ): Result<Unit> {
        val profilePath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val safeName = displayName?.trim()?.take(80)?.ifEmpty { "Nexora Performer" } ?: "Nexora Performer"
                val codeSuffix = uid.filter { it.isLetterOrDigit() }.take(4).uppercase(Locale.US).ifEmpty { "842K" }
                val performerCode = "NX$codeSuffix${Random.nextInt(10, 99)}"

                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.trim()?.take(160),
                    "performerCode" to performerCode,
                    "planTier" to PlanTier.FREE.name,
                    "defaultReceiverMode" to ReceiverMode.WEB.name,
                    "defaultDelayMs" to 2000L,
                    "vibrationEnabled" to true,
                    "soundEnabled" to true,
                    "ttsEnabled" to false,
                    "spellOutEnabled" to false,
                    "localNotificationsEnabled" to true,
                    "darkThemeEnabled" to true,
                    "languageCode" to "en",
                    "retentionHours" to 24L,
                    "customReceiverBaseUrl" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                userDoc(uid).set(payload).await()
            }

            // Seed all 10 Performance Effect Library presets if user has no effects yet
            val existingEffects = effectsCol(uid).limit(1).get().await()
            if (existingEffects.isEmpty) {
                val batch = db.batch()
                PerformanceEffectLibrary.defaultEffects(uid).forEach { eff ->
                    val ref = effectsCol(uid).document(eff.id)
                    batch.set(ref, effectCreateMap(uid, eff))
                }
                batch.commit().await()
            }

            // Seed default Web Album if empty
            val existingAlbums = albumsCol(uid).limit(1).get().await()
            if (existingAlbums.isEmpty) {
                val batch = db.batch()
                PerformanceEffectLibrary.defaultAlbums(uid).forEach { album ->
                    val ref = albumsCol(uid).document(album.id)
                    batch.set(ref, albumCreateMap(uid, album))
                }
                batch.commit().await()
            }

            // Ensure at least one initial active session exists
            val existingSessions = sessionsCol(uid).limit(1).get().await()
            if (existingSessions.isEmpty) {
                createSession(
                    userId = uid,
                    pairingMode = PairingMode.DIRECT,
                    receiverMode = ReceiverMode.WEB,
                    keywords = listOf("aurora", "nebula", "cosmos"),
                    volunteerConsentGranted = true
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profilePath)
            Result.failure(e)
        }
    }

    override suspend fun updateProfileFields(userId: String, updates: Map<String, Any>): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeUpdates = updates.toMutableMap().apply {
                remove("userId")
                remove("createdAt")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- MAGIC EFFECTS ---

    private fun effectCreateMap(uid: String, effect: MagicEffect): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to effect.name.trim().take(80).ifEmpty { "Untitled Effect" },
        "description" to effect.description.trim().take(500),
        "transmitterType" to TransmitterType.fromWire(effect.transmitterType).name,
        "receiverMode" to ReceiverMode.fromWire(effect.receiverMode).name,
        "initialContent" to effect.initialContent.take(1000),
        "templateUrl" to effect.templateUrl.take(1000),
        "customImageUrl" to effect.customImageUrl.take(1000),
        "matchingDelayMs" to effect.matchingDelayMs.coerceIn(200L, 15000L),
        "stickyMode" to effect.stickyMode,
        "builtIn" to effect.builtIn,
        "sortOrder" to effect.sortOrder.coerceIn(0L, 10000L),
        "listItems" to effect.listItems.take(100),
        "gestureEntries" to effect.gestureEntries.take(100),
        "setupInstructions" to effect.setupInstructions.take(1500),
        "performanceInstructions" to effect.performanceInstructions.take(1500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    override suspend fun saveEffect(userId: String, effect: MagicEffect): Result<String> {
        var path = "users/$userId/effects"
        return try {
            val uid = requireUserId(userId)
            val cleanName = effect.name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Effect name cannot be empty." }

            if (effect.id.isBlank()) {
                val docRef = effectsCol(uid).document()
                path = docRef.path
                docRef.set(effectCreateMap(uid, effect.copy(name = cleanName))).await()
                Result.success(docRef.id)
            } else {
                val docRef = effectsCol(uid).document(effect.id)
                path = docRef.path
                val updateMap = mapOf(
                    "name" to cleanName,
                    "description" to effect.description.trim().take(500),
                    "transmitterType" to TransmitterType.fromWire(effect.transmitterType).name,
                    "receiverMode" to ReceiverMode.fromWire(effect.receiverMode).name,
                    "initialContent" to effect.initialContent.take(1000),
                    "templateUrl" to effect.templateUrl.take(1000),
                    "customImageUrl" to effect.customImageUrl.take(1000),
                    "matchingDelayMs" to effect.matchingDelayMs.coerceIn(200L, 15000L),
                    "stickyMode" to effect.stickyMode,
                    "builtIn" to effect.builtIn,
                    "sortOrder" to effect.sortOrder.coerceIn(0L, 10000L),
                    "listItems" to effect.listItems.take(100),
                    "gestureEntries" to effect.gestureEntries.take(100),
                    "setupInstructions" to effect.setupInstructions.take(1500),
                    "performanceInstructions" to effect.performanceInstructions.take(1500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
                Result.success(effect.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun duplicateEffect(userId: String, effect: MagicEffect, nextSortOrder: Long): Result<String> {
        val copyName = "${effect.name.take(70)} (Copy)".take(80)
        return saveEffect(
            userId = userId,
            effect = effect.copy(
                id = "",
                name = copyName,
                builtIn = false,
                sortOrder = nextSortOrder.coerceIn(0L, 10000L),
                createdAt = null,
                updatedAt = null
            )
        )
    }

    override suspend fun deleteEffect(userId: String, effectId: String): Result<Unit> {
        val path = "users/$userId/effects/$effectId"
        return try {
            val uid = requireUserId(userId)
            require(effectId.isNotBlank()) { "Effect ID is blank" }
            effectsCol(uid).document(effectId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun swapEffectSortOrder(userId: String, first: MagicEffect, second: MagicEffect): Result<Unit> {
        val path = "users/$userId/effects"
        return try {
            val uid = requireUserId(userId)
            val batch = db.batch()
            val firstRef = effectsCol(uid).document(first.id)
            val secondRef = effectsCol(uid).document(second.id)
            batch.update(firstRef, mapOf("sortOrder" to second.sortOrder, "updatedAt" to FieldValue.serverTimestamp()))
            batch.update(secondRef, mapOf("sortOrder" to first.sortOrder, "updatedAt" to FieldValue.serverTimestamp()))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun resetBuiltInEffect(userId: String, effectId: String): Result<Unit> {
        val default = PerformanceEffectLibrary.defaultEffects(userId).firstOrNull { it.id == effectId }
            ?: return Result.failure(IllegalArgumentException("No built-in template found for $effectId"))
        return saveEffect(userId, default).map { Unit }
    }

    override suspend fun importEffects(userId: String, effects: List<MagicEffect>, startingOrder: Long): Result<Int> {
        val path = "users/$userId/effects"
        return try {
            val uid = requireUserId(userId)
            val batch = db.batch()
            effects.forEachIndexed { idx, effect ->
                val ref = effectsCol(uid).document()
                batch.set(ref, effectCreateMap(uid, effect.copy(sortOrder = (startingOrder + idx).coerceIn(0L, 10000L))))
            }
            batch.commit().await()
            Result.success(effects.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- PAIRING SESSIONS ---

    override suspend fun createSession(
        userId: String,
        pairingMode: PairingMode,
        receiverMode: ReceiverMode,
        keywords: List<String>,
        volunteerConsentGranted: Boolean,
        stickyMode: Boolean,
        initialContent: String
    ): Result<String> {
        var path = "users/$userId/sessions"
        return try {
            val uid = requireUserId(userId)
            val docRef = sessionsCol(uid).document()
            path = docRef.path
            val sessionCode = "NX-${Random.nextInt(1000, 9999)}"
            val stageToken = TransmissionRenderer.generateStageToken()
            val ttlMs = if (pairingMode == PairingMode.KEYWORD) {
                TransmissionRenderer.KEYWORD_SESSION_TTL_MS
            } else {
                3_600_000L // 1 hour for direct pairing
            }
            val cleanKeywords = keywords
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)

            val status = if (pairingMode == PairingMode.DIRECT && volunteerConsentGranted) {
                SessionStatus.CONNECTED.name
            } else {
                SessionStatus.ACTIVE.name
            }

            val payload = mapOf(
                "userId" to uid,
                "sessionCode" to sessionCode,
                "stageToken" to stageToken,
                "pairingMode" to pairingMode.name,
                "status" to status,
                "receiverMode" to receiverMode.name,
                "keywords" to cleanKeywords,
                "matchedKeyword" to "",
                "volunteerConsentGranted" to volunteerConsentGranted,
                "stickyMode" to stickyMode,
                "oneAheadEnabled" to false,
                "oneAheadCombined" to true,
                "oneAheadSeparator" to " ",
                "oneAheadBuffer" to emptyList<String>(),
                "initialContent" to initialContent.take(1000),
                "currentValue" to "",
                "currentImageUrl" to "",
                "selectedAlbumId" to "",
                "selectedAlbumIndex" to 0L,
                "expiresAtEpochMs" to (System.currentTimeMillis() + ttlMs),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateSessionFields(
        userId: String,
        sessionId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID is blank" }
            val safeUpdates = updates.toMutableMap().apply {
                remove("userId")
                remove("sessionCode")
                remove("pairingMode")
                remove("createdAt")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            sessionsCol(uid).document(sessionId).update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            val snap = sessionsCol(uid).document(sessionId).get().await()
            val stageToken = snap.getString("stageToken").orEmpty()
            sessionsCol(uid).document(sessionId).delete().await()
            if (TransmissionRenderer.isValidStageToken(stageToken)) {
                runCatching { liveStageDoc(stageToken).delete().await() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- TRANSMISSIONS & THUMP MONITOR ---

    override suspend fun recordTransmission(
        userId: String,
        sessionId: String,
        effectName: String,
        transmitterType: String,
        receiverMode: ReceiverMode,
        rawValue: String,
        renderedOutput: String,
        gestureSequence: String,
        senderLabel: String,
        receiverLabel: String
    ): Result<String> {
        var path = "users/$userId/transmissions"
        return try {
            val uid = requireUserId(userId)
            val cleanRaw = rawValue.trim().take(1000)
            require(cleanRaw.isNotEmpty()) { "Transmission value cannot be empty." }
            val docRef = transmissionsCol(uid).document()
            path = docRef.path

            val safeTxType = if (transmitterType.equals("ALBUM", ignoreCase = true)) {
                "ALBUM"
            } else {
                TransmitterType.fromWire(transmitterType).name
            }

            val payload = mapOf(
                "userId" to uid,
                "sessionId" to sessionId.take(128),
                "effectName" to effectName.take(100),
                "transmitterType" to safeTxType,
                "receiverMode" to receiverMode.name,
                "rawValue" to cleanRaw,
                "renderedOutput" to renderedOutput.take(2000),
                "gestureSequence" to gestureSequence.take(64),
                "deliveryStatus" to DeliveryStatus.DELIVERED.name,
                "senderLabel" to senderLabel.take(80),
                "receiverLabel" to receiverLabel.take(80),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateTransmissionStatus(
        userId: String,
        eventId: String,
        status: DeliveryStatus
    ): Result<Unit> {
        val path = "users/$userId/transmissions/$eventId"
        return try {
            val uid = requireUserId(userId)
            transmissionsCol(uid).document(eventId).update(
                mapOf(
                    "deliveryStatus" to status.name,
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

    override suspend fun deleteTransmission(userId: String, eventId: String): Result<Unit> {
        val path = "users/$userId/transmissions/$eventId"
        return try {
            val uid = requireUserId(userId)
            transmissionsCol(uid).document(eventId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun pruneExpiredTransmissions(userId: String, retentionHours: Long): Result<Int> {
        val path = "users/$userId/transmissions"
        return try {
            val uid = requireUserId(userId)
            val cutoffMs = System.currentTimeMillis() - (retentionHours.coerceAtLeast(1L) * 3_600_000L)
            val docs = transmissionsCol(uid).get().await().documents
            val expired = docs.filter { doc ->
                val ts = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                ts < cutoffMs
            }
            if (expired.isNotEmpty()) {
                val batch = db.batch()
                expired.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(expired.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- WEB ALBUMS ---

    private fun albumCreateMap(uid: String, album: WebAlbum): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to album.title.trim().take(80).ifEmpty { "Untitled Album" },
        "themeStyle" to AlbumThemeStyle.fromWire(album.themeStyle).name,
        "imageEntries" to album.imageEntries.take(100),
        "activeIndex" to album.activeIndex.coerceIn(0L, 500L),
        "stickyMode" to album.stickyMode,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    override suspend fun saveAlbum(userId: String, album: WebAlbum): Result<String> {
        var path = "users/$userId/albums"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = album.title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Album title cannot be empty." }
            if (album.id.isBlank()) {
                val docRef = albumsCol(uid).document()
                path = docRef.path
                docRef.set(albumCreateMap(uid, album.copy(title = cleanTitle))).await()
                Result.success(docRef.id)
            } else {
                val docRef = albumsCol(uid).document(album.id)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "themeStyle" to AlbumThemeStyle.fromWire(album.themeStyle).name,
                        "imageEntries" to album.imageEntries.take(100),
                        "activeIndex" to album.activeIndex.coerceIn(0L, 500L),
                        "stickyMode" to album.stickyMode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(album.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateAlbumActiveIndex(userId: String, albumId: String, index: Long): Result<Unit> {
        val path = "users/$userId/albums/$albumId"
        return try {
            val uid = requireUserId(userId)
            albumsCol(uid).document(albumId).update(
                mapOf(
                    "activeIndex" to index.coerceIn(0L, 500L),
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

    override suspend fun deleteAlbum(userId: String, albumId: String): Result<Unit> {
        val path = "users/$userId/albums/$albumId"
        return try {
            val uid = requireUserId(userId)
            albumsCol(uid).document(albumId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ZERO-PII EPHEMERAL CLOUD STAGE RELAY ---

    override suspend fun syncLiveStage(userId: String, payload: LiveStagePayload): Result<Unit> {
        val token = payload.stageToken.trim()
        if (!TransmissionRenderer.isValidStageToken(token)) {
            return Result.failure(IllegalArgumentException("Invalid stageToken format."))
        }
        val path = "liveStages/$token"
        return try {
            val uid = requireUserId(userId)
            val docRef = liveStageDoc(token)
            val existingSnap = docRef.get().await()

            val commonFields = mapOf(
                "sessionCode" to payload.sessionCode.trim().take(32).ifEmpty { "NX-STAGE" },
                "pairingMode" to PairingMode.fromWire(payload.pairingMode).name,
                "status" to SessionStatus.fromWire(payload.status).name,
                "receiverMode" to ReceiverMode.fromWire(payload.receiverMode).name,
                "keywords" to payload.keywords.take(10),
                "matchedKeyword" to payload.matchedKeyword.take(60),
                "stickyMode" to payload.stickyMode,
                "initialContent" to payload.initialContent.take(1000),
                "eventId" to payload.eventId.take(128),
                "effectName" to payload.effectName.take(100),
                "rawValue" to payload.rawValue.take(1000),
                "renderedOutput" to payload.renderedOutput.take(2000),
                "currentImageUrl" to payload.currentImageUrl.take(1000),
                "albumTitle" to payload.albumTitle.take(80),
                "albumIndex" to payload.albumIndex.coerceIn(0L, 500L),
                "albumEntries" to payload.albumEntries.take(100),
                "oneAheadEnabled" to payload.oneAheadEnabled,
                "expiresAtEpochMs" to payload.expiresAtEpochMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (!existingSnap.exists()) {
                val createPayload = commonFields + mapOf(
                    "ownerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else if (existingSnap.getString("status") != SessionStatus.EXPIRED.name) {
                docRef.update(commonFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteLiveStage(userId: String, stageToken: String): Result<Unit> {
        val token = stageToken.trim()
        if (!TransmissionRenderer.isValidStageToken(token)) return Result.success(Unit)
        val path = "liveStages/$token"
        return try {
            requireUserId(userId)
            liveStageDoc(token).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PRIVACY & DELETE ACCOUNT DATA ---

    override suspend fun deleteAllUserData(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            // Delete ephemeral liveStages first for every session owned by this user
            val sessionSnap = sessionsCol(uid).get().await()
            sessionSnap.documents.forEach { doc ->
                val token = doc.getString("stageToken").orEmpty()
                if (TransmissionRenderer.isValidStageToken(token)) {
                    runCatching { liveStageDoc(token).delete().await() }
                }
            }
            val collections = listOf(
                effectsCol(uid),
                sessionsCol(uid),
                transmissionsCol(uid),
                albumsCol(uid)
            )
            for (col in collections) {
                val snap = col.get().await()
                if (!snap.isEmpty) {
                    val batch = db.batch()
                    snap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            userDoc(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
