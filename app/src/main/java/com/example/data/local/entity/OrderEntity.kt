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
    val buyerName: String = "Customer",
    val buyerPhone: String = "",
    val sellerId: String,
    val sellerName: String,
    val quantity: Int = 1,
    val deliveryAddress: String = "Bujumbura Mairie",
    val paymentMethod: String = "Pay on Delivery (COD)",
    val notes: String = "",
    val status: String = "PENDING", // PENDING, CONFIRMED, SHIPPED, DELIVERED
    val createdAt: Long = System.currentTimeMillis(),
    val rating: Int? = null,
    val reviewComment: String? = null,
    val sellerResponse: String? = null
)

