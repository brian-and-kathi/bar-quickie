package com.brian.shoppinglist

import com.brian.shoppinglist.push.PushMessage
import com.brian.shoppinglist.push.PushRoute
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
        assertEquals(PushRoute.ApplyBar, PushMessage.route(message))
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
        assertEquals(PushRoute.ApplyBar, PushMessage.route(message))
    }

    @Test
    fun shoppingUpdated_refreshesTheList() {
        val message = PushMessage.parse(
            mapOf(
                "type" to "shopping_updated",
                "sentAt" to "2026-12-02T03:00:00.000Z"
            )
        ) as PushMessage.ShoppingUpdated
        assertEquals("2026-12-02T03:00:00.000Z", message.sentAt)
        assertEquals(PushRoute.RefreshShopping, PushMessage.route(message))

        val bare = PushMessage.parse(mapOf("type" to "shopping_updated")) as PushMessage.ShoppingUpdated
        assertEquals("", bare.sentAt)
        assertEquals(PushRoute.RefreshShopping, PushMessage.route(bare))
    }

    @Test
    fun unknownOrIncompletePayloads_areIgnored() {
        val ignored = listOf(
            emptyMap(),
            mapOf("type" to "ping"),
            mapOf("type" to "bar_status", "status" to "Open", "openUntil" to "2026-12-02T07:00:00.000Z"),
            mapOf("type" to "bar_status"),
            mapOf("status" to "open")
        )
        for (payload in ignored) {
            val message = PushMessage.parse(payload)
            assertTrue(payload.toString(), message is PushMessage.Ignored)
            assertEquals(PushRoute.Ignore, PushMessage.route(message))
        }
    }
}
