package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    private const val CHANNEL_CHATS = "chat_messages"
    private const val CHANNEL_ORDERS = "marketplace_orders"
    private const val CHANNEL_FRIENDS = "friend_requests"

    var isEnabled: Boolean = true
    var chatAlertsEnabled: Boolean = true
    var marketAlertsEnabled: Boolean = true

    fun init(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val chatChannel = NotificationChannel(
                CHANNEL_CHATS,
                "Chat Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for incoming chat messages"
                enableVibration(true)
            }

            val orderChannel = NotificationChannel(
                CHANNEL_ORDERS,
                "Marketplace Orders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for new orders and status updates"
                enableVibration(true)
            }

            val friendChannel = NotificationChannel(
                CHANNEL_FRIENDS,
                "Friend Requests",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for new friend connections"
            }

            notificationManager.createNotificationChannel(chatChannel)
            notificationManager.createNotificationChannel(orderChannel)
            notificationManager.createNotificationChannel(friendChannel)
        }
    }

    fun showChatNotification(context: Context, senderName: String, text: String, conversationId: String) {
        showNotification(
            context = context,
            channelId = CHANNEL_CHATS,
            notificationId = conversationId.hashCode(),
            title = senderName,
            content = text
        )
    }

    fun showOrderNotification(context: Context, orderId: String, title: String, text: String) {
        showNotification(
            context = context,
            channelId = CHANNEL_ORDERS,
            notificationId = orderId.hashCode(),
            title = title,
            content = text
        )
    }

    fun showFriendNotification(context: Context, requestId: String, title: String, text: String) {
        showNotification(
            context = context,
            channelId = CHANNEL_FRIENDS,
            notificationId = requestId.hashCode(),
            title = title,
            content = text
        )
    }

    private fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        content: String
    ) {
        if (!isEnabled) return
        if (channelId == CHANNEL_CHATS && !chatAlertsEnabled) return
        if (channelId == CHANNEL_ORDERS && !marketAlertsEnabled) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(notificationId, builder.build())
    }
}
