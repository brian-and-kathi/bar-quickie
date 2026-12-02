package com.brian.shoppinglist

import com.brian.shoppinglist.data.BarStatus
import com.brian.shoppinglist.data.BarStatusKind
import com.brian.shoppinglist.notify.BarQuickiePolicy
import com.brian.shoppinglist.notify.ShoppingSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarQuickiePolicyTest {
    @Test
    fun open_postsBar_andSuppressesShoppingAndSignIn() {
        val kind = BarStatus.interpret(
            200,
            """{"open":true,"openUntil":"2000-01-01T00:00:00Z","now":"2026-11-30T20:00:00Z"}"""
        )
        assertEquals(BarStatusKind.Open, kind)

        val list = BarQuickiePolicy.decide(kind, previousOpen = false, ShoppingSignal.NonEmpty)
        assertTrue(list.postBar)
        assertTrue(list.suppressShopping)
        assertFalse(list.postShopping)
        assertFalse(list.postSignIn)

        val signIn = BarQuickiePolicy.decide(kind, previousOpen = null, ShoppingSignal.NeedsSignIn)
        assertTrue(signIn.postBar)
        assertTrue(signIn.suppressShopping)
        assertFalse(signIn.postSignIn)
        assertFalse(signIn.postShopping)
    }

    @Test
    fun closed_nonEmpty_postsShoppingOnly() {
        val kind = BarStatus.interpret(
            200,
            """{"open":false,"openUntil":null,"now":"2026-11-30T20:00:00Z"}"""
        )
        assertEquals(BarStatusKind.Closed, kind)
        val decision = BarQuickiePolicy.decide(kind, previousOpen = true, ShoppingSignal.NonEmpty)
        assertFalse(decision.postBar)
        assertFalse(decision.suppressShopping)
        assertTrue(decision.postShopping)
        assertFalse(decision.postSignIn)
    }

    @Test
    fun closed_empty_postsNeitherOngoing() {
        val kind = BarStatus.interpret(200, """{"open":false,"openUntil":null,"now":"now"}""")
        val decision = BarQuickiePolicy.decide(kind, previousOpen = true, ShoppingSignal.Empty)
        assertFalse(decision.postBar)
        assertFalse(decision.postShopping)
        assertFalse(decision.postSignIn)
        assertTrue(decision.clearShopping)
        assertFalse(BarQuickiePolicy.showsForegroundLinks(false))
        assertFalse(BarQuickiePolicy.showsForegroundLinks(null))
    }

    @Test
    fun unavailable503_withNoPrior_doesNotPostBar() {
        val kind = BarStatus.interpret(503, """{"open":false}""")
        assertEquals(BarStatusKind.Unavailable, kind)
        val decision = BarQuickiePolicy.decide(kind, previousOpen = null, ShoppingSignal.NonEmpty)
        assertFalse(decision.postBar)
        assertFalse(decision.suppressShopping)
        assertTrue(decision.postShopping)
    }

    @Test
    fun unavailable503_afterClosed_leavesShoppingRules() {
        val kind = BarStatus.interpret(503, "")
        assertEquals(BarStatusKind.Unavailable, kind)
        val decision = BarQuickiePolicy.decide(kind, previousOpen = false, ShoppingSignal.NonEmpty)
        assertFalse(decision.postBar)
        assertFalse(decision.suppressShopping)
        assertTrue(decision.postShopping)
    }

    @Test
    fun unavailable503_afterOpen_keepsBarAndSuppressesShopping() {
        val kind = BarStatus.interpret(503, """{"open":false,"error":"unavailable"}""")
        assertEquals(BarStatusKind.Unavailable, kind)
        val list = BarQuickiePolicy.decide(kind, previousOpen = true, ShoppingSignal.NonEmpty)
        assertTrue(list.postBar)
        assertTrue(list.suppressShopping)
        assertFalse(list.postShopping)
        assertFalse(list.postSignIn)

        val signIn = BarQuickiePolicy.decide(kind, previousOpen = true, ShoppingSignal.NeedsSignIn)
        assertTrue(signIn.postBar)
        assertTrue(signIn.suppressShopping)
        assertFalse(signIn.postSignIn)
    }

    @Test
    fun eightLinks_inOrder() {
        assertEquals(
            listOf(
                "Guest menu" to "https://speakeasy.brianandkathi.com/menu",
                "Stock" to "https://speakeasy.brianandkathi.com/admin",
                "Recipes" to "https://speakeasy.brianandkathi.com/admin/recipes",
                "Specs" to "https://speakeasy.brianandkathi.com/admin/ingredients",
                "Bar" to "https://speakeasy.brianandkathi.com/admin/establishment",
                "Featured" to "https://speakeasy.brianandkathi.com/admin/featured",
                "Decanters" to "https://speakeasy.brianandkathi.com/admin/decanters",
                "Shopping list" to "https://speakeasy.brianandkathi.com/admin/shop"
            ),
            BarQuickiePolicy.links.map { it.label to it.url }
        )
        assertEquals(BarQuickiePolicy.COLLAPSED_TEXT, "The bar is open. The links are here.")
    }

    @Test
    fun storedOpen_keepsLinks_closedOrUnknown_keepsShadeEmpty() {
        assertTrue(BarQuickiePolicy.showsForegroundLinks(true))
        assertFalse(BarQuickiePolicy.showsForegroundLinks(false))
        assertFalse(BarQuickiePolicy.showsForegroundLinks(null))
    }
}
