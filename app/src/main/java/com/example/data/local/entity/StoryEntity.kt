package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stories")
data class StoryEntity(
    @PrimaryKey val storyId: String,
    val userId: String,
    val userName: String,
    val userAvatar: String = "",
    val mediaUrl: String = "",
    val caption: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + (24 * 60 * 60 * 1000L),
    val viewsCount: Int = 1,
    val isMyStory: Boolean = false
)
