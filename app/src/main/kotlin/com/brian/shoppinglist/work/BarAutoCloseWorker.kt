package com.brian.shoppinglist.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.brian.shoppinglist.ShoppingListApp
import kotlinx.coroutines.CancellationException

class BarAutoCloseWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val expected = inputData.getString(BarCloseWork.KEY_OPEN_UNTIL).orEmpty()
            (applicationContext as ShoppingListApp).repository.closeIfStill(expected)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            Result.retry()
        }
    }
}
