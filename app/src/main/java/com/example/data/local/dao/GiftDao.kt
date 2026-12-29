package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.GiftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GiftDao {
    @Query("SELECT * FROM gifts ORDER BY createdAt DESC")
    fun getAllGifts(): Flow<List<GiftEntity>>

    @Query("SELECT * FROM gifts ORDER BY createdAt DESC")
    suspend fun getAllGiftsDirect(): List<GiftEntity>

    @Query("SELECT * FROM gifts WHERE giftId = :giftId LIMIT 1")
    suspend fun getGiftById(giftId: String): GiftEntity?

    @Query("SELECT * FROM gifts WHERE orderId = :orderId LIMIT 1")
    suspend fun getGiftByOrderId(orderId: String): GiftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGift(gift: GiftEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGifts(gifts: List<GiftEntity>)

    @Query("UPDATE gifts SET status = :status, updatedAt = :updatedAt WHERE giftId = :giftId")
    suspend fun updateGiftStatus(giftId: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM gifts")
    suspend fun clearAllGifts()
}
