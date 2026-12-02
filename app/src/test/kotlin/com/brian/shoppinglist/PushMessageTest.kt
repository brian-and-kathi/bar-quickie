package com.brian.shoppinglist

import com.brian.shoppinglist.push.PushMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PushMessageTest {
    @Test
    fun barOpen_parsesStatusTimes() {
        val message = PushMessage.parse(
            mapOf(
                "type" to "bar_status",
                "status" to "open",
                "openUntil" to "2026-12-02T07:00:00.000Z",
                "sentAt" to "2026-12-02T01:00:00.000Z"
            )
        ) as PushMessage.BarStatus

        assertEquals(PushMessage.STATUS_OPEN, message.status)
        assertEquals("2026-12-02T07:00:00.000Z", message.openUntil)
        assertEquals("2026-12-02T01:00:00.000Z", message.sentAt)
    }

    @Test
    fun barClosed_keepsEmptyOpenUntil() {
        val message = PushMessage.parse(
            mapOf(
                "type" to " bar_status ",
                "status" to "closed",
                "openUntil" to "",
                "sentAt" to "2026-12-02T07:00:00.000Z"
            )
        ) as PushMessage.BarStatus

        assertEquals(PushMessage.STATUS_CLOSED, message.status)
        assertEquals("", message.openUntil)
        assertEquals("2026-12-02T07:00:00.000Z", message.sentAt)
    }

    @Test
    fun shoppingUpdated_isCleanWithoutExtraFields() {
        val message = PushMessage.parse(
            mapOf(
                "type" to "shopping_updated",
                "sentAt" to "2026-12-02T03:00:00.000Z"
            )
        ) as PushMessage.ShoppingUpdated
        assertEquals("2026-12-02T03:00:00.000Z", message.sentAt)

        val bare = PushMessage.parse(mapOf("type" to "shopping_updated")) as PushMessage.ShoppingUpdated
        assertEquals("", bare.sentAt)
    }

    @Test
    fun unknownOrIncompletePayloads_areIgnored() {
        assertTrue(PushMessage.parse(emptyMap()) is PushMessage.Ignored)
        assertTrue(PushMessage.parse(mapOf("type" to "ping")) is PushMessage.Ignored)
        assertTrue(
            PushMessage.parse(
                mapOf("type" to "bar_status", "status" to "Open", "openUntil" to "2026-12-02T07:00:00.000Z")
            ) is PushMessage.Ignored
        )
        assertTrue(PushMessage.parse(mapOf("type" to "bar_status")) is PushMessage.Ignored)
        assertTrue(PushMessage.parse(mapOf("status" to "open")) is PushMessage.Ignored)
    }
}
