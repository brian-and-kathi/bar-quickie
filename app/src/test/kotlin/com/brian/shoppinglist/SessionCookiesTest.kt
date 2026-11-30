package com.brian.shoppinglist

import com.brian.shoppinglist.data.SessionCookies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionCookiesTest {
    @Test
    fun formatsCookieHeaderFromStoredValues() {
        assertEquals(
            "mx_admin=admin-1; mx_device=device-2",
            SessionCookies(admin = "admin-1", device = "device-2").header()
        )
        assertEquals(
            "mx_admin=admin-1",
            SessionCookies(admin = "admin-1", device = null).header()
        )
        assertEquals(
            "mx_device=device-2",
            SessionCookies(admin = null, device = "device-2").header()
        )
        assertNull(SessionCookies(admin = null, device = null).header())
    }

    @Test
    fun parsesSetCookieAndIgnoresOtherCookies() {
        val merged = SessionCookies(admin = null, device = "device-1").applySetCookies(
            listOf(
                "theme=dark; Path=/",
                "mx_admin=admin-1; Path=/; HttpOnly; Secure",
                "mx_device=device-2; Path=/"
            )
        )
        assertEquals("admin-1", merged.admin)
        assertEquals("device-2", merged.device)
        assertEquals("mx_admin=admin-1; mx_device=device-2", merged.header())

        val untouched = merged.applySetCookies(listOf("session=xyz; Path=/; HttpOnly"))
        assertEquals("admin-1", untouched.admin)
        assertEquals("device-2", untouched.device)
    }
}
