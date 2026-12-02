package com.brian.shoppinglist

import android.app.Application
import com.brian.shoppinglist.data.AppStorage
import com.brian.shoppinglist.data.ShoppingRepository
import com.brian.shoppinglist.notify.ShoppingNotifier
import com.brian.shoppinglist.work.ShoppingWork

class ShoppingListApp : Application() {
    lateinit var repository: ShoppingRepository
        private set

    lateinit var notifier: ShoppingNotifier
        private set

    override fun onCreate() {
        super.onCreate()
        notifier = ShoppingNotifier(this)
        notifier.ensureChannel()
        repository = ShoppingRepository(AppStorage(this), notifier)
        ShoppingWork.schedule(this)
    }
}
