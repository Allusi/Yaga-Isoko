package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entity.FriendRequestEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FriendRequestDao {
    @Query("SELECT * FROM friend_requests ORDER BY timestamp DESC")
    fun getAllRequests(): Flow<List<FriendRequestEntity>>

    @Query("SELECT * FROM friend_requests WHERE requestId = :requestId LIMIT 1")
    suspend fun getRequestByIdDirect(requestId: String): FriendRequestEntity?

    @Query("SELECT * FROM friend_requests WHERE senderPhone = :phone LIMIT 1")
    suspend fun getRequestBySenderPhoneDirect(phone: String): FriendRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRequest(request: FriendRequestEntity)

    @Query("UPDATE friend_requests SET status = :status WHERE requestId = :requestId")
    suspend fun updateStatus(requestId: String, status: String)

    @Query("DELETE FROM friend_requests WHERE requestId = :requestId")
    suspend fun deleteRequest(requestId: String)
}
