package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "gifts")
data class GiftEntity(
    @PrimaryKey val giftId: String,
    val orderId: String,
    val productId: String,
    val productTitle: String,
    val productImageUrl: String = "",
    val productPrice: Double = 0.0,
    val currency: String = "BIF",
    val quantity: Int = 1,
    val senderId: String,
    val senderName: String,
    val senderPhone: String = "",
    val recipientId: String,
    val recipientName: String,
    val recipientPhone: String = "",
    val sellerId: String,
    val sellerName: String,
    val occasionTag: String = "Celebration",
    val wrapTheme: String = "ROYAL_GOLD",
    val personalNote: String = "",
    val isSurpriseHidden: Boolean = true,
    val isSecretAdmirer: Boolean = false,
    val paymentMethod: String = "Lumicash Mobile Money",
    val paymentReference: String = "",
    val deliveryMethod: String = "STANDARD",
    val deliveryAddress: String = "",
    /**
     * Lifecycle:
     * PENDING_RECIPIENT -> ACCEPTED -> CONFIRMED -> SHIPPED -> DELIVERED
     * or DECLINED (before shipping, restores stock)
     */
    val status: String = "PENDING_RECIPIENT",
    val thankYouNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val unwrappedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val unlockTimestamp: Long? = null,
    val includeHandwrittenCard: Boolean = false,
    val customCardMessage: String = "",
    val variantPreference: String = ""
) {
    fun isLockedBySchedule(now: Long = System.currentTimeMillis()): Boolean {
        return unlockTimestamp != null && unlockTimestamp > now
    }
}

data class GiftRecipientTarget(
    val userId: String,
    val name: String,
    val phone: String = "",
    val avatarUrl: String = ""
)

