package com.example.data.database

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// 1. Entities
@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val url: String,
    val title: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val message: String,
    val sectionId: String,
    val postUrl: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

// 2. DAOs
@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY timestamp DESC")
    fun getAllBookmarks(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteBookmarkByUrl(url: String)

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url LIMIT 1)")
    fun isBookmarkedFlow(url: String): Flow<Boolean>
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun getAllNotifications(): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: String)

    @Query("DELETE FROM notifications")
    suspend fun clearAllNotifications()
}

// 3. Database
@Database(entities = [BookmarkEntity::class, NotificationEntity::class], version = 1, exportSchema = false)
abstract class ForumDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        @Volatile
        private var INSTANCE: ForumDatabase? = null

        fun getDatabase(context: Context): ForumDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ForumDatabase::class.java,
                    "tunisia_sat_db"
                ).fallbackToDestructiveMigration()
                 .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

// 4. Repository Pattern
class ForumRepository(private val db: ForumDatabase) {
    val bookmarks: Flow<List<BookmarkEntity>> = db.bookmarkDao().getAllBookmarks()
    val notifications: Flow<List<NotificationEntity>> = db.notificationDao().getAllNotifications()

    suspend fun addBookmark(url: String, title: String) {
        db.bookmarkDao().insertBookmark(BookmarkEntity(url, title))
    }

    suspend fun removeBookmark(url: String) {
        db.bookmarkDao().deleteBookmarkByUrl(url)
    }

    fun isBookmarked(url: String): Flow<Boolean> {
        return db.bookmarkDao().isBookmarkedFlow(url)
    }

    suspend fun addNotification(id: String, title: String, message: String, sectionId: String, postUrl: String) {
        db.notificationDao().insertNotification(
            NotificationEntity(id, title, message, sectionId, postUrl)
        )
    }

    suspend fun markNotificationRead(id: String) {
        db.notificationDao().markAsRead(id)
    }

    suspend fun clearHistory() {
        db.notificationDao().clearAllNotifications()
    }
}
