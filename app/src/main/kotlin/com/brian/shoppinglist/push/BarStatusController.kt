package com.brian.shoppinglist.push

import android.content.Context
import com.brian.shoppinglist.data.AppStorage
import com.brian.shoppinglist.notify.BarStatusNotifier
import com.brian.shoppinglist.work.BarCloseWork
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class BarStatusController(
    private val context: Context,
    private val storage: AppStorage,
    private val notifier: BarStatusNotifier,
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val gate = Mutex()

    suspend fun apply(message: PushMessage.BarStatus) = gate.withLock {
        when (message.status) {
            PushMessage.STATUS_OPEN -> applyOpen(message.openUntil)
            PushMessage.STATUS_CLOSED -> applyClosed()
        }
    }

    /** Closes only when this worker still matches the open period stored on the device. */
    suspend fun closeIfStill(expectedOpenUntil: String) = gate.withLock {
        val (open, until) = storage.readBarStatus()
        if (!BarAutoClose.shouldAutoClose(open, until, expectedOpenUntil)) return@withLock
        val delay = BarAutoClose.delayMillis(until, nowMillis())
        if (delay != null) {
            // The job ran before openUntil. Keep the bar open and wait out the rest.
            BarCloseWork.schedule(context, until, delay)
            return@withLock
        }
        storage.writeBarStatus(open = false, openUntil = "")
        notifier.showClosed()
    }

    /**
     * On boot and process start: reschedule when [openUntil] is still in the future,
     * and close locally when that time has already passed.
     */
    suspend fun restore() = gate.withLock {
        val (open, until) = storage.readBarStatus()
        when (val plan = BarAutoClose.plan(open, until, nowMillis())) {
            is AutoClosePlan.Schedule -> BarCloseWork.schedule(context, until, plan.delayMillis)
            AutoClosePlan.CloseNow -> {
                BarCloseWork.cancel(context)
                storage.writeBarStatus(open = false, openUntil = "")
                notifier.showClosed()
            }
            AutoClosePlan.Idle -> BarCloseWork.cancel(context)
        }
    }

    private suspend fun applyOpen(openUntil: String) {
        storage.writeBarStatus(open = true, openUntil = openUntil)
        notifier.showOpen(openUntil)
        val delay = BarAutoClose.delayMillis(openUntil, nowMillis())
        if (delay != null) BarCloseWork.schedule(context, openUntil, delay)
        else BarCloseWork.cancel(context)
    }

    private suspend fun applyClosed() {
        BarCloseWork.cancel(context)
        storage.writeBarStatus(open = false, openUntil = "")
        notifier.showClosed()
    }
}
