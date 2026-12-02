package com.brian.shoppinglist

import android.app.Application
import com.brian.shoppinglist.data.AppStorage
import com.brian.shoppinglist.data.BarApi
import com.brian.shoppinglist.data.PushTokenSync
import com.brian.shoppinglist.data.ShoppingRepository
import com.brian.shoppinglist.notify.BarStatusNotifier
import com.brian.shoppinglist.notify.ShoppingNotifier
import com.brian.shoppinglist.push.BarStatusController
import com.brian.shoppinglist.work.ShoppingWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ShoppingListApp : Application() {
    lateinit var repository: ShoppingRepository
        private set

    lateinit var pushTokens: PushTokenSync
        private set

    lateinit var barStatus: BarStatusController
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val storage = AppStorage(this)
        val notifier = ShoppingNotifier(this)
        notifier.ensureChannel()
        val barNotifier = BarStatusNotifier(this)
        barNotifier.ensureChannel()
        val api = BarApi()
        pushTokens = PushTokenSync(storage, api, notifier)
        barStatus = BarStatusController(this, storage, barNotifier)
        repository = ShoppingRepository(storage, notifier, api, pushTokens)
        ShoppingWork.schedule(this)
        scope.launch {
            try {
                barStatus.restore()
                pushTokens.ensureRegistered()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // The shopping poll and the screen still run.
            }
        }
    }
}
