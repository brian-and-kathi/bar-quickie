package com.brian.shoppinglist.data

import com.brian.shoppinglist.notify.BarQuickiePolicy
import com.brian.shoppinglist.notify.ShoppingNotifier
import com.brian.shoppinglist.notify.ShoppingSignal
import com.brian.shoppinglist.notify.addBody
import com.brian.shoppinglist.notify.purchasedBody
import com.brian.shoppinglist.notify.removeBody
import com.brian.shoppinglist.notify.toggleBody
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
    private val api: BarApi = BarApi()
) {
    private val gate = Mutex()
    private var rememberedItems: List<ShoppingItem>? = null

    suspend fun hasAdmin(): Boolean = withContext(Dispatchers.IO) {
        !storage.readSession().admin.isNullOrEmpty()
    }

    /** Last successful open flag. Not behind the refresh lock, so the watcher can read it immediately. */
    suspend fun storedBarOpen(): Boolean? = storage.readBarOpen()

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
                        storage.setSignInPending(false)
                        storage.setSignInSuppressed(false)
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

    suspend fun signOut() = guarded {
        storage.clearAdmin()
        storage.setSignInPending(false)
        storage.setSignInSuppressed(false)
        rememberedItems = null
        notifier.cancelList()
    }

    private suspend fun exchange(call: (SessionCookies) -> RawHttp): Outcome {
        val session = storage.readSession()
        if (session.admin.isNullOrEmpty()) {
            applyNotices(ShoppingSignal.DropList, emptyList())
            return Outcome.SignedOut
        }
        val raw = try {
            call(session)
        } catch (_: IOException) {
            applyNotices(ShoppingSignal.Leave, emptyList())
            return Outcome.Failed(COULD_NOT_REACH)
        }
        persistCookies(session, raw)
        if (raw.code == 401) {
            storage.clearAdmin()
            applyNotices(ShoppingSignal.NeedsSignIn, emptyList())
            return Outcome.SignedOut
        }
        if (raw.code !in 200..299) {
            applyNotices(ShoppingSignal.Leave, emptyList())
            return Outcome.Failed(errorMessage(raw.body))
        }
        return try {
            when (val parsed = parseShoppingResponse(raw.body)) {
                is ShoppingResponse.Ok -> {
                    val signal = if (parsed.items.isEmpty()) ShoppingSignal.Empty else ShoppingSignal.NonEmpty
                    applyNotices(signal, parsed.items)
                    Outcome.Items(parsed.items)
                }
                is ShoppingResponse.Err -> {
                    applyNotices(ShoppingSignal.Leave, emptyList())
                    Outcome.Failed(displayError(parsed.error, parsed.retryAfterSeconds))
                }
            }
        } catch (_: JSONException) {
            applyNotices(ShoppingSignal.Leave, emptyList())
            Outcome.Failed(COULD_NOT_REACH)
        }
    }

    private suspend fun applyNotices(shopping: ShoppingSignal, items: List<ShoppingItem>) {
        val previous = storage.readBarOpen()
        val kind = readBarKind()
        when (kind) {
            BarStatusKind.Open -> storage.writeBarOpen(true)
            BarStatusKind.Closed -> storage.writeBarOpen(false)
            BarStatusKind.Unavailable -> Unit
        }

        var signal = shopping
        var rows = items
        when (shopping) {
            ShoppingSignal.NonEmpty, ShoppingSignal.Empty -> {
                rememberedItems = items
                storage.setSignInPending(false)
                storage.setSignInSuppressed(false)
            }
            ShoppingSignal.NeedsSignIn -> {
                rememberedItems = null
                storage.setSignInPending(true)
            }
            ShoppingSignal.Leave, ShoppingSignal.DropList -> Unit
        }

        val showingBar = BarQuickiePolicy.showingBar(kind, previous)
        if (!showingBar && previous == true && signal == ShoppingSignal.Leave) {
            rememberedItems?.let { remembered ->
                rows = remembered
                signal = if (remembered.isEmpty()) ShoppingSignal.Empty else ShoppingSignal.NonEmpty
            }
        }
        val pending = storage.readSignInPending()
        if (!showingBar && signal == ShoppingSignal.DropList && pending && storage.readSignInSuppressed()) {
            signal = ShoppingSignal.NeedsSignIn
        }
        if (showingBar && (pending || signal == ShoppingSignal.NeedsSignIn)) {
            storage.setSignInSuppressed(true)
        } else if (
            signal == ShoppingSignal.NeedsSignIn ||
            signal == ShoppingSignal.NonEmpty ||
            signal == ShoppingSignal.Empty
        ) {
            storage.setSignInSuppressed(false)
        }

        notifier.applyNotices(BarQuickiePolicy.decide(kind, previous, signal), rows)
    }

    private fun readBarKind(): BarStatusKind {
        val raw = try {
            api.getBarStatus()
        } catch (_: IOException) {
            return BarStatusKind.Unavailable
        }
        return BarStatus.interpret(raw.code, raw.body)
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
