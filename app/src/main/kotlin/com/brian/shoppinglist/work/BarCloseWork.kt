package com.brian.shoppinglist.work

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

object BarCloseWork {
    const val UNIQUE_NAME = "bar_auto_close"
    const val KEY_OPEN_UNTIL = "open_until"

    fun schedule(context: Context, openUntil: String, delayMillis: Long) {
        val request = OneTimeWorkRequestBuilder<BarAutoCloseWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_OPEN_UNTIL to openUntil))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
    }
}
