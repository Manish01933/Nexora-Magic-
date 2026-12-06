package com.example.domain

import com.example.model.GestureEntry
import com.example.model.PlayingCard
import com.example.model.SwipeDirection

object GestureCodingEngine {

    val defaultTwentyVariableMap: List<GestureEntry> = listOf(
        GestureEntry("1", "Mercury"),
        GestureEntry("2", "Venus"),
        GestureEntry("3", "Mars"),
        GestureEntry("4", "Jupiter"),
        GestureEntry("11", "Saturn"),
        GestureEntry("12", "Uranus"),
        GestureEntry("13", "Neptune"),
        GestureEntry("14", "Pluto"),
        GestureEntry("21", "Paris"),
        GestureEntry("22", "Tokyo"),
        GestureEntry("23", "London"),
        GestureEntry("24", "New York"),
        GestureEntry("31", "Star"),
        GestureEntry("32", "Circle"),
        GestureEntry("33", "Waves"),
        GestureEntry("34", "Cross"),
        GestureEntry("41", "Square"),
        GestureEntry("42", "Diamond"),
        GestureEntry("43", "Phoenix"),
        GestureEntry("44", "Aurora")
    )

    private val suits = listOf(
        Triple("Spades", "♠", "1"),
        Triple("Hearts", "♥", "2"),
        Triple("Clubs", "♣", "3"),
        Triple("Diamonds", "♦", "4")
    )

    private val ranks = listOf(
        "Ace" to "11",
        "2" to "12",
        "3" to "13",
        "4" to "14",
        "5" to "21",
        "6" to "22",
        "7" to "23",
        "8" to "24",
        "9" to "31",
        "10" to "32",
        "Jack" to "33",
        "Queen" to "34",
        "King" to "41"
    )

    fun fullCardDeck(includeJoker: Boolean = true): List<PlayingCard> {
        val cards = mutableListOf<PlayingCard>()
        suits.forEach { (suitName, symbol, suitCode) ->
            val isRed = suitName == "Hearts" || suitName == "Diamonds"
            ranks.forEach { (rankName, rankCode) ->
                val shortRank = when (rankName) {
                    "Ace" -> "A"
                    "Jack" -> "J"
                    "Queen" -> "Q"
                    "King" -> "K"
                    else -> rankName
                }
                cards += PlayingCard(
                    id = "${shortRank}_${suitName.uppercase()}",
                    rank = rankName,
                    suit = suitName,
                    suitSymbol = symbol,
                    gestureCode = "$suitCode$rankCode",
                    redSuit = isRed
                )
            }
        }
        if (includeJoker) {
            cards += PlayingCard(
                id = "JOKER",
                rank = "Joker",
                suit = "Joker",
                suitSymbol = "★",
                gestureCode = "444",
                redSuit = true
            )
        }
        return cards
    }

    /**
     * Converts a swipe direction list into a numeric digit sequence (Up=1, Right=2, Down=3, Left=4).
     */
    fun directionsToCode(directions: List<SwipeDirection>): String =
        directions.joinToString(separator = "") { it.code }

    /**
     * Converts a numeric digit sequence ("124") into human-readable directional arrows ("↑ → ←").
     */
    fun codeToArrows(sequence: String): String =
        sequence.mapNotNull { ch ->
            when (ch) {
                '1' -> SwipeDirection.UP.arrow
                '2' -> SwipeDirection.RIGHT.arrow
                '3' -> SwipeDirection.DOWN.arrow
                '4' -> SwipeDirection.LEFT.arrow
                else -> null
            }
        }.joinToString(" ")

    /**
     * Base-4 decoder for 2-gesture (16 combos, 0..15) or 3-gesture (64 combos, 0..63) sequences.
     * Returns null if sequence contains invalid digits or is empty.
     */
    fun decodeBase4Index(sequence: String): Int? {
        if (sequence.isEmpty() || sequence.length > 3) return null
        var acc = 0
        for (ch in sequence) {
            val digit = ch - '1'
            if (digit !in 0..3) return null
            acc = acc * 4 + digit
        }
        return acc
    }

    /**
     * Generates all 64 three-gesture base-4 combinations (111..444).
     */
    fun allThreeGestureCodes(): List<String> {
        val result = ArrayList<String>(64)
        for (a in 1..4) {
            for (b in 1..4) {
                for (c in 1..4) {
                    result += "$a$b$c"
                }
            }
        }
        return result
    }

    /**
     * Resolves a gesture sequence against custom mappings first, then card coding, then 20-variable fallback.
     */
    fun resolveGesture(
        sequence: String,
        customMappings: List<GestureEntry>,
        enableCardCoding: Boolean = false
    ): String? {
        if (sequence.isBlank()) return null
        val clean = sequence.trim()

        // 1. Exact match in custom effect mappings
        customMappings.firstOrNull { it.sequence == clean }?.let { return it.value }

        // 2. Optional 3-gesture Suit + Rank Card Coding (52 cards + Joker)
        if (enableCardCoding && clean.length == 3) {
            fullCardDeck(includeJoker = true)
                .firstOrNull { it.gestureCode == clean }
                ?.let { return it.displayName }
        }

        // 3. Base-4 numeric index preview when 2 or 3 gestures have no explicit label
        val idx = decodeBase4Index(clean)
        if (idx != null && customMappings.isEmpty()) {
            return if (clean.length == 3) "Code #${idx + 1} (Base-4: $clean)" else "Slot #${idx + 1}"
        }

        return null
    }
}
