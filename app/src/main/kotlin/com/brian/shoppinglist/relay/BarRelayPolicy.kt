package com.brian.shoppinglist.relay

import org.json.JSONException
import org.json.JSONObject

/**
 * Pure relay decisions. A message is not bar state: [ShoppingRepository.refresh]
 * still reads GET /api/bar/status. Versions are whatever the caller has already
 * applied in this process.
 */
object BarRelayPolicy {
    const val SOCKET_URL = "wss://mixology-relay.brian-952.workers.dev/ws?topic=bar:status"
    const val PING = "ping"
    const val PONG = "pong"

    /** Text ping at least every 30s. 25s leaves room for scheduler delay. */
    const val PING_INTERVAL_MS = 25_000L
    const val PONG_TIMEOUT_MS = 10_000L
    const val DOWN_REFRESH_MS = 30_000L
    const val BACKOFF_MIN_MS = 1_000L
    const val BACKOFF_MAX_MS = 15_000L

    data class MessageDecision(val refresh: Boolean, val appliedVersions: Set<Long>)

    fun onRelayMessage(message: String, appliedVersions: Set<Long>): MessageDecision {
        val json = try {
            JSONObject(message)
        } catch (_: JSONException) {
            return MessageDecision(refresh = false, appliedVersions = appliedVersions)
        }
        return when (json.optString("type", "")) {
            "notice" -> MessageDecision(refresh = true, appliedVersions = appliedVersions)
            "hello" -> onHello(json, appliedVersions)
            else -> MessageDecision(refresh = false, appliedVersions = appliedVersions)
        }
    }

    /**
     * Null while the socket is up (no fast poll). 30 seconds while it is down.
     */
    fun downRefreshDelayMs(socketUp: Boolean): Long? = if (socketUp) null else DOWN_REFRESH_MS

    /** Exponential backoff from 1s to 15s. [jitterFraction] is 0..1. */
    fun reconnectDelayMs(failedAttempts: Int, jitterFraction: Double): Long {
        val step = failedAttempts.coerceAtLeast(0)
        val cap = when {
            step <= 0 -> BACKOFF_MIN_MS
            step >= 4 -> BACKOFF_MAX_MS
            else -> (BACKOFF_MIN_MS shl step).coerceAtMost(BACKOFF_MAX_MS)
        }
        val fraction = jitterFraction.coerceIn(0.0, 1.0)
        val half = cap / 2
        return (half + (half * fraction).toLong()).coerceIn(BACKOFF_MIN_MS, BACKOFF_MAX_MS)
    }

    private fun onHello(json: JSONObject, appliedVersions: Set<Long>): MessageDecision {
        val version = versionOrNull(json) ?: return MessageDecision(false, appliedVersions)
        if (version in appliedVersions) return MessageDecision(false, appliedVersions)
        return MessageDecision(refresh = true, appliedVersions = appliedVersions + version)
    }

    private fun versionOrNull(json: JSONObject): Long? {
        if (!json.has("version") || json.isNull("version")) return null
        val raw = json.get("version")
        if (raw !is Number) return null
        val asDouble = raw.toDouble()
        if (asDouble.isNaN() || asDouble.isInfinite()) return null
        return raw.toLong()
    }
}
