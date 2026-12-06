package com.example.domain

import com.example.model.MagicEffect
import com.example.model.ReceiverMode
import com.example.model.TransmitterType
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

object TransmissionRenderer {

    const val PLACEHOLDER = "--value--"
    const val KEYWORD_SESSION_TTL_MS = 180_000L // 3 minutes
    private const val SHORT_DIGITS = "23456789"
    private const val SHORT_LETTERS = "abcdefghjkmnpqrstuvwxyz"
    private const val SHORT_ALPHABET = SHORT_DIGITS + SHORT_LETTERS
    private val secureRandom = SecureRandom()
    private val shortCodeRegex = Regex("^[a-z0-9]{4,8}$")
    private val legacyStageTokenRegex = Regex("^st_[a-zA-Z0-9]{21,61}$")

    /**
     * Generates a short, easy-to-type 4-character alphanumeric stage code (e.g. "56n7")
     * using unambiguous characters (no 0/o/1/i/l) so spectators can type it effortlessly.
     */
    fun generateStageToken(): String {
        val chars = CharArray(4)
        // Guarantee a crisp numeric-heavy mix like "56n7" (3 digits + 1 letter, shuffled)
        chars[0] = SHORT_DIGITS[secureRandom.nextInt(SHORT_DIGITS.length)]
        chars[1] = SHORT_DIGITS[secureRandom.nextInt(SHORT_DIGITS.length)]
        chars[2] = SHORT_LETTERS[secureRandom.nextInt(SHORT_LETTERS.length)]
        chars[3] = SHORT_ALPHABET[secureRandom.nextInt(SHORT_ALPHABET.length)]
        for (i in chars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    fun isShortStageCode(token: String?): Boolean =
        !token.isNullOrBlank() && shortCodeRegex.matches(token.trim())

    fun isValidStageToken(token: String?): Boolean {
        val clean = token?.trim().orEmpty()
        return clean.isNotEmpty() && (shortCodeRegex.matches(clean) || legacyStageTokenRegex.matches(clean))
    }

    fun normalizeReceiverBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.removePrefix("http://").removePrefix("HTTP://")
            else -> "https://$trimmed"
        }
        return withScheme.take(200)
    }

    fun buildCloudReceiverUrl(baseUrl: String, stageToken: String?): String {
        val cleanBase = normalizeReceiverBaseUrl(baseUrl)
        val cleanToken = stageToken?.trim().orEmpty()
        if (cleanBase.isEmpty() || !isValidStageToken(cleanToken)) return ""
        return "$cleanBase/$cleanToken"
    }

    private val reservedOrCommonKeywords = setOf(
        "test", "magic", "admin", "nexora", "default", "live", "demo"
    )

    private val alternativeKeywordPool = listOf(
        "velvet", "solstice", "eclipse", "sapphire", "prism", "mirage",
        "zenith", "oracle", "nebula", "cypher", "obsidian", "aether",
        "lumina", "veritas", "equinox", "catalyst", "enigma", "vortex"
    )

    fun applyTemplate(template: String, rawValue: String): String {
        val trimmedTemplate = template.trim()
        val trimmedValue = rawValue.trim()
        if (trimmedTemplate.isEmpty()) return trimmedValue
        if (!trimmedTemplate.contains(PLACEHOLDER)) return trimmedValue

        val replacement = if (
            trimmedTemplate.startsWith("http://", ignoreCase = true) ||
            trimmedTemplate.startsWith("https://", ignoreCase = true)
        ) {
            URLEncoder.encode(trimmedValue, StandardCharsets.UTF_8.name()).replace("+", "%20")
        } else {
            trimmedValue
        }
        return trimmedTemplate.replace(PLACEHOLDER, replacement)
    }

    fun renderForReceiver(
        mode: ReceiverMode,
        rawValue: String,
        templateUrl: String = ""
    ): String {
        val value = rawValue.trim()
        if (value.isEmpty()) return ""

        if (templateUrl.isNotBlank() && templateUrl.contains(PLACEHOLDER)) {
            return applyTemplate(templateUrl, value)
        }

        if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) {
            return value
        }

        val encoded = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
        return when (mode) {
            ReceiverMode.WEB -> "https://en.wikipedia.org/wiki/Special:Search?search=$encoded"
            ReceiverMode.IMAGES -> "https://commons.wikimedia.org/w/index.php?search=$encoded&title=Special:MediaSearch&type=image"
            ReceiverMode.MAPS -> "https://www.openstreetmap.org/search?query=$encoded"
            ReceiverMode.YOUTUBE -> "https://www.youtube.com/results?search_query=$encoded"
            ReceiverMode.VIDEO -> "https://vimeo.com/search?q=$encoded"
            ReceiverMode.VIDEOS -> "https://www.youtube.com/results?search_query=$encoded+video"
            ReceiverMode.ALBUM -> value
        }
    }

    fun formatOneAheadOutput(
        buffer: List<String>,
        combinedMode: Boolean,
        separator: String = " "
    ): String {
        val clean = buffer.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        return if (combinedMode) {
            clean.joinToString(separator = separator.ifEmpty { " " })
        } else {
            clean.last()
        }
    }

    fun checkKeywordAvailability(
        candidate: String,
        activeKeywordsInOtherSessions: Set<String>
    ): Pair<Boolean, List<String>> {
        val normalized = candidate.trim().lowercase()
        val taken = activeKeywordsInOtherSessions.map { it.trim().lowercase() }.toSet() + reservedOrCommonKeywords
        val available = normalized.length >= 3 && normalized !in taken
        if (available) return true to emptyList()

        val suggestions = alternativeKeywordPool
            .filter { it !in taken && it != normalized }
            .take(4)
        return false to suggestions
    }

    fun isSessionExpired(expiresAtEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMs > 0L && nowEpochMs >= expiresAtEpochMs

    private fun jsonEscape(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }

    private fun jsonStringList(items: List<String>): String =
        items.joinToString(prefix = "[", postfix = "]", separator = ",") { jsonEscape(it) }

    fun exportEffectsToJson(effects: List<MagicEffect>): String {
        val effectsJson = effects.joinToString(separator = ",\n") { eff ->
            """  {
    "name": ${jsonEscape(eff.name)},
    "description": ${jsonEscape(eff.description)},
    "transmitterType": ${jsonEscape(eff.transmitterType)},
    "receiverMode": ${jsonEscape(eff.receiverMode)},
    "initialContent": ${jsonEscape(eff.initialContent)},
    "templateUrl": ${jsonEscape(eff.templateUrl)},
    "customImageUrl": ${jsonEscape(eff.customImageUrl)},
    "matchingDelayMs": ${eff.matchingDelayMs},
    "stickyMode": ${eff.stickyMode},
    "listItems": ${jsonStringList(eff.listItems)},
    "gestureEntries": ${jsonStringList(eff.gestureEntries)},
    "setupInstructions": ${jsonEscape(eff.setupInstructions)},
    "performanceInstructions": ${jsonEscape(eff.performanceInstructions)}
  }"""
        }
        return "{\n  \"system\": \"NEXORA_MIND_MAGIC\",\n  \"version\": 1,\n  \"effects\": [\n$effectsJson\n  ]\n}"
    }

    fun importEffectsFromJson(jsonText: String, userId: String): Result<List<MagicEffect>> = runCatching {
        val parsed = MiniJsonParser(jsonText.trim()).parseValue() as? Map<*, *>
            ?: throw IllegalArgumentException("JSON root must be an object.")
        val rawEffects = parsed["effects"] as? List<*>
            ?: throw IllegalArgumentException("JSON must contain an 'effects' array.")
        val imported = mutableListOf<MagicEffect>()
        rawEffects.take(25).forEachIndexed { i, item ->
            val obj = item as? Map<*, *> ?: return@forEachIndexed
            val name = (obj["name"] as? String)?.trim()?.take(80).orEmpty()
            if (name.isEmpty()) return@forEachIndexed
            val listItems = (obj["listItems"] as? List<*>)?.mapNotNull { it as? String }?.take(100).orEmpty()
            val gestureEntries = (obj["gestureEntries"] as? List<*>)?.mapNotNull { it as? String }?.take(100).orEmpty()
            imported += MagicEffect(
                userId = userId,
                name = name,
                description = (obj["description"] as? String).orEmpty().take(500),
                transmitterType = TransmitterType.fromWire(obj["transmitterType"] as? String).name,
                receiverMode = ReceiverMode.fromWire(obj["receiverMode"] as? String).name,
                initialContent = (obj["initialContent"] as? String).orEmpty().take(1000),
                templateUrl = (obj["templateUrl"] as? String).orEmpty().take(1000),
                customImageUrl = (obj["customImageUrl"] as? String).orEmpty().take(1000),
                matchingDelayMs = ((obj["matchingDelayMs"] as? Number)?.toLong() ?: 2000L).coerceIn(200L, 15000L),
                stickyMode = (obj["stickyMode"] as? Boolean) ?: true,
                builtIn = false,
                sortOrder = i.toLong(),
                listItems = listItems,
                gestureEntries = gestureEntries,
                setupInstructions = (obj["setupInstructions"] as? String).orEmpty().take(1500),
                performanceInstructions = (obj["performanceInstructions"] as? String).orEmpty().take(1500)
            )
        }
        require(imported.isNotEmpty()) { "No valid effects found in JSON payload." }
        imported
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWs()
            if (peek() == '}') { pos++; return map }
            while (pos < src.length) {
                skipWs()
                val key = parseString()
                skipWs()
                require(peek() == ':') { "Expected ':' in JSON object" }
                pos++
                map[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw IllegalArgumentException("Expected ',' or '}' in JSON object")
                }
            }
            throw IllegalArgumentException("Unterminated JSON object")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWs()
            if (peek() == ']') { pos++; return list }
            while (pos < src.length) {
                list += parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw IllegalArgumentException("Expected ',' or ']' in JSON array")
                }
            }
            throw IllegalArgumentException("Unterminated JSON array")
        }

        private fun parseString(): String {
            require(peek() == '"') { "Expected string quote" }
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Invalid escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseBoolean(): Boolean = when {
            src.startsWith("true", pos) -> { pos += 4; true }
            src.startsWith("false", pos) -> { pos += 5; false }
            else -> throw IllegalArgumentException("Invalid boolean literal")
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) { pos += 4; return null }
            throw IllegalArgumentException("Invalid null literal")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            val raw = src.substring(start, pos)
            return if (raw.contains('.')) raw.toDouble() else raw.toLong()
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null
    }
}
