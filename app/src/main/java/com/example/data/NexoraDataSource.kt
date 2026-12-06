package com.example.data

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
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

interface NexoraDataSource {
    fun observeProfile(userId: String): Flow<UserProfile?>
    fun observeEffects(userId: String): Flow<List<MagicEffect>>
    fun observeSessions(userId: String): Flow<List<PairingSession>>
    fun observeTransmissions(userId: String): Flow<List<TransmissionEvent>>
    fun observeAlbums(userId: String): Flow<List<WebAlbum>>

    suspend fun ensureProfileAndSeedLibrary(
        userId: String,
        displayName: String?,
        email: String?
    ): Result<Unit>

    suspend fun updateProfileFields(userId: String, updates: Map<String, Any>): Result<Unit>

    suspend fun saveEffect(userId: String, effect: MagicEffect): Result<String>
    suspend fun duplicateEffect(userId: String, effect: MagicEffect, nextSortOrder: Long): Result<String>
    suspend fun deleteEffect(userId: String, effectId: String): Result<Unit>
    suspend fun swapEffectSortOrder(userId: String, first: MagicEffect, second: MagicEffect): Result<Unit>
    suspend fun resetBuiltInEffect(userId: String, effectId: String): Result<Unit>
    suspend fun importEffects(userId: String, effects: List<MagicEffect>, startingOrder: Long): Result<Int>

    suspend fun createSession(
        userId: String,
        pairingMode: PairingMode,
        receiverMode: ReceiverMode,
        keywords: List<String>,
        volunteerConsentGranted: Boolean,
        stickyMode: Boolean = true,
        initialContent: String = "Stage Receiver Ready"
    ): Result<String>

    suspend fun updateSessionFields(
        userId: String,
        sessionId: String,
        updates: Map<String, Any>
    ): Result<Unit>

    suspend fun deleteSession(userId: String, sessionId: String): Result<Unit>

    suspend fun recordTransmission(
        userId: String,
        sessionId: String,
        effectName: String,
        transmitterType: String,
        receiverMode: ReceiverMode,
        rawValue: String,
        renderedOutput: String,
        gestureSequence: String,
        senderLabel: String = "Android Performer",
        receiverLabel: String = "Stage Receiver"
    ): Result<String>

    suspend fun updateTransmissionStatus(
        userId: String,
        eventId: String,
        status: DeliveryStatus
    ): Result<Unit>

    suspend fun deleteTransmission(userId: String, eventId: String): Result<Unit>
    suspend fun pruneExpiredTransmissions(userId: String, retentionHours: Long): Result<Int>

    suspend fun saveAlbum(userId: String, album: WebAlbum): Result<String>
    suspend fun updateAlbumActiveIndex(userId: String, albumId: String, index: Long): Result<Unit>
    suspend fun deleteAlbum(userId: String, albumId: String): Result<Unit>

    suspend fun syncLiveStage(userId: String, payload: LiveStagePayload): Result<Unit>
    suspend fun deleteLiveStage(userId: String, stageToken: String): Result<Unit>

    suspend fun deleteAllUserData(userId: String): Result<Unit>
}

/**
 * Fully local, in-memory data source used when a user chooses "Continue as Guest".
 * Never touches Firebase Firestore or anonymous auth; cloud sync requires Google Sign-In.
 */
class GuestLocalNexoraDataSource : NexoraDataSource {

    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val effectsFlow = MutableStateFlow<List<MagicEffect>>(emptyList())
    private val sessionsFlow = MutableStateFlow<List<PairingSession>>(emptyList())
    private val transmissionsFlow = MutableStateFlow<List<TransmissionEvent>>(emptyList())
    private val albumsFlow = MutableStateFlow<List<WebAlbum>>(emptyList())

    override fun observeProfile(userId: String): Flow<UserProfile?> = profileFlow.asStateFlow()
    override fun observeEffects(userId: String): Flow<List<MagicEffect>> = effectsFlow.asStateFlow()
    override fun observeSessions(userId: String): Flow<List<PairingSession>> = sessionsFlow.asStateFlow()
    override fun observeTransmissions(userId: String): Flow<List<TransmissionEvent>> = transmissionsFlow.asStateFlow()
    override fun observeAlbums(userId: String): Flow<List<WebAlbum>> = albumsFlow.asStateFlow()

    override suspend fun ensureProfileAndSeedLibrary(
        userId: String,
        displayName: String?,
        email: String?
    ): Result<Unit> {
        val now = Timestamp.now()
        if (profileFlow.value == null) {
            profileFlow.value = UserProfile(
                userId = userId,
                displayName = displayName?.trim()?.take(80)?.ifEmpty { "Guest Performer" } ?: "Guest Performer",
                email = null,
                performerCode = "NXGUEST${Random.nextInt(10, 99)}",
                planTier = PlanTier.FREE.name,
                defaultReceiverMode = ReceiverMode.WEB.name,
                defaultDelayMs = 2000L,
                vibrationEnabled = true,
                soundEnabled = true,
                ttsEnabled = false,
                spellOutEnabled = false,
                localNotificationsEnabled = true,
                darkThemeEnabled = true,
                languageCode = "en",
                retentionHours = 24L,
                createdAt = now,
                updatedAt = now
            )
        }
        if (effectsFlow.value.isEmpty()) {
            effectsFlow.value = PerformanceEffectLibrary.defaultEffects(userId).map {
                it.copy(createdAt = now, updatedAt = now)
            }
        }
        if (albumsFlow.value.isEmpty()) {
            albumsFlow.value = PerformanceEffectLibrary.defaultAlbums(userId).map {
                it.copy(createdAt = now, updatedAt = now)
            }
        }
        if (sessionsFlow.value.isEmpty()) {
            createSession(
                userId = userId,
                pairingMode = PairingMode.DIRECT,
                receiverMode = ReceiverMode.WEB,
                keywords = listOf("aurora", "nebula", "cosmos"),
                volunteerConsentGranted = true
            )
        }
        return Result.success(Unit)
    }

    override suspend fun updateProfileFields(userId: String, updates: Map<String, Any>): Result<Unit> {
        val current = profileFlow.value ?: return Result.failure(IllegalStateException("Guest profile not initialized"))
        val now = Timestamp.now()
        profileFlow.value = current.copy(
            displayName = (updates["displayName"] as? String)?.trim()?.take(80) ?: current.displayName,
            performerCode = (updates["performerCode"] as? String)?.trim()?.take(24) ?: current.performerCode,
            planTier = (updates["planTier"] as? String)?.let { PlanTier.fromWire(it).name } ?: current.planTier,
            defaultReceiverMode = (updates["defaultReceiverMode"] as? String)?.let { ReceiverMode.fromWire(it).name }
                ?: current.defaultReceiverMode,
            defaultDelayMs = (updates["defaultDelayMs"] as? Number)?.toLong()?.coerceIn(200L, 15000L)
                ?: current.defaultDelayMs,
            vibrationEnabled = (updates["vibrationEnabled"] as? Boolean) ?: current.vibrationEnabled,
            soundEnabled = (updates["soundEnabled"] as? Boolean) ?: current.soundEnabled,
            ttsEnabled = (updates["ttsEnabled"] as? Boolean) ?: current.ttsEnabled,
            spellOutEnabled = (updates["spellOutEnabled"] as? Boolean) ?: current.spellOutEnabled,
            localNotificationsEnabled = (updates["localNotificationsEnabled"] as? Boolean)
                ?: current.localNotificationsEnabled,
            darkThemeEnabled = (updates["darkThemeEnabled"] as? Boolean) ?: current.darkThemeEnabled,
            languageCode = (updates["languageCode"] as? String) ?: current.languageCode,
            retentionHours = (updates["retentionHours"] as? Number)?.toLong()?.coerceIn(1L, 720L)
                ?: current.retentionHours,
            customReceiverBaseUrl = (updates["customReceiverBaseUrl"] as? String)?.let {
                TransmissionRenderer.normalizeReceiverBaseUrl(it)
            } ?: current.customReceiverBaseUrl,
            updatedAt = now
        )
        return Result.success(Unit)
    }

    override suspend fun saveEffect(userId: String, effect: MagicEffect): Result<String> {
        val cleanName = effect.name.trim().take(80)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Effect name cannot be empty."))
        val now = Timestamp.now()
        val id = effect.id.ifBlank { "guest_eff_${UUID.randomUUID().toString().take(8)}" }
        val normalized = effect.copy(
            id = id,
            userId = userId,
            name = cleanName,
            description = effect.description.trim().take(500),
            transmitterType = TransmitterType.fromWire(effect.transmitterType).name,
            receiverMode = ReceiverMode.fromWire(effect.receiverMode).name,
            initialContent = effect.initialContent.take(1000),
            templateUrl = effect.templateUrl.take(1000),
            customImageUrl = effect.customImageUrl.take(1000),
            matchingDelayMs = effect.matchingDelayMs.coerceIn(200L, 15000L),
            sortOrder = effect.sortOrder.coerceIn(0L, 10000L),
            listItems = effect.listItems.take(100),
            gestureEntries = effect.gestureEntries.take(100),
            setupInstructions = effect.setupInstructions.take(1500),
            performanceInstructions = effect.performanceInstructions.take(1500),
            createdAt = effect.createdAt ?: now,
            updatedAt = now
        )
        effectsFlow.update { current ->
            val updated = if (current.any { it.id == id }) {
                current.map { if (it.id == id) normalized else it }
            } else {
                current + normalized
            }
            updated.sortedBy { it.sortOrder }
        }
        return Result.success(id)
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
        effectsFlow.update { list -> list.filterNot { it.id == effectId } }
        return Result.success(Unit)
    }

    override suspend fun swapEffectSortOrder(userId: String, first: MagicEffect, second: MagicEffect): Result<Unit> {
        val now = Timestamp.now()
        effectsFlow.update { list ->
            list.map { item ->
                when (item.id) {
                    first.id -> item.copy(sortOrder = second.sortOrder, updatedAt = now)
                    second.id -> item.copy(sortOrder = first.sortOrder, updatedAt = now)
                    else -> item
                }
            }.sortedBy { it.sortOrder }
        }
        return Result.success(Unit)
    }

    override suspend fun resetBuiltInEffect(userId: String, effectId: String): Result<Unit> {
        val default = PerformanceEffectLibrary.defaultEffects(userId).firstOrNull { it.id == effectId }
            ?: return Result.failure(IllegalArgumentException("No built-in template found for $effectId"))
        return saveEffect(userId, default).map { Unit }
    }

    override suspend fun importEffects(userId: String, effects: List<MagicEffect>, startingOrder: Long): Result<Int> {
        effects.forEachIndexed { idx, effect ->
            saveEffect(userId, effect.copy(id = "", sortOrder = (startingOrder + idx).coerceIn(0L, 10000L)))
        }
        return Result.success(effects.size)
    }

    override suspend fun createSession(
        userId: String,
        pairingMode: PairingMode,
        receiverMode: ReceiverMode,
        keywords: List<String>,
        volunteerConsentGranted: Boolean,
        stickyMode: Boolean,
        initialContent: String
    ): Result<String> {
        val now = Timestamp.now()
        val id = "guest_sess_${UUID.randomUUID().toString().take(8)}"
        val ttlMs = if (pairingMode == PairingMode.KEYWORD) {
            TransmissionRenderer.KEYWORD_SESSION_TTL_MS
        } else {
            3_600_000L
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

        val session = PairingSession(
            id = id,
            userId = userId,
            sessionCode = "NX-${Random.nextInt(1000, 9999)}",
            stageToken = TransmissionRenderer.generateStageToken(),
            pairingMode = pairingMode.name,
            status = status,
            receiverMode = receiverMode.name,
            keywords = cleanKeywords,
            matchedKeyword = "",
            volunteerConsentGranted = volunteerConsentGranted,
            stickyMode = stickyMode,
            oneAheadEnabled = false,
            oneAheadCombined = true,
            oneAheadSeparator = " ",
            oneAheadBuffer = emptyList(),
            initialContent = initialContent.take(1000),
            currentValue = "",
            currentImageUrl = "",
            selectedAlbumId = "",
            selectedAlbumIndex = 0L,
            expiresAtEpochMs = System.currentTimeMillis() + ttlMs,
            createdAt = now,
            updatedAt = now
        )
        sessionsFlow.update { listOf(session) + it.take(19) }
        return Result.success(id)
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun updateSessionFields(
        userId: String,
        sessionId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val now = Timestamp.now()
        var blocked = false
        sessionsFlow.update { list ->
            list.map { sess ->
                if (sess.id != sessionId) {
                    sess
                } else if (sess.status == SessionStatus.EXPIRED.name) {
                    blocked = true
                    sess
                } else {
                    sess.copy(
                        status = (updates["status"] as? String)?.let { SessionStatus.fromWire(it).name } ?: sess.status,
                        stageToken = (updates["stageToken"] as? String)?.take(64) ?: sess.stageToken,
                        receiverMode = (updates["receiverMode"] as? String)?.let { ReceiverMode.fromWire(it).name }
                            ?: sess.receiverMode,
                        keywords = (updates["keywords"] as? List<*>)?.filterIsInstance<String>()?.take(10)
                            ?: sess.keywords,
                        matchedKeyword = (updates["matchedKeyword"] as? String)?.take(60) ?: sess.matchedKeyword,
                        volunteerConsentGranted = (updates["volunteerConsentGranted"] as? Boolean)
                            ?: sess.volunteerConsentGranted,
                        stickyMode = (updates["stickyMode"] as? Boolean) ?: sess.stickyMode,
                        oneAheadEnabled = (updates["oneAheadEnabled"] as? Boolean) ?: sess.oneAheadEnabled,
                        oneAheadCombined = (updates["oneAheadCombined"] as? Boolean) ?: sess.oneAheadCombined,
                        oneAheadSeparator = (updates["oneAheadSeparator"] as? String)?.take(20)
                            ?: sess.oneAheadSeparator,
                        oneAheadBuffer = (updates["oneAheadBuffer"] as? List<*>)?.filterIsInstance<String>()?.take(20)
                            ?: sess.oneAheadBuffer,
                        initialContent = (updates["initialContent"] as? String)?.take(1000) ?: sess.initialContent,
                        currentValue = (updates["currentValue"] as? String)?.take(1000) ?: sess.currentValue,
                        currentImageUrl = (updates["currentImageUrl"] as? String)?.take(1000) ?: sess.currentImageUrl,
                        selectedAlbumId = (updates["selectedAlbumId"] as? String)?.take(128) ?: sess.selectedAlbumId,
                        selectedAlbumIndex = (updates["selectedAlbumIndex"] as? Number)?.toLong()?.coerceIn(0L, 500L)
                            ?: sess.selectedAlbumIndex,
                        expiresAtEpochMs = (updates["expiresAtEpochMs"] as? Number)?.toLong() ?: sess.expiresAtEpochMs,
                        updatedAt = now
                    )
                }
            }
        }
        return if (blocked) {
            Result.failure(IllegalStateException("Expired session cannot be modified."))
        } else {
            Result.success(Unit)
        }
    }

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
        sessionsFlow.update { list -> list.filterNot { it.id == sessionId } }
        return Result.success(Unit)
    }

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
        val cleanRaw = rawValue.trim().take(1000)
        if (cleanRaw.isEmpty()) return Result.failure(IllegalArgumentException("Transmission value cannot be empty."))
        val now = Timestamp.now()
        val id = "guest_tx_${UUID.randomUUID().toString().take(8)}"
        val safeTxType = if (transmitterType.equals("ALBUM", ignoreCase = true)) {
            "ALBUM"
        } else {
            TransmitterType.fromWire(transmitterType).name
        }
        val event = TransmissionEvent(
            id = id,
            userId = userId,
            sessionId = sessionId.take(128),
            effectName = effectName.take(100),
            transmitterType = safeTxType,
            receiverMode = receiverMode.name,
            rawValue = cleanRaw,
            renderedOutput = renderedOutput.take(2000),
            gestureSequence = gestureSequence.take(64),
            deliveryStatus = DeliveryStatus.DELIVERED.name,
            senderLabel = senderLabel.take(80),
            receiverLabel = receiverLabel.take(80),
            createdAt = now,
            updatedAt = now
        )
        transmissionsFlow.update { listOf(event) + it.take(49) }
        return Result.success(id)
    }

    override suspend fun updateTransmissionStatus(
        userId: String,
        eventId: String,
        status: DeliveryStatus
    ): Result<Unit> {
        val now = Timestamp.now()
        transmissionsFlow.update { list ->
            list.map { ev ->
                if (ev.id == eventId) ev.copy(deliveryStatus = status.name, updatedAt = now) else ev
            }
        }
        return Result.success(Unit)
    }

    override suspend fun deleteTransmission(userId: String, eventId: String): Result<Unit> {
        transmissionsFlow.update { list -> list.filterNot { it.id == eventId } }
        return Result.success(Unit)
    }

    override suspend fun pruneExpiredTransmissions(userId: String, retentionHours: Long): Result<Int> {
        val cutoffMs = System.currentTimeMillis() - (retentionHours.coerceAtLeast(1L) * 3_600_000L)
        var removed = 0
        transmissionsFlow.update { list ->
            val kept = list.filter { ev ->
                val ts = ev.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                val keep = ts >= cutoffMs
                if (!keep) removed++
                keep
            }
            kept
        }
        return Result.success(removed)
    }

    override suspend fun saveAlbum(userId: String, album: WebAlbum): Result<String> {
        val cleanTitle = album.title.trim().take(80)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Album title cannot be empty."))
        val now = Timestamp.now()
        val id = album.id.ifBlank { "guest_alb_${UUID.randomUUID().toString().take(8)}" }
        val normalized = album.copy(
            id = id,
            userId = userId,
            title = cleanTitle,
            themeStyle = AlbumThemeStyle.fromWire(album.themeStyle).name,
            imageEntries = album.imageEntries.take(100),
            activeIndex = album.activeIndex.coerceIn(0L, 500L),
            createdAt = album.createdAt ?: now,
            updatedAt = now
        )
        albumsFlow.update { list ->
            if (list.any { it.id == id }) list.map { if (it.id == id) normalized else it } else listOf(normalized) + list
        }
        return Result.success(id)
    }

    override suspend fun updateAlbumActiveIndex(userId: String, albumId: String, index: Long): Result<Unit> {
        val now = Timestamp.now()
        albumsFlow.update { list ->
            list.map { alb ->
                if (alb.id == albumId) alb.copy(activeIndex = index.coerceIn(0L, 500L), updatedAt = now) else alb
            }
        }
        return Result.success(Unit)
    }

    override suspend fun deleteAlbum(userId: String, albumId: String): Result<Unit> {
        albumsFlow.update { list -> list.filterNot { it.id == albumId } }
        return Result.success(Unit)
    }

    override suspend fun syncLiveStage(userId: String, payload: LiveStagePayload): Result<Unit> =
        Result.success(Unit)

    override suspend fun deleteLiveStage(userId: String, stageToken: String): Result<Unit> =
        Result.success(Unit)

    override suspend fun deleteAllUserData(userId: String): Result<Unit> {
        profileFlow.value = null
        effectsFlow.value = emptyList()
        sessionsFlow.value = emptyList()
        transmissionsFlow.value = emptyList()
        albumsFlow.value = emptyList()
        return Result.success(Unit)
    }
}
