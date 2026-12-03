package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "seller_profiles")
data class SellerProfileEntity(
    @PrimaryKey val sellerId: String,
    val userId: String,
    val storeName: String,
    val storeCategory: String = "General Store",
    val storeAddress: String = "Bujumbura, Burundi",
    val storeHours: String = "Mon - Sat: 8:00 AM - 6:00 PM",
    val storePhone: String = "",
    val storeBio: String = "",
    val storeLogoUrl: String = "",
    val verified: Boolean = true,
    val rating: Float = 5.0f,
    val totalReviews: Int = 0,
    val totalSales: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

fun SellerProfileEntity?.hasActiveStore(): Boolean {
    return this != null && storeName.trim().isNotBlank()
}
