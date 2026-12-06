package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.TransmissionRenderer
import com.example.model.PairingSession
import com.example.model.ReceiverMode
import com.example.model.SessionStatus
import com.example.model.TransmissionEvent
import com.example.model.UserProfile
import com.example.model.WebAlbum
import com.example.ui.theme.AmberPending
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.RoyalSapphireBright
import com.example.ui.theme.RoyalSapphireDeep
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NexoraGlassCard(
    modifier: Modifier = Modifier,
    goldAccent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderBrush = Brush.linearGradient(
        colors = if (goldAccent) {
            listOf(BurnishedGold.copy(alpha = 0.65f), RoyalSapphireBright.copy(alpha = 0.35f))
        } else {
            listOf(
                MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
                RoyalSapphireBright.copy(alpha = 0.25f)
            )
        }
    )
    val shape = RoundedCornerShape(20.dp)
    val baseMod = modifier
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f))
        .border(1.dp, borderBrush, shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Column(
        modifier = baseMod.padding(16.dp),
        content = content
    )
}

@Composable
fun ConnectionStatusPill(
    status: SessionStatus,
    modifier: Modifier = Modifier
) {
    val (dotColor, label) = when (status) {
        SessionStatus.CONNECTED -> EmeraldLive to "LIVE CONNECTED"
        SessionStatus.ACTIVE -> AmberPending to "LISTENING"
        SessionStatus.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant to "DISCONNECTED"
        SessionStatus.EXPIRED -> CrimsonAlert to "EXPIRED"
    }
    val pulse = rememberInfiniteTransition(label = "statusPulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = dotColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(if (status == SessionStatus.CONNECTED || status == SessionStatus.ACTIVE) alpha else 1f)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    badge: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (badge != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.4f))
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun CopyableUrlBar(
    label: String,
    url: String,
    onCopied: (String) -> Unit,
    onPreviewClick: (() -> Unit)? = null,
    testTagPrefix: String = "url_bar"
) {
    val clipboard = LocalClipboardManager.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampagneGold
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onPreviewClick != null) {
                IconButton(
                    onClick = onPreviewClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${testTagPrefix}_preview")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = stringResource(R.string.cd_open_preview),
                        tint = ChampagneGold
                    )
                }
            }
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(url))
                    onCopied("Copied $label to clipboard")
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_copy")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_url),
                    tint = RoyalSapphireBright
                )
            }
        }
    }
}

@Composable
fun NexoraRevealImage(
    imageSource: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val resId = when (imageSource.trim()) {
        "drawable://img_reveal_cosmos" -> R.drawable.img_reveal_cosmos_1796480523299
        "drawable://img_reveal_esp" -> R.drawable.img_reveal_esp_1796480526249
        "drawable://img_nexora_hero" -> R.drawable.img_nexora_hero_1796480524739
        else -> null
    }
    if (resId != null) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else if (imageSource.isNotBlank()) {
        AsyncImage(
            model = imageSource,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            placeholder = painterResource(R.drawable.img_reveal_cosmos_1796480523299),
            error = painterResource(R.drawable.img_reveal_esp_1796480526249),
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.img_reveal_cosmos_1796480523299),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

fun formatEventTimestamp(epochMs: Long?): String {
    if (epochMs == null || epochMs <= 0L) return "Just now"
    val fmt = SimpleDateFormat("HH:mm:ss • MMM d", Locale.getDefault())
    return fmt.format(Date(epochMs))
}

@Composable
fun LiveReceiverPreviewDialog(
    profile: UserProfile,
    session: PairingSession?,
    latestTransmission: TransmissionEvent?,
    albums: List<WebAlbum>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val mode = ReceiverMode.fromWire(session?.receiverMode ?: latestTransmission?.receiverMode ?: profile.defaultReceiverMode)
    val sticky = session?.stickyMode ?: true
    val displayValue = when {
        sticky && !session?.currentValue.isNullOrBlank() -> session?.currentValue.orEmpty()
        sticky && !latestTransmission?.rawValue.isNullOrBlank() -> latestTransmission?.rawValue.orEmpty()
        else -> session?.initialContent?.ifBlank { "Awaiting Transmission..." } ?: "Awaiting Transmission..."
    }
    val renderedUrl = latestTransmission?.renderedOutput?.takeIf { it.startsWith("http") }
        ?: TransmissionRenderer.renderForReceiver(mode, displayValue)

    val selectedAlbum = albums.firstOrNull { it.id == session?.selectedAlbumId } ?: albums.firstOrNull()
    val albumEntries = selectedAlbum?.parsedEntries().orEmpty()
    val rawAlbumIdx = if (sticky) {
        session?.selectedAlbumIndex?.toInt() ?: selectedAlbum?.activeIndex?.toInt() ?: 0
    } else {
        0
    }
    val albumIdx = rawAlbumIdx.coerceIn(0, (albumEntries.size - 1).coerceAtLeast(0))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.5.dp, BurnishedGold.copy(alpha = 0.65f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Live Stage Receiver",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${profile.receiverUrl} • ${mode.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_receiver_preview")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_back))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConnectionStatusPill(
                        status = SessionStatus.fromWire(session?.status)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = RoyalSapphireDeep.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = if (sticky) "STICKY ON" else "STICKY OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    NexoraGlassCard(goldAccent = true, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "LIVE REVEAL OUTPUT (${mode.label.uppercase()})",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = displayValue,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (session?.oneAheadEnabled == true && session.oneAheadBuffer.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "One-Ahead Buffer: ${session.oneAheadBuffer.joinToString(" + ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = RoyalSapphireBright
                            )
                        }
                    }

                    if (mode == ReceiverMode.ALBUM && albumEntries.isNotEmpty()) {
                        val activeEntry = albumEntries[albumIdx]
                        NexoraGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${selectedAlbum?.title ?: "Web Album"} • Slide ${albumIdx + 1}/${albumEntries.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            NexoraRevealImage(
                                imageSource = activeEntry.imageUrl,
                                contentDescription = activeEntry.caption,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = activeEntry.caption,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    } else if (mode == ReceiverMode.IMAGES || !session?.currentImageUrl.isNullOrBlank()) {
                        val imgSrc = if (sticky && !session?.currentImageUrl.isNullOrBlank()) {
                            session?.currentImageUrl.orEmpty()
                        } else {
                            "drawable://img_reveal_cosmos"
                        }
                        NexoraGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "IMAGE RECEIVER FRAME",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampagneGold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            NexoraRevealImage(
                                imageSource = imgSrc,
                                contentDescription = displayValue,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                    }

                    if (renderedUrl.startsWith("http")) {
                        NexoraGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "RESOLVED EXTERNAL PROVIDER LINK",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = renderedUrl,
                                style = MaterialTheme.typography.labelMedium,
                                color = RoyalSapphireBright
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(renderedUrl))
                                        context.startActivity(intent)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalSapphireBright),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open Legitimate Provider Link")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Close Stage Preview")
                }
            }
        }
    }
}
