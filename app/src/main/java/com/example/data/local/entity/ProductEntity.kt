package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val productId: String,
    val sellerId: String,
    val sellerName: String,
    val sellerPhone: String,
    val title: String,
    val description: String,
    val price: Double,
    val currency: String = "BIF",
    val category: String,
    val imageUrl: String = "",
    val location: String = "Bujumbura",
    val rating: Float = 4.8f,
    val reviewCount: Int = 12,
    val createdAt: Long = System.currentTimeMillis(),
    val isAvailable: Boolean = true
)
