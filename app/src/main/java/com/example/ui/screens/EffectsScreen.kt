package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.GestureCodingEngine
import com.example.model.AlbumEntry
import com.example.model.AlbumThemeStyle
import com.example.model.GestureEntry
import com.example.model.ListEntry
import com.example.model.MagicEffect
import com.example.model.PairingSession
import com.example.model.ReceiverMode
import com.example.model.SwipeDirection
import com.example.model.TransmitterType
import com.example.model.WebAlbum
import com.example.ui.components.NexoraGlassCard
import com.example.ui.components.NexoraRevealImage
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RoyalSapphireBright
import com.example.ui.theme.RoyalSapphireDeep
import com.example.ui.viewmodel.SwipePadState
import kotlin.math.abs

@Composable
fun EffectsScreen(
    effects: List<MagicEffect>,
    albums: List<WebAlbum>,
    activeSession: PairingSession?,
    swipePadState: SwipePadState,
    onSaveEffect: (MagicEffect) -> Unit,
    onDeleteEffect: (String) -> Unit,
    onPracticeSwipe: (SwipeDirection) -> Unit,
    onSaveAlbum: (WebAlbum) -> Unit,
    onSyncAlbumIndex: (WebAlbum, Int) -> Unit,
    onDeleteAlbum: (String) -> Unit,
    onUpdateSessionSticky: (Boolean, String?) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Builder", "Gestures", "Albums")

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = ChampagneGold
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("effects_subtab_${title.lowercase()}")
                )
            }
        }

        when (selectedTab) {
            0 -> CustomEffectBuilderTab(
                effects = effects,
                onSaveEffect = onSaveEffect,
                onDeleteEffect = onDeleteEffect
            )
            1 -> GestureCodingStudioTab(
                swipePadState = swipePadState,
                onPracticeSwipe = onPracticeSwipe
            )
            2 -> ImageAndAlbumStudioTab(
                albums = albums,
                activeSession = activeSession,
                onSaveAlbum = onSaveAlbum,
                onSyncAlbumIndex = onSyncAlbumIndex,
                onDeleteAlbum = onDeleteAlbum,
                onUpdateSessionSticky = onUpdateSessionSticky
            )
        }
    }
}

@Composable
private fun CustomEffectBuilderTab(
    effects: List<MagicEffect>,
    onSaveEffect: (MagicEffect) -> Unit,
    onDeleteEffect: (String) -> Unit
) {
    var editingId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(TransmitterType.SWIPE) }
    var rxMode by remember { mutableStateOf(ReceiverMode.WEB) }
    var initialContent by remember { mutableStateOf("Stage Standby") }
    var templateUrl by remember { mutableStateOf("https://en.wikipedia.org/wiki/Special:Search?search=--value--") }
    var customImageUrl by remember { mutableStateOf("") }
    var delayMs by remember { mutableFloatStateOf(2000f) }
    var stickyMode by remember { mutableStateOf(true) }
    var gestureSeqInput by remember { mutableStateOf("") }
    var gestureValInput by remember { mutableStateOf("") }
    var gestures by remember { mutableStateOf(listOf(GestureEntry("1", "Star"), GestureEntry("2", "Circle"))) }
    var listLabelInput by remember { mutableStateOf("") }
    var listItems by remember { mutableStateOf(listOf(ListEntry("Mercury", "Mercury"), ListEntry("Venus", "Venus"))) }

    // Zero-permission Android Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            customImageUrl = uri.toString()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = if (editingId.isBlank()) "Create Custom Effect" else "Edit Effect",
                badge = if (editingId.isBlank()) "NEW" else "EDITING"
            )
        }

        item {
            NexoraGlassCard(goldAccent = true) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Effect Name *") },
                    placeholder = { Text("e.g. Midnight Zodiac Reveal") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builder_name_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text("TRANSMITTER TYPE", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TransmitterType.entries.forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = { txType = t },
                            label = { Text(t.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("RECEIVER MODE", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReceiverMode.entries.forEach { m ->
                        FilterChip(
                            selected = rxMode == m,
                            onClick = { rxMode = m },
                            label = { Text(m.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = initialContent,
                    onValueChange = { initialContent = it },
                    label = { Text("Initial Content (Sticky OFF fallback)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = templateUrl,
                    onValueChange = { templateUrl = it },
                    label = { Text("Custom Template URL (--value--)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customImageUrl,
                        onValueChange = { customImageUrl = it },
                        label = { Text("Custom Image / GIF URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick image via Photo Picker", tint = ChampagneGold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Matching Delay", style = MaterialTheme.typography.titleSmall)
                    Text("${delayMs.toLong()} ms", style = MaterialTheme.typography.labelMedium, color = ChampagneGold)
                }
                Slider(
                    value = delayMs,
                    onValueChange = { delayMs = it },
                    valueRange = 400f..6000f,
                    steps = 27
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sticky Reveal Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (stickyMode) "ON: Retains last transmitted value" else "OFF: Resets to Initial Content",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = stickyMode, onCheckedChange = { stickyMode = it })
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("GESTURE MAPPINGS (${gestures.size})", style = MaterialTheme.typography.labelSmall, color = RoyalSapphireBright)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = gestureSeqInput,
                        onValueChange = { gestureSeqInput = it.filter { ch -> ch in '1'..'4' }.take(4) },
                        label = { Text("Code (1-4)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.4f)
                    )
                    OutlinedTextField(
                        value = gestureValInput,
                        onValueChange = { gestureValInput = it },
                        label = { Text("Mapped Value") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                    IconButton(
                        onClick = {
                            if (gestureSeqInput.isNotBlank() && gestureValInput.isNotBlank() && gestures.size < 100) {
                                gestures = gestures.filterNot { it.sequence == gestureSeqInput } +
                                    GestureEntry(gestureSeqInput, gestureValInput.trim())
                                gestureSeqInput = ""
                                gestureValInput = ""
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add gesture mapping", tint = ChampagneGold)
                    }
                }
                gestures.forEach { g ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${GestureCodingEngine.codeToArrows(g.sequence)} (${g.sequence}) -> ${g.value}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        IconButton(onClick = { gestures = gestures - g }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove gesture", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("LIST ITEMS (${listItems.size}/100)", style = MaterialTheme.typography.labelSmall, color = RoyalSapphireBright)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = listLabelInput,
                        onValueChange = { listLabelInput = it },
                        label = { Text("Add List Item") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (listLabelInput.isNotBlank() && listItems.size < 100) {
                                val txt = listLabelInput.trim()
                                listItems = listItems + ListEntry(txt, txt)
                                listLabelInput = ""
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add list entry", tint = ChampagneGold)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onSaveEffect(
                                    MagicEffect(
                                        id = editingId,
                                        name = name.trim(),
                                        description = description.trim(),
                                        transmitterType = txType.name,
                                        receiverMode = rxMode.name,
                                        initialContent = initialContent.trim(),
                                        templateUrl = templateUrl.trim(),
                                        customImageUrl = customImageUrl.trim(),
                                        matchingDelayMs = delayMs.toLong(),
                                        stickyMode = stickyMode,
                                        builtIn = false,
                                        listItems = listItems.map { it.toWire() },
                                        gestureEntries = gestures.map { it.toWire() },
                                        setupInstructions = "Open paired receiver and launch ${name.trim()}.",
                                        performanceInstructions = "Use ${txType.label} to transmit your reveal live."
                                    )
                                )
                                editingId = ""
                                name = ""
                                description = ""
                            }
                        },
                        enabled = name.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("builder_save_effect_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (editingId.isBlank()) "Save Custom Effect" else "Update Effect")
                    }
                    if (editingId.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                editingId = ""
                                name = ""
                                description = ""
                            },
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Saved Effects", badge = "${effects.size}")
        }

        items(effects, key = { it.id.ifBlank { it.name } }) { eff ->
            NexoraGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(eff.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${eff.transmitterType} -> ${eff.receiverMode} • ${eff.matchingDelayMs}ms",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            editingId = eff.id
                            name = eff.name
                            description = eff.description
                            txType = TransmitterType.fromWire(eff.transmitterType)
                            rxMode = ReceiverMode.fromWire(eff.receiverMode)
                            initialContent = eff.initialContent
                            templateUrl = eff.templateUrl
                            customImageUrl = eff.customImageUrl
                            delayMs = eff.matchingDelayMs.toFloat().coerceIn(400f, 6000f)
                            stickyMode = eff.stickyMode
                            gestures = eff.parsedGestureEntries()
                            listItems = eff.parsedListItems()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${eff.name}", tint = ChampagneGold)
                    }
                    IconButton(
                        onClick = { onDeleteEffect(eff.id) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${eff.name}", tint = CrimsonAlert)
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureCodingStudioTab(
    swipePadState: SwipePadState,
    onPracticeSwipe: (SwipeDirection) -> Unit
) {
    var dragDx by remember { mutableFloatStateOf(0f) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    val all64Codes = remember { GestureCodingEngine.allThreeGestureCodes() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(title = "Gesture Practice Pad", badge = "SAFE DRILL")
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.radialGradient(listOf(RoyalSapphireDeep.copy(alpha = 0.65f), ObsidianVoid)))
                    .border(1.5.dp, BurnishedGold.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { dragDx = 0f; dragDy = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                dragDx += amount.x
                                dragDy += amount.y
                            },
                            onDragEnd = {
                                if (abs(dragDx) >= 56f || abs(dragDy) >= 56f) {
                                    val dir = if (abs(dragDx) > abs(dragDy)) {
                                        if (dragDx > 0f) SwipeDirection.RIGHT else SwipeDirection.LEFT
                                    } else {
                                        if (dragDy > 0f) SwipeDirection.DOWN else SwipeDirection.UP
                                    }
                                    onPracticeSwipe(dir)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PRACTICE WITHOUT TRANSMITTING", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (swipePadState.sequence.isBlank()) "Swipe ↑ 1  → 2  ↓ 3  ← 4" else "${GestureCodingEngine.codeToArrows(swipePadState.sequence)} [${swipePadState.sequence}]",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Text(
                        text = swipePadState.matchedPreview ?: "Try 2-gesture (16 slots) or 3-gesture (64 slots)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }

        if (swipePadState.practiceHistory.isNotEmpty()) {
            item {
                NexoraGlassCard {
                    Text("GESTURE PRACTICE HISTORY", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                    Spacer(modifier = Modifier.height(6.dp))
                    swipePadState.practiceHistory.take(8).forEach { entry ->
                        Text(entry, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        item {
            NexoraGlassCard {
                Text("BASE-4 DIRECTIONAL ENCODING MATRIX", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "• 1 Gesture: 4 primary outputs (↑=1, →=2, ↓=3, ←=4)\n" +
                        "• 2 Gestures (Base-4): 16 outputs (11..44)\n" +
                        "• 3 Gestures (Base-4): ${all64Codes.size} outputs (${all64Codes.first()}..${all64Codes.last()})\n" +
                        "• Card Coding: 1st swipe = Suit (↑♠ →♥ ↓♣ ←♦), 2nd+3rd = Rank (A=11 .. K=41, Joker=444)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            NexoraGlassCard {
                Text("DEFAULT 20-VARIABLE MAPPING TABLE", style = MaterialTheme.typography.labelSmall, color = RoyalSapphireBright)
                Spacer(modifier = Modifier.height(8.dp))
                GestureCodingEngine.defaultTwentyVariableMap.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        pair.forEach { g ->
                            Text(
                                text = "${g.sequence}: ${g.value}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageAndAlbumStudioTab(
    albums: List<WebAlbum>,
    activeSession: PairingSession?,
    onSaveAlbum: (WebAlbum) -> Unit,
    onSyncAlbumIndex: (WebAlbum, Int) -> Unit,
    onDeleteAlbum: (String) -> Unit,
    onUpdateSessionSticky: (Boolean, String?) -> Unit
) {
    var albumTitle by remember { mutableStateOf("") }
    var albumTheme by remember { mutableStateOf(AlbumThemeStyle.OBSIDIAN_GOLD) }
    var captionInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var draftEntries by remember {
        mutableStateOf(
            listOf(
                AlbumEntry("Cosmic Saturn", "drawable://img_reveal_cosmos"),
                AlbumEntry("Golden ESP Star", "drawable://img_reveal_esp")
            )
        )
    }
    var quickImageUrl by remember { mutableStateOf(activeSession?.currentImageUrl.orEmpty()) }

    val albumPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            urlInput = uri.toString()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Direct Image Receiver & Sticky Mode Card
        item {
            SectionHeader(title = "Image Receiver", badge = "GIF & STICKY")
        }

        item {
            val stickyOn = activeSession?.stickyMode ?: true
            NexoraGlassCard(goldAccent = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sticky Image Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (stickyOn) "ON: Receiver remembers the last revealed image" else "OFF: Receiver displays configured initial image",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = stickyOn,
                        onCheckedChange = { onUpdateSessionSticky(it, null) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quickImageUrl,
                        onValueChange = { quickImageUrl = it },
                        label = { Text("Remote Image or GIF URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onUpdateSessionSticky(stickyOn, quickImageUrl.trim()) },
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Push")
                    }
                }
            }
        }

        // 2. Web Album Creator
        item {
            SectionHeader(title = "Web Album Studio", badge = "${albums.size} ALBUMS")
        }

        item {
            NexoraGlassCard {
                OutlinedTextField(
                    value = albumTitle,
                    onValueChange = { albumTitle = it },
                    label = { Text("New Web Album Title") },
                    placeholder = { Text("e.g. Celebrity & Landmark Deck") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("album_title_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlbumThemeStyle.entries.forEach { theme ->
                        FilterChip(
                            selected = albumTheme == theme,
                            onClick = { albumTheme = theme },
                            label = { Text(theme.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = captionInput,
                        onValueChange = { captionInput = it },
                        label = { Text("Caption") },
                        singleLine = true,
                        modifier = Modifier.weight(0.45f)
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Image/GIF URL") },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                    IconButton(
                        onClick = {
                            albumPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick photo", tint = ChampagneGold)
                    }
                    IconButton(
                        onClick = {
                            if (urlInput.isNotBlank() && draftEntries.size < 100) {
                                draftEntries = draftEntries + AlbumEntry(
                                    captionInput.trim().ifEmpty { "Slide ${draftEntries.size + 1}" },
                                    urlInput.trim()
                                )
                                captionInput = ""
                                urlInput = ""
                            }
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add slide", tint = RoyalSapphireBright)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Draft Slides: ${draftEntries.size}/100 (${draftEntries.joinToString { it.caption }})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (albumTitle.isNotBlank() && draftEntries.isNotEmpty()) {
                            onSaveAlbum(
                                WebAlbum(
                                    title = albumTitle.trim(),
                                    themeStyle = albumTheme.name,
                                    imageEntries = draftEntries.map { it.toWire() },
                                    activeIndex = 0L,
                                    stickyMode = true
                                )
                            )
                            albumTitle = ""
                        }
                    },
                    enabled = albumTitle.isNotBlank() && draftEntries.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_album_btn")
                ) {
                    Icon(Icons.Rounded.Collections, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create Synced Web Album")
                }
            }
        }

        // 3. Synchronized Live Web Albums
        items(albums, key = { it.id.ifBlank { it.title } }) { album ->
            val entries = album.parsedEntries()
            val idx = album.activeIndex.toInt().coerceIn(0, (entries.size - 1).coerceAtLeast(0))
            val currentEntry = entries.getOrNull(idx)

            NexoraGlassCard(goldAccent = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(album.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${AlbumThemeStyle.fromWire(album.themeStyle).label} • Slide ${idx + 1}/${entries.size.coerceAtLeast(1)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold
                        )
                    }
                    IconButton(onClick = { onDeleteAlbum(album.id) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete album", tint = CrimsonAlert)
                    }
                }

                if (currentEntry != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    NexoraRevealImage(
                        imageSource = currentEntry.imageUrl,
                        contentDescription = currentEntry.caption,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val prev = if (idx > 0) idx - 1 else entries.lastIndex
                                onSyncAlbumIndex(album, prev)
                            },
                            enabled = entries.size > 1,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous slide")
                        }
                        Text(
                            text = currentEntry.caption,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                val next = (idx + 1) % entries.size
                                onSyncAlbumIndex(album, next)
                            },
                            enabled = entries.size > 1,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next slide")
                        }
                    }
                }
            }
        }
    }
}
