package com.brian.shoppinglist.push

import com.brian.shoppinglist.ShoppingListApp
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class BarMessagingService : FirebaseMessagingService() {
    // onNewToken is the FCM registration token. onRegistered is the installation id.
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        val app = application as ShoppingListApp
        runBlocking(Dispatchers.IO) {
            app.pushTokens.onNewToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val parsed = PushMessage.parse(message.data)
        if (PushMessage.route(parsed) == PushRoute.Ignore) return
        val app = application as ShoppingListApp
        runBlocking(Dispatchers.IO) {
            try {
                when (PushMessage.route(parsed)) {
                    PushRoute.ApplyBar -> app.repository.onBarPush(parsed as PushMessage.BarStatus)
                    PushRoute.RefreshShopping -> app.repository.refresh()
                    PushRoute.Ignore -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // A bad payload must not crash the process or clear the shopping notification.
            }
        }
    }
}
