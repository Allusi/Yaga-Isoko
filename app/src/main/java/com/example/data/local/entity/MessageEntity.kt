package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val messageId: String,
    val conversationId: String,
    val senderId: String,
    val text: String,
    val mediaUrl: String = "",
    val mediaType: String = "NONE", // NONE, IMAGE, DOCUMENT
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "READ", // SENT, DELIVERED, READ
    val isOutgoing: Boolean = true,
    val reactions: String = ""
)
