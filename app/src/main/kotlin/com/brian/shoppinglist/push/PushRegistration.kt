package com.brian.shoppinglist.push

import org.json.JSONException
import org.json.JSONObject

object PushRegistration {
    /**
     * Post the token only when signed in, the token is non-blank, and it is not
     * the one already accepted by the server.
     */
    fun shouldRegister(signedIn: Boolean, token: String?, registeredToken: String?): Boolean {
        if (!signedIn) return false
        val current = token?.trim().orEmpty()
        if (current.isEmpty()) return false
        return current != registeredToken
    }

    enum class HttpResult {
        StoreToken,
        ClearRegistered,
        Keep
    }

    /** 2xx with `{"ok":true}` stores the token. 401 drops it. Anything else retries later. */
    fun interpret(code: Int, body: String): HttpResult {
        if (code == 401) return HttpResult.ClearRegistered
        if (code !in 200..299) return HttpResult.Keep
        return try {
            if (JSONObject(body).optBoolean("ok", false)) HttpResult.StoreToken else HttpResult.Keep
        } catch (_: JSONException) {
            HttpResult.Keep
        }
    }
}
