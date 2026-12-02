package com.brian.shoppinglist.data

import com.brian.shoppinglist.notify.ShoppingNotifier
import com.brian.shoppinglist.push.PushRegistration
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.coroutines.resume

/**
 * Registers the device FCM token with the bar.
 * Tokens, PINs, and cookies are never logged. A failed registration does not throw.
 */
class PushTokenSync(
    private val storage: AppStorage,
    private val api: BarApi,
    private val notifier: ShoppingNotifier,
    private val currentToken: suspend () -> String? = { FcmTokens.current() }
) {
    private val gate = Mutex()

    suspend fun onNewToken(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return
        gate.withLock {
            storage.setString(AppStorage.Keys.FCM_TOKEN, trimmed)
            postIfNeeded(trimmed)
        }
    }

    suspend fun ensureRegistered() {
        gate.withLock {
            val fetched = currentToken()?.trim()?.takeIf { it.isNotEmpty() }
            val token = fetched
                ?: storage.getStringOnce(AppStorage.Keys.FCM_TOKEN)?.trim()?.takeIf { it.isNotEmpty() }
            if (token == null) return@withLock
            storage.setString(AppStorage.Keys.FCM_TOKEN, token)
            postIfNeeded(token)
        }
    }

    /** Best-effort delete while the admin cookie is still valid. Clears the registered marker. */
    suspend fun unregisterBestEffort() {
        gate.withLock {
            val token = storage.getStringOnce(AppStorage.Keys.FCM_TOKEN)?.trim().orEmpty()
            val session = storage.readSession()
            if (token.isNotEmpty() && !session.admin.isNullOrEmpty()) {
                try {
                    api.deletePushToken(session, token)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: IOException) {
                    // The caller still clears the local session.
                }
            }
            storage.remove(AppStorage.Keys.FCM_REGISTERED)
        }
    }

    private suspend fun postIfNeeded(token: String) {
        val session = storage.readSession()
        val registered = storage.getStringOnce(AppStorage.Keys.FCM_REGISTERED)
        val signedIn = !session.admin.isNullOrEmpty()
        if (!PushRegistration.shouldRegister(signedIn, token, registered)) return
        val raw = try {
            api.registerPushToken(session, token)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            return
        }
        val merged = session.applySetCookies(raw.setCookies)
        if (merged != session) storage.writeSession(merged)
        when (PushRegistration.interpret(raw.code, raw.body)) {
            PushRegistration.HttpResult.StoreToken ->
                storage.setString(AppStorage.Keys.FCM_REGISTERED, token)
            PushRegistration.HttpResult.ClearRegistered -> {
                storage.remove(AppStorage.Keys.FCM_REGISTERED)
                storage.clearAdmin()
                notifier.cancelList()
                notifier.showNeedsSignIn()
            }
            PushRegistration.HttpResult.Keep -> Unit
        }
    }
}

private object FcmTokens {
    suspend fun current(): String? {
        val token = try {
            withTimeoutOrNull(15_000) { fetch() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        return token?.takeIf { it.isNotBlank() }
    }

    // getToken() is the FCM registration token. register() does not return one.
    @Suppress("DEPRECATION")
    private suspend fun fetch(): String? = suspendCancellableCoroutine { cont ->
        val task = try {
            FirebaseMessaging.getInstance().token
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            if (cont.isActive) cont.resume(null)
            return@suspendCancellableCoroutine
        }
        task.addOnCompleteListener { completed ->
            if (!cont.isActive) return@addOnCompleteListener
            val value = if (completed.isSuccessful) completed.result else null
            cont.resume(value)
        }
    }
}
