package com.brian.shoppinglist.util

import android.content.Intent
import android.net.Uri

/**
 * Shopping List does not register deep links. The launcher and the
 * shopping notification open [com.brian.shoppinglist.MainActivity] directly.
 */
object DeepLinkUtils {
    fun isDeepLink(intent: Intent?): Boolean = false

    fun routeFromDeepLink(uri: Uri): String? = null
}
