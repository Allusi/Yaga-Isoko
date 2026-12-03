package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.SellerProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SellerProfileDao {
    @Query("SELECT * FROM seller_profiles WHERE userId = :userId OR sellerId = :userId LIMIT 1")
    fun getSellerProfileFlow(userId: String): Flow<SellerProfileEntity?>

    @Query("SELECT * FROM seller_profiles WHERE userId = :userId OR sellerId = :userId LIMIT 1")
    suspend fun getSellerProfileDirect(userId: String): SellerProfileEntity?

    @Query("SELECT * FROM seller_profiles LIMIT 1")
    fun getCurrentSellerProfileFlow(): Flow<SellerProfileEntity?>

    @Query("SELECT * FROM seller_profiles LIMIT 1")
    suspend fun getCurrentSellerProfileDirect(): SellerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(profile: SellerProfileEntity)

    @Query("DELETE FROM seller_profiles WHERE userId = :userId OR sellerId = :userId")
    suspend fun deleteSellerProfile(userId: String)

    @Query("DELETE FROM seller_profiles")
    suspend fun clearAll()
}
