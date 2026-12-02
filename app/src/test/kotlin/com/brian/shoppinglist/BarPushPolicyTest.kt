package com.brian.shoppinglist

import com.brian.shoppinglist.data.BarStatus
import com.brian.shoppinglist.data.BarStatusKind
import com.brian.shoppinglist.notify.BarQuickiePolicy
import com.brian.shoppinglist.notify.ShoppingSignal
import com.brian.shoppinglist.push.AutoClosePlan
import com.brian.shoppinglist.push.BarAutoClose
import com.brian.shoppinglist.push.BarPushPolicy
import com.brian.shoppinglist.push.PushMessage
import com.brian.shoppinglist.work.BarCloseWork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BarPushPolicyTest {
    private val openUntil = "2026-12-02T07:00:00.000Z"
    private val atOpen = Instant.parse(openUntil).toEpochMilli()

    @Test
    fun open_postsBarQuickieLinks_andSchedulesAutoClose() {
        val now = atOpen - 30L * 60L * 1000L
        val message = PushMessage.BarStatus(
            status = PushMessage.STATUS_OPEN,
            openUntil = openUntil,
            sentAt = "2026-12-02T01:00:00.000Z"
        )
        val effect = BarPushPolicy.effect(message, ShoppingSignal.NonEmpty, now)

        assertEquals(BarStatusKind.Open, effect.kind)
        assertEquals(openUntil, effect.openUntil)
        assertEquals(BarAutoClose.delayMillis(openUntil, now), effect.scheduleDelayMillis)
        assertEquals(30L * 60L * 1000L, effect.scheduleDelayMillis)
        assertEquals(
            BarQuickiePolicy.decide(BarStatusKind.Open, previousOpen = null, ShoppingSignal.NonEmpty),
            effect.decision
        )
        assertTrue(effect.decision.postBar)
        assertTrue(effect.decision.suppressShopping)
        assertFalse(effect.decision.postShopping)
        assertFalse(effect.decision.postSignIn)
        assertEquals(BarQuickiePolicy.COLLAPSED_TEXT, "The bar is open. The links are here.")
        assertEquals(8, BarQuickiePolicy.links.size)
        assertEquals("bar_auto_close", BarCloseWork.UNIQUE_NAME)
    }

    @Test
    fun open_suppressesSignInUntilTheBarCloses() {
        val now = atOpen - 60_000L
        val open = BarPushPolicy.effect(
            PushMessage.BarStatus(PushMessage.STATUS_OPEN, openUntil, ""),
            ShoppingSignal.NeedsSignIn,
            now
        )
        assertEquals(
            BarQuickiePolicy.decide(BarStatusKind.Open, previousOpen = true, ShoppingSignal.NeedsSignIn),
            open.decision
        )
        assertTrue(open.decision.postBar)
        assertFalse(open.decision.postSignIn)
        assertEquals(AutoClosePlan.Schedule(60_000L), BarAutoClose.plan(true, openUntil, now))

        val closed = BarPushPolicy.effect(
            PushMessage.BarStatus(PushMessage.STATUS_CLOSED, "", ""),
            ShoppingSignal.NeedsSignIn,
            now
        )
        assertEquals(BarPushPolicy.closed(ShoppingSignal.NeedsSignIn).decision, closed.decision)
        assertFalse(closed.decision.postBar)
        assertTrue(closed.decision.postSignIn)
        assertFalse(closed.decision.postShopping)
        assertNull(closed.scheduleDelayMillis)
    }

    @Test
    fun closed_postsShopping_andCancelsAutoClose() {
        val effect = BarPushPolicy.effect(
            PushMessage.BarStatus(PushMessage.STATUS_CLOSED, openUntil, "2026-12-02T07:00:00.000Z"),
            ShoppingSignal.NonEmpty,
            atOpen - 60_000L
        )
        assertEquals(BarStatusKind.Closed, effect.kind)
        assertEquals("", effect.openUntil)
        assertNull(effect.scheduleDelayMillis)
        assertEquals(
            BarQuickiePolicy.decide(BarStatusKind.Closed, previousOpen = true, ShoppingSignal.NonEmpty),
            effect.decision
        )
        assertFalse(effect.decision.postBar)
        assertFalse(effect.decision.suppressShopping)
        assertTrue(effect.decision.postShopping)
        assertFalse(effect.decision.postSignIn)
        assertEquals(effect.decision, BarPushPolicy.closed(ShoppingSignal.NonEmpty).decision)
    }

    @Test
    fun closedEmpty_clearsShopping() {
        val effect = BarPushPolicy.closed(ShoppingSignal.Empty)
        assertEquals(
            BarQuickiePolicy.decide(BarStatusKind.Closed, previousOpen = true, ShoppingSignal.Empty),
            effect.decision
        )
        assertFalse(effect.decision.postBar)
        assertFalse(effect.decision.postShopping)
        assertTrue(effect.decision.clearShopping)
        assertNull(effect.scheduleDelayMillis)
    }

    @Test
    fun openUntilAlreadyPassed_switchesToClosedShopping() {
        val effect = BarPushPolicy.effect(
            PushMessage.BarStatus(PushMessage.STATUS_OPEN, openUntil, ""),
            ShoppingSignal.NonEmpty,
            atOpen
        )
        assertEquals(BarStatusKind.Closed, effect.kind)
        assertEquals("", effect.openUntil)
        assertNull(effect.scheduleDelayMillis)
        assertTrue(effect.decision.postShopping)
        assertFalse(effect.decision.postBar)
        assertEquals(AutoClosePlan.CloseNow, BarAutoClose.plan(true, openUntil, atOpen))
        assertEquals(BarPushPolicy.closed(ShoppingSignal.NonEmpty).decision, effect.decision)
    }

    @Test
    fun openWithoutAParsableTime_staysOpenAndCancelsTheJob() {
        val effect = BarPushPolicy.effect(
            PushMessage.BarStatus(PushMessage.STATUS_OPEN, "", ""),
            ShoppingSignal.NonEmpty,
            atOpen
        )
        assertEquals(BarStatusKind.Open, effect.kind)
        assertEquals("", effect.openUntil)
        assertNull(effect.scheduleDelayMillis)
        assertTrue(effect.decision.postBar)
        assertFalse(effect.decision.postShopping)
        assertEquals(AutoClosePlan.Idle, BarAutoClose.plan(true, "", atOpen))
    }

    @Test
    fun statusOpenUntil_readsAStringAndDropsNull() {
        assertEquals(
            "2026-12-02T07:00:00.000Z",
            BarStatus.openUntil("""{"open":true,"openUntil":"2026-12-02T07:00:00.000Z","now":"x"}""")
        )
        assertEquals("", BarStatus.openUntil("""{"open":true,"openUntil":null}"""))
        assertEquals("", BarStatus.openUntil("""{"open":false}"""))
        assertEquals("", BarStatus.openUntil("not-json"))
        assertEquals(BarStatusKind.Open, BarStatus.interpret(200, """{"open":true,"openUntil":"2000-01-01T00:00:00Z"}"""))
    }
}
