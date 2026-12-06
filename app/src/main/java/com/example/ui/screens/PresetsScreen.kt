package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.GestureCodingEngine
import com.example.domain.TransmissionRenderer
import com.example.model.MagicEffect
import com.example.model.ReceiverMode
import com.example.model.TransmitterType
import com.example.ui.components.NexoraGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.RoyalSapphireBright
import com.example.ui.theme.RoyalSapphireDeep

@Composable
fun PresetsScreen(
    effects: List<MagicEffect>,
    activeEffectId: String?,
    onArmAndPerform: (MagicEffect) -> Unit,
    onMoveUp: (MagicEffect) -> Unit,
    onMoveDown: (MagicEffect) -> Unit,
    onDuplicate: (MagicEffect) -> Unit,
    onResetBuiltIn: (String) -> Unit,
    onImportJson: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var search by remember { mutableStateOf("") }
    var inspectingEffect by remember { mutableStateOf<MagicEffect?>(null) }
    var showImportExportDialog by remember { mutableStateOf(false) }

    val filtered = remember(effects, search) {
        if (search.isBlank()) effects else effects.filter {
            it.name.contains(search, ignoreCase = true) ||
                it.description.contains(search, ignoreCase = true) ||
                it.transmitterType.contains(search, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Performance Library",
                    badge = "${effects.size} PRESETS",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text("Search routines...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("presets_search_input")
                )
                OutlinedButton(
                    onClick = { showImportExportDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("presets_import_export_btn")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = "Import or export JSON")
                }
            }
        }

        item {
            Text(
                text = "All routines are theatrical entertainment demonstrations. Tap any preset for full setup, gesture map, and performance script.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        itemsIndexed(filtered, key = { _, eff -> eff.id.ifBlank { eff.name } }) { index, effect ->
            val isArmed = effect.id == activeEffectId
            NexoraGlassCard(
                goldAccent = isArmed,
                onClick = { inspectingEffect = effect },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preset_card_${effect.id}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = effect.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (isArmed) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = BurnishedGold.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "ARMED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = effect.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PresetBadge(TransmitterType.fromWire(effect.transmitterType).label)
                            PresetBadge(ReceiverMode.fromWire(effect.receiverMode).label)
                            if (effect.stickyMode) PresetBadge("Sticky", gold = true)
                        }
                    }

                    // Reorder & Instant Launch
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { onArmAndPerform(effect) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Perform ${effect.name}",
                                tint = RoyalSapphireBright
                            )
                        }
                        if (search.isBlank()) {
                            Row {
                                IconButton(
                                    onClick = { onMoveUp(effect) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { onMoveDown(effect) },
                                    enabled = index < filtered.lastIndex,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Detailed Routine Briefing Dialog
    inspectingEffect?.let { effect ->
        AlertDialog(
            onDismissRequest = { inspectingEffect = null },
            title = {
                Column {
                    Text(effect.name, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${TransmitterType.fromWire(effect.transmitterType).label} -> ${ReceiverMode.fromWire(effect.receiverMode).label} • Delay ${effect.matchingDelayMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChampagneGold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(effect.description, style = MaterialTheme.typography.bodyMedium)

                    if (effect.setupInstructions.isNotBlank()) {
                        Text("SETUP INSTRUCTIONS", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                        Text(effect.setupInstructions, style = MaterialTheme.typography.bodySmall)
                    }

                    if (effect.performanceInstructions.isNotBlank()) {
                        Text("PERFORMANCE ROUTINE", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                        Text(effect.performanceInstructions, style = MaterialTheme.typography.bodySmall)
                    }

                    val gestures = effect.parsedGestureEntries()
                    if (gestures.isNotEmpty()) {
                        Text("GESTURE MAPPING (${gestures.size})", style = MaterialTheme.typography.labelSmall, color = RoyalSapphireBright)
                        gestures.take(8).forEach { g ->
                            Text(
                                text = "${GestureCodingEngine.codeToArrows(g.sequence)} (${g.sequence}) -> ${g.value}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onDuplicate(effect)
                                inspectingEffect = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Duplicate")
                        }
                        if (effect.builtIn) {
                            OutlinedButton(
                                onClick = {
                                    onResetBuiltIn(effect.id)
                                    inspectingEffect = null
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onArmAndPerform(effect)
                        inspectingEffect = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright)
                ) {
                    Text("Arm & Perform")
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingEffect = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Import / Export JSON Presets Dialog
    if (showImportExportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        val exportedJson = remember(effects) { TransmissionRenderer.exportEffectsToJson(effects) }

        AlertDialog(
            onDismissRequest = { showImportExportDialog = false },
            title = { Text("Import / Export Presets JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(exportedJson))
                            onMessage("Copied ${effects.size} presets as JSON to clipboard.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Copy All Presets JSON")
                    }
                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it },
                        label = { Text("Paste Preset JSON to Import") },
                        minLines = 4,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (jsonInput.isNotBlank()) {
                            onImportJson(jsonInput)
                            showImportExportDialog = false
                        }
                    },
                    enabled = jsonInput.isNotBlank()
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportExportDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun PresetBadge(text: String, gold: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (gold) BurnishedGold.copy(alpha = 0.16f) else RoyalSapphireDeep.copy(alpha = 0.7f),
        border = BorderStroke(
            1.dp,
            if (gold) BurnishedGold.copy(alpha = 0.45f) else RoyalSapphireBright.copy(alpha = 0.35f)
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (gold) ChampagneGold else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
