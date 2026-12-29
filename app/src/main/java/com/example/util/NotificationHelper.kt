package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object NotificationHelper {
    private const val CHANNEL_CHATS = "chat_messages"
    private const val CHANNEL_ORDERS = "marketplace_orders"
    private const val CHANNEL_FRIENDS = "friend_requests"
    private const val CHANNEL_TEST = "test_alerts"

    const val KEY_TEXT_REPLY = "key_text_reply"
    const val ACTION_DIRECT_REPLY = "com.example.ACTION_DIRECT_REPLY"

    const val EXTRA_TARGET_SCREEN = "EXTRA_TARGET_SCREEN"
    const val EXTRA_CONVERSATION_ID = "EXTRA_CONVERSATION_ID"
    const val EXTRA_PRODUCT_ID = "EXTRA_PRODUCT_ID"
    const val EXTRA_ORDER_ID = "EXTRA_ORDER_ID"

    var isEnabled: Boolean = true
    var chatAlertsEnabled: Boolean = true
    var marketAlertsEnabled: Boolean = true
    var friendAlertsEnabled: Boolean = true
    var soundAndVibrationEnabled: Boolean = true
    var hideNotificationPreviews: Boolean = false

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
                "Marketplace Orders & Products",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for marketplace products, new orders and status updates"
                enableVibration(true)
            }

            val friendChannel = NotificationChannel(
                CHANNEL_FRIENDS,
                "Friend Requests",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for new friend connections"
            }

            val testChannel = NotificationChannel(
                CHANNEL_TEST,
                "System & Test Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Test notifications and system integration updates"
                enableVibration(true)
            }

            notificationManager.createNotificationChannel(chatChannel)
            notificationManager.createNotificationChannel(orderChannel)
            notificationManager.createNotificationChannel(friendChannel)
            notificationManager.createNotificationChannel(testChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!notificationManager.areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sendTestNotification(context: Context): Boolean {
        if (!isEnabled || !hasNotificationPermission(context)) return false

        val previewNote = if (hideNotificationPreviews) "Private preview mode active" else "Notifications, alerts & system permissions are active!"
        showNotification(
            context = context,
            channelId = CHANNEL_TEST,
            notificationId = (System.currentTimeMillis() % 10000).toInt(),
            title = "Yaga Isoko Notification Test",
            content = previewNote,
            targetScreen = "CHAT"
        )
        return true
    }

    fun showChatNotification(
        context: Context,
        senderName: String,
        text: String,
        conversationId: String
    ) {
        if (!isEnabled || !chatAlertsEnabled || !hasNotificationPermission(context)) return

        val notificationId = conversationId.hashCode()

        // Content intent opens directly into the chat conversation screen
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_SCREEN, "CHAT")
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // RemoteInput for inline message replies right in the notification shade
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Type reply...")
            .build()

        val replyIntent = Intent(context, com.example.receiver.DirectReplyReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra("EXTRA_SENDER_NAME", senderName)
        }

        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_foreground,
            "Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val safeContentText = if (hideNotificationPreviews) "New message received (preview hidden)" else text
        val builder = NotificationCompat.Builder(context, CHANNEL_CHATS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (hideNotificationPreviews) "Yaga Chat" else senderName)
            .setContentText(safeContentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(!soundAndVibrationEnabled)
            .setContentIntent(pendingIntent)
            .apply {
                if (!hideNotificationPreviews) addAction(replyAction)
            }
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            notificationManager.notify(notificationId, builder.build())
        } catch (e: Exception) {
            android.util.Log.e("NotificationHelper", "Failed to send chat notification: ${e.message}")
        }
    }

    fun showReplyConfirmationNotification(
        context: Context,
        conversationId: String,
        senderName: String,
        replyText: String
    ) {
        if (!hasNotificationPermission(context)) return

        val notificationId = conversationId.hashCode()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_SCREEN, "CHAT")
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Type reply...")
            .build()

        val replyIntent = Intent(context, com.example.receiver.DirectReplyReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra("EXTRA_SENDER_NAME", senderName)
        }

        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_foreground,
            "Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL_CHATS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(senderName)
            .setContentText("You: $replyText")
            .setSubText("Reply sent")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .addAction(replyAction)
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            notificationManager.notify(notificationId, builder.build())
        } catch (e: Exception) {
            android.util.Log.e("NotificationHelper", "Failed to send reply confirmation: ${e.message}")
        }
    }

    fun showProductNotification(
        context: Context,
        productId: String,
        title: String,
        content: String,
        sellerShopName: String? = null,
        imageUrl: String? = null
    ) {
        if (!isEnabled || !marketAlertsEnabled || !hasNotificationPermission(context)) return

        CoroutineScope(Dispatchers.IO).launch {
            val notificationId = productId.hashCode()

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_SCREEN, "MARKETPLACE")
                putExtra(EXTRA_PRODUCT_ID, productId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            var bitmap: Bitmap? = null
            if (!imageUrl.isNullOrBlank()) {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(imageUrl)
                        .allowHardware(false)
                        .build()
                    val result = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                    bitmap = (result as? BitmapDrawable)?.bitmap
                } catch (e: Exception) {
                    android.util.Log.w("NotificationHelper", "Could not load image for product notification: ${e.message}")
                }
            }

            val shopNameText = if (!sellerShopName.isNullOrBlank()) "Shop: $sellerShopName" else "Isoko Marketplace"

            val builder = NotificationCompat.Builder(context, CHANNEL_ORDERS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(if (hideNotificationPreviews) "Isoko Marketplace" else title)
                .setContentText(if (hideNotificationPreviews) "New product listing available" else content)
                .setSubText(shopNameText)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(!soundAndVibrationEnabled)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            if (bitmap != null) {
                builder.setLargeIcon(bitmap)
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(bitmap)
                        .setSummaryText("$content • $shopNameText")
                )
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                notificationManager.notify(notificationId, builder.build())
            } catch (e: Exception) {
                android.util.Log.e("NotificationHelper", "Failed to send product notification: ${e.message}")
            }
        }
    }

    fun showOrderNotification(
        context: Context,
        orderId: String,
        title: String,
        text: String,
        productId: String? = null,
        sellerShopName: String? = null,
        imageUrl: String? = null
    ) {
        if (!isEnabled || !marketAlertsEnabled || !hasNotificationPermission(context)) return

        CoroutineScope(Dispatchers.IO).launch {
            val notificationId = orderId.hashCode()

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_SCREEN, "ORDER")
                putExtra(EXTRA_ORDER_ID, orderId)
                if (productId != null) putExtra(EXTRA_PRODUCT_ID, productId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            var bitmap: Bitmap? = null
            if (!imageUrl.isNullOrBlank()) {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(imageUrl)
                        .allowHardware(false)
                        .build()
                    val result = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                    bitmap = (result as? BitmapDrawable)?.bitmap
                } catch (e: Exception) {
                    android.util.Log.w("NotificationHelper", "Could not load order image: ${e.message}")
                }
            }

            val shopText = if (!sellerShopName.isNullOrBlank()) "Shop: $sellerShopName" else "Isoko Order"

            val builder = NotificationCompat.Builder(context, CHANNEL_ORDERS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(if (hideNotificationPreviews) "Isoko Order Update" else title)
                .setContentText(if (hideNotificationPreviews) "Tap to view order details" else text)
                .setSubText(shopText)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(!soundAndVibrationEnabled)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            if (bitmap != null) {
                builder.setLargeIcon(bitmap)
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(bitmap)
                        .setSummaryText("$text • $shopText")
                )
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                notificationManager.notify(notificationId, builder.build())
            } catch (e: Exception) {
                android.util.Log.e("NotificationHelper", "Failed to send order notification: ${e.message}")
            }
        }
    }

    fun showFriendNotification(
        context: Context,
        requestId: String,
        title: String,
        text: String
    ) {
        if (!friendAlertsEnabled) return
        showNotification(
            context = context,
            channelId = CHANNEL_FRIENDS,
            notificationId = requestId.hashCode(),
            title = if (hideNotificationPreviews) "Yaga Friends" else title,
            content = if (hideNotificationPreviews) "New friend request activity" else text,
            targetScreen = "FRIENDS"
        )
    }

    fun showGiftNotification(
        context: Context,
        giftId: String,
        title: String,
        text: String
    ) {
        if (!isEnabled || !marketAlertsEnabled || !hasNotificationPermission(context)) return
        showNotification(
            context = context,
            channelId = CHANNEL_ORDERS,
            notificationId = ("gift_$giftId").hashCode(),
            title = if (hideNotificationPreviews) "Yaga Surprise Gift" else title,
            content = if (hideNotificationPreviews) "Someone sent you a surprise gift! Tap to open." else text,
            targetScreen = "GIFTS"
        )
    }

    fun showLowStockWarningNotification(
        context: Context,
        productId: String,
        productTitle: String,
        currentStock: Int,
        imageUrl: String? = null
    ) {
        if (!isEnabled || !marketAlertsEnabled || !hasNotificationPermission(context)) return

        CoroutineScope(Dispatchers.IO).launch {
            val notificationId = ("low_stock_" + productId).hashCode()

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_SCREEN, "MARKETPLACE")
                putExtra(EXTRA_PRODUCT_ID, productId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ORDERS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("⚠️ Low Stock Warning!")
                .setContentText("Only $currentStock left in stock for '$productTitle'")
                .setSubText("Inventory Alert")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(!soundAndVibrationEnabled)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            var bitmap: Bitmap? = null
            if (!imageUrl.isNullOrBlank()) {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(imageUrl)
                        .allowHardware(false)
                        .build()
                    val result = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                    bitmap = (result as? BitmapDrawable)?.bitmap
                } catch (e: Exception) {
                    android.util.Log.w("NotificationHelper", "Could not load image for stock warning: ${e.message}")
                }
            }
            if (bitmap != null) {
                builder.setLargeIcon(bitmap)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                notificationManager.notify(notificationId, builder.build())
            } catch (e: Exception) {
                android.util.Log.e("NotificationHelper", "Failed to send stock warning: ${e.message}")
            }
        }
    }

    fun showNegotiationNotification(
        context: Context,
        negotiationId: String,
        title: String,
        text: String,
        productId: String,
        imageUrl: String? = null
    ) {
        if (!isEnabled || !marketAlertsEnabled || !hasNotificationPermission(context)) return

        CoroutineScope(Dispatchers.IO).launch {
            val notificationId = negotiationId.hashCode()

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_SCREEN, "CHAT")
                putExtra(EXTRA_PRODUCT_ID, productId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ORDERS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText("Offer & Bids")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(!soundAndVibrationEnabled)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            var bitmap: Bitmap? = null
            if (!imageUrl.isNullOrBlank()) {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(imageUrl)
                        .allowHardware(false)
                        .build()
                    val result = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                    bitmap = (result as? BitmapDrawable)?.bitmap
                } catch (e: Exception) {
                    android.util.Log.w("NotificationHelper", "Could not load image for negotiation: ${e.message}")
                }
            }
            if (bitmap != null) {
                builder.setLargeIcon(bitmap)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                notificationManager.notify(notificationId, builder.build())
            } catch (e: Exception) {
                android.util.Log.e("NotificationHelper", "Failed to send negotiation notification: ${e.message}")
            }
        }
    }

    private fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        content: String,
        targetScreen: String = "CHAT"
    ) {
        if (!isEnabled) return
        if (channelId == CHANNEL_CHATS && !chatAlertsEnabled) return
        if (channelId == CHANNEL_ORDERS && !marketAlertsEnabled) return
        if (channelId == CHANNEL_FRIENDS && !friendAlertsEnabled) return
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_SCREEN, targetScreen)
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
            .setSilent(!soundAndVibrationEnabled)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            notificationManager.notify(notificationId, builder.build())
        } catch (e: Exception) {
            android.util.Log.e("NotificationHelper", "Failed to send notification: ${e.message}")
        }
    }
}
