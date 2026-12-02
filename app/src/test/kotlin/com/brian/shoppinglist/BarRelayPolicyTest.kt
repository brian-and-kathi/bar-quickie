package com.brian.shoppinglist

import com.brian.shoppinglist.relay.BarRelayPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarRelayPolicyTest {
    @Test
    fun noticeAlwaysRefreshes_andKindIsNotState() {
        val open = BarRelayPolicy.onRelayMessage(
            """{"type":"notice","kind":"open"}""",
            emptySet()
        )
        assertTrue(open.refresh)
        assertEquals(emptySet<Long>(), open.appliedVersions)

        val close = BarRelayPolicy.onRelayMessage(
            """{"type":"notice","kind":"close"}""",
            setOf(7L)
        )
        assertTrue(close.refresh)
        assertEquals(setOf(7L), close.appliedVersions)
    }

    @Test
    fun helloRefreshesOnlyWhenVersionWasNotApplied() {
        val first = BarRelayPolicy.onRelayMessage(
            """{"type":"hello","topic":"bar:status","version":3,"kind":"close"}""",
            emptySet()
        )
        assertTrue(first.refresh)
        assertEquals(setOf(3L), first.appliedVersions)

        val same = BarRelayPolicy.onRelayMessage(
            """{"type":"hello","version":3,"kind":"open"}""",
            first.appliedVersions
        )
        assertFalse(same.refresh)
        assertEquals(setOf(3L), same.appliedVersions)

        val next = BarRelayPolicy.onRelayMessage(
            """{"type":"hello","version":4,"kind":"open"}""",
            same.appliedVersions
        )
        assertTrue(next.refresh)
        assertEquals(setOf(3L, 4L), next.appliedVersions)
    }

    @Test
    fun junkIsIgnored() {
        val applied = setOf(1L)
        val junk = listOf(
            "",
            "ping",
            "pong",
            "not-json",
            "{}",
            """{"type":"hello"}""",
            """{"type":"hello","version":null}""",
            """{"type":"hello","version":"nope"}""",
            """{"type":"hello","version":true}""",
            """{"kind":"open"}""",
            """{"type":"publish","kind":"open"}""",
            """{"type":"Notice"}"""
        )
        for (message in junk) {
            val decision = BarRelayPolicy.onRelayMessage(message, applied)
            assertFalse(message, decision.refresh)
            assertEquals(message, applied, decision.appliedVersions)
        }
    }

    @Test
    fun downSocketAsksForThirtySecondRefresh() {
        assertEquals(30_000L, BarRelayPolicy.downRefreshDelayMs(socketUp = false))
        assertNull(BarRelayPolicy.downRefreshDelayMs(socketUp = true))
    }
}
