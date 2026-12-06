package com.example

import com.example.model.AlbumEntry
import com.example.model.GestureEntry
import com.example.model.ListEntry
import com.example.model.ReceiverMode
import com.example.model.TransmitterType
import com.example.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun userProfileGeneratesUniqueReceiverAndTransmitterUrls() {
        val defaultProfile = UserProfile(userId = "uid_1", performerCode = "NX842K")
        assertEquals("", defaultProfile.receiverUrl)
        assertEquals("https://nexoramind.app/t/NX842K/SEND01", defaultProfile.transmitterEndpoint)

        val configuredProfile = defaultProfile.copy(customReceiverBaseUrl = "https://stage.nexora.web.app/")
        assertEquals("https://stage.nexora.web.app", configuredProfile.receiverUrl)
    }

    @Test
    fun wireCodecsAndSafeEnumFallbacksWorkReliably() {
        val listEntry = ListEntry.fromWire(ListEntry("Paris, France", "Paris").toWire())
        assertEquals("Paris, France", listEntry.label)
        assertEquals("Paris", listEntry.value)

        val gesture = GestureEntry.fromWire(GestureEntry("123", "Saturn").toWire())
        assertEquals("123", gesture.sequence)
        assertEquals("Saturn", gesture.value)

        val albumEntry = AlbumEntry.fromWire(AlbumEntry("ESP Star", "drawable://img_reveal_esp").toWire())
        assertEquals("ESP Star", albumEntry.caption)
        assertEquals("drawable://img_reveal_esp", albumEntry.imageUrl)

        assertEquals(TransmitterType.BASIC, TransmitterType.fromWire("UNKNOWN_LEGACY_VALUE"))
        assertEquals(ReceiverMode.WEB, ReceiverMode.fromWire("UNKNOWN_LEGACY_MODE"))
    }
}
