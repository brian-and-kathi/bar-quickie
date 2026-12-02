package com.brian.shoppinglist

import com.brian.shoppinglist.data.BarApi
import com.brian.shoppinglist.push.PushRegistration
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushRegistrationTest {
    @Test
    fun registersOnlyANewTokenWhileSignedIn() {
        assertFalse(PushRegistration.shouldRegister(signedIn = false, token = "abc", registeredToken = null))
        assertFalse(PushRegistration.shouldRegister(signedIn = true, token = null, registeredToken = null))
        assertFalse(PushRegistration.shouldRegister(signedIn = true, token = "   ", registeredToken = null))
        assertTrue(PushRegistration.shouldRegister(signedIn = true, token = "abc", registeredToken = null))
        assertTrue(PushRegistration.shouldRegister(signedIn = true, token = "abc", registeredToken = ""))
        assertFalse(PushRegistration.shouldRegister(signedIn = true, token = "abc", registeredToken = "abc"))
        assertTrue(PushRegistration.shouldRegister(signedIn = true, token = "  abc  ", registeredToken = "old"))
        assertFalse(PushRegistration.shouldRegister(signedIn = true, token = "  abc  ", registeredToken = "abc"))
        assertTrue(PushRegistration.shouldRegister(signedIn = true, token = "next", registeredToken = "abc"))
    }

    @Test
    fun httpResult_storesOnOk_clearsOn401_andRetriesOtherwise() {
        assertEquals(
            PushRegistration.HttpResult.StoreToken,
            PushRegistration.interpret(200, """{"ok":true}""")
        )
        assertEquals(
            PushRegistration.HttpResult.Keep,
            PushRegistration.interpret(200, """{"ok":false}""")
        )
        assertEquals(PushRegistration.HttpResult.Keep, PushRegistration.interpret(200, ""))
        assertEquals(PushRegistration.HttpResult.Keep, PushRegistration.interpret(200, "not-json"))
        assertEquals(
            PushRegistration.HttpResult.Keep,
            PushRegistration.interpret(500, """{"ok":true}""")
        )
        assertEquals(
            PushRegistration.HttpResult.Keep,
            PushRegistration.interpret(429, """{"error":"locked","retryAfter":30}""")
        )
        assertEquals(
            PushRegistration.HttpResult.ClearRegistered,
            PushRegistration.interpret(401, """{"error":"wrong"}""")
        )
    }

    @Test
    fun pushTokenRequests_postAndDeleteTheToken() {
        val register = BarApi.registerPushTokenRequest("device-token")
        assertEquals("POST", register.method)
        assertEquals("/api/admin/push-tokens", register.path)
        val registerJson = JSONObject(register.body)
        assertEquals("device-token", registerJson.getString("token"))
        assertEquals("android", registerJson.getString("platform"))
        assertEquals(2, registerJson.length())

        val quoted = BarApi.registerPushTokenRequest("a\"b\\c")
        assertEquals("a\"b\\c", JSONObject(quoted.body).getString("token"))
        assertEquals(BarApi.PLATFORM_ANDROID, JSONObject(quoted.body).getString("platform"))

        val delete = BarApi.deletePushTokenRequest("device-token")
        assertEquals("DELETE", delete.method)
        assertEquals(BarApi.PUSH_TOKENS_PATH, delete.path)
        val deleteJson = JSONObject(delete.body)
        assertEquals("device-token", deleteJson.getString("token"))
        assertEquals(1, deleteJson.length())
        assertFalse(deleteJson.has("platform"))
    }
}
