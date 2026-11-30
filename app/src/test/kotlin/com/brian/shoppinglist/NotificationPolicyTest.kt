package com.brian.shoppinglist

import com.brian.shoppinglist.data.ShoppingItem
import com.brian.shoppinglist.notify.NotificationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPolicyTest {
    @Test
    fun emptyList_doesNotNotify() {
        val plan = NotificationPolicy.plan(emptyList())
        assertFalse(plan.show)
        assertEquals(0, plan.toBuyCount)
        assertFalse(plan.offerPurchased)
        assertEquals(0, plan.remainder)
        assertNull(plan.moreText)
    }

    @Test
    fun anyLine_notifies_andToBuyIgnoresDone() {
        val plan = NotificationPolicy.plan(
            listOf(
                item("1", "Lemons", done = false),
                item("2", "Gin", done = true),
                item("3", "Limes", done = false)
            )
        )
        assertTrue(plan.show)
        assertEquals(2, plan.toBuyCount)
        assertEquals("2 to buy, Lemons, Limes", plan.collapsedText)
        assertTrue(plan.offerPurchased)
        assertEquals(listOf("1", "3", "2"), plan.rows.map { it.id })
        assertFalse(plan.collapsedText.contains("Gin"))
    }

    @Test
    fun singleUnchecked_usesSingularCopy_andHidesPurchased() {
        val plan = NotificationPolicy.plan(listOf(item("1", "Lemons", done = false)))
        assertEquals(1, plan.toBuyCount)
        assertEquals("1 to buy, Lemons", plan.collapsedText)
        assertFalse(plan.offerPurchased)
    }

    @Test
    fun allDone_isReadyToMarkPurchased() {
        val plan = NotificationPolicy.plan(
            listOf(
                item("1", "Gin", done = true),
                item("2", "Tonic", done = true)
            )
        )
        assertTrue(plan.show)
        assertEquals(0, plan.toBuyCount)
        assertEquals(NotificationPolicy.READY_TO_MARK_PURCHASED, plan.collapsedText)
        assertTrue(plan.offerPurchased)
        assertEquals(listOf("1", "2"), plan.rows.map { it.id })
    }

    @Test
    fun rowsAreNotDoneFirstThenDone_cappedAtSix() {
        val items = listOf(
            item("a", "A", done = true),
            item("b", "B", done = false),
            item("c", "C", done = false),
            item("d", "D", done = true),
            item("e", "E", done = false),
            item("f", "F", done = false),
            item("i", "I", done = true),
            item("j", "J", done = true)
        )
        val plan = NotificationPolicy.plan(items)
        assertEquals(listOf("b", "c", "e", "f", "a", "d"), plan.rows.map { it.id })
        assertEquals(6, plan.rows.size)
        assertEquals(2, plan.remainder)
        assertEquals("2 more", plan.moreText)
        assertEquals(4, plan.toBuyCount)
        assertTrue(plan.offerPurchased)
        assertEquals("4 to buy, B, C, E, F", plan.collapsedText)
    }

    private fun item(id: String, label: String, done: Boolean) = ShoppingItem(
        id = id,
        label = label,
        done = done,
        doubleCheck = false
    )
}
