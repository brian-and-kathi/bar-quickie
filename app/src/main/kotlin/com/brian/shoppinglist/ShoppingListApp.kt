package com.brian.shoppinglist

import android.app.Application
import com.brian.shoppinglist.data.AppStorage
import com.brian.shoppinglist.data.BarApi
import com.brian.shoppinglist.data.PushTokenSync
import com.brian.shoppinglist.data.ShoppingRepository
import com.brian.shoppinglist.notify.ShoppingNotifier
import com.brian.shoppinglist.work.BarCloseScheduler
import com.brian.shoppinglist.work.BarCloseWork
import com.brian.shoppinglist.work.ShoppingWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ShoppingListApp : Application() {
    lateinit var repository: ShoppingRepository
        private set

    lateinit var notifier: ShoppingNotifier
        private set

    lateinit var pushTokens: PushTokenSync
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val storage = AppStorage(this)
        notifier = ShoppingNotifier(this)
        notifier.ensureChannel()
        val api = BarApi()
        val scheduler = object : BarCloseScheduler {
            override fun schedule(openUntil: String, delayMillis: Long) {
                BarCloseWork.schedule(this@ShoppingListApp, openUntil, delayMillis)
            }

            override fun cancel() {
                BarCloseWork.cancel(this@ShoppingListApp)
            }
        }
        pushTokens = PushTokenSync(
            storage,
            api,
            onUnauthorized = { repository.onPushUnauthorized() }
        )
        repository = ShoppingRepository(storage, notifier, api, pushTokens, scheduler)
        ShoppingWork.schedule(this)
        scope.launch {
            try {
                catchUp()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // The shopping poll and the screen still run.
            }
        }
    }

    suspend fun catchUp() {
        repository.restoreAutoClose()
        repository.refresh()
        pushTokens.ensureRegistered()
    }
}
