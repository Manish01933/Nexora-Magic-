package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MagicEffect
import com.example.model.PairingSession
import com.example.model.ReceiverMode
import com.example.model.SessionStatus
import com.example.model.TransmissionEvent
import com.example.model.TransmitterType
import com.example.model.UserProfile
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.CopyableUrlBar
import com.example.ui.components.NexoraGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatEventTimestamp
import com.example.ui.theme.AmberPending
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RoyalSapphireBright
import com.example.ui.theme.RoyalSapphireDeep

@Composable
fun DashboardScreen(
    profile: UserProfile,
    isGuestMode: Boolean,
    activeEffect: MagicEffect?,
    activeSession: PairingSession?,
    transmissions: List<TransmissionEvent>,
    cloudReceiverUrl: String,
    cloudRelaySynced: Boolean,
    onOpenTransmitter: (TransmitterType) -> Unit,
    onOpenReceiverPreview: () -> Unit,
    onNavigateMonitor: () -> Unit,
    onNavigatePresets: () -> Unit,
    onNavigateEffects: () -> Unit,
    onNavigateSettings: () -> Unit,
    onReplayEvent: (TransmissionEvent) -> Unit,
    onCopyMessage: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Luxury Hero Stage Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(ObsidianVoid)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_nexora_hero_1796480524739),
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                    alpha = 0.65f
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ObsidianVoid.copy(alpha = 0.94f),
                                    ObsidianVoid.copy(alpha = 0.65f),
                                    ObsidianVoid.copy(alpha = 0.25f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NEXORA MIND MAGIC",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampagneGold
                            )
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ConnectionStatusPill(
                            status = SessionStatus.fromWire(activeSession?.status)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(label = "ID: ${profile.performerCode}", gold = true)
                        StatusChip(
                            label = when {
                                isGuestMode -> "GUEST • LOCAL"
                                cloudReceiverUrl.isNotBlank() && cloudRelaySynced -> "4G/5G CLOUD LIVE"
                                cloudRelaySynced -> "CLOUD RELAY READY"
                                else -> "CONNECTING CLOUD"
                            },
                            gold = !isGuestMode && cloudRelaySynced
                        )
                        if (activeSession?.oneAheadEnabled == true) {
                            StatusChip(label = "ONE-AHEAD ON", gold = true)
                        }
                    }

                    if (!isGuestMode && cloudReceiverUrl.isNotBlank()) {
                        CopyableUrlBar(
                            label = "4G/5G ZERO-HOTSPOT RECEIVER LINK",
                            url = cloudReceiverUrl,
                            onCopied = onCopyMessage,
                            onPreviewClick = onOpenReceiverPreview,
                            testTagPrefix = "dashboard_receiver_url"
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = EmeraldLive,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Works on spectator's own 4G/5G mobile data. Zero hotspot, zero Wi-Fi sharing, zero spectator data collected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    } else if (!isGuestMode) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = null,
                                        tint = ChampagneGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "4G/5G ZERO-HOTSPOT CLOUD RELAY READY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGold
                                    )
                                }
                                Text(
                                    text = "Add your hosted HTTPS Web Receiver URL in Settings so spectators can open a normal web link on their own mobile data — no hotspot or personal data needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onNavigateSettings,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("dashboard_setup_domain_btn")
                                    ) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Set HTTPS Domain")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenReceiverPreview,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dashboard_preview_btn")
                                    ) {
                                        Text("Preview", color = ChampagneGold)
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, AmberPending.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "GUEST MODE (OFFLINE REHEARSAL)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberPending
                                )
                                Text(
                                    text = "Sign in with Google in Settings to activate zero-hotspot 4G/5G cloud stage links. Tap Preview below to test reveals on this phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onOpenReceiverPreview,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("dashboard_guest_preview_btn")
                                    ) {
                                        Text("Open Stage Preview", color = ChampagneGold)
                                    }
                                    OutlinedButton(
                                        onClick = onNavigateSettings,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dashboard_guest_settings_btn")
                                    ) {
                                        Text("Sign In", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Active Routine Quick Launch Card
        item {
            NexoraGlassCard(goldAccent = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ARMED PERFORMANCE EFFECT",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = activeEffect?.name ?: "Quick Performance Mode",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${TransmitterType.fromWire(activeEffect?.transmitterType).label} -> ${ReceiverMode.fromWire(activeEffect?.receiverMode).label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            onOpenTransmitter(TransmitterType.fromWire(activeEffect?.transmitterType))
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("launch_armed_effect_button")
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Perform")
                    }
                }
            }
        }

        // 3. Five Transmitter Engines (One-Handed Grid)
        item {
            SectionHeader(title = "Transmitter Engine", badge = "5 MODES")
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TransmitterTile(
                        title = "Basic",
                        subtitle = "Text, Numbers, URLs",
                        icon = Icons.Rounded.Send,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_tile_basic"),
                        onClick = { onOpenTransmitter(TransmitterType.BASIC) }
                    )
                    TransmitterTile(
                        title = "Swipe Pad",
                        subtitle = "4-Way Gesture Code",
                        icon = Icons.Rounded.Swipe,
                        highlight = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_tile_swipe"),
                        onClick = { onOpenTransmitter(TransmitterType.SWIPE) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TransmitterTile(
                        title = "List (100)",
                        subtitle = "Search & Tap Reveal",
                        icon = Icons.Rounded.FormatListBulleted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_tile_list"),
                        onClick = { onOpenTransmitter(TransmitterType.LIST) }
                    )
                    TransmitterTile(
                        title = "53 Cards",
                        subtitle = "Deck + Joker Coding",
                        icon = Icons.Rounded.Style,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_tile_cards"),
                        onClick = { onOpenTransmitter(TransmitterType.CARDS) }
                    )
                }
                TransmitterTile(
                    title = "Template Transmitter (--value--)",
                    subtitle = "Dynamic URL placeholder injection for custom web reveals",
                    icon = Icons.Rounded.Code,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_tile_template"),
                    onClick = { onOpenTransmitter(TransmitterType.TEMPLATE) }
                )
            }
        }

        // 4. Quick Command Center Shortcuts
        item {
            SectionHeader(title = "Stage Operations")
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickCommandButton(
                    icon = Icons.Rounded.NotificationsActive,
                    label = "Thump Monitor",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_thump_monitor"),
                    onClick = onNavigateMonitor
                )
                QuickCommandButton(
                    icon = Icons.Rounded.Link,
                    label = "Pairing Engine",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_pairing_engine"),
                    onClick = onNavigateMonitor
                )
                QuickCommandButton(
                    icon = Icons.Rounded.AddCircle,
                    label = "Add Effect",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_effect"),
                    onClick = onNavigateEffects
                )
                QuickCommandButton(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "10 Presets",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_presets"),
                    onClick = onNavigatePresets
                )
            }
        }

        // 5. Recent Performance History
        item {
            SectionHeader(
                title = "Performance History",
                badge = "${transmissions.size} EVENTS"
            )
        }

        if (transmissions.isEmpty()) {
            item {
                NexoraGlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Ready for your first live reveal",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tap any Transmitter above to send a real-time value to your receiver and Thump Monitor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(transmissions.take(6), key = { it.id.ifBlank { "${it.rawValue}_${it.createdAt}" } }) { event ->
                NexoraGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = event.rawValue,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldLive.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = event.deliveryStatus,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldLive,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${event.effectName} • ${event.transmitterType} -> ${event.receiverMode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatEventTimestamp(event.createdAt?.toDate()?.time),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        IconButton(
                            onClick = { onReplayEvent(event) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = "Replay event",
                                tint = ChampagneGold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, gold: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (gold) BurnishedGold.copy(alpha = 0.18f) else RoyalSapphireDeep.copy(alpha = 0.75f),
        border = BorderStroke(
            1.dp,
            if (gold) BurnishedGold.copy(alpha = 0.45f) else RoyalSapphireBright.copy(alpha = 0.45f)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (gold) ChampagneGold else Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TransmitterTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    NexoraGlassCard(
        modifier = modifier,
        goldAccent = highlight,
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (highlight) BurnishedGold.copy(alpha = 0.18f) else RoyalSapphireDeep.copy(alpha = 0.7f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (highlight) ChampagneGold else RoyalSapphireBright,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun QuickCommandButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = ChampagneGold,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
