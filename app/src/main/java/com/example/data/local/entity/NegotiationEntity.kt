package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "negotiations")
data class NegotiationEntity(
    @PrimaryKey val negotiationId: String,
    val productId: String,
    val productTitle: String,
    val productPrice: Double,
    val buyerId: String,
    val buyerName: String,
    val sellerId: String,
    val sellerName: String,
    val bidPrice: Double,
    val status: String = "PENDING", // PENDING, ACCEPTED, DECLINED, COMPLETED
    val createdAt: Long = System.currentTimeMillis()
)
