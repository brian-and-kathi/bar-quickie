package com.brian.shoppinglist.push

import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed class AutoClosePlan {
    data class Schedule(val delayMillis: Long) : AutoClosePlan()
    data object CloseNow : AutoClosePlan()
    data object Idle : AutoClosePlan()
}

object BarStatusCopy {
    const val OPEN_TITLE = "Speakeasy is open"
    const val CLOSED_TITLE = "Speakeasy is closed"
    const val OPEN_FALLBACK = "The bar is open."
    const val CLOSED_DETAIL = "The bar is closed."

    fun openDetail(openUntil: String, zone: ZoneId, locale: Locale): String {
        val local = BarAutoClose.formatOpenUntilLocal(openUntil, zone, locale) ?: return OPEN_FALLBACK
        return "Open until $local"
    }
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

    fun formatOpenUntilLocal(openUntil: String, zone: ZoneId, locale: Locale): String? {
        val instant = parseInstant(openUntil) ?: return null
        val formatted = DateTimeFormatter.ofPattern("h:mm a", locale).format(instant.atZone(zone))
        return formatted.replace('\u202F', ' ').replace('\u00A0', ' ')
    }
}
