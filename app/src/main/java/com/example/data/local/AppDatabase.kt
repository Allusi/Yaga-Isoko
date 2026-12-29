package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.data.local.dao.*
import com.example.data.local.entity.*
import com.example.data.local.Converters

@Database(
    entities = [
        UserEntity::class,
        FriendRequestEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        LocalChatEntity::class,
        ProductEntity::class,
        OrderEntity::class,
        StoryEntity::class,
        CallLogEntity::class,
        ProductReviewEntity::class,
        NegotiationEntity::class,
        SellerProfileEntity::class,
        GiftEntity::class
    ],
    version = 18,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun friendRequestDao(): FriendRequestDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun localChatDao(): LocalChatDao
    abstract fun productDao(): ProductDao
    abstract fun orderDao(): OrderDao
    abstract fun storyDao(): StoryDao
    abstract fun callLogDao(): CallLogDao
    abstract fun productReviewDao(): ProductReviewDao
    abstract fun negotiationDao(): NegotiationDao
    abstract fun sellerProfileDao(): SellerProfileDao
    abstract fun giftDao(): GiftDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "yaga_isoko_db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
