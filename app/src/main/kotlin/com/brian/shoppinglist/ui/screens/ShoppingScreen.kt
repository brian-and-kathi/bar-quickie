package com.brian.shoppinglist.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brian.shoppinglist.R
import com.brian.shoppinglist.data.ShoppingItem
import com.brian.shoppinglist.viewmodel.ShoppingUiState
import com.brian.shoppinglist.viewmodel.ShoppingViewModel

@Composable
fun ShoppingScreen(
    viewModel: ShoppingViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Header(signedIn = state.signedIn, onSignOut = viewModel::signOut)
        Spacer(Modifier.height(12.dp))
        when {
            state.booting -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            !state.signedIn -> PinPane(state, viewModel)
            else -> ListPane(state, viewModel, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Header(signedIn: Boolean, onSignOut: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        if (signedIn) {
            TextButton(onClick = onSignOut) {
                Text(
                    text = "Sign out",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PinPane(state: ShoppingUiState, viewModel: ShoppingViewModel) {
    Text(
        text = "Four-digit PIN for the bar.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = state.pin,
        onValueChange = viewModel::onPinChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("PIN") },
        singleLine = true,
        enabled = !state.submitting,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { viewModel.submitPin() })
    )
    Spacer(Modifier.height(12.dp))
    Button(
        onClick = viewModel::submitPin,
        enabled = state.canSubmitPin,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (state.submitting) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            Text("Sign in")
        }
    }
    state.error?.let { message ->
        Spacer(Modifier.height(12.dp))
        Text(text = message, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ListPane(
    state: ShoppingUiState,
    viewModel: ShoppingViewModel,
    modifier: Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.draft,
                onValueChange = viewModel::onDraftChange,
                modifier = Modifier.weight(1f),
                label = { Text("Add an item") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { viewModel.addItem() })
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = viewModel::addItem,
                enabled = state.draft.isNotBlank() && !state.loading
            ) {
                Text("Add")
            }
        }
        if (state.loading && state.items.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        state.error?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(text = message, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading && state.items.isEmpty() -> {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
                state.items.isEmpty() && state.error == null -> {
                    Text(
                        text = "Nothing on the list.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
                state.items.isEmpty() -> Unit
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(state.items, key = { it.id }) { item ->
                            ItemRow(
                                item = item,
                                onToggle = { viewModel.toggle(item) },
                                onRemove = { viewModel.remove(item.id) }
                            )
                        }
                    }
                }
            }
        }
        if (state.canMarkPurchased) {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = viewModel::markPurchased,
                enabled = !state.loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mark purchased")
            }
        }
    }
}

@Composable
private fun ItemRow(
    item: ShoppingItem,
    onToggle: () -> Unit,
    onRemove: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = item.done, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                color = if (item.done) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            if (item.doubleCheck) {
                Text(
                    text = "Double check",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
        TextButton(onClick = onRemove) {
            Text("Remove")
        }
    }
}
