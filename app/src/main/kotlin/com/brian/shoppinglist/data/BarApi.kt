package com.brian.shoppinglist.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RawHttp(
    val code: Int,
    val body: String,
    val setCookies: List<String>
)

class BarApi {
    fun login(pin: String, cookies: SessionCookies): RawHttp {
        val body = JSONObject().put("pin", pin).toString()
        return send("POST", "/api/admin/login", cookies, body)
    }

    fun getShopping(cookies: SessionCookies): RawHttp =
        send("GET", "/api/admin/shopping", cookies, null)

    /** Public open/closed. No admin cookie. */
    fun getBarStatus(): RawHttp =
        send("GET", "/api/bar/status", SessionCookies(), null)

    fun postShopping(cookies: SessionCookies, json: String): RawHttp =
        send("POST", "/api/admin/shopping", cookies, json)

    fun registerPushToken(cookies: SessionCookies, token: String): RawHttp {
        val request = registerPushTokenRequest(token)
        return send(request.method, request.path, cookies, request.body)
    }

    fun deletePushToken(cookies: SessionCookies, token: String): RawHttp {
        val request = deletePushTokenRequest(token)
        return send(request.method, request.path, cookies, request.body)
    }

    private fun send(
        method: String,
        path: String,
        cookies: SessionCookies,
        body: String?
    ): RawHttp {
        val connection = (URL(ORIGIN + path).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            cookies.header()?.let { connection.setRequestProperty("Cookie", it) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { stream ->
                    stream.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return RawHttp(code, text, setCookieHeaders(connection))
        } finally {
            connection.disconnect()
        }
    }

    private fun setCookieHeaders(connection: HttpURLConnection): List<String> {
        val headers = ArrayList<String>()
        var index = 0
        while (index < 64) {
            val key = connection.getHeaderFieldKey(index)
            if (key == null && index > 0) break
            if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                connection.getHeaderField(index)?.let { headers.add(it) }
            }
            index++
        }
        return headers
    }

    companion object {
        const val ORIGIN = "https://speakeasy.brianandkathi.com"
        const val USER_AGENT = "ShoppingList/1.0.0"
        const val PUSH_TOKENS_PATH = "/api/admin/push-tokens"
        const val PLATFORM_ANDROID = "android"

        fun registerPushTokenRequest(token: String): PushTokenRequest =
            PushTokenRequest(
                method = "POST",
                path = PUSH_TOKENS_PATH,
                body = JSONObject()
                    .put("token", token)
                    .put("platform", PLATFORM_ANDROID)
                    .toString()
            )

        fun deletePushTokenRequest(token: String): PushTokenRequest =
            PushTokenRequest(
                method = "DELETE",
                path = PUSH_TOKENS_PATH,
                body = JSONObject().put("token", token).toString()
            )
    }
}

data class PushTokenRequest(
    val method: String,
    val path: String,
    val body: String
)
