package com.brian.shoppinglist.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.brian.shoppinglist.ShoppingListApp
import com.brian.shoppinglist.relay.BarWatchService

class ShoppingPollWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Success even when the fetch fails so WorkManager does not retry
        // sooner than the 15-minute unique periodic job.
        BarWatchService.start(applicationContext)
        return try {
            (applicationContext as ShoppingListApp).repository.refresh()
            Result.success()
        } catch (_: Throwable) {
            Result.success()
        }
    }
}
