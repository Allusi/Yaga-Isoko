package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entity.StoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StoryDao {
    @Query("SELECT * FROM stories WHERE expiresAt > :now ORDER BY timestamp DESC")
    fun getActiveStories(now: Long = System.currentTimeMillis()): Flow<List<StoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStory(story: StoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStories(stories: List<StoryEntity>)

    @Query("SELECT * FROM stories WHERE storyId = :storyId LIMIT 1")
    suspend fun getStoryById(storyId: String): StoryEntity?

    @Query("SELECT * FROM stories ORDER BY timestamp DESC")
    suspend fun getAllStoriesDirect(): List<StoryEntity>

    @Query("SELECT * FROM stories LIMIT 1")
    suspend fun getAnyStoryDirect(): StoryEntity?

    @Query("UPDATE stories SET viewsCount = viewsCount + 1 WHERE storyId = :storyId")
    suspend fun incrementViewCount(storyId: String)

    @Query("DELETE FROM stories WHERE storyId = :storyId")
    suspend fun deleteStoryById(storyId: String)

    @Query("DELETE FROM stories WHERE storyId IN (:storyIds)")
    suspend fun deleteStoriesByIds(storyIds: List<String>)

    @Query("DELETE FROM stories WHERE expiresAt <= :now")
    suspend fun deleteExpiredStories(now: Long = System.currentTimeMillis())
}
