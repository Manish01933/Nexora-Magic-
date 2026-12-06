package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.billing.BillingUiState
import com.example.billing.PlayBillingProductCatalog
import com.example.model.PlanTier
import com.example.model.ReceiverMode
import com.example.model.UserProfile
import com.example.ui.components.CopyableUrlBar
import com.example.ui.components.NexoraGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberPending
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.RoyalSapphireBright
import com.example.ui.viewmodel.DomainCheckState

@Composable
fun SettingsScreen(
    profile: UserProfile,
    isGuestMode: Boolean,
    cloudReceiverUrl: String,
    activeStageToken: String,
    domainCheckState: DomainCheckState,
    billingState: BillingUiState,
    onSaveReceiverDomain: (String) -> Unit,
    onUpdateSettings: (Map<String, Any>, String?) -> Unit,
    onRequestPlanUpgrade: (PlanTier, Boolean) -> Unit,
    onRestorePurchases: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onCopyMessage: (String) -> Unit
) {
    var yearlyBilling by remember { mutableStateOf(true) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var domainInput by remember(profile.customReceiverBaseUrl) {
        mutableStateOf(profile.customReceiverBaseUrl)
    }
    var delaySlider by remember(profile.defaultDelayMs) {
        mutableFloatStateOf(profile.defaultDelayMs.toFloat().coerceIn(400f, 6000f))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdateSettings(mapOf("localNotificationsEnabled" to true), "Thump Monitor notifications enabled.")
        } else {
            onUpdateSettings(mapOf("localNotificationsEnabled" to false), "Notification permission denied by system.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Account & Unique Endpoints
        item {
            SectionHeader(
                title = "Account & Endpoints",
                badge = if (isGuestMode) "GUEST • LOCAL" else profile.planTier
            )
        }

        item {
            NexoraGlassCard(goldAccent = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = null,
                        tint = ChampagneGold,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (!profile.email.isNullOrBlank()) {
                            Text(
                                profile.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (isGuestMode) {
                                "Guest Session ID: ${profile.performerCode} (Local Only)"
                            } else {
                                "Unique Performer ID: ${profile.performerCode}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = RoyalSapphireBright
                        )
                    }
                }

                if (isGuestMode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberPending.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AmberPending.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "You are exploring in Guest Mode. Effects, sessions, and transmissions stay in local memory until you exit and sign in with Google for cloud backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberPending,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Public,
                        contentDescription = null,
                        tint = ChampagneGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "4G/5G CLOUD WEB RECEIVER DOMAIN (ZERO HOTSPOT)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChampagneGold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Deploy the included web-receiver/index.html file to Firebase Hosting or Netlify, then paste your HTTPS URL below. Spectators open it on their own mobile data — no hotspot, no Wi-Fi, no personal data shared.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = domainInput,
                    onValueChange = { domainInput = it },
                    label = { Text("Public HTTPS Receiver Domain") },
                    placeholder = { Text("https://your-stage.web.app") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_receiver_domain_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onSaveReceiverDomain(domainInput) },
                        enabled = !domainCheckState.checking,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_save_domain_btn")
                    ) {
                        Text(if (domainCheckState.checking) "Verifying..." else "Verify & Save Domain")
                    }
                    if (profile.customReceiverBaseUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                domainInput = ""
                                onSaveReceiverDomain("")
                            },
                            enabled = !domainCheckState.checking,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Clear")
                        }
                    }
                }

                if (domainCheckState.message.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val accent = when {
                        domainCheckState.checking -> AmberPending
                        domainCheckState.verified -> EmeraldLive
                        else -> CrimsonAlert
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = domainCheckState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                            modifier = Modifier
                                .padding(10.dp)
                                .testTag("settings_domain_check_status")
                        )
                    }
                }

                if (cloudReceiverUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    CopyableUrlBar(
                        label = "ACTIVE 4G/5G SPECTATOR LINK",
                        url = cloudReceiverUrl,
                        onCopied = onCopyMessage,
                        testTagPrefix = "settings_receiver_url"
                    )
                } else if (activeStageToken.isNotBlank() && !isGuestMode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    CopyableUrlBar(
                        label = "ACTIVE CLOUD STAGE TOKEN (ZERO PII)",
                        url = activeStageToken,
                        onCopied = onCopyMessage,
                        testTagPrefix = "settings_stage_token"
                    )
                }
            }
        }

        // 2. Notification & Feedback Settings
        item {
            SectionHeader(title = "Notifications & Feedback")
        }

        item {
            NexoraGlassCard {
                SettingToggleRow(
                    title = "Vibration Feedback",
                    subtitle = "Haptic pulse on swipe coding & received thumps",
                    checked = profile.vibrationEnabled,
                    onCheckedChange = { onUpdateSettings(mapOf("vibrationEnabled" to it), null) }
                )
                SettingToggleRow(
                    title = "Audio Notifications",
                    subtitle = "Subtle confirmation tone on transmission",
                    checked = profile.soundEnabled,
                    onCheckedChange = { onUpdateSettings(mapOf("soundEnabled" to it), null) }
                )
                SettingToggleRow(
                    title = "Text-to-Speech (TTS)",
                    subtitle = "Whisper received values via audio output",
                    checked = profile.ttsEnabled,
                    onCheckedChange = { onUpdateSettings(mapOf("ttsEnabled" to it), null) }
                )
                SettingToggleRow(
                    title = "Spell-Out Notifications",
                    subtitle = "Speak received text letter by letter (V-E-N-U-S)",
                    checked = profile.spellOutEnabled,
                    onCheckedChange = { onUpdateSettings(mapOf("spellOutEnabled" to it), null) }
                )
                SettingToggleRow(
                    title = "Local Notifications",
                    subtitle = "Display Thump Monitor alerts while backgrounded",
                    checked = profile.localNotificationsEnabled,
                    onCheckedChange = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onUpdateSettings(mapOf("localNotificationsEnabled" to enable), null)
                        }
                    }
                )
            }
        }

        // 3. Performance Defaults & Localization
        item {
            SectionHeader(title = "Performance Defaults")
        }

        item {
            NexoraGlassCard {
                Text("DEFAULT RECEIVER MODE", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReceiverMode.entries.forEach { mode ->
                        FilterChip(
                            selected = profile.defaultReceiverMode == mode.name,
                            onClick = { onUpdateSettings(mapOf("defaultReceiverMode" to mode.name), "Default mode: ${mode.label}") },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Default Gesture Delay", style = MaterialTheme.typography.titleSmall)
                    Text("${delaySlider.toLong()} ms", style = MaterialTheme.typography.labelMedium, color = ChampagneGold)
                }
                Slider(
                    value = delaySlider,
                    onValueChange = { delaySlider = it },
                    onValueChangeFinished = {
                        onUpdateSettings(mapOf("defaultDelayMs" to delaySlider.toLong()), null)
                    },
                    valueRange = 400f..6000f,
                    steps = 27
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("LANGUAGE & RECEIVER LOCALIZATION", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("en" to "English", "es" to "Español", "fr" to "Français", "de" to "Deutsch", "hi" to "हिन्दी").forEach { (code, name) ->
                        FilterChip(
                            selected = profile.languageCode == code,
                            onClick = { onUpdateSettings(mapOf("languageCode" to code), "Language set to $name") },
                            label = { Text(name) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("HISTORY RETENTION WINDOW", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1L to "1h", 24L to "24h", 72L to "3d", 168L to "7d").forEach { (hrs, label) ->
                        FilterChip(
                            selected = profile.retentionHours == hrs,
                            onClick = { onUpdateSettings(mapOf("retentionHours" to hrs), "Retention set to $label") },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "Obsidian Dark Theme",
                    subtitle = "Signature black, royal blue & burnished gold stage UI",
                    checked = profile.darkThemeEnabled,
                    onCheckedChange = { onUpdateSettings(mapOf("darkThemeEnabled" to it), null) },
                    testTag = "settings_theme_switch"
                )
            }
        }

        // 4. Google Play Billing Architecture (Free / Pro / Premium)
        item {
            SectionHeader(
                title = "Google Play Subscriptions",
                badge = if (billingState.playBillingConfigured) "PLAY BILLING LIVE" else "PLAY CONSOLE PENDING"
            )
        }

        item {
            NexoraGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = ChampagneGold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Billing Cycle", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Monthly", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(checked = yearlyBilling, onCheckedChange = { yearlyBilling = it })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Yearly", style = MaterialTheme.typography.bodySmall, color = ChampagneGold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (billingState.playBillingConfigured) {
                        EmeraldLive.copy(alpha = 0.12f)
                    } else {
                        AmberPending.copy(alpha = 0.12f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (billingState.playBillingConfigured) {
                            EmeraldLive.copy(alpha = 0.4f)
                        } else {
                            AmberPending.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = billingState.statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (billingState.playBillingConfigured) EmeraldLive else AmberPending,
                        modifier = Modifier
                            .padding(10.dp)
                            .testTag("settings_billing_status")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlanTier.entries.forEach { tier ->
                        val active = profile.planTier == tier.name
                        val spec = PlayBillingProductCatalog.findSpec(tier, yearlyBilling)
                        val perks = when (tier) {
                            PlanTier.FREE -> "Core transmitters, Direct pairing & 10 Library Presets"
                            PlanTier.PRO -> "Unlimited custom effects, Keyword pairing, Web Albums & Delayed Replay"
                            PlanTier.PREMIUM -> "One-Ahead multi-receiver sync, 64-combo gesture packs & priority cloud"
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) BurnishedGold.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                if (active) BurnishedGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tier.displayName} • ${if (yearlyBilling) tier.yearlyPrice else tier.monthlyPrice}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = perks,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (spec != null) {
                                        Text(
                                            text = "Play SKU: ${spec.productId} (${spec.basePlanId})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RoyalSapphireBright
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (active) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldLive,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    OutlinedButton(
                                        onClick = { onRequestPlanUpgrade(tier, yearlyBilling) },
                                        enabled = !billingState.isBusy,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("settings_select_plan_${tier.name.lowercase()}")
                                    ) {
                                        Text(if (tier == PlanTier.FREE) "Use Free" else "Subscribe")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onRestorePurchases,
                    enabled = !billingState.isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_restore_purchases_btn")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restore Purchases")
                }
            }
        }

        // 5. Privacy, Consent & Account Controls
        item {
            SectionHeader(title = "Privacy & Security")
        }

        item {
            NexoraGlassCard {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldLive)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Nexora Magic enforces strict zero-hotspot privacy: spectators stay on their own mobile data, live stage links contain zero performer PII, and the web receiver collects zero spectator data, permissions, or cookies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isGuestMode) {
                    Button(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_guest_sign_in_btn")
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign In with Google (Enable Cloud Sync)")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_sign_out_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Exit Guest Mode")
                    }
                } else {
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_sign_out_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_delete_account_btn")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete Account & Cloud Data")
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Account Data?") },
            text = {
                Text("This permanently erases your custom effects, pairing sessions, Web Albums, transmission history, and performer profile, then signs you out.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert)
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}
