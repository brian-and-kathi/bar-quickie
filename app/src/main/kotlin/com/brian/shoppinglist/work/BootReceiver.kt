package com.brian.shoppinglist.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.brian.shoppinglist.relay.BarWatchService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val appContext = context.applicationContext
        ShoppingWork.schedule(appContext)
        // Start from the receiver itself. Application.onCreate is not the boot exemption.
        BarWatchService.start(appContext)
    }
}
