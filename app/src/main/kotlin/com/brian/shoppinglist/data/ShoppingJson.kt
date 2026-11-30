package com.brian.shoppinglist.data

import org.json.JSONException
import org.json.JSONObject

sealed class ShoppingResponse {
    data class Ok(val items: List<ShoppingItem>) : ShoppingResponse()
    data class Err(val error: String, val retryAfterSeconds: Int?) : ShoppingResponse()
}

sealed class LoginParse {
    data object Ok : LoginParse()
    data class Err(val error: String, val retryAfterSeconds: Int?) : LoginParse()
}

fun parseShoppingResponse(body: String): ShoppingResponse {
    val json = JSONObject(body)
    if (json.has("items")) {
        val array = json.getJSONArray("items")
        val items = buildList {
            for (index in 0 until array.length()) {
                val row = array.getJSONObject(index)
                add(
                    ShoppingItem(
                        id = row.getString("id"),
                        label = row.getString("label"),
                        done = row.optBoolean("done", false),
                        doubleCheck = row.optBoolean("doubleCheck", false)
                    )
                )
            }
        }
        return ShoppingResponse.Ok(items)
    }
    if (json.has("error")) {
        return ShoppingResponse.Err(
            error = json.getString("error"),
            retryAfterSeconds = retryAfter(json)
        )
    }
    throw JSONException("Unrecognized shopping payload")
}

fun parseLoginResponse(body: String): LoginParse {
    val json = JSONObject(body)
    if (json.optBoolean("ok", false)) return LoginParse.Ok
    if (json.has("error")) {
        return LoginParse.Err(
            error = json.getString("error"),
            retryAfterSeconds = retryAfter(json)
        )
    }
    return LoginParse.Err(error = "unavailable", retryAfterSeconds = null)
}

private fun retryAfter(json: JSONObject): Int? {
    if (!json.has("retryAfter") || json.isNull("retryAfter")) return null
    return json.optInt("retryAfter")
}
