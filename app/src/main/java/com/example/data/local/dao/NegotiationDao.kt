package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entity.NegotiationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NegotiationDao {
    @Query("SELECT * FROM negotiations ORDER BY createdAt DESC")
    fun getAllNegotiations(): Flow<List<NegotiationEntity>>

    @Query("SELECT * FROM negotiations ORDER BY createdAt DESC")
    suspend fun getAllNegotiationsDirect(): List<NegotiationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNegotiation(negotiation: NegotiationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNegotiations(negotiations: List<NegotiationEntity>)

    @Query("SELECT * FROM negotiations WHERE productId = :productId ORDER BY createdAt DESC")
    fun getNegotiationsForProduct(productId: String): Flow<List<NegotiationEntity>>

    @Query("SELECT * FROM negotiations WHERE productId = :productId AND buyerId = :buyerId LIMIT 1")
    suspend fun getNegotiationForProductAndBuyer(productId: String, buyerId: String): NegotiationEntity?

    @Query("SELECT * FROM negotiations WHERE negotiationId = :negotiationId")
    suspend fun getNegotiationById(negotiationId: String): NegotiationEntity?

    @Query("UPDATE negotiations SET status = :status WHERE negotiationId = :negotiationId")
    suspend fun updateNegotiationStatus(negotiationId: String, status: String)

    @Query("UPDATE negotiations SET bidPrice = :bidPrice, status = :status WHERE negotiationId = :negotiationId")
    suspend fun updateNegotiationBid(negotiationId: String, bidPrice: Double, status: String)
}
