package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.GestureCodingEngine
import com.example.domain.TransmissionRenderer
import com.example.model.ListEntry
import com.example.model.MagicEffect
import com.example.model.ReceiverMode
import com.example.model.SwipeDirection
import com.example.model.TransmissionEvent
import com.example.model.TransmitterType
import com.example.ui.components.NexoraGlassCard
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RoyalSapphireBright
import com.example.ui.theme.RoyalSapphireDeep
import com.example.ui.viewmodel.SwipePadState
import kotlin.math.abs

@Composable
fun TransmitterStudioOverlay(
    initialMode: TransmitterType,
    activeEffect: MagicEffect?,
    swipePadState: SwipePadState,
    latestEvent: TransmissionEvent?,
    onBack: () -> Unit,
    onTransmit: (rawValue: String, type: TransmitterType, receiverMode: ReceiverMode?, templateUrl: String?) -> Unit,
    onSwipeDirection: (SwipeDirection) -> Unit,
    onCancelSwipe: () -> Unit,
    onToggleCardCoding: (Boolean) -> Unit,
    onAddListItemToEffect: (ListEntry) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember(initialMode) { mutableStateOf(initialMode) }
    val tabs = TransmitterType.entries

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("transmitter_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transmitter Studio",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = activeEffect?.name ?: "Active Session",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChampagneGold
                    )
                }
                if (latestEvent != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = EmeraldLive.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldLive,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = latestEvent.rawValue.take(14),
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldLive
                            )
                        }
                    }
                }
            }

            // Mode Tabs
            ScrollableTabRow(
                selectedTabIndex = tabs.indexOf(selectedTab),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = ChampagneGold,
                edgePadding = 12.dp
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier.testTag("tx_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Selected Transmitter Panel
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                    TransmitterType.BASIC -> BasicTransmitterPane(
                        defaultMode = ReceiverMode.fromWire(activeEffect?.receiverMode),
                        latestEvent = latestEvent,
                        onSend = { value, mode -> onTransmit(value, TransmitterType.BASIC, mode, "") }
                    )
                    TransmitterType.SWIPE -> SwipeTransmitterPane(
                        activeEffect = activeEffect,
                        swipePadState = swipePadState,
                        onSwipeDirection = onSwipeDirection,
                        onCancelSwipe = onCancelSwipe,
                        onToggleCardCoding = onToggleCardCoding
                    )
                    TransmitterType.LIST -> ListTransmitterPane(
                        activeEffect = activeEffect,
                        onSelectValue = { value -> onTransmit(value, TransmitterType.LIST, null, null) },
                        onAddItem = onAddListItemToEffect
                    )
                    TransmitterType.CARDS -> CardsTransmitterPane(
                        onTransmitCard = { value -> onTransmit(value, TransmitterType.CARDS, null, null) }
                    )
                    TransmitterType.TEMPLATE -> TemplateTransmitterPane(
                        initialTemplate = activeEffect?.templateUrl?.ifBlank {
                            "https://en.wikipedia.org/wiki/Special:Search?search=--value--"
                        } ?: "https://en.wikipedia.org/wiki/Special:Search?search=--value--",
                        onSendTemplate = { value, template ->
                            onTransmit(value, TransmitterType.TEMPLATE, ReceiverMode.WEB, template)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BasicTransmitterPane(
    defaultMode: ReceiverMode,
    latestEvent: TransmissionEvent?,
    onSend: (String, ReceiverMode) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var targetMode by remember(defaultMode) { mutableStateOf(defaultMode) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NexoraGlassCard(goldAccent = true) {
            Text(
                text = "BASIC TRANSMITTER",
                style = MaterialTheme.typography.labelSmall,
                color = ChampagneGold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Transmit any text, secret number, or full HTTPS URL directly to your paired receiver.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Text, Number, or URL") },
                placeholder = { Text("e.g. Venus, 42, or https://...") },
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("basic_tx_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "TARGET RECEIVER MODE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReceiverMode.entries.forEach { mode ->
                    FilterChip(
                        selected = targetMode == mode,
                        onClick = { targetMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    if (inputText.isNotBlank()) {
                        onSend(inputText.trim(), targetMode)
                        inputText = ""
                    }
                },
                enabled = inputText.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("basic_tx_send_button")
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Transmit Now", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (latestEvent != null) {
            NexoraGlassCard {
                Text(
                    text = "LAST DELIVERY CONFIRMATION",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldLive
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = latestEvent.rawValue,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Status: ${latestEvent.deliveryStatus} -> ${latestEvent.renderedOutput}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SwipeTransmitterPane(
    activeEffect: MagicEffect?,
    swipePadState: SwipePadState,
    onSwipeDirection: (SwipeDirection) -> Unit,
    onCancelSwipe: () -> Unit,
    onToggleCardCoding: (Boolean) -> Unit
) {
    val mappings = activeEffect?.parsedGestureEntries().orEmpty().ifEmpty {
        GestureCodingEngine.defaultTwentyVariableMap
    }

    var dragDx by remember { mutableFloatStateOf(0f) }
    var dragDy by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Full-touch stealth gesture canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            RoyalSapphireDeep.copy(alpha = 0.6f),
                            ObsidianVoid
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(BurnishedGold.copy(alpha = 0.7f), RoyalSapphireBright)),
                    shape = RoundedCornerShape(24.dp)
                )
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            dragDx = 0f
                            dragDy = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragDx += dragAmount.x
                            dragDy += dragAmount.y
                        },
                        onDragEnd = {
                            // Deadzone threshold prevents accidental micro-swipes
                            val threshold = 64f
                            if (abs(dragDx) >= threshold || abs(dragDy) >= threshold) {
                                val direction = if (abs(dragDx) > abs(dragDy)) {
                                    if (dragDx > 0f) SwipeDirection.RIGHT else SwipeDirection.LEFT
                                } else {
                                    if (dragDy > 0f) SwipeDirection.DOWN else SwipeDirection.UP
                                }
                                onSwipeDirection(direction)
                            }
                        }
                    )
                }
                .testTag("swipe_gesture_canvas"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "SWIPE ANYWHERE ON PAD",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampagneGold
                )

                Text(
                    text = if (swipePadState.sequence.isBlank()) {
                        "↑ 1   → 2   ↓ 3   ← 4"
                    } else {
                        "${GestureCodingEngine.codeToArrows(swipePadState.sequence)}  [${swipePadState.sequence}]"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = swipePadState.matchedPreview ?: "Waiting for consecutive gesture sequence...",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (swipePadState.matchedPreview != null) EmeraldLive else Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )

                if (swipePadState.countdownRemainingMs > 0L) {
                    val progress = (swipePadState.countdownRemainingMs.toFloat() / swipePadState.totalDelayMs.coerceAtLeast(1L))
                        .coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        color = ChampagneGold,
                        trackColor = Color.White.copy(alpha = 0.15f),
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "Transmitting in ${swipePadState.countdownRemainingMs} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChampagneGold
                    )
                    OutlinedButton(
                        onClick = onCancelSwipe,
                        border = BorderStroke(1.dp, CrimsonAlert),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("swipe_cancel_button")
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel Transmission")
                    }
                }
            }
        }

        // Tactile D-Pad Fallback for One-Handed Accessibility
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                SwipeDirection.UP to Icons.Rounded.KeyboardArrowUp,
                SwipeDirection.RIGHT to Icons.Rounded.KeyboardArrowRight,
                SwipeDirection.DOWN to Icons.Rounded.KeyboardArrowDown,
                SwipeDirection.LEFT to Icons.Rounded.KeyboardArrowLeft
            ).forEach { (dir, icon) ->
                OutlinedButton(
                    onClick = { onSwipeDirection(dir) },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("swipe_btn_${dir.name.lowercase()}")
                ) {
                    Icon(icon, contentDescription = dir.label, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(dir.code)
                }
            }
        }

        // Card Coding Toggle
        NexoraGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "3-Gesture Card Coding (52 + Joker)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "1st swipe = Suit (↑♠ →♥ ↓♣ ←♦), 2nd+3rd = Rank",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = swipePadState.cardCodingEnabled,
                    onCheckedChange = onToggleCardCoding
                )
            }
        }

        // Active Gesture Mappings Reference
        NexoraGlassCard {
            Text(
                text = "ACTIVE GESTURE MAPPINGS (${mappings.size})",
                style = MaterialTheme.typography.labelSmall,
                color = ChampagneGold
            )
            Spacer(modifier = Modifier.height(8.dp))
            mappings.take(12).forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${GestureCodingEngine.codeToArrows(entry.sequence)} (${entry.sequence})",
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalSapphireBright
                    )
                    Text(
                        text = entry.value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ListTransmitterPane(
    activeEffect: MagicEffect?,
    onSelectValue: (String) -> Unit,
    onAddItem: (ListEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var newLabel by remember { mutableStateOf("") }
    var newValue by remember { mutableStateOf("") }

    val items = activeEffect?.parsedListItems().orEmpty().ifEmpty {
        listOf(
            ListEntry("Mercury", "Mercury"),
            ListEntry("Venus", "Venus"),
            ListEntry("Mars", "Mars"),
            ListEntry("Paris", "Paris"),
            ListEntry("Tokyo", "Tokyo"),
            ListEntry("Ace of Spades", "Ace of Spades")
        )
    }

    val filtered = remember(items, query) {
        if (query.isBlank()) items else items.filter {
            it.label.contains(query, ignoreCase = true) || it.value.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            label = { Text("Search ${items.size}/100 items") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("list_tx_search")
        )

        if (activeEffect != null && items.size < 100) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = newValue,
                    onValueChange = { newValue = it },
                    label = { Text("Value") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        if (newLabel.isNotBlank()) {
                            onAddItem(ListEntry(newLabel.trim(), newValue.trim().ifEmpty { newLabel.trim() }))
                            newLabel = ""
                            newValue = ""
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add list item", tint = ChampagneGold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered) { entry ->
                NexoraGlassCard(
                    onClick = { onSelectValue(entry.value) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = entry.label, style = MaterialTheme.typography.titleSmall)
                            if (entry.value != entry.label) {
                                Text(
                                    text = entry.value,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = "Transmit ${entry.label}",
                            tint = RoyalSapphireBright,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardsTransmitterPane(
    onTransmitCard: (String) -> Unit
) {
    var includeJoker by remember { mutableStateOf(true) }
    var suitFilter by remember { mutableStateOf("All") }
    var customPrefix by remember { mutableStateOf("") }

    val deck = remember(includeJoker) { GestureCodingEngine.fullCardDeck(includeJoker) }
    val filteredDeck = remember(deck, suitFilter) {
        if (suitFilter == "All") deck else deck.filter { it.suit == suitFilter }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Deck Size: ${deck.size} Cards",
                style = MaterialTheme.typography.titleSmall,
                color = ChampagneGold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Joker", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = includeJoker, onCheckedChange = { includeJoker = it })
            }
        }

        OutlinedTextField(
            value = customPrefix,
            onValueChange = { customPrefix = it },
            label = { Text("Optional Card-to-Value Prefix (e.g. 'Card: ')") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Spades", "Hearts", "Clubs", "Diamonds", "Joker").forEach { suit ->
                FilterChip(
                    selected = suitFilter == suit,
                    onClick = { suitFilter = suit },
                    label = { Text(suit) }
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 84.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filteredDeck, key = { it.id }) { card ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (card.redSuit) CrimsonAlert.copy(alpha = 0.5f) else RoyalSapphireBright.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .height(78.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            val payload = if (customPrefix.isBlank()) card.displayName else "${customPrefix.trim()} ${card.displayName}"
                            onTransmitCard(payload)
                        }
                        .testTag("card_${card.id.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = card.shortName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (card.redSuit) Color(0xFFFF6B6B) else ChampagneGold
                        )
                        Text(
                            text = card.gestureCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateTransmitterPane(
    initialTemplate: String,
    onSendTemplate: (String, String) -> Unit
) {
    var templateUrl by remember(initialTemplate) { mutableStateOf(initialTemplate) }
    var rawValue by remember { mutableStateOf("") }
    val preview = remember(templateUrl, rawValue) {
        if (rawValue.isBlank()) templateUrl else TransmissionRenderer.applyTemplate(templateUrl, rawValue)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NexoraGlassCard(goldAccent = true) {
            Text(
                text = "DYNAMIC TEMPLATE ENGINE",
                style = MaterialTheme.typography.labelSmall,
                color = ChampagneGold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Insert --value-- anywhere inside a URL or presentation template to dynamically inject the selected reveal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = templateUrl,
                onValueChange = { templateUrl = it },
                label = { Text("Template URL with --value--") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = rawValue,
                onValueChange = { rawValue = it },
                label = { Text("Value to Inject") },
                placeholder = { Text("e.g. Serendipity") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("template_tx_value_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "LIVE RENDERED OUTPUT",
                        style = MaterialTheme.typography.labelSmall,
                        color = RoyalSapphireBright
                    )
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    if (rawValue.isNotBlank()) {
                        onSendTemplate(rawValue.trim(), templateUrl.trim())
                        rawValue = ""
                    }
                },
                enabled = rawValue.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("template_tx_send_button")
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Transmit Rendered Template")
            }
        }
    }
}
