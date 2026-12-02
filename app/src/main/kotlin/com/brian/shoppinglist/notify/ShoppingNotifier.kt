package com.brian.shoppinglist.notify

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.brian.shoppinglist.MainActivity
import com.brian.shoppinglist.R
import com.brian.shoppinglist.data.ShoppingItem
import com.brian.shoppinglist.relay.startBlocked
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ShoppingNotifier(private val context: Context) {
    private var cachedLarge: Bitmap? = null

    @Volatile private var watchService: Service? = null

    @Volatile private var barInForeground = false

    private var shadeLoaded = false

    private var shadeLinks = false

    fun ensureChannel() {
        val manager = NotificationManagerCompat.from(context)
        val shopping = NotificationChannelCompat.Builder(
            CHANNEL_ID,
            NotificationManagerCompat.IMPORTANCE_DEFAULT
        )
            .setName(context.getString(R.string.channel_name))
            .build()
        val bar = NotificationChannelCompat.Builder(
            BarQuickiePolicy.CHANNEL_ID,
            NotificationManagerCompat.IMPORTANCE_DEFAULT
        )
            .setName(context.getString(R.string.bar_channel_name))
            .build()
        val handshake = NotificationChannelCompat.Builder(
            HANDSHAKE_CHANNEL_ID,
            NotificationManagerCompat.IMPORTANCE_LOW
        )
            .setName(context.getString(R.string.app_name))
            .setSound(null, null)
            .setShowBadge(false)
            .build()
        manager.createNotificationChannel(shopping)
        manager.createNotificationChannel(bar)
        manager.createNotificationChannel(handshake)
        // Removes the old "Bar status" channel and any "Bar is closed" notice still on it.
        manager.deleteNotificationChannel(LEGACY_WATCH_CHANNEL_ID)
    }

    /**
     * Called on the main thread from [android.app.Service.onStartCommand] before it returns.
     * A stored open bar becomes the links notification. Anything else is started and removed
     * in this call so the shade stays empty. [applyNotices] also runs on the main thread.
     */
    fun enterWatchForeground(service: Service, storedOpen: Boolean?) {
        watchService = service
        if (!shadeLoaded) {
            shadeLinks = BarQuickiePolicy.showsForegroundLinks(storedOpen)
            shadeLoaded = true
        }
        if (shadeLinks) {
            showLinksForegroundLocked()
        } else {
            satisfyThenHideLocked(service)
        }
    }

    fun detachWatch(service: Service) {
        if (watchService === service) {
            watchService = null
            barInForeground = false
        }
    }

    suspend fun applyNotices(decision: NoticeDecision, items: List<ShoppingItem>) {
        withContext(Dispatchers.Main.immediate) {
            shadeLoaded = true
            shadeLinks = decision.postBar
            if (decision.postBar) {
                showBarLocked()
                cancel(LIST_ID)
                cancel(SIGN_IN_ID)
                return@withContext
            }
            hideBarLocked()
            when {
                decision.postShopping -> showList(items)
                decision.postSignIn -> showNeedsSignIn()
                decision.clearShopping -> {
                    cancel(LIST_ID)
                    cancel(SIGN_IN_ID)
                }
                decision.dropList -> cancel(LIST_ID)
            }
        }
    }

    fun showList(items: List<ShoppingItem>) {
        cancel(SIGN_IN_ID)
        val plan = NotificationPolicy.plan(items)
        if (!plan.show) {
            cancel(LIST_ID)
            return
        }
        if (!notificationsAllowed()) return
        try {
            NotificationManagerCompat.from(context).notify(LIST_ID, buildList(plan))
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
    }

    fun cancelList() {
        cancel(LIST_ID)
    }

    fun cancelNeedsSignIn() {
        cancel(SIGN_IN_ID)
    }

    fun showNeedsSignIn() {
        cancel(LIST_ID)
        if (!notificationsAllowed()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_cart)
            .setColor(0xFF2E7D32.toInt()) // header tint; status bar stays white
            .setContentTitle(context.getString(R.string.channel_name))
            .setContentText(context.getString(R.string.needs_sign_in))
            .setContentIntent(openAppPending())
            .setAutoCancel(true)
            .setOngoing(false)
            .setOnlyAlertOnce(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(SIGN_IN_ID, notification)
        } catch (_: SecurityException) {
            // Can't post. The screen still asks for the PIN.
        }
    }

    private fun buildList(plan: NotificationPlan): android.app.Notification {
        val open = openAppPending()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_cart)
            .setColor(0xFF2E7D32.toInt()) // header tint; status bar stays white
            .setContentTitle(context.getString(R.string.channel_name))
            .setContentText(plan.collapsedText)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomBigContentView(bigView(plan, open))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (plan.offerPurchased) {
            builder.addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_stat_bag,
                    context.getString(R.string.action_purchased),
                    actionPending(ShoppingActions.PURCHASED, "shoppinglist://purchased", PURCHASED_CODE)
                ).build()
            )
        }
        return builder.build()
    }

    private fun showLinksForegroundLocked() {
        val service = watchService ?: return
        promote(service, BAR_ID, buildBar())
        barInForeground = true
        cancel(WATCH_ID)
        cancel(LIST_ID)
        cancel(SIGN_IN_ID)
    }

    private fun showBarLocked() {
        val notification = buildBar()
        val service = watchService
        if (service != null) {
            val becomingOpen = !barInForeground
            try {
                if (becomingOpen) postBar(notification)
                promote(service, BAR_ID, notification)
                barInForeground = true
                cancel(WATCH_ID)
                return
            } catch (error: RuntimeException) {
                if (!startBlocked(error)) throw error
            }
        }
        postBar(notification)
        barInForeground = false
    }

    /** startForegroundService still requires startForeground, then the shade is cleared. */
    private fun satisfyThenHideLocked(service: Service) {
        promote(service, WATCH_ID, buildEphemeral())
        try {
            ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (error: RuntimeException) {
            if (!startBlocked(error)) throw error
        }
        barInForeground = false
        cancel(BAR_ID)
        cancel(WATCH_ID)
    }

    private fun hideBarLocked() {
        val service = watchService
        if (service != null) {
            try {
                ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
            } catch (error: RuntimeException) {
                if (!startBlocked(error)) throw error
            }
        }
        barInForeground = false
        cancel(BAR_ID)
        cancel(WATCH_ID)
    }

    private fun postBar(notification: Notification) {
        if (!notificationsAllowed()) return
        try {
            NotificationManagerCompat.from(context).notify(BAR_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
    }

    private fun promote(service: Service, id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            service.startForeground(
                id,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            service.startForeground(id, notification)
        }
    }

    private fun buildEphemeral(): Notification {
        return NotificationCompat.Builder(context, HANDSHAKE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_martini)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    private fun buildBar(): android.app.Notification {
        val open = openAppPending(BAR_OPEN_CODE)
        val builder = NotificationCompat.Builder(context, BarQuickiePolicy.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_martini)
            .setColor(context.getColor(R.color.bar_quickie_red))
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(BarQuickiePolicy.COLLAPSED_TEXT)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomBigContentView(barLinksView())
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        martiniLarge()?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    private fun barLinksView(): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_bar)
        for (index in BarQuickiePolicy.links.indices) {
            val link = BarQuickiePolicy.links[index]
            views.setTextViewText(BAR_LINK_IDS[index], link.label)
            views.setOnClickPendingIntent(BAR_LINK_IDS[index], browsePending(link.url, index))
        }
        return views
    }

    private fun browsePending(url: String, index: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return PendingIntent.getActivity(
            context,
            BAR_LINK_CODE + index,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun martiniLarge(): Bitmap? {
        cachedLarge?.let { return it }
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_martini_large) ?: return null
        val size = (64 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        cachedLarge = bitmap
        return bitmap
    }

    private fun bigView(plan: NotificationPlan, open: PendingIntent): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_shopping)
        for (index in ROW_IDS.indices) {
            val row = plan.rows.getOrNull(index)
            if (row == null) {
                views.setViewVisibility(ROW_IDS[index], View.GONE)
                continue
            }
            views.setViewVisibility(ROW_IDS[index], View.VISIBLE)
            views.setTextViewText(LABEL_IDS[index], row.label)
            views.setTextViewText(CHECK_IDS[index], if (row.done) "☑" else "☐")
            val flags = if (row.done) {
                Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
            } else {
                Paint.ANTI_ALIAS_FLAG
            }
            views.setInt(LABEL_IDS[index], "setPaintFlags", flags)
            views.setViewVisibility(
                TAG_IDS[index],
                if (row.doubleCheck) View.VISIBLE else View.GONE
            )
            val toggle = togglePending(row)
            views.setOnClickPendingIntent(ROW_IDS[index], toggle)
            views.setOnClickPendingIntent(CHECK_IDS[index], toggle)
        }
        if (plan.moreText == null) {
            views.setViewVisibility(R.id.more, View.GONE)
        } else {
            views.setViewVisibility(R.id.more, View.VISIBLE)
            views.setTextViewText(R.id.more, plan.moreText)
            views.setOnClickPendingIntent(R.id.more, open)
        }
        return views
    }

    private fun togglePending(item: ShoppingItem): PendingIntent {
        val intent = Intent(context, ShoppingActionReceiver::class.java).apply {
            action = ShoppingActions.TOGGLE
            data = Uri.parse("shoppinglist://item/${Uri.encode(item.id)}")
            putExtra(ShoppingActions.EXTRA_ID, item.id)
            putExtra(ShoppingActions.EXTRA_DONE, !item.done)
        }
        return PendingIntent.getBroadcast(
            context,
            item.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPending(action: String, uri: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, ShoppingActionReceiver::class.java).apply {
            this.action = action
            data = Uri.parse(uri)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openAppPending(requestCode: Int = OPEN_CODE): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationsAllowed(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun cancel(id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
    }

    companion object {
        const val CHANNEL_ID = "shopping_list"
        private const val LEGACY_WATCH_CHANNEL_ID = "bar_watch"
        private const val HANDSHAKE_CHANNEL_ID = "bar_fg"
        private const val LIST_ID = 41
        private const val SIGN_IN_ID = 42
        private const val BAR_ID = 43
        private const val WATCH_ID = 44
        private const val OPEN_CODE = 1000
        private const val PURCHASED_CODE = 1001
        private const val BAR_OPEN_CODE = 1100
        private const val BAR_LINK_CODE = 1200

        private val BAR_LINK_IDS = intArrayOf(
            R.id.link0, R.id.link1, R.id.link2, R.id.link3,
            R.id.link4, R.id.link5, R.id.link6, R.id.link7
        )

        private val ROW_IDS = intArrayOf(
            R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5
        )
        private val CHECK_IDS = intArrayOf(
            R.id.check0, R.id.check1, R.id.check2, R.id.check3, R.id.check4, R.id.check5
        )
        private val LABEL_IDS = intArrayOf(
            R.id.label0, R.id.label1, R.id.label2, R.id.label3, R.id.label4, R.id.label5
        )
        private val TAG_IDS = intArrayOf(
            R.id.tag0, R.id.tag1, R.id.tag2, R.id.tag3, R.id.tag4, R.id.tag5
        )
    }
}
