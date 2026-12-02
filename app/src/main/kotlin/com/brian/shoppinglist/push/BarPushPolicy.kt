package com.brian.shoppinglist.push

import com.brian.shoppinglist.data.BarStatusKind
import com.brian.shoppinglist.notify.BarQuickiePolicy
import com.brian.shoppinglist.notify.NoticeDecision
import com.brian.shoppinglist.notify.ShoppingSignal

/**
 * Maps an FCM bar payload onto the Bar Quickie notification policy and the
 * one-time auto-close job. A null [BarPushEffect.scheduleDelayMillis] cancels that job.
 */
data class BarPushEffect(
    val kind: BarStatusKind,
    val openUntil: String,
    val decision: NoticeDecision,
    val scheduleDelayMillis: Long?
)

object BarPushPolicy {
    fun effect(
        message: PushMessage.BarStatus,
        shopping: ShoppingSignal,
        nowEpochMillis: Long
    ): BarPushEffect {
        val passed = BarAutoClose.parseInstant(message.openUntil) != null &&
            BarAutoClose.delayMillis(message.openUntil, nowEpochMillis) == null
        if (message.status == PushMessage.STATUS_CLOSED || passed) return closed(shopping)
        val delay = BarAutoClose.delayMillis(message.openUntil, nowEpochMillis)
        val until = if (delay != null) message.openUntil else ""
        return BarPushEffect(
            kind = BarStatusKind.Open,
            openUntil = until,
            decision = BarQuickiePolicy.decide(BarStatusKind.Open, previousOpen = false, shopping),
            scheduleDelayMillis = delay
        )
    }

    /** Local 2:00 AM close and a closed push share this decision. */
    fun closed(shopping: ShoppingSignal): BarPushEffect = BarPushEffect(
        kind = BarStatusKind.Closed,
        openUntil = "",
        decision = BarQuickiePolicy.decide(BarStatusKind.Closed, previousOpen = true, shopping),
        scheduleDelayMillis = null
    )
}
