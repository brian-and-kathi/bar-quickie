package com.brian.shoppinglist

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.navigation.compose.rememberNavController
import com.brian.shoppinglist.navigation.AppNavHost
import com.brian.shoppinglist.relay.BarWatchService
import com.brian.shoppinglist.ui.theme.ShoppingListTheme
import com.brian.shoppinglist.util.AppUpdate
import com.brian.shoppinglist.util.ReleaseOffer
import com.brian.shoppinglist.viewmodel.ShoppingViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: ShoppingViewModel by viewModels()
    private var readyOffer by mutableStateOf<ReleaseOffer?>(null)

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()
        setContent {
            ShoppingListTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    AppNavHost(
                        navController = navController,
                        viewModel = viewModel
                    )
                    val offer = readyOffer
                    if (offer != null) {
                        ReadyUpdateDialog(
                            versionName = offer.versionName,
                            onLater = {
                                readyOffer = null
                                AppUpdate.dismiss(this@MainActivity, offer.versionName)
                            },
                            onInstall = {
                                if (AppUpdate.startInstall(this@MainActivity, offer)) {
                                    readyOffer = null
                                }
                            },
                            onDismiss = {
                                readyOffer = null
                                AppUpdate.hidePrompt()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        BarWatchService.start(this)
        readyOffer = AppUpdate.shownOffer(this)
        AppUpdate.refreshAsync(this) { offer ->
            if (offer != null && AppUpdate.claimPrompt(this, offer)) readyOffer = offer
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onHostResume()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33 || askedNotificationPermission) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        askedNotificationPermission = true
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    companion object {
        private var askedNotificationPermission = false
    }
}

@Composable
private fun ReadyUpdateDialog(
    versionName: String,
    onLater: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.update_ready, versionName)) },
        confirmButton = {
            TextButton(onClick = onInstall) { Text(stringResource(R.string.update_install)) }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text(stringResource(R.string.update_later)) }
        }
    )
}
