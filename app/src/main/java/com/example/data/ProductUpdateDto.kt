package com.example.data

import com.example.data.local.entity.ProductEntity
import org.json.JSONObject

/**
 * Data model for inserting and updating Products in Supabase rest/v1/products.
 * Maps Kotlin camelCase fields (e.g. [ProductEntity.createdAt], [ProductEntity.sellerId])
 * to Supabase 'snake_case' column definitions (e.g. 'created_at', 'seller_id').
 */
data class ProductUpdateDto(
    val id: String,
    val product_id: String = id,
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

    /**
     * Serializes to a strictly snake_case JSONObject for Supabase REST API insertion/upsert/patch operations.
     */
    fun toSnakeCaseJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("product_id", product_id)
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
        put("rating", rating.toDouble())
        put("review_count", review_count)
        put("created_at", created_at)
        put("is_available", is_available)
        put("condition", condition)
        put("stock_count", stock_count)
    }

    /**
     * Serializes to a camelCase JSONObject for tables created with double-quoted column names.
     * Includes dual key aliases to satisfy NOT NULL constraints on both camelCase and snake_case schema definitions.
     */
    fun toCamelCaseJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("productId", id)
        put("product_id", product_id)
        put("sellerId", seller_id)
        put("seller_id", seller_id)
        put("sellerName", seller_name)
        put("seller_name", seller_name)
        put("sellerPhone", seller_phone)
        put("seller_phone", seller_phone)
        put("title", title)
        put("description", description)
        put("price", price)
        put("currency", currency)
        put("category", category)
        put("imageUrl", image_url)
        put("image_url", image_url)
        put("location", location)
        put("rating", rating.toDouble())
        put("reviewCount", review_count)
        put("review_count", review_count)
        put("createdAt", created_at)
        put("created_at", created_at)
        put("isAvailable", is_available)
        put("is_available", is_available)
        put("condition", condition)
        put("stockCount", stock_count)
        put("stock_count", stock_count)
    }

    companion object {
        fun fromEntity(product: ProductEntity): ProductUpdateDto {
            return ProductUpdateDto(
                id = product.productId,
                product_id = product.productId,
                seller_id = product.sellerId,
                seller_name = product.sellerName,
                seller_phone = product.sellerPhone,
                title = product.title,
                description = product.description,
                price = product.price,
                currency = product.currency,
                category = product.category,
                image_url = if (product.imageUrls.isNotEmpty()) product.imageUrls.joinToString(",") else "",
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
