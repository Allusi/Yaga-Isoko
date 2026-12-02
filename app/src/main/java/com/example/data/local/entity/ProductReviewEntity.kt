package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "product_reviews")
data class ProductReviewEntity(
    @PrimaryKey val reviewId: String,
    val productId: String,
    val userId: String,
    val userName: String = "Verified Buyer",
    val userAvatarUrl: String = "",
    val rating: Int = 5,
    val comment: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
