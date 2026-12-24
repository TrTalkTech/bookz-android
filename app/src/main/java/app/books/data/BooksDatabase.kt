package app.books.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BookEntity::class,
        HighlightEntity::class,
        BookmarkEntity::class,
        SyncStateEntity::class,
        ReadingSessionEntity::class,
        DailyRollupEntity::class,
        StreakStateEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class BooksDatabase : RoomDatabase() {
    abstract fun books(): BookDao
    abstract fun highlights(): HighlightDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun syncState(): SyncStateDao
    abstract fun readingSessions(): ReadingSessionDao
    abstract fun dailyRollups(): DailyRollupDao
    abstract fun streakState(): StreakStateDao
    abstract fun highlightInbox(): HighlightInboxDao

    companion object {
        @Volatile private var instance: BooksDatabase? = null

        fun get(context: Context): BooksDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BooksDatabase::class.java,
                    "books.db",
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }

        fun resetForTests() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }
    }
}
