package com.brian.shoppinglist.relay

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random

/**
 * One relay socket for the life of the watcher. OkHttp masks client frames.
 * Versions stay on this runner so a reconnect hello does not refetch, while the
 * first hello after the watcher starts does.
 */
internal class BarRelayRunner(
    private val client: OkHttpClient,
    private val refresh: suspend () -> Unit,
    private val jitter: () -> Double = { Random.nextDouble() }
) {
    private val up = MutableStateFlow(false)
    private val versionsLock = Any()
    private var appliedVersions: Set<Long> = emptySet()
    private var requests: Channel<Unit>? = null

    suspend fun loop() = coroutineScope {
        val incoming = Channel<Unit>(Channel.CONFLATED)
        requests = incoming
        launch {
            for (ignored in incoming) {
                try {
                    refresh()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    // The 15-minute worker and the next notice try again.
                }
            }
        }
        launch { downPoll() }
        var failures = 0
        while (isActive) {
            val opened = try {
                openOnce()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                false
            }
            up.value = false
            if (opened) {
                failures = 0
                delay(BarRelayPolicy.reconnectDelayMs(0, jitter()))
            } else {
                delay(BarRelayPolicy.reconnectDelayMs(failures, jitter()))
                failures++
            }
        }
    }

    private suspend fun downPoll() {
        while (currentCoroutineContext().isActive) {
            up.first { !it }
            val wait = BarRelayPolicy.downRefreshDelayMs(socketUp = up.value) ?: continue
            delay(wait)
            if (BarRelayPolicy.downRefreshDelayMs(socketUp = up.value) != null) {
                requests?.trySend(Unit)
            }
        }
    }

    private fun shouldRefresh(message: String): Boolean = synchronized(versionsLock) {
        val decision = BarRelayPolicy.onRelayMessage(message, appliedVersions)
        appliedVersions = decision.appliedVersions
        decision.refresh
    }

    private suspend fun openOnce(): Boolean = coroutineScope {
        val opened = CompletableDeferred<Boolean>()
        val closed = CompletableDeferred<Unit>()
        val pong = AtomicReference<CompletableDeferred<Unit>?>(null)
        val request = Request.Builder().url(BarRelayPolicy.SOCKET_URL).build()
        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!opened.isCompleted) opened.complete(true)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text == BarRelayPolicy.PONG) {
                    pong.getAndSet(null)?.complete(Unit)
                    return
                }
                if (shouldRefresh(text)) requests?.trySend(Unit)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!opened.isCompleted) opened.complete(false)
                if (!closed.isCompleted) closed.complete(Unit)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!opened.isCompleted) opened.complete(false)
                if (!closed.isCompleted) closed.complete(Unit)
            }
        })
        coroutineContext[Job]?.invokeOnCompletion { socket.cancel() }

        val didOpen = opened.await()
        if (!didOpen) {
            socket.cancel()
            return@coroutineScope false
        }
        up.value = true
        val ping = launch {
            while (isActive) {
                delay(BarRelayPolicy.PING_INTERVAL_MS)
                val mine = CompletableDeferred<Unit>()
                pong.set(mine)
                if (!socket.send(BarRelayPolicy.PING)) {
                    if (!closed.isCompleted) closed.complete(Unit)
                    break
                }
                val got = withTimeoutOrNull(BarRelayPolicy.PONG_TIMEOUT_MS) { mine.await() }
                if (got == null) {
                    pong.compareAndSet(mine, null)
                    socket.cancel()
                    if (!closed.isCompleted) closed.complete(Unit)
                    break
                }
            }
        }
        try {
            closed.await()
        } finally {
            ping.cancel()
            up.value = false
        }
        true
    }
}
