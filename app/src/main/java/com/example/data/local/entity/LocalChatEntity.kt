package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_chats")
data class LocalChatEntity(
    @PrimaryKey val chatId: String,
    val conversationId: String,
    val senderId: String,
    val recipientId: String = "",
    val messageText: String,
    val mediaUrl: String = "",
    val mediaType: String = "NONE", // NONE, IMAGE, DOCUMENT, VOICE
    val timestamp: Long = System.currentTimeMillis(),
    val isSynced: Boolean = true,
    val syncStatus: String = "SYNCED", // SYNCED, PENDING, FAILED
    val isOutgoing: Boolean = true,
    val reactions: String = ""
)
