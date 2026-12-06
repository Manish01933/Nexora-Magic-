package com.example

import com.example.billing.BackendPurchaseVerifier
import com.example.billing.NexoraBillingController
import com.example.billing.PlayBillingProductCatalog
import com.example.billing.PurchaseVerificationRequest
import com.example.billing.PurchaseVerificationResult
import com.example.billing.SubscriptionEntitlementResolver
import com.example.billing.VerifiedSubscriptionEntitlement
import com.example.data.GuestLocalNexoraDataSource
import com.example.domain.GestureCodingEngine
import com.example.domain.PerformanceEffectLibrary
import com.example.domain.TransmissionRenderer
import com.example.model.DeliveryStatus
import com.example.model.GestureEntry
import com.example.model.ListEntry
import com.example.model.PlanTier
import com.example.model.ReceiverMode
import com.example.model.SessionStatus
import com.example.model.SwipeDirection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoraEngineTest {

    @Test
    fun allFiveTransmitters_transformActualInputsToExpectedOutputs() {
        // 1. BASIC Transmitter (text, numbers, direct URL)
        assertEquals(
            "https://en.wikipedia.org/wiki/Special:Search?search=42",
            TransmissionRenderer.renderForReceiver(ReceiverMode.WEB, "42")
        )
        assertEquals(
            "https://nexoramind.app/stage/reveal",
            TransmissionRenderer.renderForReceiver(ReceiverMode.WEB, "https://nexoramind.app/stage/reveal")
        )

        // 2. SWIPE Transmitter (directional sequence -> mapped value -> receiver output)
        val swipeSeq = GestureCodingEngine.directionsToCode(listOf(SwipeDirection.UP, SwipeDirection.RIGHT))
        assertEquals("12", swipeSeq)
        val swipeVal = GestureCodingEngine.resolveGesture(swipeSeq, listOf(GestureEntry("12", "Neptune")))
        assertEquals("Neptune", swipeVal)
        assertEquals(
            "https://en.wikipedia.org/wiki/Special:Search?search=Neptune",
            TransmissionRenderer.renderForReceiver(ReceiverMode.WEB, swipeVal!!)
        )

        // 3. LIST Transmitter (wire format label|value -> Maps receiver output)
        val listEntry = ListEntry.fromWire("Tokyo|Tokyo, Japan")
        assertEquals("Tokyo", listEntry.label)
        assertEquals("Tokyo, Japan", listEntry.value)
        assertEquals(
            "https://www.openstreetmap.org/search?query=Tokyo%2C+Japan",
            TransmissionRenderer.renderForReceiver(ReceiverMode.MAPS, listEntry.value)
        )

        // 4. CARDS Transmitter (52 cards + Joker, card gesture code -> Card value)
        val deckWithJoker = GestureCodingEngine.fullCardDeck(includeJoker = true)
        assertEquals(53, deckWithJoker.size)
        val cardVal = GestureCodingEngine.resolveGesture("111", emptyList(), enableCardCoding = true)
        assertEquals("Ace of Spades", cardVal)
        assertEquals(
            "https://en.wikipedia.org/wiki/Special:Search?search=Ace+of+Spades",
            TransmissionRenderer.renderForReceiver(ReceiverMode.WEB, cardVal!!)
        )

        // 5. TEMPLATE Transmitter (--value-- dynamic placeholder)
        val templateOut = TransmissionRenderer.renderForReceiver(
            mode = ReceiverMode.WEB,
            rawValue = "Frozen Venus",
            templateUrl = "https://example.com/search?q=--value--"
        )
        assertEquals("https://example.com/search?q=Frozen%20Venus", templateOut)
    }

    @Test
    fun gestureCoding_fourDirectionsAndBase4Sequences() {
        val code = GestureCodingEngine.directionsToCode(
            listOf(SwipeDirection.UP, SwipeDirection.RIGHT, SwipeDirection.DOWN, SwipeDirection.LEFT)
        )
        assertEquals("1234", code)
        assertEquals("↑ → ↓ ←", GestureCodingEngine.codeToArrows(code))

        // Base-4 2-gesture bounds (0..15)
        assertEquals(0, GestureCodingEngine.decodeBase4Index("11"))
        assertEquals(15, GestureCodingEngine.decodeBase4Index("44"))

        // Base-4 3-gesture combinations (64 total: 111..444)
        val all64 = GestureCodingEngine.allThreeGestureCodes()
        assertEquals(64, all64.size)
        assertEquals("111", all64.first())
        assertEquals("444", all64.last())
        assertEquals(0, GestureCodingEngine.decodeBase4Index("111"))
        assertEquals(63, GestureCodingEngine.decodeBase4Index("444"))
    }

    @Test
    fun cardDeck_has52CardsPlusOptionalJokerAndDirectionalCodes() {
        val deckWithJoker = GestureCodingEngine.fullCardDeck(includeJoker = true)
        val deckWithoutJoker = GestureCodingEngine.fullCardDeck(includeJoker = false)
        assertEquals(53, deckWithJoker.size)
        assertEquals(52, deckWithoutJoker.size)

        assertEquals(
            "Ace of Spades",
            GestureCodingEngine.resolveGesture("111", emptyList(), enableCardCoding = true)
        )
        assertEquals(
            "Joker",
            GestureCodingEngine.resolveGesture("444", emptyList(), enableCardCoding = true)
        )
    }

    @Test
    fun gestureCoding_prioritizesCustomEffectMappings() {
        val custom = listOf(GestureEntry("12", "Custom Venus"))
        assertEquals("Custom Venus", GestureCodingEngine.resolveGesture("12", custom))
    }

    @Test
    fun templateTransmitter_replacesPlaceholderAndEncodesUrls() {
        val rendered = TransmissionRenderer.applyTemplate(
            "https://example.com/search?q=--value--",
            "Frozen Venus"
        )
        assertEquals("https://example.com/search?q=Frozen%20Venus", rendered)

        val plainText = TransmissionRenderer.applyTemplate("Reveal: --value--!", "Saturn")
        assertEquals("Reveal: Saturn!", plainText)
    }

    @Test
    fun receiverModes_generateLegitimateExternalLinks() {
        assertTrue(TransmissionRenderer.renderForReceiver(ReceiverMode.WEB, "Venus").startsWith("https://en.wikipedia.org"))
        assertTrue(TransmissionRenderer.renderForReceiver(ReceiverMode.MAPS, "Paris").startsWith("https://www.openstreetmap.org"))
        assertTrue(TransmissionRenderer.renderForReceiver(ReceiverMode.YOUTUBE, "Moonlight").startsWith("https://www.youtube.com"))
        assertTrue(TransmissionRenderer.renderForReceiver(ReceiverMode.IMAGES, "Star").startsWith("https://commons.wikimedia.org"))
    }

    @Test
    fun oneAheadEngine_combinesAndSeparatesProperly() {
        val combined = TransmissionRenderer.formatOneAheadOutput(
            buffer = listOf("Frozen", "Venus"),
            combinedMode = true,
            separator = " "
        )
        assertEquals("Frozen Venus", combined)

        val individual = TransmissionRenderer.formatOneAheadOutput(
            buffer = listOf("Frozen", "Venus"),
            combinedMode = false,
            separator = " "
        )
        assertEquals("Venus", individual)
    }

    @Test
    fun keywordPairing_detectsCollisionsSuggestsAlternativesAndChecksExpiry() {
        val (takenAvail, suggestions) = TransmissionRenderer.checkKeywordAvailability(
            candidate = "aurora",
            activeKeywordsInOtherSessions = setOf("aurora", "nebula")
        )
        assertFalse(takenAvail)
        assertTrue(suggestions.isNotEmpty())
        assertFalse(suggestions.contains("aurora"))

        val (freeAvail, emptySuggestions) = TransmissionRenderer.checkKeywordAvailability(
            candidate = "solstice",
            activeKeywordsInOtherSessions = setOf("aurora")
        )
        assertTrue(freeAvail)
        assertTrue(emptySuggestions.isEmpty())

        assertTrue(TransmissionRenderer.isSessionExpired(expiresAtEpochMs = 1000L, nowEpochMs = 2000L))
        assertFalse(TransmissionRenderer.isSessionExpired(expiresAtEpochMs = 5000L, nowEpochMs = 2000L))
    }

    @Test
    fun effectLibrary_containsAllTenNamedRoutinesAndJsonRoundtripWorks() {
        val library = PerformanceEffectLibrary.defaultEffects("user_test")
        assertEquals(10, library.size)
        val expectedNames = listOf(
            "Planet Prediction",
            "Dictionary Demonstration",
            "City Prediction",
            "Actor Prediction",
            "ESP Symbol Demonstration",
            "Card Prediction",
            "YouTube Prediction",
            "Image Prediction",
            "Custom Image Reveal",
            "Number Prediction"
        )
        assertEquals(expectedNames, library.map { it.name })
        library.forEach { eff ->
            assertTrue(eff.setupInstructions.isNotBlank())
            assertTrue(eff.performanceInstructions.isNotBlank())
        }

        val json = TransmissionRenderer.exportEffectsToJson(library.take(2))
        val imported = TransmissionRenderer.importEffectsFromJson(json, "user_test").getOrNull()
        assertNotNull(imported)
        assertEquals(2, imported!!.size)
        assertEquals("Planet Prediction", imported[0].name)
    }

    @Test
    fun playBillingArchitecture_catalogEntitlementsAndRestorePurchases() = runBlocking {
        // Product catalog SKUs
        assertEquals(4, PlayBillingProductCatalog.products.size)
        assertEquals(
            "nexora_pro_yearly",
            PlayBillingProductCatalog.findSpec(PlanTier.PRO, yearly = true)?.productId
        )
        assertEquals(
            PlanTier.PREMIUM,
            PlayBillingProductCatalog.tierForProductId("nexora_premium_monthly")
        )

        val now = 1_700_000_000_000L
        val entitlements = listOf(
            // Expired Premium should be ignored
            VerifiedSubscriptionEntitlement(
                productId = PlayBillingProductCatalog.SUB_PREMIUM_MONTHLY,
                tier = PlanTier.PREMIUM,
                active = true,
                autoRenewing = false,
                expiryTimeEpochMs = now - 10_000L,
                acknowledged = true
            ),
            // Unacknowledged Pro should be ignored until server acknowledges
            VerifiedSubscriptionEntitlement(
                productId = PlayBillingProductCatalog.SUB_PRO_MONTHLY,
                tier = PlanTier.PRO,
                active = true,
                autoRenewing = true,
                expiryTimeEpochMs = now + 100_000L,
                acknowledged = false
            ),
            // Valid acknowledged Pro
            VerifiedSubscriptionEntitlement(
                productId = PlayBillingProductCatalog.SUB_PRO_YEARLY,
                tier = PlanTier.PRO,
                active = true,
                autoRenewing = true,
                expiryTimeEpochMs = now + 86_400_000L,
                acknowledged = true
            )
        )
        assertEquals(PlanTier.PRO, SubscriptionEntitlementResolver.resolveActiveTier(entitlements, now))
        assertTrue(SubscriptionEntitlementResolver.isFeatureAllowed(PlanTier.PRO, PlanTier.PRO))
        assertFalse(SubscriptionEntitlementResolver.isFeatureAllowed(PlanTier.PRO, PlanTier.PREMIUM))

        // Default unconfigured verifier truthfully reports PendingBackendConfiguration
        val unconfiguredController = NexoraBillingController()
        val pendingResult = unconfiguredController.requestSubscriptionPurchase(
            userId = "uid_1",
            packageName = "com.aistudio.nexoramind.kxvqmr",
            tier = PlanTier.PRO,
            yearly = true
        )
        assertTrue(pendingResult is PurchaseVerificationResult.PendingBackendConfiguration)
        assertFalse(unconfiguredController.state.value.playBillingConfigured)

        // Verified backend stub validates purchase + restore flow
        val fakeVerifier = object : BackendPurchaseVerifier {
            private val stored = mutableListOf<VerifiedSubscriptionEntitlement>()
            override suspend fun verifySubscription(request: PurchaseVerificationRequest): PurchaseVerificationResult {
                val ent = VerifiedSubscriptionEntitlement(
                    productId = request.productId,
                    tier = PlayBillingProductCatalog.tierForProductId(request.productId),
                    active = true,
                    autoRenewing = true,
                    expiryTimeEpochMs = System.currentTimeMillis() + 3_600_000L,
                    acknowledged = true
                )
                stored.add(ent)
                return PurchaseVerificationResult.Verified(ent)
            }

            override suspend fun fetchServerEntitlements(userId: String): List<VerifiedSubscriptionEntitlement> = stored.toList()
        }

        val liveController = NexoraBillingController(fakeVerifier)
        val verified = liveController.requestSubscriptionPurchase(
            userId = "uid_1",
            packageName = "com.aistudio.nexoramind.kxvqmr",
            tier = PlanTier.PREMIUM,
            yearly = true
        )
        assertTrue(verified is PurchaseVerificationResult.Verified)
        assertEquals(PlanTier.PREMIUM, liveController.state.value.activeTier)
        assertTrue(liveController.state.value.playBillingConfigured)

        val restored = liveController.restorePurchases("uid_1")
        assertEquals(PlanTier.PREMIUM, restored)
        assertEquals(1, liveController.state.value.lastRestoredCount)
    }

    @Test
    fun guestModeLocalDataSource_seedsWorkspaceTransmitsAndEnforcesExpiry() = runBlocking {
        val guestStore = GuestLocalNexoraDataSource()
        val uid = "guest_local_session"

        assertTrue(guestStore.ensureProfileAndSeedLibrary(uid, "Guest Performer", null).isSuccess)

        val profile = guestStore.observeProfile(uid).first()
        assertNotNull(profile)
        assertEquals("Guest Performer", profile!!.displayName)
        assertEquals(10, guestStore.observeEffects(uid).first().size)
        assertEquals(1, guestStore.observeAlbums(uid).first().size)

        val sessions = guestStore.observeSessions(uid).first()
        assertEquals(1, sessions.size)
        val sessionId = sessions.first().id

        val txId = guestStore.recordTransmission(
            userId = uid,
            sessionId = sessionId,
            effectName = "Planet Prediction",
            transmitterType = "SWIPE",
            receiverMode = ReceiverMode.WEB,
            rawValue = "Mars",
            renderedOutput = "https://en.wikipedia.org/wiki/Mars_(planet)",
            gestureSequence = "3"
        ).getOrThrow()

        assertTrue(guestStore.updateTransmissionStatus(uid, txId, DeliveryStatus.ACKNOWLEDGED).isSuccess)
        val events = guestStore.observeTransmissions(uid).first()
        assertEquals(1, events.size)
        assertEquals("Mars", events.first().rawValue)
        assertEquals(DeliveryStatus.ACKNOWLEDGED.name, events.first().deliveryStatus)

        // Expire session and verify further mutation is blocked
        assertTrue(guestStore.updateSessionFields(uid, sessionId, mapOf("status" to SessionStatus.EXPIRED.name)).isSuccess)
        assertTrue(guestStore.updateSessionFields(uid, sessionId, mapOf("status" to SessionStatus.CONNECTED.name)).isFailure)
    }

    @Test
    fun parityAudit_hundredItemList_fiftyThreeUniqueCards_andAllReceiverModes() = runBlocking {
        // 1. Custom List with 100 items round-trip & storage
        val guestStore = GuestLocalNexoraDataSource()
        val uid = "audit_user"
        guestStore.ensureProfileAndSeedLibrary(uid, "Audit Performer", null)
        val hundredItems = (1..100).map { idx -> ListEntry("Item $idx", "Payload_$idx").toWire() }
        val baseEffect = guestStore.observeEffects(uid).first().first()
        val savedId = guestStore.saveEffect(uid, baseEffect.copy(id = "", name = "100-Item List Test", listItems = hundredItems)).getOrThrow()
        val persisted = guestStore.observeEffects(uid).first().first { it.id == savedId }
        assertEquals(100, persisted.parsedListItems().size)
        assertEquals("Payload_1", persisted.parsedListItems().first().value)
        assertEquals("Payload_100", persisted.parsedListItems().last().value)

        // 2. Complete 52-card deck + Joker uniqueness & 3-gesture card code resolution
        val fullDeck = GestureCodingEngine.fullCardDeck(includeJoker = true)
        assertEquals(53, fullDeck.size)
        assertEquals(53, fullDeck.map { it.id }.toSet().size)
        assertEquals(53, fullDeck.map { it.displayName }.toSet().size)
        assertEquals(53, fullDeck.map { it.gestureCode }.toSet().size)
        fullDeck.forEach { card ->
            val resolved = GestureCodingEngine.resolveGesture(card.gestureCode, emptyList(), enableCardCoding = true)
            assertEquals("Card code ${card.gestureCode} should resolve to ${card.displayName}", card.displayName, resolved)
        }

        // 3. All Receiver Modes produce legitimate external provider URLs (no third-party impersonation)
        assertEquals("https://en.wikipedia.org/wiki/Special:Search?search=Aurora", TransmissionRenderer.renderForReceiver(ReceiverMode.WEB, "Aurora"))
        assertEquals("https://commons.wikimedia.org/w/index.php?search=Aurora&title=Special:MediaSearch&type=image", TransmissionRenderer.renderForReceiver(ReceiverMode.IMAGES, "Aurora"))
        assertEquals("https://www.openstreetmap.org/search?query=Aurora", TransmissionRenderer.renderForReceiver(ReceiverMode.MAPS, "Aurora"))
        assertEquals("https://www.youtube.com/results?search_query=Aurora", TransmissionRenderer.renderForReceiver(ReceiverMode.YOUTUBE, "Aurora"))
        assertEquals("https://vimeo.com/search?q=Aurora", TransmissionRenderer.renderForReceiver(ReceiverMode.VIDEO, "Aurora"))
        assertEquals("https://www.youtube.com/results?search_query=Aurora+video", TransmissionRenderer.renderForReceiver(ReceiverMode.VIDEOS, "Aurora"))
        assertEquals("Aurora", TransmissionRenderer.renderForReceiver(ReceiverMode.ALBUM, "Aurora"))

        // 4. Five independent transmitter recordings produce exactly 5 distinct events (no missing/duplicate events)
        val sessionId = guestStore.observeSessions(uid).first().first().id
        val inputs = listOf(
            Triple("BASIC", ReceiverMode.WEB, "42"),
            Triple("SWIPE", ReceiverMode.WEB, "Mars"),
            Triple("LIST", ReceiverMode.MAPS, "Payload_100"),
            Triple("CARDS", ReceiverMode.WEB, "Queen of Hearts"),
            Triple("TEMPLATE", ReceiverMode.WEB, "Serendipity")
        )
        inputs.forEach { (txType, rxMode, value) ->
            val rendered = if (txType == "TEMPLATE") {
                TransmissionRenderer.renderForReceiver(rxMode, value, "https://en.wiktionary.org/wiki/--value--")
            } else {
                TransmissionRenderer.renderForReceiver(rxMode, value)
            }
            guestStore.recordTransmission(uid, sessionId, "Audit $txType", txType, rxMode, value, rendered, "")
        }
        val history = guestStore.observeTransmissions(uid).first()
        assertEquals(5, history.size)
        assertEquals(5, history.map { it.id }.toSet().size)
        assertEquals(listOf("Serendipity", "Queen of Hearts", "Payload_100", "Mars", "42"), history.map { it.rawValue })
    }

    @Test
    fun cloudStageRelay_generatesShortStageCodesAndCleanPathUrls() {
        val codeA = TransmissionRenderer.generateStageToken()
        val codeB = TransmissionRenderer.generateStageToken()
        assertTrue(TransmissionRenderer.isShortStageCode(codeA))
        assertTrue(TransmissionRenderer.isValidStageToken(codeA))
        assertTrue(TransmissionRenderer.isShortStageCode(codeB))
        assertEquals(4, codeA.length)
        assertTrue(codeA.all { it in 'a'..'z' || it in '0'..'9' })
        assertTrue(TransmissionRenderer.isValidStageToken("56n7"))
        assertFalse(TransmissionRenderer.isValidStageToken("56n"))
        assertFalse(TransmissionRenderer.isValidStageToken("st_short"))
        assertFalse(TransmissionRenderer.isValidStageToken("bad_code_format"))

        assertEquals(
            "https://nex.web.app",
            TransmissionRenderer.normalizeReceiverBaseUrl("  nex.web.app/  ")
        )
        assertEquals(
            "https://nex.web.app",
            TransmissionRenderer.normalizeReceiverBaseUrl("http://nex.web.app/")
        )
        assertEquals(
            "https://nex.web.app/56n7",
            TransmissionRenderer.buildCloudReceiverUrl("https://nex.web.app/", "56n7")
        )
        assertEquals(
            "",
            TransmissionRenderer.buildCloudReceiverUrl("", "56n7")
        )
    }
}
