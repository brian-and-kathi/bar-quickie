package com.brian.shoppinglist.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.brian.shoppinglist.MainActivity
import com.brian.shoppinglist.R
import com.brian.shoppinglist.data.ShoppingItem

class ShoppingNotifier(private val context: Context) {

    fun ensureChannel() {
        val channel = NotificationChannelCompat.Builder(
            CHANNEL_ID,
            NotificationManagerCompat.IMPORTANCE_DEFAULT
        )
            .setName(context.getString(R.string.channel_name))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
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
            .setContentTitle(context.getString(R.string.app_name))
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
            .setContentTitle(context.getString(R.string.app_name))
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

    private fun openAppPending(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            OPEN_CODE,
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
        private const val LIST_ID = 41
        private const val SIGN_IN_ID = 42
        private const val OPEN_CODE = 1000
        private const val PURCHASED_CODE = 1001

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
