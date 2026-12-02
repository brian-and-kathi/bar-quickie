package com.brian.shoppinglist.data

import org.json.JSONException
import org.json.JSONObject

enum class BarStatusKind {
    Open,
    Closed,
    Unavailable
}

object BarStatus {
    /**
     * Trust the boolean `open` only. Do not compare `openUntil` to the clock.
     * Any non-2xx, including 503, is unavailable — not closed.
     */
    fun interpret(code: Int, body: String): BarStatusKind {
        if (code !in 200..299) return BarStatusKind.Unavailable
        return try {
            val json = JSONObject(body)
            if (!json.has("open") || json.isNull("open")) return BarStatusKind.Unavailable
            if (json.getBoolean("open")) BarStatusKind.Open else BarStatusKind.Closed
        } catch (_: JSONException) {
            BarStatusKind.Unavailable
        }
    }
}
