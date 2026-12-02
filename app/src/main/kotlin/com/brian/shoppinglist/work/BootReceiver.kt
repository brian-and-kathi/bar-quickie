package com.brian.shoppinglist.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.brian.shoppinglist.ShoppingListApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val appContext = context.applicationContext
        ShoppingWork.schedule(appContext)
        val pending = goAsync()
        val app = appContext as ShoppingListApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.barStatus.restore()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // The next process start restores again.
            } finally {
                pending.finish()
            }
        }
    }
}
