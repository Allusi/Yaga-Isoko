package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entity.LocalChatEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalChatDao {
    @Query("SELECT * FROM local_chats WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun getCachedChatsForConversation(conversationId: String): Flow<List<LocalChatEntity>>

    @Query("SELECT * FROM local_chats WHERE isSynced = 0 ORDER BY timestamp ASC")
    suspend fun getPendingUnsyncedChats(): List<LocalChatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(chat: LocalChatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllChats(chats: List<LocalChatEntity>)

    @Query("UPDATE local_chats SET syncStatus = :status, isSynced = :isSynced WHERE chatId = :chatId")
    suspend fun updateSyncStatus(chatId: String, status: String, isSynced: Boolean)

    @Query("UPDATE local_chats SET syncStatus = :status, isSynced = :isSynced, mediaUrl = :mediaUrl WHERE chatId = :chatId")
    suspend fun updateSyncStatusAndMediaUrl(chatId: String, status: String, isSynced: Boolean, mediaUrl: String)

    @Query("UPDATE local_chats SET messageText = :text WHERE chatId = :chatId")
    suspend fun updateChatText(chatId: String, text: String)

    @Query("DELETE FROM local_chats WHERE chatId = :chatId")
    suspend fun deleteChatById(chatId: String)

    @Query("DELETE FROM local_chats WHERE conversationId = :conversationId")
    suspend fun clearConversationCache(conversationId: String)
}
