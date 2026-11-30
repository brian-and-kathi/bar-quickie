package com.brian.shoppinglist

import com.brian.shoppinglist.data.ShoppingResponse
import com.brian.shoppinglist.data.parseShoppingResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingJsonTest {
    @Test
    fun parsesItemsWithDoubleCheckAndAnErrorBody() {
        val ok = parseShoppingResponse(
            """
            {"items":[
              {"id":"u1","label":"Lemons","done":false,"doubleCheck":true},
              {"id":"u2","label":"Gin","done":true}
            ]}
            """.trimIndent()
        ) as ShoppingResponse.Ok

        assertEquals(2, ok.items.size)
        assertEquals("u1", ok.items[0].id)
        assertEquals("Lemons", ok.items[0].label)
        assertFalse(ok.items[0].done)
        assertTrue(ok.items[0].doubleCheck)
        assertEquals("u2", ok.items[1].id)
        assertTrue(ok.items[1].done)
        assertFalse(ok.items[1].doubleCheck)

        val err = parseShoppingResponse(
            """{"error":"That line is already gone."}"""
        ) as ShoppingResponse.Err
        assertEquals("That line is already gone.", err.error)
        assertNull(err.retryAfterSeconds)

        val locked = parseShoppingResponse(
            """{"error":"locked","retryAfter":42}"""
        ) as ShoppingResponse.Err
        assertEquals("locked", locked.error)
        assertEquals(42, locked.retryAfterSeconds)
    }
}
