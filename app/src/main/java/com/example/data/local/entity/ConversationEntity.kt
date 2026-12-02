package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val conversationId: String,
    val participantId: String,
    val participantName: String,
    val participantPhone: String,
    val participantAvatar: String = "",
    val lastMessage: String = "",
    val lastMessageTime: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0,
    val isOnline: Boolean = false,
    val lastSeenTimestamp: Long = 0L,
    val isTyping: Boolean = false,
    val isPinned: Boolean = false,
    val isGroup: Boolean = false,
    val groupTitle: String = "",
    val groupAvatar: String = "",
    val groupDescription: String = "",
    val adminIds: String = "",
    val memberIds: String = "",
    val memberCount: Int = 1,
    val lastMessageStatus: String = "READ",
    val isLastMessageOutgoing: Boolean = false
)
