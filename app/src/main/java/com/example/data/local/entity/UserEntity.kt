package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val userId: String,
    val name: String,
    val phone: String = "",
    val location: String = "Bujumbura, Burundi",
    val email: String = "",
    val bio: String = "Hey there! I am using Yaga Isoko Burundi.",
    val avatarUrl: String = "",
    val accountType: String = "PERSONAL", // "PERSONAL" or "BUSINESS"
    val businessName: String = "",
    val businessCategory: String = "",
    val businessAddress: String = "",
    val businessHours: String = "",
    val verified: Boolean = true,
    val isOnboarded: Boolean = false,
    val onlinePresence: Boolean = true,
    val lastSeenTimestamp: Long = 0L,
    val allowContactSync: Boolean = true,
    val allowReadReceipts: Boolean = true,
    val lastBackupTime: Long = 0L,
    val chatWallpaperColor: String = "0xFFE5DDD5",
    val chatWallpaperPattern: String = "None"
)

fun UserEntity?.hasSellerHubProfile(): Boolean {
    return this != null &&
        accountType.equals("BUSINESS", ignoreCase = true) &&
        businessName.trim().isNotBlank()
}


