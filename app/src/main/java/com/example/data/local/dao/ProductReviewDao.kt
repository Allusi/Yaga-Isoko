package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.ProductReviewEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductReviewDao {
    @Query("SELECT * FROM product_reviews WHERE productId = :productId ORDER BY createdAt DESC")
    fun getReviewsForProduct(productId: String): Flow<List<ProductReviewEntity>>

    @Query("SELECT * FROM product_reviews WHERE productId = :productId ORDER BY createdAt DESC")
    suspend fun getReviewsForProductDirect(productId: String): List<ProductReviewEntity>

    @Query("SELECT * FROM product_reviews ORDER BY createdAt DESC")
    suspend fun getAllReviewsDirect(): List<ProductReviewEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReview(review: ProductReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviews(reviews: List<ProductReviewEntity>)
}
