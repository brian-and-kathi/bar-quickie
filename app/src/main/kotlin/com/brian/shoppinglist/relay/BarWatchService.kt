package com.brian.shoppinglist.relay

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.brian.shoppinglist.ShoppingListApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class BarWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watcher: Job? = null
    private var client: OkHttpClient? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as ShoppingListApp
        val notifier = app.notifier
        notifier.ensureChannel()
        val storedOpen = runBlocking { app.repository.storedBarOpen() }
        try {
            notifier.enterWatchForeground(this, storedOpen)
        } catch (error: RuntimeException) {
            if (!startBlocked(error)) throw error
            stopSelf()
            return START_NOT_STICKY
        }
        startWatcher()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        client?.let { http ->
            http.dispatcher.cancelAll()
            http.dispatcher.executorService.shutdown()
            http.connectionPool.evictAll()
        }
        (application as? ShoppingListApp)?.notifier?.detachWatch(this)
        super.onDestroy()
    }

    private fun startWatcher() {
        if (watcher?.isActive == true) return
        val http = client ?: newRelayClient().also { client = it }
        val repository = (application as ShoppingListApp).repository
        val runner = BarRelayRunner(
            client = http,
            refresh = suspend {
                try {
                    repository.refresh()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                }
                Unit
            }
        )
        watcher = scope.launch {
            while (isActive) {
                try {
                    runner.loop()
                    break
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    delay(BarRelayPolicy.reconnectDelayMs(0, Random.nextDouble()))
                }
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, BarWatchService::class.java)
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (error: RuntimeException) {
                if (!startBlocked(error)) throw error
            }
        }
    }
}

internal fun newRelayClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(0, TimeUnit.MILLISECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .callTimeout(0, TimeUnit.MILLISECONDS)
    .pingInterval(0, TimeUnit.MILLISECONDS)
    .build()

internal fun startBlocked(error: RuntimeException): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isForegroundStartBlocked(error)) {
        return true
    }
    // API 26–30 background starts throw IllegalStateException. The API 31
    // ForegroundServiceStartNotAllowedException is an IllegalStateException too.
    return error is IllegalStateException || error is SecurityException
}

@RequiresApi(Build.VERSION_CODES.S)
private fun isForegroundStartBlocked(error: RuntimeException): Boolean =
    error is ForegroundServiceStartNotAllowedException
