package com.brian.shoppinglist.push

import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime

sealed class AutoClosePlan {
    data class Schedule(val delayMillis: Long) : AutoClosePlan()
    data object CloseNow : AutoClosePlan()
    data object Idle : AutoClosePlan()
}

object BarAutoClose {
    fun parseInstant(openUntil: String): Instant? {
        val text = openUntil.trim()
        if (text.isEmpty()) return null
        return try {
            OffsetDateTime.parse(text).toInstant()
        } catch (_: DateTimeException) {
            null
        }
    }

    /** Delay until [openUntil], or null when it is missing, unparsable, or not still in the future. */
    fun delayMillis(openUntil: String, nowEpochMillis: Long): Long? {
        val instant = parseInstant(openUntil) ?: return null
        val delay = instant.toEpochMilli() - nowEpochMillis
        return delay.takeIf { it > 0 }
    }

    /**
     * What to do with a stored open bar on process start or boot.
     * A future [openUntil] is rescheduled. A parsed time that has passed closes locally,
     * because the 2:00 AM self-close does not send a push.
     */
    fun plan(open: Boolean, openUntil: String, nowEpochMillis: Long): AutoClosePlan {
        if (!open) return AutoClosePlan.Idle
        val delay = delayMillis(openUntil, nowEpochMillis)
        if (delay != null) return AutoClosePlan.Schedule(delay)
        if (parseInstant(openUntil) != null) return AutoClosePlan.CloseNow
        return AutoClosePlan.Idle
    }

    /** The auto-close worker closes only the open period it was scheduled for. */
    fun shouldAutoClose(open: Boolean, storedOpenUntil: String, scheduledOpenUntil: String): Boolean {
        if (!open) return false
        if (storedOpenUntil.isEmpty() || scheduledOpenUntil.isEmpty()) return false
        return storedOpenUntil == scheduledOpenUntil
    }
}
