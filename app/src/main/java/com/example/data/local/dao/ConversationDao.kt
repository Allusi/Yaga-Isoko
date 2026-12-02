package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entity.ConversationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY lastMessageTime DESC")
    fun getAllConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations")
    suspend fun getAllConversationsDirect(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE conversationId = :id")
    suspend fun getConversationById(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE participantId = :participantId LIMIT 1")
    suspend fun getConversationByParticipantDirect(participantId: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE participantPhone = :phone LIMIT 1")
    suspend fun getConversationByParticipantPhoneDirect(phone: String): ConversationEntity?

    @Query("UPDATE conversations SET isOnline = :isOnline WHERE conversationId = :id")
    suspend fun updateOnlineStatus(id: String, isOnline: Boolean)

    @Query("UPDATE conversations SET isOnline = :isOnline WHERE participantPhone = :phone")
    suspend fun updateOnlineStatusByPhone(phone: String, isOnline: Boolean)

    @Query("UPDATE conversations SET isOnline = :isOnline, lastSeenTimestamp = :lastSeen WHERE conversationId = :id")
    suspend fun updateOnlineAndLastSeen(id: String, isOnline: Boolean, lastSeen: Long)

    @Query("UPDATE conversations SET isOnline = :isOnline, lastSeenTimestamp = :lastSeen WHERE participantPhone = :phone")
    suspend fun updateOnlineAndLastSeenByPhone(phone: String, isOnline: Boolean, lastSeen: Long)

    @Query("UPDATE conversations SET isOnline = 0 WHERE isGroup = 0")
    suspend fun resetAllOnlineStatuses()

    @Query("UPDATE conversations SET participantName = :name, participantAvatar = :avatar WHERE conversationId = :id")
    suspend fun updateParticipantProfile(id: String, name: String, avatar: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET lastMessage = :lastMessage, lastMessageTime = :timestamp WHERE conversationId = :id")
    suspend fun updateLastMessage(id: String, lastMessage: String, timestamp: Long)

    @Query("UPDATE conversations SET lastMessage = :lastMessage, lastMessageTime = :timestamp, lastMessageStatus = :status, isLastMessageOutgoing = :isOutgoing WHERE conversationId = :id")
    suspend fun updateLastMessageDetails(id: String, lastMessage: String, timestamp: Long, status: String, isOutgoing: Boolean)

    @Query("UPDATE conversations SET lastMessageStatus = :status WHERE conversationId = :id")
    suspend fun updateLastMessageStatus(id: String, status: String)

    @Query("UPDATE conversations SET isTyping = :isTyping WHERE conversationId = :id")
    suspend fun updateTypingStatus(id: String, isTyping: Boolean)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE conversationId = :id")
    suspend fun resetUnreadCount(id: String)

    @Query("UPDATE conversations SET unreadCount = unreadCount + 1 WHERE conversationId = :id")
    suspend fun incrementUnreadCount(id: String)

    @Query("UPDATE conversations SET memberIds = :memberIds, adminIds = :adminIds, memberCount = :count WHERE conversationId = :id")
    suspend fun updateGroupMembers(id: String, memberIds: String, adminIds: String, count: Int)

    @Query("UPDATE conversations SET groupTitle = :groupTitle, groupDescription = :groupDescription WHERE conversationId = :id")
    suspend fun updateGroupDetails(id: String, groupTitle: String, groupDescription: String)

    @Query("UPDATE conversations SET isPinned = :isPinned WHERE conversationId = :id")
    suspend fun updatePinnedStatus(id: String, isPinned: Boolean)

    @Query("UPDATE conversations SET unreadCount = :unreadCount WHERE conversationId = :id")
    suspend fun updateUnreadCount(id: String, unreadCount: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversations(conversations: List<ConversationEntity>)

    @Query("DELETE FROM conversations WHERE conversationId = :id")
    suspend fun deleteConversation(id: String)
}
