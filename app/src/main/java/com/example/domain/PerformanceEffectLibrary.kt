package com.example.domain

import com.example.model.AlbumThemeStyle
import com.example.model.MagicEffect
import com.example.model.ReceiverMode
import com.example.model.TransmitterType
import com.example.model.WebAlbum

object PerformanceEffectLibrary {

    /**
     * All 10 ready-to-use theatrical mentalism demonstration effects.
     * Strictly entertainment routines requiring explicit volunteer participation.
     */
    fun defaultEffects(userId: String): List<MagicEffect> = listOf(
        MagicEffect(
            id = "lib_planet_prediction",
            userId = userId,
            name = "Planet Prediction",
            description = "A volunteer freely imagines any planet in our solar system and sees it revealed on the paired stage receiver.",
            transmitterType = TransmitterType.SWIPE.name,
            receiverMode = ReceiverMode.WEB.name,
            initialContent = "Explore the Solar System",
            templateUrl = "https://en.wikipedia.org/wiki/--value--_(planet)",
            customImageUrl = "",
            matchingDelayMs = 2000L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 0L,
            listItems = listOf(
                "Mercury|Mercury", "Venus|Venus", "Earth|Earth", "Mars|Mars",
                "Jupiter|Jupiter", "Saturn|Saturn", "Uranus|Uranus", "Neptune|Neptune"
            ),
            gestureEntries = listOf(
                "1|Mercury", "2|Venus", "3|Mars", "4|Jupiter",
                "11|Saturn", "12|Uranus", "13|Neptune", "14|Earth"
            ),
            setupInstructions = "1. Open your Nexora Receiver screen on a volunteer-consented tablet or browser.\n2. Confirm Pairing status is Connected.\n3. Review the 4-way swipe codes (Up=Mercury, Right=Venus, Down=Mars, Left=Jupiter).",
            performanceInstructions = "Invite a volunteer to name any planet aloud as part of the routine. Casually enter the matching swipe gesture on your phone. After the 2000ms confirmation pulse, invite the volunteer to tap Refresh on the stage receiver."
        ),
        MagicEffect(
            id = "lib_dictionary_demo",
            userId = userId,
            name = "Dictionary Demonstration",
            description = "Reveal the exact definition of a freely selected literary word using a dynamic template URL.",
            transmitterType = TransmitterType.TEMPLATE.name,
            receiverMode = ReceiverMode.WEB.name,
            initialContent = "Lexicon Reference Ready",
            templateUrl = "https://en.wiktionary.org/wiki/--value--",
            customImageUrl = "",
            matchingDelayMs = 2000L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 1L,
            listItems = listOf(
                "Serendipity|serendipity", "Ephemeral|ephemeral", "Labyrinth|labyrinth",
                "Equinox|equinox", "Solstice|solstice", "Mirage|mirage"
            ),
            gestureEntries = listOf(
                "11|serendipity", "12|ephemeral", "13|labyrinth", "14|equinox"
            ),
            setupInstructions = "1. Select the Dictionary Demonstration effect.\n2. Verify the Wiktionary template URL includes the --value-- placeholder.\n3. Enable Thump Monitor if working with a stage assistant.",
            performanceInstructions = "Have your volunteer choose any page and word from a book. Enter the word in the Template Transmitter (or receive it via Thump Monitor) and reveal the live dictionary entry."
        ),
        MagicEffect(
            id = "lib_city_prediction",
            userId = userId,
            name = "City Prediction",
            description = "Pinpoint a volunteer's dream travel destination directly on an interactive world map.",
            transmitterType = TransmitterType.LIST.name,
            receiverMode = ReceiverMode.MAPS.name,
            initialContent = "World Atlas Standby",
            templateUrl = "https://www.openstreetmap.org/search?query=--value--",
            customImageUrl = "",
            matchingDelayMs = 2000L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 2L,
            listItems = listOf(
                "Paris, France|Paris", "Tokyo, Japan|Tokyo", "London, UK|London",
                "New York, USA|New York", "Rome, Italy|Rome", "Sydney, Australia|Sydney",
                "Cairo, Egypt|Cairo", "Reykjavik, Iceland|Reykjavik", "Kyoto, Japan|Kyoto",
                "Rio de Janeiro|Rio de Janeiro"
            ),
            gestureEntries = listOf(
                "21|Paris", "22|Tokyo", "23|London", "24|New York"
            ),
            setupInstructions = "1. Set Receiver mode to MAPS.\n2. Optionally customize the 100-item city list with local venues or audience favorites.",
            performanceInstructions = "Ask the volunteer to visualize boarding a flight to any iconic city. Tap the destination in the searchable List Transmitter to queue the map reveal."
        ),
        MagicEffect(
            id = "lib_actor_prediction",
            userId = userId,
            name = "Actor Prediction",
            description = "Showcase a theatrical celebrity mentalism reveal with biography and filmography lookup.",
            transmitterType = TransmitterType.BASIC.name,
            receiverMode = ReceiverMode.WEB.name,
            initialContent = "Cinema Spotlight",
            templateUrl = "https://en.wikipedia.org/wiki/Special:Search?search=--value--",
            customImageUrl = "",
            matchingDelayMs = 2000L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 3L,
            listItems = listOf(
                "Audrey Hepburn|Audrey Hepburn", "Keanu Reeves|Keanu Reeves",
                "Meryl Streep|Meryl Streep", "Cillian Murphy|Cillian Murphy"
            ),
            gestureEntries = emptyList(),
            setupInstructions = "1. Open Basic Transmitter or enable One-Ahead mode to combine Actor + Film title.\n2. Confirm receiver display is connected.",
            performanceInstructions = "Invite the participant to think of a favorite screen legend. Type the name into the Basic Transmitter and deliver with haptic confirmation before the big reveal."
        ),
        MagicEffect(
            id = "lib_esp_symbol",
            userId = userId,
            name = "ESP Symbol Demonstration",
            description = "Classic Zener five-symbol mind-reading showcase using instant single-swipe coding.",
            transmitterType = TransmitterType.SWIPE.name,
            receiverMode = ReceiverMode.IMAGES.name,
            initialContent = "Focus on One Geometric Symbol",
            templateUrl = "https://commons.wikimedia.org/w/index.php?search=--value--+symbol&title=Special:MediaSearch&type=image",
            customImageUrl = "drawable://img_reveal_esp",
            matchingDelayMs = 1500L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 4L,
            listItems = listOf(
                "Circle (1)|Zener Circle", "Cross (2)|Zener Cross",
                "Waves (3)|Zener Waves", "Square (4)|Zener Square", "Star (11)|Zener Star"
            ),
            gestureEntries = listOf(
                "1|Circle", "2|Cross", "3|Waves", "4|Square", "11|Star"
            ),
            setupInstructions = "1. Use 1500ms matching delay for rapid close-up performance.\n2. Practice the 5 Zener gestures in Effects -> Gesture Practice Mode.",
            performanceInstructions = "Display five ESP cards (Circle, Cross, Waves, Square, Star). Once the participant locks in their mental image, execute the single swipe and reveal the matching symbol."
        ),
        MagicEffect(
            id = "lib_card_prediction",
            userId = userId,
            name = "Card Prediction",
            description = "Full 52-card deck plus Joker visual selection or 3-swipe directional suit+rank coding.",
            transmitterType = TransmitterType.CARDS.name,
            receiverMode = ReceiverMode.IMAGES.name,
            initialContent = "A Single Playing Card Awaits",
            templateUrl = "https://commons.wikimedia.org/w/index.php?search=--value--+playing+card&title=Special:MediaSearch&type=image",
            customImageUrl = "",
            matchingDelayMs = 2000L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 5L,
            listItems = listOf(
                "Ace of Spades|Ace of Spades", "Queen of Hearts|Queen of Hearts",
                "7 of Diamonds|7 of Diamonds", "King of Clubs|King of Clubs"
            ),
            gestureEntries = listOf(
                "111|Ace of Spades", "234|Queen of Hearts", "423|7 of Diamonds", "444|Joker"
            ),
            setupInstructions = "1. Launch the Cards Transmitter for tactile 1-tap selection across all 53 cards.\n2. Or switch to Swipe Transmitter with Card Coding enabled (Suit + Rank).",
            performanceInstructions = "Have a spectator name any playing card in a shuffled deck. Tap the card in the deck grid (or swipe its 3-gesture code) and reveal the prediction."
        ),
        MagicEffect(
            id = "lib_youtube_prediction",
            userId = userId,
            name = "YouTube Prediction",
            description = "Cue up any thought-of song, trailer, or viral performance video on the stage screen.",
            transmitterType = TransmitterType.BASIC.name,
            receiverMode = ReceiverMode.YOUTUBE.name,
            initialContent = "Media Stage Standby",
            templateUrl = "https://www.youtube.com/results?search_query=--value--",
            customImageUrl = "",
            matchingDelayMs = 2000L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 6L,
            listItems = listOf(
                "Bohemian Rhapsody|Bohemian Rhapsody Queen",
                "Moonlight Sonata|Beethoven Moonlight Sonata",
                "Clair de Lune|Debussy Clair de Lune"
            ),
            gestureEntries = listOf(
                "11|Bohemian Rhapsody", "12|Moonlight Sonata", "13|Clair de Lune"
            ),
            setupInstructions = "1. Receiver mode is set to YOUTUBE.\n2. Confirm audio playback volume on the presentation device if playing music reveals.",
            performanceInstructions = "Ask your volunteer to think of an unforgettable song. Transmit the title and open the YouTube receiver link to display the exact track."
        ),
        MagicEffect(
            id = "lib_image_prediction",
            userId = userId,
            name = "Image Prediction",
            description = "Remotely reveal a visual gallery photograph matching the volunteer's imagined object.",
            transmitterType = TransmitterType.LIST.name,
            receiverMode = ReceiverMode.IMAGES.name,
            initialContent = "Gallery Frame Ready",
            templateUrl = "https://commons.wikimedia.org/w/index.php?search=--value--&title=Special:MediaSearch&type=image",
            customImageUrl = "drawable://img_reveal_cosmos",
            matchingDelayMs = 2000L,
            stickyMode = false,
            builtIn = true,
            sortOrder = 7L,
            listItems = listOf(
                "Golden Compass|Antique Compass", "Vintage Pocket Watch|Pocket Watch",
                "Grand Piano|Grand Piano", "Lighthouse|Ocean Lighthouse",
                "Hot Air Balloon|Hot Air Balloon"
            ),
            gestureEntries = listOf("1|Compass", "2|Pocket Watch", "3|Grand Piano", "4|Lighthouse"),
            setupInstructions = "1. Toggle Sticky Mode OFF if you want the receiver to revert to the initial frame between guests.\n2. Toggle Sticky Mode ON to lock the reveal.",
            performanceInstructions = "Show a set of curated mental images or let the volunteer imagine an iconic object, then tap the matching visual in your List Transmitter."
        ),
        MagicEffect(
            id = "lib_custom_image_reveal",
            userId = userId,
            name = "Custom Image Reveal",
            description = "Swap custom stage artwork, photographs, or animated GIF reveals in real time via Web Album.",
            transmitterType = TransmitterType.LIST.name,
            receiverMode = ReceiverMode.ALBUM.name,
            initialContent = "Envelope Sealed",
            templateUrl = "",
            customImageUrl = "drawable://img_reveal_cosmos",
            matchingDelayMs = 2000L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 8L,
            listItems = listOf(
                "Reveal 1: Saturn Cosmos|0", "Reveal 2: Golden ESP Star|1",
                "Reveal 3: Nexora Stage Emblem|2"
            ),
            gestureEntries = listOf("1|0", "2|1", "3|2"),
            setupInstructions = "1. Open Effects -> Image & Web Album Studio to upload or add image/GIF URLs.\n2. Select your active album and choose Sticky ON or OFF.",
            performanceInstructions = "Present the closed digital envelope on the receiver. Swipe or tap the target album index to swap the artwork instantaneously."
        ),
        MagicEffect(
            id = "lib_number_prediction",
            userId = userId,
            name = "Number Prediction",
            description = "Encode any 2-digit or 3-digit secret number using Base-4 multi-gesture swipes (up to 64+ slots).",
            transmitterType = TransmitterType.SWIPE.name,
            receiverMode = ReceiverMode.WEB.name,
            initialContent = "Numeric Vault Locked",
            templateUrl = "https://en.wikipedia.org/wiki/--value--_(number)",
            customImageUrl = "",
            matchingDelayMs = 2200L,
            stickyMode = true,
            builtIn = true,
            sortOrder = 9L,
            listItems = listOf(
                "7|7", "13|13", "27|27", "37|37", "42|42", "73|73", "108|108"
            ),
            gestureEntries = listOf(
                "11|7", "12|13", "13|27", "14|37",
                "21|42", "22|56", "23|73", "24|88", "31|108"
            ),
            setupInstructions = "1. Review the Base-4 coding matrix in Effects -> Gesture Coding Studio.\n2. Adjust Matching Delay to 2200ms for comfortable multi-swipe sequences.",
            performanceInstructions = "Invite a participant to lock a lucky number in mind. Swipe the corresponding sequence discreetly, feel the confirmation pulse, and unlock the Numeric Vault reveal."
        )
    )

    fun defaultAlbums(userId: String): List<WebAlbum> = listOf(
        WebAlbum(
            id = "album_nexora_signature",
            userId = userId,
            title = "Nexora Signature Reveals",
            themeStyle = AlbumThemeStyle.OBSIDIAN_GOLD.name,
            imageEntries = listOf(
                "Saturn Cosmic Prediction|drawable://img_reveal_cosmos",
                "Burnished Gold ESP Star|drawable://img_reveal_esp",
                "Nexora Stage Constellation|drawable://img_nexora_hero"
            ),
            activeIndex = 0L,
            stickyMode = true
        )
    )
}
