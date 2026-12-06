package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.TransmissionRenderer
import com.example.model.DeliveryStatus
import com.example.model.PairingMode
import com.example.model.PairingSession
import com.example.model.ReceiverMode
import com.example.model.SessionStatus
import com.example.model.TransmissionEvent
import com.example.model.UserProfile
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.NexoraGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatEventTimestamp
import com.example.ui.theme.AmberPending
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.RoyalSapphireBright
import kotlinx.coroutines.delay

@Composable
fun MonitorScreen(
    profile: UserProfile,
    activeSession: PairingSession?,
    allSessions: List<PairingSession>,
    transmissions: List<TransmissionEvent>,
    onToggleFeedbackSetting: (String, Boolean) -> Unit,
    onCreateSession: (PairingMode, ReceiverMode, List<String>, Boolean) -> Unit,
    onMatchKeyword: (String) -> Unit,
    onDisconnectSession: (String) -> Unit,
    onReconnectSession: (String) -> Unit,
    onExpireSession: (String) -> Unit,
    onCleanupExpiredSessions: () -> Unit,
    onUpdateOneAhead: (enabled: Boolean?, combined: Boolean?, separator: String?, clearBuffer: Boolean) -> Unit,
    onAcknowledgeEvent: (String) -> Unit,
    onReplayEvent: (TransmissionEvent) -> Unit,
    onPruneHistory: () -> Unit,
    onOpenReceiverPreview: () -> Unit
) {
    var pairingTab by remember { mutableStateOf(PairingMode.DIRECT) }
    var selectedReceiverMode by remember { mutableStateOf(ReceiverMode.fromWire(profile.defaultReceiverMode)) }
    var consentChecked by remember { mutableStateOf(true) }
    var keywordInput by remember { mutableStateOf("") }
    var keywordList by remember { mutableStateOf(listOf("aurora", "nebula", "cosmos")) }
    var collisionWarning by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var incomingKeywordTest by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val latestEvent = transmissions.firstOrNull()
    val takenKeywords = remember(allSessions) {
        allSessions
            .filter { it.status == SessionStatus.ACTIVE.name || it.status == SessionStatus.CONNECTED.name }
            .flatMap { it.keywords }
            .toSet()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Dedicated Thump Monitor Spotlight
        item {
            SectionHeader(title = "Thump Monitor", badge = "REAL-TIME")
        }

        item {
            NexoraGlassCard(goldAccent = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "INCOMING THUMP FEED",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold
                        )
                    }
                    ConnectionStatusPill(status = SessionStatus.fromWire(activeSession?.status))
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = latestEvent?.rawValue ?: "Standing by for transmission...",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("thump_latest_value")
                )

                if (latestEvent != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${latestEvent.effectName} • ${latestEvent.senderLabel} -> ${latestEvent.receiverLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${formatEventTimestamp(latestEvent.createdAt?.toDate()?.time)} • Status: ${latestEvent.deliveryStatus}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldLive
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Quick Feedback Alert Toggles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = profile.vibrationEnabled,
                        onClick = { onToggleFeedbackSetting("vibrationEnabled", !profile.vibrationEnabled) },
                        leadingIcon = { Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Vibrate") },
                        modifier = Modifier.testTag("toggle_vibrate_chip")
                    )
                    FilterChip(
                        selected = profile.soundEnabled,
                        onClick = { onToggleFeedbackSetting("soundEnabled", !profile.soundEnabled) },
                        leadingIcon = { Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Sound") }
                    )
                    FilterChip(
                        selected = profile.ttsEnabled,
                        onClick = { onToggleFeedbackSetting("ttsEnabled", !profile.ttsEnabled) },
                        leadingIcon = { Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("TTS") }
                    )
                    FilterChip(
                        selected = profile.spellOutEnabled,
                        onClick = { onToggleFeedbackSetting("spellOutEnabled", !profile.spellOutEnabled) },
                        leadingIcon = { Icon(Icons.Rounded.Spellcheck, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Spell Out") }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenReceiverPreview,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("monitor_open_receiver_btn")
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stage Receiver")
                    }
                    if (latestEvent != null) {
                        OutlinedButton(
                            onClick = { onAcknowledgeEvent(latestEvent.id) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Acknowledge")
                        }
                    }
                }
            }
        }

        // 2. Real-Time Pairing Engine (Direct & Keyword)
        item {
            SectionHeader(title = "Real-Time Pairing Engine", badge = "CONSENT REQUIRED")
        }

        item {
            NexoraGlassCard {
                if (activeSession != null) {
                    val remainingSec = ((activeSession.expiresAtEpochMs - nowMs) / 1000L).coerceAtLeast(0L)
                    LaunchedEffect(activeSession.id, activeSession.status, remainingSec == 0L) {
                        if (remainingSec == 0L && activeSession.status != SessionStatus.EXPIRED.name) {
                            onExpireSession(activeSession.id)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE SESSION ${activeSession.sessionCode}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGold
                            )
                            Text(
                                text = "${PairingMode.fromWire(activeSession.pairingMode).label} • ${SessionStatus.fromWire(activeSession.status).label} • TTL ${remainingSec / 60}m ${remainingSec % 60}s",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (remainingSec == 0L || activeSession.status == SessionStatus.EXPIRED.name) {
                                    CrimsonAlert
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (activeSession.matchedKeyword.isNotBlank()) {
                                Text(
                                    text = "Matched Keyword: ${activeSession.matchedKeyword}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldLive
                                )
                            }
                        }
                        if (activeSession.status == SessionStatus.DISCONNECTED.name && remainingSec > 0L) {
                            IconButton(
                                onClick = { onReconnectSession(activeSession.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("monitor_reconnect_session_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Link,
                                    contentDescription = "Reconnect session",
                                    tint = EmeraldLive
                                )
                            }
                        } else if (activeSession.status == SessionStatus.ACTIVE.name || activeSession.status == SessionStatus.CONNECTED.name) {
                            IconButton(
                                onClick = { onDisconnectSession(activeSession.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("monitor_disconnect_session_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.LinkOff,
                                    contentDescription = "Disconnect session",
                                    tint = CrimsonAlert
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PairingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = pairingTab == mode,
                            onClick = { pairingTab = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("pairing_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReceiverMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedReceiverMode == mode,
                            onClick = { selectedReceiverMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                if (pairingTab == PairingMode.KEYWORD) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Configure up to 10 authorized keywords (3-minute auto-expiry):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = keywordInput,
                            onValueChange = {
                                keywordInput = it
                                collisionWarning = null
                            },
                            label = { Text("Add keyword (${keywordList.size}/10)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("keyword_add_input")
                        )
                        IconButton(
                            onClick = {
                                val cand = keywordInput.trim().lowercase()
                                if (cand.isNotEmpty() && keywordList.size < 10) {
                                    val (avail, suggestions) = TransmissionRenderer.checkKeywordAvailability(
                                        cand,
                                        takenKeywords + keywordList.toSet()
                                    )
                                    if (avail) {
                                        keywordList = keywordList + cand
                                        keywordInput = ""
                                        collisionWarning = null
                                    } else {
                                        collisionWarning = cand to suggestions
                                    }
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add keyword", tint = ChampagneGold)
                        }
                    }

                    collisionWarning?.let { (word, alts) ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AmberPending.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AmberPending.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Keyword '$word' unavailable or already active. Try an available alternative:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberPending
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    alts.forEach { alt ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                if (keywordList.size < 10) {
                                                    keywordList = keywordList + alt
                                                    keywordInput = ""
                                                    collisionWarning = null
                                                }
                                            },
                                            label = { Text(alt) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        keywordList.forEach { kw ->
                            FilterChip(
                                selected = true,
                                onClick = { keywordList = keywordList - kw },
                                label = { Text("$kw ×") }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Explicit volunteer consent confirmed",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = consentChecked,
                        onCheckedChange = { consentChecked = it },
                        modifier = Modifier.testTag("pairing_consent_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onCreateSession(pairingTab, selectedReceiverMode, keywordList, consentChecked)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("start_pairing_session_btn")
                    ) {
                        Text(if (pairingTab == PairingMode.DIRECT) "Start Direct Pair" else "Start 3m Keyword Pair")
                    }
                    OutlinedButton(
                        onClick = onCleanupExpiredSessions,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = "Clean expired", modifier = Modifier.size(18.dp))
                    }
                }

                // Authorized Keyword Verification Bar
                if (activeSession != null && activeSession.pairingMode == PairingMode.KEYWORD.name && activeSession.status == SessionStatus.ACTIVE.name) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = incomingKeywordTest,
                            onValueChange = { incomingKeywordTest = it },
                            label = { Text("Enter Volunteer Keyword") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (incomingKeywordTest.isNotBlank()) {
                                    onMatchKeyword(incomingKeywordTest)
                                    incomingKeywordTest = ""
                                }
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Pair")
                        }
                    }
                }
            }
        }

        // 3. One-Ahead Performance Mode
        item {
            SectionHeader(title = "One-Ahead Mode", badge = "MULTI-INPUT")
        }

        item {
            val oneAheadOn = activeSession?.oneAheadEnabled ?: false
            val combinedOn = activeSession?.oneAheadCombined ?: true
            val buffer = activeSession?.oneAheadBuffer.orEmpty()
            var sepText by remember(activeSession?.oneAheadSeparator) {
                mutableStateOf(activeSession?.oneAheadSeparator ?: " ")
            }

            NexoraGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable One-Ahead Buffering", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Queue sequential values (e.g. 'Frozen' + 'Venus' -> 'Frozen Venus').",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = oneAheadOn,
                        onCheckedChange = { onUpdateOneAhead(it, null, null, false) },
                        modifier = Modifier.testTag("one_ahead_switch")
                    )
                }

                if (oneAheadOn) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (combinedOn) "Output Mode: Combined" else "Output Mode: Individual",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = combinedOn,
                            onCheckedChange = { onUpdateOneAhead(null, it, null, false) }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = sepText,
                            onValueChange = {
                                sepText = it
                                onUpdateOneAhead(null, null, it, false)
                            },
                            label = { Text("Concatenation Separator") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onUpdateOneAhead(null, null, null, true) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Reset Buffer")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Live Output Preview: ${
                            TransmissionRenderer.formatOneAheadOutput(buffer, combinedOn, sepText).ifBlank { "(empty)" }
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGold
                    )
                }
            }
        }

        // 4. Delayed Receiver Event Replay Queue
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Delayed Receiver Queue",
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedButton(
                    onClick = onPruneHistory,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text("Prune >${profile.retentionHours}h", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (transmissions.isEmpty()) {
            item {
                NexoraGlassCard {
                    Text(
                        text = "No stored events yet. Transmitted values are persisted here for instant replay if a receiver reconnects.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(transmissions, key = { it.id.ifBlank { "${it.rawValue}_${it.createdAt}" } }) { event ->
                NexoraGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = event.rawValue,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${event.effectName} • ${event.deliveryStatus} • ${formatEventTimestamp(event.createdAt?.toDate()?.time)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (event.gestureSequence.isNotBlank()) {
                                Text(
                                    text = "Gesture Code: ${event.gestureSequence}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalSapphireBright
                                )
                            }
                        }
                        if (event.deliveryStatus != DeliveryStatus.ACKNOWLEDGED.name) {
                            IconButton(
                                onClick = { onAcknowledgeEvent(event.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Acknowledge delivery",
                                    tint = EmeraldLive
                                )
                            }
                        }
                        IconButton(
                            onClick = { onReplayEvent(event) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Replay,
                                contentDescription = "Replay to receiver",
                                tint = ChampagneGold
                            )
                        }
                    }
                }
            }
        }
    }
}
