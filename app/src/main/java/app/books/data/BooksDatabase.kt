package app.books.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        HighlightEntity::class,
        BookmarkEntity::class,
        SyncStateEntity::class,
        ReadingSessionEntity::class,
        DailyRollupEntity::class,
        StreakStateEntity::class,
        YearSummaryEntity::class,
        ReadingQueueEntity::class,
    ],
    version = 4,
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
    abstract fun yearSummaries(): YearSummaryDao
    abstract fun readingQueue(): ReadingQueueDao

    companion object {
        @Volatile private var instance: BooksDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reading_sessions ADD COLUMN format TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS year_summaries (
                        year INTEGER NOT NULL PRIMARY KEY,
                        frozenAt INTEGER NOT NULL,
                        payload TEXT NOT NULL,
                        schema INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS reading_queue (
                        bookId TEXT NOT NULL PRIMARY KEY,
                        position INTEGER NOT NULL,
                        FOREIGN KEY(bookId) REFERENCES books(id) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_reading_queue_bookId ON reading_queue(bookId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_reading_queue_position ON reading_queue(position)")
            }
        }

        fun get(context: Context): BooksDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BooksDatabase::class.java,
                    "books.db",
                ).addMigrations(MIGRATION_3_4).build().also { instance = it }
            }

        fun resetForTests() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }
    }
}
