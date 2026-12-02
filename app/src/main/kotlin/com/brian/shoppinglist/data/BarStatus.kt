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
     * Trust the boolean `open` only. A past `openUntil` on this response stays open.
     * The local auto-close job is what applies 2:00 AM when no later push arrives.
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

    /** Trimmed `openUntil` string, or empty when it is missing, null, or unreadable. */
    fun openUntil(body: String): String {
        return try {
            val json = JSONObject(body)
            if (!json.has("openUntil") || json.isNull("openUntil")) return ""
            json.optString("openUntil", "").trim()
        } catch (_: JSONException) {
            ""
        }
    }
}
