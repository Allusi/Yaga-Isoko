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
    val imageUrls: List<String> = emptyList(),
    val location: String = "Bujumbura",
    val rating: Float = 4.8f,
    val reviewCount: Int = 12,
    val createdAt: Long = System.currentTimeMillis(),
    val isAvailable: Boolean = true,
    val isFavorite: Boolean = false,
    val isVerifiedSeller: Boolean = true,
    val condition: String = "Brand New",
    val stockCount: Int = 8
)

