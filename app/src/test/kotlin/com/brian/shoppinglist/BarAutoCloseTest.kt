package com.brian.shoppinglist

import com.brian.shoppinglist.push.AutoClosePlan
import com.brian.shoppinglist.push.BarAutoClose
import com.brian.shoppinglist.push.BarStatusCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class BarAutoCloseTest {
    private val openUntil = "2026-12-02T07:00:00.000Z"
    private val atOpen = Instant.parse(openUntil).toEpochMilli()

    @Test
    fun delay_isTheGapUntilOpenUntil() {
        assertEquals(30L * 60L * 1000L, BarAutoClose.delayMillis(openUntil, atOpen - 30L * 60L * 1000L))
        assertEquals(1L, BarAutoClose.delayMillis(openUntil, atOpen - 1L))
        assertNull(BarAutoClose.delayMillis(openUntil, atOpen))
        assertNull(BarAutoClose.delayMillis(openUntil, atOpen + 1L))
    }

    @Test
    fun delay_acceptsOffsetsAndRejectsBlankOrGarbage() {
        val now = atOpen - 3_600_000L
        assertEquals(
            BarAutoClose.delayMillis(openUntil, now),
            BarAutoClose.delayMillis("2026-12-02T07:00:00.000+00:00", now)
        )
        assertEquals(
            BarAutoClose.delayMillis(openUntil, now),
            BarAutoClose.delayMillis("2026-12-02T02:00:00-05:00", now)
        )
        assertEquals(3_600_000L, BarAutoClose.delayMillis("2026-12-02T07:00:00Z", now))
        assertNull(BarAutoClose.delayMillis("", now))
        assertNull(BarAutoClose.delayMillis("   ", now))
        assertNull(BarAutoClose.delayMillis("tomorrow", now))
        assertNull(BarAutoClose.delayMillis("2026-12-02", now))
    }

    @Test
    fun plan_reschedulesFutureCloseAndClosesWhenTheTimeHasPassed() {
        assertEquals(AutoClosePlan.Schedule(60_000L), BarAutoClose.plan(true, openUntil, atOpen - 60_000L))
        assertEquals(AutoClosePlan.CloseNow, BarAutoClose.plan(true, openUntil, atOpen))
        assertEquals(AutoClosePlan.CloseNow, BarAutoClose.plan(true, openUntil, atOpen + 1L))
        assertEquals(AutoClosePlan.Idle, BarAutoClose.plan(false, openUntil, atOpen - 60_000L))
        assertEquals(AutoClosePlan.Idle, BarAutoClose.plan(true, "", atOpen))
        assertEquals(AutoClosePlan.Idle, BarAutoClose.plan(true, "not-a-time", atOpen))
    }

    @Test
    fun autoClose_matchesOnlyTheScheduledOpenPeriod() {
        assertTrue(BarAutoClose.shouldAutoClose(true, openUntil, openUntil))
        assertFalse(BarAutoClose.shouldAutoClose(true, openUntil, "2026-12-03T07:00:00.000Z"))
        assertFalse(BarAutoClose.shouldAutoClose(false, openUntil, openUntil))
        assertFalse(BarAutoClose.shouldAutoClose(true, "", openUntil))
        assertFalse(BarAutoClose.shouldAutoClose(true, openUntil, ""))
    }

    @Test
    fun openUntil_formatsInTheLocalZone() {
        val newYork = ZoneId.of("America/New_York")
        val losAngeles = ZoneId.of("America/Los_Angeles")
        assertEquals(
            "Open until 2:00 AM",
            BarStatusCopy.openDetail(openUntil, newYork, Locale.US)
        )
        assertEquals(
            "Open until 11:00 PM",
            BarStatusCopy.openDetail(openUntil, losAngeles, Locale.US)
        )
        assertEquals(BarStatusCopy.OPEN_FALLBACK, BarStatusCopy.openDetail("", newYork, Locale.US))
        assertEquals(BarStatusCopy.OPEN_FALLBACK, BarStatusCopy.openDetail("nope", newYork, Locale.US))
        assertEquals("Speakeasy is open", BarStatusCopy.OPEN_TITLE)
        assertEquals("Speakeasy is closed", BarStatusCopy.CLOSED_TITLE)
        assertEquals("The bar is closed.", BarStatusCopy.CLOSED_DETAIL)
    }
}
