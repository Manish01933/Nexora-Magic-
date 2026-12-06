package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TransmitterType(val label: String, val shortCode: String) {
    BASIC("Basic Text & URL", "BSC"),
    SWIPE("Swipe Gesture", "SWP"),
    LIST("Custom List", "LST"),
    CARDS("52 Cards + Joker", "CRD"),
    TEMPLATE("Template URL", "TPL");

    companion object {
        fun fromWire(raw: String?): TransmitterType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BASIC
    }
}

enum class ReceiverMode(val label: String) {
    WEB("Web Search"),
    IMAGES("Images"),
    MAPS("Maps"),
    YOUTUBE("YouTube"),
    VIDEO("Video"),
    VIDEOS("Videos Feed"),
    ALBUM("Web Album");

    companion object {
        fun fromWire(raw: String?): ReceiverMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WEB
    }
}

enum class PairingMode(val label: String) {
    DIRECT("Direct Session ID"),
    KEYWORD("Keyword Pairing");

    companion object {
        fun fromWire(raw: String?): PairingMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DIRECT
    }
}

enum class SessionStatus(val label: String) {
    ACTIVE("Listening"),
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected"),
    EXPIRED("Expired");

    companion object {
        fun fromWire(raw: String?): SessionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

enum class DeliveryStatus(val label: String) {
    SENT("Sent"),
    DELIVERED("Delivered"),
    ACKNOWLEDGED("Acknowledged"),
    REPLAYED("Replayed");

    companion object {
        fun fromWire(raw: String?): DeliveryStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SENT
    }
}

enum class PlanTier(val displayName: String, val monthlyPrice: String, val yearlyPrice: String) {
    FREE("Free", "$0 / mo", "$0 / yr"),
    PRO("Pro Performer", "$9.99 / mo", "$79.99 / yr"),
    PREMIUM("Master Mentalist", "$19.99 / mo", "$149.99 / yr");

    companion object {
        fun fromWire(raw: String?): PlanTier =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FREE
    }
}

enum class AlbumThemeStyle(val label: String) {
    OBSIDIAN_GOLD("Obsidian & Gold"),
    ROYAL_VELVET("Royal Velvet"),
    MINIMAL_GALLERY("Minimal Gallery"),
    CINEMA_DARK("Cinema Dark");

    companion object {
        fun fromWire(raw: String?): AlbumThemeStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OBSIDIAN_GOLD
    }
}

enum class SwipeDirection(val code: String, val arrow: String, val label: String) {
    UP("1", "↑", "Up"),
    RIGHT("2", "→", "Right"),
    DOWN("3", "↓", "Down"),
    LEFT("4", "←", "Left")
}

data class ListEntry(val label: String, val value: String) {
    fun toWire(): String = "${label.replace("|", "/").trim()}|${value.replace("|", "/").trim()}"

    companion object {
        fun fromWire(raw: String): ListEntry {
            val idx = raw.indexOf('|')
            return if (idx <= 0) {
                val clean = raw.trim()
                ListEntry(clean, clean)
            } else {
                ListEntry(raw.substring(0, idx).trim(), raw.substring(idx + 1).trim())
            }
        }
    }
}

data class GestureEntry(val sequence: String, val value: String) {
    fun toWire(): String = "${sequence.trim()}|${value.replace("|", "/").trim()}"

    companion object {
        fun fromWire(raw: String): GestureEntry {
            val idx = raw.indexOf('|')
            return if (idx <= 0) {
                GestureEntry(raw.trim(), raw.trim())
            } else {
                GestureEntry(raw.substring(0, idx).trim(), raw.substring(idx + 1).trim())
            }
        }
    }
}

data class AlbumEntry(val caption: String, val imageUrl: String) {
    fun toWire(): String = "${caption.replace("|", "/").trim()}|${imageUrl.trim()}"

    companion object {
        fun fromWire(raw: String): AlbumEntry {
            val idx = raw.indexOf('|')
            return if (idx <= 0) {
                AlbumEntry("Image", raw.trim())
            } else {
                AlbumEntry(raw.substring(0, idx).trim(), raw.substring(idx + 1).trim())
            }
        }
    }
}

data class PlayingCard(
    val id: String,
    val rank: String,
    val suit: String,
    val suitSymbol: String,
    val gestureCode: String,
    val redSuit: Boolean
) {
    val displayName: String
        get() = if (suit == "Joker") "Joker" else "$rank of $suit"

    val shortName: String
        get() = if (suit == "Joker") "JKR" else "$rank$suitSymbol"
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Nexora Performer",
    val email: String? = null,
    val performerCode: String = "NX0001",
    val planTier: String = PlanTier.FREE.name,
    val defaultReceiverMode: String = ReceiverMode.WEB.name,
    val defaultDelayMs: Long = 2000L,
    val vibrationEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val ttsEnabled: Boolean = false,
    val spellOutEnabled: Boolean = false,
    val localNotificationsEnabled: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    val languageCode: String = "en",
    val retentionHours: Long = 24L,
    val customReceiverBaseUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val receiverUrl: String
        get() = if (customReceiverBaseUrl.isNotBlank()) {
            customReceiverBaseUrl.trimEnd('/')
        } else {
            ""
        }

    val transmitterEndpoint: String
        get() = "https://nexoramind.app/t/$performerCode/SEND01"
}

@Keep
@IgnoreExtraProperties
data class MagicEffect(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val transmitterType: String = TransmitterType.BASIC.name,
    val receiverMode: String = ReceiverMode.WEB.name,
    val initialContent: String = "",
    val templateUrl: String = "",
    val customImageUrl: String = "",
    val matchingDelayMs: Long = 2000L,
    val stickyMode: Boolean = true,
    val builtIn: Boolean = false,
    val sortOrder: Long = 0L,
    val listItems: List<String> = emptyList(),
    val gestureEntries: List<String> = emptyList(),
    val setupInstructions: String = "",
    val performanceInstructions: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedListItems(): List<ListEntry> = listItems.map { ListEntry.fromWire(it) }
    fun parsedGestureEntries(): List<GestureEntry> = gestureEntries.map { GestureEntry.fromWire(it) }
}

@Keep
@IgnoreExtraProperties
data class PairingSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionCode: String = "",
    val stageToken: String = "",
    val pairingMode: String = PairingMode.DIRECT.name,
    val status: String = SessionStatus.ACTIVE.name,
    val receiverMode: String = ReceiverMode.WEB.name,
    val keywords: List<String> = emptyList(),
    val matchedKeyword: String = "",
    val volunteerConsentGranted: Boolean = false,
    val stickyMode: Boolean = true,
    val oneAheadEnabled: Boolean = false,
    val oneAheadCombined: Boolean = true,
    val oneAheadSeparator: String = " ",
    val oneAheadBuffer: List<String> = emptyList(),
    val initialContent: String = "",
    val currentValue: String = "",
    val currentImageUrl: String = "",
    val selectedAlbumId: String = "",
    val selectedAlbumIndex: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Zero-PII ephemeral cloud stage payload published to /liveStages/{stageToken}
 * so any spectator browser on 4G/5G mobile data can view the live stage reveal
 * without hotspot/Wi-Fi sharing, account exposure, or spectator data collection.
 */
data class LiveStagePayload(
    val stageToken: String,
    val sessionCode: String,
    val pairingMode: String,
    val status: String,
    val receiverMode: String,
    val keywords: List<String>,
    val matchedKeyword: String,
    val stickyMode: Boolean,
    val initialContent: String,
    val eventId: String,
    val effectName: String,
    val rawValue: String,
    val renderedOutput: String,
    val currentImageUrl: String,
    val albumTitle: String,
    val albumIndex: Long,
    val albumEntries: List<String>,
    val oneAheadEnabled: Boolean,
    val expiresAtEpochMs: Long
)

@Keep
@IgnoreExtraProperties
data class TransmissionEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val effectName: String = "",
    val transmitterType: String = TransmitterType.BASIC.name,
    val receiverMode: String = ReceiverMode.WEB.name,
    val rawValue: String = "",
    val renderedOutput: String = "",
    val gestureSequence: String = "",
    val deliveryStatus: String = DeliveryStatus.SENT.name,
    val senderLabel: String = "Android Performer",
    val receiverLabel: String = "Live Receiver",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WebAlbum(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val themeStyle: String = AlbumThemeStyle.OBSIDIAN_GOLD.name,
    val imageEntries: List<String> = emptyList(),
    val activeIndex: Long = 0L,
    val stickyMode: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedEntries(): List<AlbumEntry> = imageEntries.map { AlbumEntry.fromWire(it) }
}
