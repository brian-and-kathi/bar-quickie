package com.brian.shoppinglist.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.brian.shoppinglist.ShoppingListApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Manifest-registered and not exported. Notification actions are explicit
 * PendingIntents. HTTP runs off the main thread; a failure leaves the
 * previous notification in place.
 */
class ShoppingActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val pending = goAsync()
        val app = context.applicationContext as ShoppingListApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ShoppingActions.TOGGLE -> {
                        val id = intent.getStringExtra(ShoppingActions.EXTRA_ID)
                        if (!id.isNullOrBlank()) {
                            val done = intent.getBooleanExtra(ShoppingActions.EXTRA_DONE, false)
                            app.repository.setDone(id, done)
                        }
                    }
                    ShoppingActions.PURCHASED -> app.repository.markPurchased()
                }
            } catch (_: Throwable) {
                // Leave the previous notification in place.
            } finally {
                pending.finish()
            }
        }
    }
}

fun toggleBody(id: String, done: Boolean): JSONObject =
    JSONObject().put("id", id).put("done", done)

fun purchasedBody(): JSONObject = JSONObject().put("clear", "done")

fun addBody(label: String): JSONObject = JSONObject().put("label", label)

fun removeBody(id: String): JSONObject = JSONObject().put("id", id).put("remove", true)
