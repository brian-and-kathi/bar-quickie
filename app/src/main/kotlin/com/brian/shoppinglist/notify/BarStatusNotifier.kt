package com.brian.shoppinglist.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.brian.shoppinglist.MainActivity
import com.brian.shoppinglist.R
import com.brian.shoppinglist.push.BarStatusCopy
import java.time.ZoneId
import java.util.Locale

class BarStatusNotifier(private val context: Context) {

    fun ensureChannel() {
        val channel = NotificationChannelCompat.Builder(channelId(), NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.channel_bar_status_name))
            .setDescription(context.getString(R.string.channel_bar_status_desc))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    fun showOpen(openUntil: String) {
        val detail = BarStatusCopy.openDetail(openUntil, ZoneId.systemDefault(), Locale.getDefault())
        show(BarStatusCopy.OPEN_TITLE, detail)
    }

    fun showClosed() {
        show(BarStatusCopy.CLOSED_TITLE, BarStatusCopy.CLOSED_DETAIL)
    }

    private fun show(title: String, detail: String) {
        ensureChannel()
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, channelId())
            .setSmallIcon(R.drawable.ic_stat_bar)
            .setColor(ContextCompat.getColor(context, R.color.amber))
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(openApp())
            .setAutoCancel(false)
            .setOngoing(false)
            .setOnlyAlertOnce(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
    }

    private fun channelId(): String = context.getString(R.string.channel_bar_status_id)

    private fun openApp(): PendingIntent {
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

    companion object {
        const val NOTIFICATION_ID = 43
        private const val OPEN_CODE = 1100
    }
}
