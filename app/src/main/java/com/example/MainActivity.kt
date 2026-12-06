package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GuestLocalNexoraDataSource
import com.example.data.NexoraDataSource
import com.example.data.NexoraRepository
import com.example.domain.TransmissionRenderer
import com.example.feedback.PerformanceFeedbackController
import com.example.model.TransmitterType
import com.example.model.UserProfile
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutNexora
import com.example.ui.components.LiveReceiverPreviewDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EffectsScreen
import com.example.ui.screens.MonitorScreen
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransmitterStudioOverlay
import com.example.ui.theme.NexoraTheme
import com.example.ui.viewmodel.NexoraViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppContent()
        }
    }
}

private enum class NexoraTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    MONITOR("monitor", "Monitor", Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive),
    PRESETS("presets", "Presets", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    EFFECTS("effects", "Effects", Icons.Filled.Tune, Icons.Outlined.Tune),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isGuestSession by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                isGuestSession = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null && !isGuestSession) {
        NexoraTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = {
                    isGuestSession = false
                    currentUser = Firebase.auth.currentUser
                },
                onContinueAsGuest = {
                    isGuestSession = true
                }
            )
        }
    } else {
        val isGuest = user == null
        val sessionKey = user?.uid ?: "guest_local_session"
        key(sessionKey) {
            AuthenticatedNexoraApp(
                currentUserId = sessionKey,
                userDisplayName = user?.displayName ?: "Guest Performer",
                userEmail = user?.email,
                isGuestMode = isGuest,
                onExitGuestMode = { isGuestSession = false }
            )
        }
    }
}

@Composable
private fun AuthenticatedNexoraApp(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
    isGuestMode: Boolean,
    onExitGuestMode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: NexoraViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dataSource: NexoraDataSource = if (isGuestMode) {
                    GuestLocalNexoraDataSource()
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    NexoraRepository(db)
                }
                val assetProvider: (String) -> ByteArray? = { key ->
                    val resId = when (key) {
                        "cosmos.jpg" -> R.drawable.img_reveal_cosmos_1796480523299
                        "esp.jpg" -> R.drawable.img_reveal_esp_1796480526249
                        else -> null
                    }
                    resId?.let { id ->
                        runCatching { app.resources.openRawResource(id).use { it.readBytes() } }.getOrNull()
                    }
                }
                NexoraViewModel(
                    repository = dataSource,
                    feedback = PerformanceFeedbackController(app),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    isGuestMode = isGuestMode,
                    packageName = app.packageName,
                    assetProvider = assetProvider
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val effectsState by viewModel.effectsState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val transmissionsState by viewModel.transmissionsState.collectAsStateWithLifecycle()
    val albumsState by viewModel.albumsState.collectAsStateWithLifecycle()
    val swipePadState by viewModel.swipePadState.collectAsStateWithLifecycle()
    val billingState by viewModel.billingState.collectAsStateWithLifecycle()
    val cloudRelaySynced by viewModel.cloudRelaySynced.collectAsStateWithLifecycle()
    val domainCheckState by viewModel.domainCheckState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val selectedEffectId by viewModel.selectedEffectId.collectAsStateWithLifecycle()
    val selectedSessionId by viewModel.selectedSessionId.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
        ?: UserProfile(userId = currentUserId, displayName = userDisplayName ?: "Nexora Performer", email = userEmail)
    val effects = (effectsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val transmissions = (transmissionsState as? UiState.Success)?.data.orEmpty()
    val albums = (albumsState as? UiState.Success)?.data.orEmpty()

    val activeEffect = effects.firstOrNull { it.id == selectedEffectId } ?: effects.firstOrNull()
    val activeSession = sessions.firstOrNull { it.id == selectedSessionId }
        ?: sessions.firstOrNull { it.status == "CONNECTED" || it.status == "ACTIVE" }
        ?: sessions.firstOrNull()
    val cloudReceiverUrl = TransmissionRenderer.buildCloudReceiverUrl(
        baseUrl = profile.customReceiverBaseUrl,
        stageToken = activeSession?.stageToken
    )

    var currentTab by remember { mutableStateOf(NexoraTab.HOME) }
    var activeTransmitterOverlay by remember { mutableStateOf<TransmitterType?>(null) }
    var showReceiverPreview by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    NexoraTheme(darkTheme = profile.darkThemeEnabled) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail && activeTransmitterOverlay == null) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            NexoraTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail && activeTransmitterOverlay == null) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            NexoraTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp)
                        ) {
                            if (activeTransmitterOverlay != null) {
                                TransmitterStudioOverlay(
                                    initialMode = activeTransmitterOverlay ?: TransmitterType.BASIC,
                                    activeEffect = activeEffect,
                                    swipePadState = swipePadState,
                                    latestEvent = transmissions.firstOrNull(),
                                    onBack = { activeTransmitterOverlay = null },
                                    onTransmit = { raw, type, modeOverride, templateOverride ->
                                        viewModel.transmitValue(
                                            rawValue = raw,
                                            transmitterType = type,
                                            receiverModeOverride = modeOverride,
                                            templateUrlOverride = templateOverride
                                        )
                                    },
                                    onSwipeDirection = { dir -> viewModel.recordSwipeDirection(dir, practiceOnly = false) },
                                    onCancelSwipe = { viewModel.cancelPendingSwipe() },
                                    onToggleCardCoding = { viewModel.toggleCardCodingMode(it) },
                                    onAddListItemToEffect = { entry ->
                                        activeEffect?.let { eff ->
                                            viewModel.saveEffect(eff.copy(listItems = (eff.listItems + entry.toWire()).take(100)))
                                        }
                                    }
                                )
                            } else if (profileState is UiState.Loading && effects.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            } else {
                                when (currentTab) {
                                    NexoraTab.HOME -> DashboardScreen(
                                        profile = profile,
                                        isGuestMode = isGuestMode,
                                        activeEffect = activeEffect,
                                        activeSession = activeSession,
                                        transmissions = transmissions,
                                        cloudReceiverUrl = cloudReceiverUrl,
                                        cloudRelaySynced = cloudRelaySynced,
                                        onOpenTransmitter = { activeTransmitterOverlay = it },
                                        onOpenReceiverPreview = { showReceiverPreview = true },
                                        onNavigateMonitor = { currentTab = NexoraTab.MONITOR },
                                        onNavigatePresets = { currentTab = NexoraTab.PRESETS },
                                        onNavigateEffects = { currentTab = NexoraTab.EFFECTS },
                                        onNavigateSettings = { currentTab = NexoraTab.SETTINGS },
                                        onReplayEvent = { viewModel.replayTransmission(it) },
                                        onCopyMessage = { viewModel.showMessage(it) }
                                    )
                                    NexoraTab.MONITOR -> MonitorScreen(
                                        profile = profile,
                                        activeSession = activeSession,
                                        allSessions = sessions,
                                        transmissions = transmissions,
                                        onToggleFeedbackSetting = { key, value ->
                                            viewModel.updateSettings(mapOf(key to value), null)
                                        },
                                        onCreateSession = { mode, rxMode, keywords, consent ->
                                            viewModel.createPairingSession(mode, rxMode, keywords, consent)
                                        },
                                        onMatchKeyword = { viewModel.matchKeywordOnActiveSession(it) },
                                        onDisconnectSession = { viewModel.disconnectSession(it) },
                                        onReconnectSession = { viewModel.reconnectSession(it) },
                                        onExpireSession = { viewModel.expireSession(it) },
                                        onCleanupExpiredSessions = { viewModel.cleanupExpiredSessions() },
                                        onUpdateOneAhead = { enabled, combined, separator, clear ->
                                            viewModel.updateActiveSessionConfig(
                                                oneAheadEnabled = enabled,
                                                oneAheadCombined = combined,
                                                oneAheadSeparator = separator,
                                                clearBuffer = clear
                                            )
                                        },
                                        onAcknowledgeEvent = { viewModel.acknowledgeTransmission(it) },
                                        onReplayEvent = { viewModel.replayTransmission(it) },
                                        onPruneHistory = { viewModel.pruneExpiredHistory() },
                                        onOpenReceiverPreview = { showReceiverPreview = true }
                                    )
                                    NexoraTab.PRESETS -> PresetsScreen(
                                        effects = effects,
                                        activeEffectId = activeEffect?.id,
                                        onArmAndPerform = { eff ->
                                            viewModel.selectEffect(eff.id)
                                            activeTransmitterOverlay = TransmitterType.fromWire(eff.transmitterType)
                                        },
                                        onMoveUp = { viewModel.moveEffectUp(it) },
                                        onMoveDown = { viewModel.moveEffectDown(it) },
                                        onDuplicate = { viewModel.duplicateEffect(it) },
                                        onResetBuiltIn = { viewModel.resetBuiltInEffect(it) },
                                        onImportJson = { viewModel.importEffectsJson(it) },
                                        onMessage = { viewModel.showMessage(it) }
                                    )
                                    NexoraTab.EFFECTS -> EffectsScreen(
                                        effects = effects,
                                        albums = albums,
                                        activeSession = activeSession,
                                        swipePadState = swipePadState,
                                        onSaveEffect = { viewModel.saveEffect(it) },
                                        onDeleteEffect = { viewModel.deleteEffect(it) },
                                        onPracticeSwipe = { dir -> viewModel.recordSwipeDirection(dir, practiceOnly = true) },
                                        onSaveAlbum = { viewModel.saveAlbum(it) },
                                        onSyncAlbumIndex = { album, idx -> viewModel.syncAlbumImageIndex(album, idx) },
                                        onDeleteAlbum = { viewModel.deleteAlbum(it) },
                                        onUpdateSessionSticky = { sticky, imgUrl ->
                                            viewModel.updateActiveSessionConfig(
                                                stickyMode = sticky,
                                                currentImageUrl = imgUrl
                                            )
                                        }
                                    )
                                    NexoraTab.SETTINGS -> SettingsScreen(
                                        profile = profile,
                                        isGuestMode = isGuestMode,
                                        cloudReceiverUrl = cloudReceiverUrl,
                                        activeStageToken = activeSession?.stageToken.orEmpty(),
                                        domainCheckState = domainCheckState,
                                        billingState = billingState,
                                        onSaveReceiverDomain = { viewModel.saveCustomReceiverBaseUrl(it) },
                                        onUpdateSettings = { updates, msg -> viewModel.updateSettings(updates, msg) },
                                        onRequestPlanUpgrade = { tier, yearly -> viewModel.requestPlanUpgrade(tier, yearly) },
                                        onRestorePurchases = { viewModel.restoreSubscriptionPurchases() },
                                        onSignOut = {
                                            if (isGuestMode) {
                                                onExitGuestMode()
                                            } else {
                                                signOutNexora(credentialManager, scope)
                                            }
                                        },
                                        onDeleteAccount = {
                                            if (isGuestMode) {
                                                onExitGuestMode()
                                            } else {
                                                signOutNexora(
                                                    credentialManager = credentialManager,
                                                    scope = scope,
                                                    onBeforeSignOut = {
                                                        viewModel.deleteAccountDataBeforeSignOut()
                                                    }
                                                )
                                            }
                                        },
                                        onCopyMessage = { viewModel.showMessage(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showReceiverPreview) {
            LiveReceiverPreviewDialog(
                profile = profile,
                session = activeSession,
                latestTransmission = transmissions.firstOrNull(),
                albums = albums,
                onDismiss = { showReceiverPreview = false }
            )
        }
    }
}
