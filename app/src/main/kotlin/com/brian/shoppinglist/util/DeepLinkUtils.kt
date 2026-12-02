package com.brian.shoppinglist.util

import android.content.Intent
import android.net.Uri

/**
 * Bar Quickie does not register deep links. The launcher and the
 * shopping notification open [com.brian.shoppinglist.MainActivity] directly.
 * Bar-notification rows are browser ACTION_VIEW intents, not app routes.
 */
object DeepLinkUtils {
    fun isDeepLink(intent: Intent?): Boolean = false

    fun routeFromDeepLink(uri: Uri): String? = null
}
