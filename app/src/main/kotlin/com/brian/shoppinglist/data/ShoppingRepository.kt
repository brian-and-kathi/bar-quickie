package com.brian.shoppinglist.data

import com.brian.shoppinglist.notify.ShoppingNotifier
import com.brian.shoppinglist.notify.addBody
import com.brian.shoppinglist.notify.purchasedBody
import com.brian.shoppinglist.notify.removeBody
import com.brian.shoppinglist.notify.toggleBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

sealed class Outcome {
    data class Items(val items: List<ShoppingItem>) : Outcome()
    data class Failed(val message: String) : Outcome()
    data object SignedOut : Outcome()
}

sealed class LoginResult {
    data object Success : LoginResult()
    data object WrongPin : LoginResult()
    data class Locked(val retryAfterSeconds: Int?) : LoginResult()
    data object Unreachable : LoginResult()
    data object Rejected : LoginResult()
}

class ShoppingRepository(
    private val storage: AppStorage,
    private val notifier: ShoppingNotifier,
    private val api: BarApi = BarApi(),
    private val pushTokens: PushTokenSync? = null
) {
    private val gate = Mutex()

    suspend fun hasAdmin(): Boolean = withContext(Dispatchers.IO) {
        !storage.readSession().admin.isNullOrEmpty()
    }

    suspend fun login(pin: String): LoginResult = guarded {
        if (!PIN.matches(pin)) return@guarded LoginResult.Rejected
        val session = storage.readSession()
        val raw = try {
            api.login(pin, session)
        } catch (_: IOException) {
            return@guarded LoginResult.Unreachable
        }
        persistCookies(session, raw)
        try {
            when (raw.code) {
                200 -> when (parseLoginResponse(raw.body)) {
                    LoginParse.Ok -> {
                        notifier.cancelNeedsSignIn()
                        runPush { pushTokens?.ensureRegistered() }
                        LoginResult.Success
                    }
                    is LoginParse.Err -> LoginResult.Unreachable
                }
                401 -> LoginResult.WrongPin
                429 -> {
                    val parsed = runCatching { parseLoginResponse(raw.body) }.getOrNull()
                    val seconds = (parsed as? LoginParse.Err)?.retryAfterSeconds
                    LoginResult.Locked(seconds)
                }
                else -> LoginResult.Unreachable
            }
        } catch (_: JSONException) {
            when (raw.code) {
                401 -> LoginResult.WrongPin
                429 -> LoginResult.Locked(null)
                else -> LoginResult.Unreachable
            }
        }
    }

    suspend fun refresh(): Outcome = guarded { exchange { api.getShopping(it) } }

    suspend fun setDone(id: String, done: Boolean): Outcome = guarded {
        exchange { api.postShopping(it, toggleBody(id, done).toString()) }
    }

    suspend fun add(label: String): Outcome = guarded {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return@guarded Outcome.Failed("Enter an item.")
        if (trimmed.length > MAX_LABEL) {
            return@guarded Outcome.Failed("Keep the item under 120 characters.")
        }
        exchange { api.postShopping(it, addBody(trimmed).toString()) }
    }

    suspend fun remove(id: String): Outcome = guarded {
        exchange { api.postShopping(it, removeBody(id).toString()) }
    }

    suspend fun markPurchased(): Outcome = guarded {
        exchange { api.postShopping(it, purchasedBody().toString()) }
    }

    suspend fun syncPushToken() = guarded {
        runPush { pushTokens?.ensureRegistered() }
    }

    suspend fun signOut() = guarded {
        runPush { pushTokens?.unregisterBestEffort() }
        storage.clearAdmin()
        notifier.cancelList()
    }

    private suspend fun exchange(call: (SessionCookies) -> RawHttp): Outcome {
        val session = storage.readSession()
        if (session.admin.isNullOrEmpty()) {
            notifier.cancelList()
            return Outcome.SignedOut
        }
        val raw = try {
            call(session)
        } catch (_: IOException) {
            return Outcome.Failed(COULD_NOT_REACH)
        }
        persistCookies(session, raw)
        if (raw.code == 401) {
            storage.clearAdmin()
            notifier.cancelList()
            notifier.showNeedsSignIn()
            return Outcome.SignedOut
        }
        if (raw.code !in 200..299) {
            return Outcome.Failed(errorMessage(raw.body))
        }
        return try {
            when (val parsed = parseShoppingResponse(raw.body)) {
                is ShoppingResponse.Ok -> {
                    notifier.showList(parsed.items)
                    Outcome.Items(parsed.items)
                }
                is ShoppingResponse.Err -> Outcome.Failed(displayError(parsed.error, parsed.retryAfterSeconds))
            }
        } catch (_: JSONException) {
            Outcome.Failed(COULD_NOT_REACH)
        }
    }

    private suspend fun persistCookies(previous: SessionCookies, raw: RawHttp) {
        val merged = previous.applySetCookies(raw.setCookies)
        if (merged != previous) storage.writeSession(merged)
    }

    private fun errorMessage(body: String): String = try {
        when (val parsed = parseShoppingResponse(body)) {
            is ShoppingResponse.Err -> displayError(parsed.error, parsed.retryAfterSeconds)
            is ShoppingResponse.Ok -> COULD_NOT_REACH
        }
    } catch (_: JSONException) {
        COULD_NOT_REACH
    }

    private suspend fun <T> guarded(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        gate.withLock { block() }
    }

    private suspend fun runPush(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            // Push registration must not break the shopping list.
        }
    }

    companion object {
        const val COULD_NOT_REACH = "Couldn't reach the bar."
        const val MAX_LABEL = 120
        private val PIN = Regex("\\d{4}")

        fun displayError(error: String, retryAfterSeconds: Int? = null): String {
            val text = error.trim()
            return when (text) {
                "", "config", "unavailable" -> COULD_NOT_REACH
                "wrong" -> "The list needs a sign-in."
                "locked" -> waitMessage(retryAfterSeconds)
                else -> text
            }
        }

        fun waitMessage(retryAfterSeconds: Int?): String = when (retryAfterSeconds) {
            null -> "Try again later."
            1 -> "Try again in 1 second."
            else -> "Try again in $retryAfterSeconds seconds."
        }

        fun loginMessage(result: LoginResult): String = when (result) {
            LoginResult.WrongPin -> "Wrong PIN."
            is LoginResult.Locked -> waitMessage(result.retryAfterSeconds)
            else -> COULD_NOT_REACH
        }
    }
}
