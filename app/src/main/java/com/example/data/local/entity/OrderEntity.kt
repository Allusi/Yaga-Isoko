package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "orders")
data class OrderEntity(
    @PrimaryKey val orderId: String,
    val productId: String,
    val productTitle: String,
    val productPrice: Double,
    val buyerId: String,
    val sellerId: String,
    val sellerName: String,
    val status: String = "PENDING", // PENDING, CONFIRMED, SHIPPED, DELIVERED
    val createdAt: Long = System.currentTimeMillis()
)
