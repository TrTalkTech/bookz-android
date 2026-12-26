package app.books.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class BookStatus {
    WANT,
    READING,
    FINISHED,
}

enum class BookFormat {
    EPUB,
    TXT,
    HTML,
    FB2,
    PDF,
    AUDIO,
}

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val authors: String,
    val format: String,
    val filePath: String,
    val packagePath: String,
    val coverPath: String?,
    val contentHash: String,
    val status: String = BookStatus.WANT.name,
    val progressLocator: String? = null,
    val progressPercent: Float = 0f,
    val addedAt: Long,
    val openedAt: Long? = null,
    val finishedAt: Long? = null,
    val sourceName: String? = null,
)

@Entity(
    tableName = "highlights",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class HighlightEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val color: String,
    val underline: Boolean = false,
    val locator: String,
    val textQuote: String,
    val textPrefix: String? = null,
    val textSuffix: String? = null,
    val comment: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val orphan: Boolean = false,
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val locator: String,
    val label: String? = null,
    val createdAt: Long,
    /** ASR text snippet for audiobook bookmarks (±window around mark). */
    val snippetText: String? = null,
    val asrTier: String? = null,
    val asrLatencyMs: Long? = null,
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val bookId: String,
    val remoteKey: String,
    val etag: String? = null,
    val lastSyncedAt: Long? = null,
    val dirty: Boolean = true,
)

@Entity(tableName = "reading_sessions")
data class ReadingSessionEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val startedAt: Long,
    val endedAt: Long,
    val durationMs: Long,
    val pagesDelta: Int = 0,
    /** TEXT or AUDIO. Older rows stay null and still count toward daily minutes. */
    val format: String? = null,
)

@Entity(tableName = "year_summaries")
data class YearSummaryEntity(
    @PrimaryKey val year: Int,
    val frozenAt: Long,
    val payload: String,
    val schema: Int = 1,
)

@Entity(
    tableName = "reading_queue",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId"), Index("position")],
)
data class ReadingQueueEntity(
    @PrimaryKey val bookId: String,
    val position: Int,
)

@Entity(tableName = "daily_rollups")
data class DailyRollupEntity(
    @PrimaryKey val date: String,
    val totalMs: Long = 0,
    val pages: Int = 0,
    val booksTouched: Int = 0,
    val sessionCount: Int = 0,
)

@Entity(tableName = "streak_state")
data class StreakStateEntity(
    @PrimaryKey val id: Int = 1,
    val current: Int = 0,
    val best: Int = 0,
    val lastActiveDate: String? = null,
)
