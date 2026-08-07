package com.example.data

import com.example.data.local.entity.ProductEntity
import org.json.JSONObject

data class ProductUpdateDto(
    val id: String,
    val seller_id: String,
    val seller_name: String,
    val seller_phone: String,
    val title: String,
    val description: String,
    val price: Double,
    val currency: String = "BIF",
    val category: String,
    val image_url: String = "",
    val location: String = "Bujumbura",
    val rating: Float = 4.8f,
    val review_count: Int = 12,
    val created_at: Long = System.currentTimeMillis(),
    val is_available: Boolean = true,
    val condition: String = "Brand New",
    val stock_count: Int = 8
) {
    fun toJsonObject(): JSONObject = toSnakeCaseJsonObject()

    fun toSnakeCaseJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("product_id", id)
        put("seller_id", seller_id)
        put("seller_name", seller_name)
        put("seller_phone", seller_phone)
        put("title", title)
        put("description", description)
        put("price", price)
        put("currency", currency)
        put("category", category)
        put("image_url", image_url)
        put("location", location)
        put("rating", rating)
        put("review_count", review_count)
        put("created_at", created_at)
        put("is_available", is_available)
        put("condition", condition)
        put("stock_count", stock_count)
    }

    fun toCamelCaseJsonObject(): JSONObject = JSONObject().apply {
        put("productId", id)
        put("sellerId", seller_id)
        put("sellerName", seller_name)
        put("sellerPhone", seller_phone)
        put("title", title)
        put("description", description)
        put("price", price)
        put("currency", currency)
        put("category", category)
        put("imageUrl", image_url)
        put("location", location)
        put("rating", rating)
        put("reviewCount", review_count)
        put("createdAt", created_at)
    }

    companion object {
        fun fromEntity(product: ProductEntity): ProductUpdateDto {
            return ProductUpdateDto(
                id = product.productId,
                seller_id = product.sellerId,
                seller_name = product.sellerName,
                seller_phone = product.sellerPhone,
                title = product.title,
                description = product.description,
                price = product.price,
                currency = product.currency,
                category = product.category,
                image_url = product.imageUrls.firstOrNull() ?: "",
                location = product.location,
                rating = product.rating,
                review_count = product.reviewCount,
                created_at = product.createdAt,
                is_available = product.isAvailable,
                condition = product.condition,
                stock_count = product.stockCount
            )
        }
    }
}
