package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "friend_requests")
data class FriendRequestEntity(
    @PrimaryKey val requestId: String,
    val senderId: String,
    val senderName: String,
    val senderPhone: String,
    val recipientPhone: String = "",
    val isOutgoing: Boolean = false,
    val senderAvatar: String = "",
    val status: String = "PENDING", // PENDING, ACCEPTED, REJECTED, BLOCKED
    val timestamp: Long = System.currentTimeMillis()
)
