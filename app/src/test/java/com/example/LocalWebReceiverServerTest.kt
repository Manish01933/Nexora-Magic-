package com.example

import com.example.server.LiveReceiverAlbumItem
import com.example.server.LiveReceiverSnapshot
import com.example.server.LocalWebReceiverServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

class LocalWebReceiverServerTest {

    private fun httpCall(urlStr: String, method: String = "GET"): Pair<Int, String> {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 3000
        conn.readTimeout = 3000
        if (method == "POST") {
            conn.doOutput = true
            conn.outputStream.use { it.write(ByteArray(0)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..399) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }

    @Test
    fun embeddedHttpReceiverServer_endToEndTwoDeviceProtocol() {
        val connectedEvents = CopyOnWriteArrayList<Pair<String, String?>>()
        val ackedEventIds = CopyOnWriteArrayList<String>()
        val remoteTransmits = CopyOnWriteArrayList<String>()

        val server = LocalWebReceiverServer(
            preferredPort = 0,
            assetProvider = { key -> if (key == "cosmos.jpg") byteArrayOf(1, 2, 3, 4) else null },
            onBrowserConnected = { sid, kw -> connectedEvents.add(sid to kw) },
            onDeliveryAcknowledged = { eid -> ackedEventIds.add(eid) },
            onRemoteTransmit = { value -> remoteTransmits.add(value) }
        )

        try {
            assertTrue("Server should start on ephemeral port", server.start())
            val port = server.state.value.port
            val base = "http://127.0.0.1:$port"

            val activeSnapshot = LiveReceiverSnapshot(
                sessionId = "sess_live_1",
                sessionCode = "NX-7711",
                pairingMode = "KEYWORD",
                status = "ACTIVE",
                receiverMode = "WEB",
                keywords = listOf("aurora", "nebula"),
                stickyMode = true,
                initialContent = "Stage Ready",
                currentImageUrl = "drawable://img_reveal_cosmos",
                albumTitle = "Cosmic Deck",
                albumIndex = 0,
                albumItems = listOf(LiveReceiverAlbumItem("Cosmos", "drawable://img_reveal_cosmos")),
                expiresAtEpochMs = System.currentTimeMillis() + 180_000L,
                performerCode = "NX842K"
            )
            server.updateSnapshot(activeSnapshot)

            // 1. Unauthorized session code is rejected with HTTP 403
            val (wrongCodeStatus, _) = httpCall("$base/r/WRONG-9999")
            assertEquals(403, wrongCodeStatus)

            // 2. Unpaired browser cannot read /api/state (HTTP 403)
            val (unpairedStateStatus, _) = httpCall("$base/api/state?code=NX-7711&clientId=intruder")
            assertEquals(403, unpairedStateStatus)

            // 3. Valid receiver URL serves mobile-first HTML5 consent & live receiver page
            val (pageStatus, pageHtml) = httpCall("$base/r/NX-7711")
            assertEquals(200, pageStatus)
            assertTrue(pageHtml.contains("Join Session NX-7711"))
            assertTrue(pageHtml.contains("Consent &amp; Connect"))

            // 4. Keyword Pairing rejects wrong keyword (403) and accepts authorized keyword (200)
            val (wrongKwStatus, _) = httpCall("$base/api/connect?code=NX-7711&clientId=phone_b&keyword=invalid", "POST")
            assertEquals(403, wrongKwStatus)

            val (pairStatus, pairBody) = httpCall("$base/api/connect?code=NX-7711&clientId=phone_b&keyword=aurora", "POST")
            assertEquals(200, pairStatus)
            assertTrue(pairBody.contains("\"ok\":true"))
            assertEquals(1, server.state.value.connectedBrowsers)
            assertEquals("sess_live_1" to "aurora", connectedEvents.first())

            // 5. Performer transmits "Mars" -> Phone B receives exact JSON + sends HTTP ACK
            server.updateSnapshot(
                activeSnapshot.copy(
                    status = "CONNECTED",
                    matchedKeyword = "aurora",
                    eventId = "ev_mars_01",
                    effectName = "Planet Prediction",
                    rawValue = "Mars",
                    renderedOutput = "https://en.wikipedia.org/wiki/Mars_(planet)"
                )
            )
            val (stateStatus, stateJson) = httpCall("$base/api/state?code=NX-7711&clientId=phone_b")
            assertEquals(200, stateStatus)
            assertTrue(stateJson.contains("\"rawValue\":\"Mars\""))
            assertTrue(stateJson.contains("\"renderedOutput\":\"https://en.wikipedia.org/wiki/Mars_(planet)\""))
            assertTrue(stateJson.contains("/assets/cosmos.jpg"))

            val (ackStatus, ackBody) = httpCall("$base/api/ack?code=NX-7711&clientId=phone_b&eventId=ev_mars_01", "POST")
            assertEquals(200, ackStatus)
            assertTrue(ackBody.contains("ev_mars_01"))
            assertEquals(listOf("ev_mars_01"), ackedEventIds)

            // 6. Bundled drawable asset endpoint serves image bytes
            val (assetStatus, _) = httpCall("$base/assets/cosmos.jpg")
            assertEquals(200, assetStatus)

            // 7. Disconnect -> Reconnect -> Expire transitions reflect over live HTTP
            server.updateSnapshot(activeSnapshot.copy(status = "DISCONNECTED"))
            val (_, discJson) = httpCall("$base/api/state?code=NX-7711&clientId=phone_b")
            assertTrue(discJson.contains("\"status\":\"DISCONNECTED\""))

            server.updateSnapshot(activeSnapshot.copy(status = "CONNECTED"))
            val (_, reconnJson) = httpCall("$base/api/state?code=NX-7711&clientId=phone_b")
            assertTrue(reconnJson.contains("\"status\":\"CONNECTED\""))

            // 8. Assistant Web Transmitter endpoint works for valid performer code & rejects invalid code
            val (badTxStatus, _) = httpCall("$base/t/WRONG/SEND01?value=Venus", "POST")
            assertEquals(403, badTxStatus)
            val (goodTxStatus, _) = httpCall("$base/t/NX842K/SEND01?value=Venus", "POST")
            assertEquals(200, goodTxStatus)
            assertEquals(listOf("Venus"), remoteTransmits)

            // 9. Expired session returns HTTP 410 Gone on /r/ and EXPIRED in /api/state
            server.updateSnapshot(activeSnapshot.copy(status = "EXPIRED"))
            val (_, expJson) = httpCall("$base/api/state?code=NX-7711&clientId=phone_b")
            assertTrue(expJson.contains("\"status\":\"EXPIRED\""))
            val (expiredPageStatus, _) = httpCall("$base/r/NX-7711")
            assertEquals(410, expiredPageStatus)
        } finally {
            server.release()
        }
    }
}
