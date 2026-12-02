package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.example.data.local.AppDatabase
import com.example.data.repository.YagaRepository
import com.example.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DirectReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationHelper.ACTION_DIRECT_REPLY) return

        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val replyText = results.getCharSequence(NotificationHelper.KEY_TEXT_REPLY)?.toString()
        val conversationId = intent.getStringExtra(NotificationHelper.EXTRA_CONVERSATION_ID)
        val senderName = intent.getStringExtra("EXTRA_SENDER_NAME") ?: "Chat"

        if (replyText.isNullOrBlank() || conversationId.isNullOrEmpty()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context.applicationContext)
                val repository = YagaRepository(db)
                repository.sendMessage(conversationId, replyText)

                // Show confirmation in notification bar
                NotificationHelper.showReplyConfirmationNotification(
                    context = context,
                    conversationId = conversationId,
                    senderName = senderName,
                    replyText = replyText
                )
            } catch (e: Exception) {
                android.util.Log.e("DirectReplyReceiver", "Failed to process direct reply: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
