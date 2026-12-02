package com.brian.shoppinglist.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.brian.shoppinglist.ShoppingListApp
import com.brian.shoppinglist.data.LoginResult
import com.brian.shoppinglist.data.Outcome
import com.brian.shoppinglist.data.ShoppingItem
import com.brian.shoppinglist.data.ShoppingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShoppingUiState(
    val booting: Boolean = true,
    val signedIn: Boolean = false,
    val pin: String = "",
    val submitting: Boolean = false,
    val items: List<ShoppingItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val draft: String = ""
) {
    val canSubmitPin: Boolean = pin.length == 4 && !submitting
    val canMarkPurchased: Boolean = signedIn && items.any { it.done }
}

class ShoppingViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as ShoppingListApp).repository
    private val _state = MutableStateFlow(ShoppingUiState())
    val state: StateFlow<ShoppingUiState> = _state.asStateFlow()
    private var epoch = 0

    fun onPinChange(value: String) {
        val digits = value.filter { it.isDigit() }.take(4)
        _state.update { it.copy(pin = digits) }
    }

    fun onDraftChange(value: String) {
        _state.update { it.copy(draft = value.take(ShoppingRepository.MAX_LABEL)) }
    }

    fun submitPin() {
        val pin = _state.value.pin
        if (pin.length != 4 || pin.any { !it.isDigit() } || _state.value.submitting) return
        val token = nextToken()
        _state.update { it.copy(pin = "", submitting = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.login(pin)) {
                LoginResult.Success -> {
                    if (token != epoch) return@launch
                    if (!repository.hasAdmin()) {
                        showSignedOut()
                        return@launch
                    }
                    _state.update {
                        it.copy(signedIn = true, submitting = false, loading = true, booting = false)
                    }
                    applyResult(token, repository.refresh(), clearDraft = false)
                }
                LoginResult.Rejected -> {
                    if (token != epoch) return@launch
                    _state.update { it.copy(submitting = false) }
                }
                else -> {
                    if (token != epoch) return@launch
                    _state.update {
                        it.copy(
                            submitting = false,
                            signedIn = false,
                            loading = false,
                            booting = false,
                            error = ShoppingRepository.loginMessage(result)
                        )
                    }
                }
            }
        }
    }

    fun onHostResume() {
        viewModelScope.launch {
            if (!repository.hasAdmin()) {
                if (_state.value.signedIn && !_state.value.submitting) {
                    showSignedOut()
                } else {
                    _state.update { current ->
                        if (current.submitting || current.signedIn) current.copy(booting = false)
                        else current.copy(booting = false, loading = false, signedIn = false)
                    }
                }
                repository.syncPushToken()
                repository.refresh()
                return@launch
            }
            repository.syncPushToken()
            if (!repository.hasAdmin()) {
                showSignedOut()
                return@launch
            }
            val token = nextToken()
            _state.update {
                it.copy(booting = false, signedIn = true, loading = it.items.isEmpty())
            }
            applyResult(token, repository.refresh(), clearDraft = false)
        }
    }

    fun toggle(item: ShoppingItem) {
        val token = nextToken()
        val snapshot = _state.value.items
        _state.update { state ->
            state.copy(
                items = state.items.map { row ->
                    if (row.id == item.id) row.copy(done = !row.done) else row
                },
                error = null
            )
        }
        viewModelScope.launch {
            when (val result = repository.setDone(item.id, !item.done)) {
                is Outcome.Items -> applyResult(token, result, clearDraft = false)
                is Outcome.Failed -> {
                    if (token != epoch) return@launch
                    _state.update { it.copy(items = snapshot, error = result.message, loading = false) }
                }
                Outcome.SignedOut -> {
                    if (token == epoch) showSignedOut()
                }
            }
        }
    }

    fun addItem() {
        val draft = _state.value.draft
        if (draft.isBlank() || _state.value.loading) return
        val token = nextToken()
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            applyResult(token, repository.add(draft), clearDraft = true)
        }
    }

    fun remove(id: String) {
        if (_state.value.loading) return
        val token = nextToken()
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            applyResult(token, repository.remove(id), clearDraft = false)
        }
    }

    fun markPurchased() {
        if (!_state.value.canMarkPurchased || _state.value.loading) return
        val token = nextToken()
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            applyResult(token, repository.markPurchased(), clearDraft = false)
        }
    }

    fun signOut() {
        val token = nextToken()
        viewModelScope.launch {
            repository.signOut()
            if (token != epoch) return@launch
            _state.value = ShoppingUiState(booting = false, signedIn = false)
        }
    }

    private fun applyResult(token: Int, result: Outcome, clearDraft: Boolean) {
        if (token != epoch) return
        when (result) {
            is Outcome.Items -> _state.update {
                it.copy(
                    booting = false,
                    signedIn = true,
                    loading = false,
                    submitting = false,
                    items = result.items,
                    error = null,
                    draft = if (clearDraft) "" else it.draft,
                    pin = ""
                )
            }
            is Outcome.Failed -> _state.update {
                it.copy(
                    booting = false,
                    loading = false,
                    submitting = false,
                    error = result.message
                )
            }
            Outcome.SignedOut -> showSignedOut()
        }
    }

    private fun showSignedOut() {
        _state.value = ShoppingUiState(
            booting = false,
            signedIn = false,
            error = "The list needs a sign-in."
        )
    }

    private fun nextToken(): Int = ++epoch
}
