package app.books.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY COALESCE(openedAt, addedAt) DESC")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getById(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE contentHash = :hash LIMIT 1")
    suspend fun findByHash(hash: String): BookEntity?

    @Query("SELECT * FROM books")
    suspend fun listAll(): List<BookEntity>

    @Query("SELECT COUNT(*) FROM books WHERE addedAt >= :fromMs AND addedAt < :toMs")
    suspend fun countAddedBetween(fromMs: Long, toMs: Long): Int

    @Query("SELECT COUNT(*) FROM books WHERE status = :status")
    suspend fun countByStatus(status: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: BookEntity)

    @Update
    suspend fun update(book: BookEntity)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM highlights WHERE bookId = :bookId")
    suspend fun highlightCount(bookId: String): Int
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY createdAt ASC")
    fun observeForBook(bookId: String): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY createdAt ASC")
    suspend fun listForBook(bookId: String): List<HighlightEntity>

    @Query("SELECT * FROM highlights WHERE id = :id")
    suspend fun getById(id: String): HighlightEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(highlight: HighlightEntity)

    @Query("DELETE FROM highlights WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT DISTINCT bookId FROM highlights")
    suspend fun bookIdsWithHighlights(): List<String>
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeForBook(bookId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE id = :id")
    suspend fun getById(id: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE bookId = :bookId")
    suspend fun get(bookId: String): SyncStateEntity?

    @Query("SELECT * FROM sync_state WHERE dirty = 1")
    suspend fun dirty(): List<SyncStateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: SyncStateEntity)
}

@Dao
interface ReadingSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: ReadingSessionEntity)

    @Query("SELECT * FROM reading_sessions ORDER BY startedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ReadingSessionEntity>

    @Query(
        "SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions " +
            "WHERE startedAt >= :fromMs AND startedAt < :toMs",
    )
    suspend fun sumDuration(fromMs: Long, toMs: Long): Long

    @Query(
        "SELECT * FROM reading_sessions WHERE startedAt >= :fromMs AND startedAt < :toMs",
    )
    suspend fun between(fromMs: Long, toMs: Long): List<ReadingSessionEntity>
}

@Dao
interface DailyRollupDao {
    @Query("SELECT * FROM daily_rollups WHERE date = :date")
    suspend fun get(date: String): DailyRollupEntity?

    @Query(
        "SELECT * FROM daily_rollups WHERE date >= :fromDate AND date <= :toDate ORDER BY date ASC",
    )
    suspend fun range(fromDate: String, toDate: String): List<DailyRollupEntity>

    @Query("SELECT * FROM daily_rollups ORDER BY pages DESC, totalMs DESC LIMIT 1")
    suspend fun bestDay(): DailyRollupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: DailyRollupEntity)
}

@Dao
interface StreakStateDao {
    @Query("SELECT * FROM streak_state WHERE id = 1")
    suspend fun get(): StreakStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: StreakStateEntity)
}

@Dao
interface HighlightInboxDao {
    @Query(
        """
        SELECT h.* FROM highlights h
        WHERE (:q = '' OR h.textQuote LIKE '%' || :q || '%' OR IFNULL(h.comment,'') LIKE '%' || :q || '%')
        ORDER BY h.createdAt DESC
        """,
    )
    fun observeAll(q: String): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM highlights
        WHERE createdAt >= :fromMs AND createdAt < :toMs
        """,
    )
    suspend fun countCreatedBetween(fromMs: Long, toMs: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM highlights
        WHERE createdAt >= :fromMs AND createdAt < :toMs
          AND comment IS NOT NULL AND TRIM(comment) != ''
        """,
    )
    suspend fun countNotesBetween(fromMs: Long, toMs: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM bookmarks
        WHERE createdAt >= :fromMs AND createdAt < :toMs
        """,
    )
    suspend fun countBookmarksBetween(fromMs: Long, toMs: Long): Int
}

@Dao
interface YearSummaryDao {
    @Query("SELECT * FROM year_summaries ORDER BY year DESC")
    fun observeAll(): Flow<List<YearSummaryEntity>>

    @Query("SELECT * FROM year_summaries ORDER BY year DESC")
    suspend fun listAll(): List<YearSummaryEntity>

    @Query("SELECT * FROM year_summaries WHERE year = :year")
    suspend fun get(year: Int): YearSummaryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(row: YearSummaryEntity)
}

@Dao
interface ReadingQueueDao {
    @Query("SELECT * FROM reading_queue ORDER BY position ASC")
    fun observeAll(): Flow<List<ReadingQueueEntity>>

    @Query("SELECT * FROM reading_queue ORDER BY position ASC")
    suspend fun listAll(): List<ReadingQueueEntity>

    @Query("SELECT * FROM reading_queue WHERE bookId = :bookId")
    suspend fun get(bookId: String): ReadingQueueEntity?

    @Query("SELECT COALESCE(MAX(position), 0) FROM reading_queue")
    suspend fun maxPosition(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ReadingQueueEntity)

    @Query("DELETE FROM reading_queue WHERE bookId = :bookId")
    suspend fun delete(bookId: String)
}
