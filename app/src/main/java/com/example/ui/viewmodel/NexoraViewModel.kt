package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.billing.BillingUiState
import com.example.billing.NexoraBillingController
import com.example.billing.PurchaseVerificationResult
import com.example.data.NexoraDataSource
import com.example.domain.GestureCodingEngine
import com.example.domain.TransmissionRenderer
import com.example.feedback.PerformanceFeedbackController
import com.example.model.DeliveryStatus
import com.example.model.LiveStagePayload
import com.example.model.MagicEffect
import com.example.model.PairingMode
import com.example.model.PairingSession
import com.example.model.PlanTier
import com.example.model.ReceiverMode
import com.example.model.SessionStatus
import com.example.model.SwipeDirection
import com.example.model.TransmissionEvent
import com.example.model.TransmitterType
import com.example.model.UserProfile
import com.example.model.WebAlbum
import com.example.server.LiveReceiverAlbumItem
import com.example.server.LiveReceiverSnapshot
import com.example.server.LocalWebReceiverServer
import com.example.server.WebReceiverServerState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DomainCheckState(
    val checking: Boolean = false,
    val verified: Boolean = false,
    val message: String = ""
)

data class SwipePadState(
    val sequence: String = "",
    val directions: List<SwipeDirection> = emptyList(),
    val matchedPreview: String? = null,
    val countdownRemainingMs: Long = 0L,
    val totalDelayMs: Long = 2000L,
    val cardCodingEnabled: Boolean = false,
    val practiceHistory: List<String> = emptyList()
)

class NexoraViewModel(
    private val repository: NexoraDataSource,
    private val feedback: PerformanceFeedbackController,
    val currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
    val isGuestMode: Boolean = false,
    private val packageName: String = "com.aistudio.nexoramind.kxvqmr",
    private val billingController: NexoraBillingController = NexoraBillingController(),
    assetProvider: (String) -> ByteArray? = { null }
) : ViewModel() {

    val billingState: StateFlow<BillingUiState> = billingController.state

    private val webServer = LocalWebReceiverServer(
        preferredPort = 8765,
        assetProvider = assetProvider,
        onBrowserConnected = { sessionId, matchedKeyword ->
            handleRemoteBrowserConnected(sessionId, matchedKeyword)
        },
        onDeliveryAcknowledged = { eventId ->
            acknowledgeTransmission(eventId)
        },
        onRemoteTransmit = { incomingValue ->
            transmitValue(
                rawValue = incomingValue,
                transmitterType = TransmitterType.BASIC,
                effectNameOverride = "Assistant Web Thumper"
            )
        }
    )

    val webServerState: StateFlow<WebReceiverServerState> = webServer.state

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _selectedEffectId = MutableStateFlow<String?>(null)
    val selectedEffectId: StateFlow<String?> = _selectedEffectId.asStateFlow()

    private val _selectedSessionId = MutableStateFlow<String?>(null)
    val selectedSessionId: StateFlow<String?> = _selectedSessionId.asStateFlow()

    private val _swipePadState = MutableStateFlow(SwipePadState())
    val swipePadState: StateFlow<SwipePadState> = _swipePadState.asStateFlow()

    private val _cloudRelaySynced = MutableStateFlow(false)
    val cloudRelaySynced: StateFlow<Boolean> = _cloudRelaySynced.asStateFlow()

    private val _domainCheckState = MutableStateFlow(DomainCheckState())
    val domainCheckState: StateFlow<DomainCheckState> = _domainCheckState.asStateFlow()

    private var swipeCountdownJob: Job? = null
    private var lastAnnouncedTransmissionId: String? = null
    private var lastSyncedStagePayload: LiveStagePayload? = null
    private val tokenBackfillAttemptedIds = mutableSetOf<String>()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> emitStreamError("profile", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val effectsState: StateFlow<UiState<List<MagicEffect>>> = repository.observeEffects(currentUserId)
        .map<List<MagicEffect>, UiState<List<MagicEffect>>> { UiState.Success(it) }
        .catch { error -> emitStreamError("effects", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val sessionsState: StateFlow<UiState<List<PairingSession>>> = repository.observeSessions(currentUserId)
        .map<List<PairingSession>, UiState<List<PairingSession>>> { UiState.Success(it) }
        .catch { error -> emitStreamError("sessions", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val transmissionsState: StateFlow<UiState<List<TransmissionEvent>>> = repository.observeTransmissions(currentUserId)
        .map<List<TransmissionEvent>, UiState<List<TransmissionEvent>>> { list ->
            maybeTriggerThumpFeedback(list.firstOrNull())
            UiState.Success(list)
        }
        .catch { error -> emitStreamError("transmissions", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val albumsState: StateFlow<UiState<List<WebAlbum>>> = repository.observeAlbums(currentUserId)
        .map<List<WebAlbum>, UiState<List<WebAlbum>>> { UiState.Success(it) }
        .catch { error -> emitStreamError("albums", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    init {
        webServer.start()

        viewModelScope.launch {
            val result = repository.ensureProfileAndSeedLibrary(
                userId = currentUserId,
                displayName = userDisplayName,
                email = userEmail
            )
            result.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Unable to sync performer workspace."
            }
        }

        // Keep zero-PII Cloud Stage Relay (/liveStages/{stageToken}) and local rehearsal preview synchronized
        viewModelScope.launch {
            combine(
                profileState,
                sessionsState,
                transmissionsState,
                albumsState,
                selectedSessionId
            ) { profUi, sessUi, txUi, albUi, selSessId ->
                val prof = (profUi as? UiState.Success)?.data
                val sessions = (sessUi as? UiState.Success)?.data.orEmpty()
                val txs = (txUi as? UiState.Success)?.data.orEmpty()
                val albums = (albUi as? UiState.Success)?.data.orEmpty()

                val activeSess = sessions.firstOrNull { it.id == selSessId }
                    ?: sessions.firstOrNull { it.status == SessionStatus.CONNECTED.name || it.status == SessionStatus.ACTIVE.name }
                    ?: sessions.firstOrNull()
                val latestTx = txs.firstOrNull()
                val activeAlbum = albums.firstOrNull { it.id == activeSess?.selectedAlbumId } ?: albums.firstOrNull()

                val snapshot = LiveReceiverSnapshot(
                    sessionId = activeSess?.id.orEmpty(),
                    sessionCode = activeSess?.sessionCode.orEmpty(),
                    pairingMode = activeSess?.pairingMode ?: PairingMode.DIRECT.name,
                    status = activeSess?.status ?: SessionStatus.ACTIVE.name,
                    receiverMode = activeSess?.receiverMode ?: ReceiverMode.WEB.name,
                    keywords = activeSess?.keywords.orEmpty(),
                    matchedKeyword = activeSess?.matchedKeyword.orEmpty(),
                    stickyMode = activeSess?.stickyMode ?: true,
                    initialContent = activeSess?.initialContent?.ifBlank { "Stage Receiver Ready" } ?: "Stage Receiver Ready",
                    eventId = latestTx?.id.orEmpty(),
                    effectName = latestTx?.effectName.orEmpty(),
                    rawValue = activeSess?.currentValue?.ifBlank { latestTx?.rawValue.orEmpty() } ?: latestTx?.rawValue.orEmpty(),
                    renderedOutput = latestTx?.renderedOutput.orEmpty(),
                    deliveryStatus = latestTx?.deliveryStatus ?: DeliveryStatus.SENT.name,
                    currentImageUrl = activeSess?.currentImageUrl.orEmpty(),
                    albumTitle = activeAlbum?.title.orEmpty(),
                    albumIndex = (activeSess?.selectedAlbumIndex ?: activeAlbum?.activeIndex ?: 0L).toInt(),
                    albumItems = activeAlbum?.parsedEntries().orEmpty().map { LiveReceiverAlbumItem(it.caption, it.imageUrl) },
                    oneAheadEnabled = activeSess?.oneAheadEnabled ?: false,
                    oneAheadBuffer = activeSess?.oneAheadBuffer.orEmpty(),
                    expiresAtEpochMs = activeSess?.expiresAtEpochMs ?: 0L,
                    performerCode = prof?.performerCode.orEmpty()
                )

                val stagePayload = if (activeSess != null && TransmissionRenderer.isValidStageToken(activeSess.stageToken)) {
                    LiveStagePayload(
                        stageToken = activeSess.stageToken,
                        sessionCode = activeSess.sessionCode,
                        pairingMode = activeSess.pairingMode,
                        status = activeSess.status,
                        receiverMode = activeSess.receiverMode,
                        keywords = activeSess.keywords,
                        matchedKeyword = activeSess.matchedKeyword,
                        stickyMode = activeSess.stickyMode,
                        initialContent = activeSess.initialContent.ifBlank { "Stage Receiver Ready" },
                        eventId = latestTx?.id.orEmpty(),
                        effectName = latestTx?.effectName.orEmpty(),
                        rawValue = activeSess.currentValue.ifBlank { latestTx?.rawValue.orEmpty() },
                        renderedOutput = latestTx?.renderedOutput.orEmpty(),
                        currentImageUrl = activeSess.currentImageUrl,
                        albumTitle = activeAlbum?.title.orEmpty(),
                        albumIndex = activeSess.selectedAlbumIndex,
                        albumEntries = activeAlbum?.imageEntries.orEmpty(),
                        oneAheadEnabled = activeSess.oneAheadEnabled,
                        expiresAtEpochMs = activeSess.expiresAtEpochMs
                    )
                } else {
                    null
                }

                Triple(activeSess, snapshot, stagePayload)
            }.collect { (activeSess, snapshot, stagePayload) ->
                webServer.updateSnapshot(snapshot)

                // Backfill or shorten stageToken to a crisp 4-char code (e.g. 56n7) for active sessions
                if (activeSess != null &&
                    activeSess.id.isNotBlank() &&
                    activeSess.status != SessionStatus.EXPIRED.name &&
                    !TransmissionRenderer.isShortStageCode(activeSess.stageToken) &&
                    tokenBackfillAttemptedIds.add(activeSess.id)
                ) {
                    val freshToken = TransmissionRenderer.generateStageToken()
                    repository.updateSessionFields(
                        userId = currentUserId,
                        sessionId = activeSess.id,
                        updates = mapOf("stageToken" to freshToken)
                    )
                }

                // Publish zero-PII live stage payload to Firestore for signed-in performers
                if (!isGuestMode && stagePayload != null && stagePayload != lastSyncedStagePayload) {
                    val syncRes = repository.syncLiveStage(currentUserId, stagePayload)
                    if (syncRes.isSuccess) {
                        lastSyncedStagePayload = stagePayload
                        _cloudRelaySynced.value = true
                    } else {
                        _cloudRelaySynced.value = false
                    }
                } else if (isGuestMode || stagePayload == null) {
                    _cloudRelaySynced.value = false
                }
            }
        }
    }

    fun saveCustomReceiverBaseUrl(rawUrl: String) {
        val cleaned = TransmissionRenderer.normalizeReceiverBaseUrl(rawUrl)
        if (cleaned.isEmpty()) {
            _domainCheckState.value = DomainCheckState()
            updateSettings(
                updates = mapOf("customReceiverBaseUrl" to ""),
                message = "Cloud Web Receiver domain cleared."
            )
            return
        }

        viewModelScope.launch {
            _domainCheckState.value = DomainCheckState(
                checking = true,
                verified = false,
                message = "Checking $cleaned over HTTPS..."
            )
            val checkResult = withContext(Dispatchers.IO) {
                verifyLiveReceiverUrl(cleaned)
            }
            if (checkResult.first) {
                _domainCheckState.value = DomainCheckState(
                    checking = false,
                    verified = true,
                    message = checkResult.second
                )
                updateSettings(
                    updates = mapOf("customReceiverBaseUrl" to cleaned),
                    message = "Verified & saved: $cleaned"
                )
            } else {
                _domainCheckState.value = DomainCheckState(
                    checking = false,
                    verified = false,
                    message = checkResult.second
                )
                _statusBanner.value = "Domain is not live on the internet yet. See message in Settings."
            }
        }
    }

    private fun verifyLiveReceiverUrl(urlString: String): Pair<Boolean, String> {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
            }
            try {
                val code = conn.responseCode
                if (code in 200..399) {
                    val bodySnippet = runCatching {
                        conn.inputStream.bufferedReader().use { it.readText().take(4096) }
                    }.getOrDefault("")
                    if (bodySnippet.contains("Nexora", ignoreCase = true)) {
                        true to "Live & verified! Nexora Web Receiver is reachable at $urlString."
                    } else {
                        false to "This website responded (HTTP $code), but Nexora's web-receiver/index.html is not hosted there yet. Upload the web-receiver folder first."
                    }
                } else {
                    false to "Website returned HTTP $code. Make sure web-receiver/index.html is uploaded and published."
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: UnknownHostException) {
            false to "Domain not found on the internet (ERR_NAME_NOT_RESOLVED). Typing a name here does not create a website — first upload the web-receiver folder to Netlify Drop (app.netlify.com/drop) or Firebase Hosting, then paste the real https:// URL it gives you."
        } catch (e: Exception) {
            false to "Could not reach $urlString (${e.localizedMessage ?: "connection error"}). Verify the URL is live on HTTPS."
        }
    }

    fun refreshLiveReceiverServer() {
        webServer.start()
        webServer.refreshNetworkAddress()
        _statusBanner.value = "Receiver status refreshed."
    }

    private fun handleRemoteBrowserConnected(sessionId: String, matchedKeyword: String?) {
        if (sessionId.isBlank()) return
        val profile = currentProfile()
        feedback.pulseHaptic(60L, profile.vibrationEnabled)
        feedback.playConfirmationTone(profile.soundEnabled)
        viewModelScope.launch {
            val updates = mutableMapOf<String, Any>("status" to SessionStatus.CONNECTED.name)
            if (!matchedKeyword.isNullOrBlank()) {
                updates["matchedKeyword"] = matchedKeyword
            }
            repository.updateSessionFields(currentUserId, sessionId, updates)
            _statusBanner.value = if (!matchedKeyword.isNullOrBlank()) {
                "Second phone paired via keyword '$matchedKeyword'!"
            } else {
                "Second phone browser connected live!"
            }
        }
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.emitStreamError(
        name: String,
        error: Throwable
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $name", rootError)
        emit(UiState.Error(rootError.message ?: "Failed to load $name"))
    }

    fun currentProfile(): UserProfile =
        (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)

    fun currentEffects(): List<MagicEffect> =
        (effectsState.value as? UiState.Success)?.data.orEmpty()

    fun currentSessions(): List<PairingSession> =
        (sessionsState.value as? UiState.Success)?.data.orEmpty()

    fun currentAlbums(): List<WebAlbum> =
        (albumsState.value as? UiState.Success)?.data.orEmpty()

    fun activeEffect(): MagicEffect? {
        val list = currentEffects()
        val selected = _selectedEffectId.value
        return list.firstOrNull { it.id == selected } ?: list.firstOrNull()
    }

    fun activeSession(): PairingSession? {
        val list = currentSessions()
        val selected = _selectedSessionId.value
        return list.firstOrNull { it.id == selected }
            ?: list.firstOrNull { it.status == SessionStatus.CONNECTED.name || it.status == SessionStatus.ACTIVE.name }
            ?: list.firstOrNull()
    }

    fun selectEffect(effectId: String) {
        _selectedEffectId.value = effectId
    }

    fun selectSession(sessionId: String) {
        _selectedSessionId.value = sessionId
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    private fun maybeTriggerThumpFeedback(latest: TransmissionEvent?) {
        if (latest == null || latest.id.isBlank()) return
        if (lastAnnouncedTransmissionId == null) {
            lastAnnouncedTransmissionId = latest.id
            return
        }
        if (latest.id == lastAnnouncedTransmissionId) return
        lastAnnouncedTransmissionId = latest.id

        val profile = currentProfile()
        feedback.pulseHaptic(durationMs = 55L, enabled = profile.vibrationEnabled)
        feedback.playConfirmationTone(enabled = profile.soundEnabled)
        feedback.speakValue(
            text = latest.rawValue,
            ttsEnabled = profile.ttsEnabled,
            spellOut = profile.spellOutEnabled
        )
        feedback.postThumpNotification(
            title = "Thump Received • ${latest.effectName}",
            body = latest.rawValue,
            enabled = profile.localNotificationsEnabled
        )
    }

    // --- TRANSMITTER OPERATIONS ---

    fun transmitValue(
        rawValue: String,
        transmitterType: TransmitterType,
        receiverModeOverride: ReceiverMode? = null,
        templateUrlOverride: String? = null,
        effectNameOverride: String? = null,
        gestureSequence: String = "",
        imageUrlOverride: String? = null
    ) {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) {
            _statusBanner.value = "Enter or select a value to transmit."
            return
        }
        val profile = currentProfile()
        val effect = activeEffect()
        val session = activeSession()

        val targetMode = receiverModeOverride
            ?: effect?.let { ReceiverMode.fromWire(it.receiverMode) }
            ?: ReceiverMode.fromWire(profile.defaultReceiverMode)
        val template = templateUrlOverride ?: effect?.templateUrl.orEmpty()
        val effectName = effectNameOverride ?: effect?.name ?: transmitterType.label

        viewModelScope.launch {
            feedback.pulseHaptic(45L, profile.vibrationEnabled)

            var finalValue = trimmed
            var updatedBuffer = session?.oneAheadBuffer.orEmpty()
            if (session != null && session.oneAheadEnabled && session.status != SessionStatus.EXPIRED.name) {
                updatedBuffer = (updatedBuffer + trimmed).takeLast(20)
                finalValue = TransmissionRenderer.formatOneAheadOutput(
                    buffer = updatedBuffer,
                    combinedMode = session.oneAheadCombined,
                    separator = session.oneAheadSeparator
                )
            }

            val rendered = TransmissionRenderer.renderForReceiver(
                mode = targetMode,
                rawValue = finalValue,
                templateUrl = template
            )

            val txResult = repository.recordTransmission(
                userId = currentUserId,
                sessionId = session?.id.orEmpty(),
                effectName = effectName,
                transmitterType = transmitterType.name,
                receiverMode = targetMode,
                rawValue = finalValue,
                renderedOutput = rendered,
                gestureSequence = gestureSequence
            )

            if (session != null && session.status != SessionStatus.EXPIRED.name) {
                val sessionUpdates = mutableMapOf<String, Any>(
                    "receiverMode" to targetMode.name,
                    "currentValue" to finalValue,
                    "oneAheadBuffer" to updatedBuffer
                )
                if (!imageUrlOverride.isNullOrBlank()) {
                    sessionUpdates["currentImageUrl"] = imageUrlOverride
                } else if (targetMode == ReceiverMode.IMAGES && (trimmed.startsWith("http") || trimmed.startsWith("drawable://"))) {
                    sessionUpdates["currentImageUrl"] = trimmed
                }
                repository.updateSessionFields(currentUserId, session.id, sessionUpdates)
            }

            txResult.onSuccess {
                feedback.playConfirmationTone(profile.soundEnabled)
                _statusBanner.value = "Transmitted \"$finalValue\" -> ${targetMode.label}"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Transmission failed."
            }
        }
    }

    // --- SWIPE GESTURE ENGINE ---

    fun toggleCardCodingMode(enabled: Boolean) {
        _swipePadState.update { it.copy(cardCodingEnabled = enabled) }
    }

    fun recordSwipeDirection(
        direction: SwipeDirection,
        practiceOnly: Boolean = false
    ) {
        val profile = currentProfile()
        val effect = activeEffect()
        val delayMs = (effect?.matchingDelayMs ?: profile.defaultDelayMs).coerceIn(200L, 15000L)
        feedback.pulseHaptic(30L, profile.vibrationEnabled)

        val current = _swipePadState.value
        val nextDirs = (current.directions + direction).takeLast(6)
        val seq = GestureCodingEngine.directionsToCode(nextDirs)
        val mappings = effect?.parsedGestureEntries().orEmpty().ifEmpty {
            GestureCodingEngine.defaultTwentyVariableMap
        }
        val matched = GestureCodingEngine.resolveGesture(
            sequence = seq,
            customMappings = mappings,
            enableCardCoding = current.cardCodingEnabled
        )

        _swipePadState.update {
            it.copy(
                sequence = seq,
                directions = nextDirs,
                matchedPreview = matched,
                countdownRemainingMs = delayMs,
                totalDelayMs = delayMs
            )
        }

        swipeCountdownJob?.cancel()
        swipeCountdownJob = viewModelScope.launch {
            var remaining = delayMs
            val tickMs = 50L
            while (remaining > 0L) {
                delay(tickMs)
                remaining = (remaining - tickMs).coerceAtLeast(0L)
                _swipePadState.update { it.copy(countdownRemainingMs = remaining) }
            }

            val finalState = _swipePadState.value
            val resolvedValue = finalState.matchedPreview
            if (practiceOnly) {
                val entry = "${GestureCodingEngine.codeToArrows(finalState.sequence)} (${finalState.sequence}) -> ${resolvedValue ?: "Unmapped"}"
                _swipePadState.update {
                    it.copy(
                        sequence = "",
                        directions = emptyList(),
                        matchedPreview = null,
                        countdownRemainingMs = 0L,
                        practiceHistory = (listOf(entry) + it.practiceHistory).take(15)
                    )
                }
            } else if (!resolvedValue.isNullOrBlank()) {
                transmitValue(
                    rawValue = resolvedValue,
                    transmitterType = TransmitterType.SWIPE,
                    gestureSequence = finalState.sequence
                )
                _swipePadState.update {
                    it.copy(
                        sequence = "",
                        directions = emptyList(),
                        matchedPreview = null,
                        countdownRemainingMs = 0L
                    )
                }
            } else {
                _statusBanner.value = "Gesture ${finalState.sequence} has no mapped value."
                _swipePadState.update {
                    it.copy(
                        sequence = "",
                        directions = emptyList(),
                        matchedPreview = null,
                        countdownRemainingMs = 0L
                    )
                }
            }
        }
    }

    fun cancelPendingSwipe() {
        swipeCountdownJob?.cancel()
        val profile = currentProfile()
        feedback.pulseHaptic(20L, profile.vibrationEnabled)
        _swipePadState.update {
            it.copy(
                sequence = "",
                directions = emptyList(),
                matchedPreview = null,
                countdownRemainingMs = 0L
            )
        }
        _statusBanner.value = "Pending gesture cancelled before transmission."
    }

    // --- PAIRING & ONE-AHEAD OPERATIONS ---

    fun createPairingSession(
        mode: PairingMode,
        receiverMode: ReceiverMode,
        keywords: List<String>,
        consentGranted: Boolean
    ) {
        if (!consentGranted) {
            _statusBanner.value = "Explicit volunteer consent is required before opening a pairing session."
            return
        }
        viewModelScope.launch {
            repository.createSession(
                userId = currentUserId,
                pairingMode = mode,
                receiverMode = receiverMode,
                keywords = keywords,
                volunteerConsentGranted = consentGranted
            ).onSuccess { newId ->
                _selectedSessionId.value = newId
                _statusBanner.value = if (mode == PairingMode.KEYWORD) {
                    "Keyword session active (auto-expires in 3 minutes)."
                } else {
                    "Direct pairing session connected."
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not create session."
            }
        }
    }

    fun matchKeywordOnActiveSession(keywordInput: String) {
        val session = activeSession() ?: return
        if (session.status == SessionStatus.EXPIRED.name || TransmissionRenderer.isSessionExpired(session.expiresAtEpochMs)) {
            expireSession(session.id)
            _statusBanner.value = "Session expired after 3-minute window. Start a fresh session."
            return
        }
        val normalized = keywordInput.trim().lowercase()
        if (normalized in session.keywords.map { it.lowercase() }) {
            viewModelScope.launch {
                repository.updateSessionFields(
                    userId = currentUserId,
                    sessionId = session.id,
                    updates = mapOf(
                        "status" to SessionStatus.CONNECTED.name,
                        "matchedKeyword" to normalized
                    )
                ).onSuccess {
                    _statusBanner.value = "Keyword '$normalized' paired to session ${session.sessionCode}!"
                }
            }
        } else {
            _statusBanner.value = "Keyword '$normalized' does not match this session's authorized keywords."
        }
    }

    fun disconnectSession(sessionId: String) {
        viewModelScope.launch {
            repository.updateSessionFields(
                userId = currentUserId,
                sessionId = sessionId,
                updates = mapOf("status" to SessionStatus.DISCONNECTED.name)
            ).onSuccess {
                _statusBanner.value = "Session disconnected."
            }
        }
    }

    fun reconnectSession(sessionId: String) {
        val target = currentSessions().firstOrNull { it.id == sessionId } ?: return
        if (target.status == SessionStatus.EXPIRED.name || TransmissionRenderer.isSessionExpired(target.expiresAtEpochMs)) {
            expireSession(sessionId)
            _statusBanner.value = "Session has expired. Create a new pairing session."
            return
        }
        viewModelScope.launch {
            repository.updateSessionFields(
                userId = currentUserId,
                sessionId = sessionId,
                updates = mapOf("status" to SessionStatus.CONNECTED.name)
            ).onSuccess {
                _statusBanner.value = "Session ${target.sessionCode} reconnected."
            }
        }
    }

    fun expireSession(sessionId: String) {
        viewModelScope.launch {
            repository.updateSessionFields(
                userId = currentUserId,
                sessionId = sessionId,
                updates = mapOf("status" to SessionStatus.EXPIRED.name)
            )
        }
    }

    fun cleanupExpiredSessions() {
        val now = System.currentTimeMillis()
        val expired = currentSessions().filter {
            it.status == SessionStatus.EXPIRED.name || TransmissionRenderer.isSessionExpired(it.expiresAtEpochMs, now)
        }
        viewModelScope.launch {
            var count = 0
            expired.forEach { sess ->
                repository.deleteSession(currentUserId, sess.id).onSuccess { count++ }
            }
            _statusBanner.value = if (count > 0) "Cleaned up $count expired session(s)." else "No expired sessions to clean."
        }
    }

    fun updateActiveSessionConfig(
        stickyMode: Boolean? = null,
        oneAheadEnabled: Boolean? = null,
        oneAheadCombined: Boolean? = null,
        oneAheadSeparator: String? = null,
        receiverMode: ReceiverMode? = null,
        initialContent: String? = null,
        currentImageUrl: String? = null,
        clearBuffer: Boolean = false
    ) {
        val session = activeSession() ?: return
        if (session.status == SessionStatus.EXPIRED.name) {
            _statusBanner.value = "Expired session is locked. Create a new pairing session."
            return
        }
        val updates = mutableMapOf<String, Any>()
        stickyMode?.let { updates["stickyMode"] = it }
        oneAheadEnabled?.let { updates["oneAheadEnabled"] = it }
        oneAheadCombined?.let { updates["oneAheadCombined"] = it }
        oneAheadSeparator?.let { updates["oneAheadSeparator"] = it.take(20) }
        receiverMode?.let { updates["receiverMode"] = it.name }
        initialContent?.let { updates["initialContent"] = it.take(1000) }
        currentImageUrl?.let { updates["currentImageUrl"] = it.take(1000) }
        if (clearBuffer) {
            updates["oneAheadBuffer"] = emptyList<String>()
            updates["currentValue"] = ""
        }
        if (updates.isEmpty()) return
        viewModelScope.launch {
            repository.updateSessionFields(currentUserId, session.id, updates)
        }
    }

    // --- DELAYED RECEIVER & THUMP ACTIONS ---

    fun acknowledgeTransmission(eventId: String) {
        viewModelScope.launch {
            repository.updateTransmissionStatus(currentUserId, eventId, DeliveryStatus.ACKNOWLEDGED)
                .onSuccess { _statusBanner.value = "Delivery acknowledged." }
        }
    }

    fun replayTransmission(event: TransmissionEvent) {
        viewModelScope.launch {
            repository.updateTransmissionStatus(currentUserId, event.id, DeliveryStatus.REPLAYED)
            val session = activeSession()
            if (session != null && session.status != SessionStatus.EXPIRED.name) {
                repository.updateSessionFields(
                    userId = currentUserId,
                    sessionId = session.id,
                    updates = mapOf(
                        "currentValue" to event.rawValue,
                        "receiverMode" to ReceiverMode.fromWire(event.receiverMode).name
                    )
                )
            }
            val profile = currentProfile()
            feedback.pulseHaptic(45L, profile.vibrationEnabled)
            feedback.speakValue(event.rawValue, profile.ttsEnabled, profile.spellOutEnabled)
            _statusBanner.value = "Replayed \"${event.rawValue}\" to active receiver."
        }
    }

    fun pruneExpiredHistory() {
        val hours = currentProfile().retentionHours
        viewModelScope.launch {
            repository.pruneExpiredTransmissions(currentUserId, hours)
                .onSuccess { removed ->
                    _statusBanner.value = "Pruned $removed expired event(s) older than ${hours}h."
                }
        }
    }

    // --- EFFECT BUILDER & PRESETS ---

    fun saveEffect(effect: MagicEffect) {
        viewModelScope.launch {
            val nextOrder = currentEffects().size.toLong()
            val toSave = if (effect.id.isBlank()) effect.copy(sortOrder = nextOrder) else effect
            repository.saveEffect(currentUserId, toSave)
                .onSuccess { id ->
                    _selectedEffectId.value = id
                    _statusBanner.value = "Saved effect \"${effect.name}\"."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to save effect."
                }
        }
    }

    fun duplicateEffect(effect: MagicEffect) {
        viewModelScope.launch {
            repository.duplicateEffect(currentUserId, effect, currentEffects().size.toLong())
                .onSuccess { _statusBanner.value = "Duplicated \"${effect.name}\"." }
        }
    }

    fun deleteEffect(effectId: String) {
        viewModelScope.launch {
            repository.deleteEffect(currentUserId, effectId)
                .onSuccess { _statusBanner.value = "Effect deleted." }
        }
    }

    fun moveEffectUp(effect: MagicEffect) {
        val list = currentEffects()
        val idx = list.indexOfFirst { it.id == effect.id }
        if (idx > 0) {
            viewModelScope.launch {
                repository.swapEffectSortOrder(currentUserId, list[idx], list[idx - 1])
            }
        }
    }

    fun moveEffectDown(effect: MagicEffect) {
        val list = currentEffects()
        val idx = list.indexOfFirst { it.id == effect.id }
        if (idx in 0 until list.lastIndex) {
            viewModelScope.launch {
                repository.swapEffectSortOrder(currentUserId, list[idx], list[idx + 1])
            }
        }
    }

    fun resetBuiltInEffect(effectId: String) {
        viewModelScope.launch {
            repository.resetBuiltInEffect(currentUserId, effectId)
                .onSuccess { _statusBanner.value = "Effect reset to factory routine defaults." }
        }
    }

    fun importEffectsJson(jsonText: String) {
        val parsed = TransmissionRenderer.importEffectsFromJson(jsonText, currentUserId)
        parsed.onFailure { err ->
            _statusBanner.value = "Import error: ${err.localizedMessage}"
        }.onSuccess { imported ->
            viewModelScope.launch {
                repository.importEffects(currentUserId, imported, currentEffects().size.toLong())
                    .onSuccess { count -> _statusBanner.value = "Imported $count preset effect(s)." }
                    .onFailure { err -> _statusBanner.value = err.localizedMessage ?: "Import failed." }
            }
        }
    }

    // --- WEB ALBUM & IMAGE RECEIVER ---

    fun saveAlbum(album: WebAlbum) {
        viewModelScope.launch {
            repository.saveAlbum(currentUserId, album)
                .onSuccess { _statusBanner.value = "Saved album \"${album.title}\"." }
                .onFailure { err -> _statusBanner.value = err.localizedMessage ?: "Failed to save album." }
        }
    }

    fun syncAlbumImageIndex(album: WebAlbum, index: Int) {
        val entries = album.parsedEntries()
        if (index !in entries.indices) return
        val entry = entries[index]
        val profile = currentProfile()
        feedback.pulseHaptic(35L, profile.vibrationEnabled)
        viewModelScope.launch {
            repository.updateAlbumActiveIndex(currentUserId, album.id, index.toLong())
            val session = activeSession()
            if (session != null && session.status != SessionStatus.EXPIRED.name) {
                repository.updateSessionFields(
                    userId = currentUserId,
                    sessionId = session.id,
                    updates = mapOf(
                        "receiverMode" to ReceiverMode.ALBUM.name,
                        "selectedAlbumId" to album.id,
                        "selectedAlbumIndex" to index.toLong(),
                        "currentValue" to entry.caption,
                        "currentImageUrl" to entry.imageUrl
                    )
                )
            }
            repository.recordTransmission(
                userId = currentUserId,
                sessionId = session?.id.orEmpty(),
                effectName = album.title,
                transmitterType = "ALBUM",
                receiverMode = ReceiverMode.ALBUM,
                rawValue = "${entry.caption} (#${index + 1})",
                renderedOutput = entry.imageUrl,
                gestureSequence = ""
            )
            _statusBanner.value = "Album synced -> #${index + 1}: ${entry.caption}"
        }
    }

    fun deleteAlbum(albumId: String) {
        viewModelScope.launch {
            repository.deleteAlbum(currentUserId, albumId)
                .onSuccess { _statusBanner.value = "Album deleted." }
        }
    }

    // --- SETTINGS & ACCOUNT ---

    fun updateSettings(updates: Map<String, Any>, message: String? = null) {
        viewModelScope.launch {
            repository.updateProfileFields(currentUserId, updates)
                .onSuccess {
                    if (message != null) _statusBanner.value = message
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Could not update settings."
                }
        }
    }

    fun requestPlanUpgrade(tier: PlanTier, yearly: Boolean) {
        viewModelScope.launch {
            val result = billingController.requestSubscriptionPurchase(
                userId = currentUserId,
                packageName = packageName,
                tier = tier,
                yearly = yearly
            )
            when (result) {
                is PurchaseVerificationResult.Verified -> {
                    updateSettings(
                        updates = mapOf("planTier" to result.entitlement.tier.name),
                        message = "Verified subscription active: ${result.entitlement.tier.displayName}."
                    )
                }
                is PurchaseVerificationResult.Rejected -> {
                    _statusBanner.value = "Subscription rejected: ${result.reason}"
                }
                is PurchaseVerificationResult.PendingBackendConfiguration -> {
                    _statusBanner.value = "Play Console billing setup required before live purchase."
                }
            }
        }
    }

    fun restoreSubscriptionPurchases() {
        viewModelScope.launch {
            val resolvedTier = billingController.restorePurchases(currentUserId)
            if (resolvedTier != PlanTier.FREE) {
                updateSettings(
                    updates = mapOf("planTier" to resolvedTier.name),
                    message = "Restored ${resolvedTier.displayName} entitlement."
                )
            } else {
                _statusBanner.value = billingController.state.value.statusDetail
            }
        }
    }

    suspend fun deleteAccountDataBeforeSignOut(): Result<Unit> =
        repository.deleteAllUserData(currentUserId)

    override fun onCleared() {
        super.onCleared()
        swipeCountdownJob?.cancel()
        webServer.release()
        feedback.release()
    }

    private companion object {
        const val TAG = "NexoraVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
