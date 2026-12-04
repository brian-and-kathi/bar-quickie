package com.brian.shoppinglist.notify

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.brian.shoppinglist.MainActivity
import com.brian.shoppinglist.R
import com.brian.shoppinglist.data.ShoppingItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ShoppingNotifier(private val context: Context) {
    private var cachedLarge: Bitmap? = null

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
        manager.createNotificationChannel(shopping)
        manager.createNotificationChannel(bar)
        manager.deleteNotificationChannel(LEGACY_WATCH_CHANNEL_ID)
        manager.deleteNotificationChannel(HANDSHAKE_CHANNEL_ID)
        manager.deleteNotificationChannel(LEGACY_STATUS_CHANNEL_ID)
    }

    suspend fun applyNotices(decision: NoticeDecision, items: List<ShoppingItem>) {
        withContext(Dispatchers.Main.immediate) {
            if (decision.postBar) {
                postBar(buildBar())
                cancel(WATCH_ID)
                cancel(LIST_ID)
                cancel(SIGN_IN_ID)
                return@withContext
            }
            cancel(BAR_ID)
            cancel(WATCH_ID)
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

    private fun postBar(notification: Notification) {
        if (!notificationsAllowed()) return
        try {
            NotificationManagerCompat.from(context).notify(BAR_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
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
        val shown = plan.rows.size
        val more = plan.moreText != null
        for (index in ROW_IDS.indices) {
            val row = plan.rows.getOrNull(index)
            if (row == null) {
                views.setViewVisibility(ROW_IDS[index], View.GONE)
                views.setViewVisibility(DIV_IDS[index], View.GONE)
                continue
            }
            views.setViewVisibility(ROW_IDS[index], View.VISIBLE)
            val showDivider = index < shown - 1 || (index == shown - 1 && more)
            views.setViewVisibility(DIV_IDS[index], if (showDivider) View.VISIBLE else View.GONE)
            views.setTextViewText(LABEL_IDS[index], row.label)
            views.setViewVisibility(BOX_IDS[index], if (row.done) View.GONE else View.VISIBLE)
            views.setViewVisibility(TICK_IDS[index], if (row.done) View.VISIBLE else View.GONE)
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
            views.setOnClickPendingIntent(ICON_IDS[index], toggle)
            views.setOnClickPendingIntent(LABEL_IDS[index], toggle)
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
        private const val LEGACY_STATUS_CHANNEL_ID = "bar_status"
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
        private val ICON_IDS = intArrayOf(
            R.id.icon0, R.id.icon1, R.id.icon2, R.id.icon3, R.id.icon4, R.id.icon5
        )
        private val BOX_IDS = intArrayOf(
            R.id.box0, R.id.box1, R.id.box2, R.id.box3, R.id.box4, R.id.box5
        )
        private val TICK_IDS = intArrayOf(
            R.id.tick0, R.id.tick1, R.id.tick2, R.id.tick3, R.id.tick4, R.id.tick5
        )
        private val LABEL_IDS = intArrayOf(
            R.id.label0, R.id.label1, R.id.label2, R.id.label3, R.id.label4, R.id.label5
        )
        private val TAG_IDS = intArrayOf(
            R.id.tag0, R.id.tag1, R.id.tag2, R.id.tag3, R.id.tag4, R.id.tag5
        )
        private val DIV_IDS = intArrayOf(
            R.id.div0, R.id.div1, R.id.div2, R.id.div3, R.id.div4, R.id.div5
        )
    }
}
