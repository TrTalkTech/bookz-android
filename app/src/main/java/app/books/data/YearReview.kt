package app.books.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class YearBookStat(
    val id: String,
    val title: String,
    val authors: String,
    val coverPath: String?,
    val durationMs: Long,
)

data class YearSummary(
    val year: Int,
    val frozen: Boolean,
    val frozenAt: Long? = null,
    val totalMs: Long,
    val daysWithReading: Int,
    val streakDays: Int,
    val bestStreak: Int,
    val bestDayDate: String?,
    val bestDayPages: Int,
    val bestDayMs: Long,
    val pages: Int,
    val sessions: Int,
    val booksOpened: Int,
    val topBooks: List<YearBookStat>,
    val highlights: Int,
    val notes: Int,
    val bookmarks: Int,
    val booksAdded: Int,
    val readingNow: Int,
    val monthMs: List<Long>,
    val includesAudio: Boolean,
    val minutesAccountingNote: String?,
) {
    fun hasContent(): Boolean =
        totalMs > 0L || highlights > 0 || bookmarks > 0 || booksOpened > 0
}

object YearReviewLogic {
    const val SCHEMA = 1
    const val MINUTES_JOURNAL_START = "2026-12-17"

    fun yearBounds(year: Int, zone: ZoneId): Pair<Long, Long> {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun liveYear(today: LocalDate): Int = today.year

    fun showLiveEntry(today: LocalDate, summary: YearSummary?): Boolean {
        if (summary == null || !summary.hasContent()) return false
        return today.monthValue == 12 && today.dayOfMonth >= 15
    }

    fun showClosedYearEntry(today: LocalDate, previous: YearSummary?): Boolean {
        if (previous == null || !previous.hasContent()) return false
        return today.monthValue == 1
    }

    fun showArchiveLink(frozenYears: List<Int>): Boolean = frozenYears.isNotEmpty()

    fun yearsToFreeze(today: LocalDate, existing: Set<Int>, candidateYears: Set<Int>): List<Int> =
        candidateYears.filter { it < today.year && it !in existing }.sorted()

    fun isStreakDay(row: DailyRollupEntity): Boolean =
        row.totalMs >= 2 * 60_000L || row.pages >= 1

    fun bestStreakInYear(rows: List<DailyRollupEntity>): Int {
        val days = rows.filter(::isStreakDay).map { LocalDate.parse(it.date) }.sorted()
        if (days.isEmpty()) return 0
        var best = 1
        var cur = 1
        for (i in 1 until days.size) {
            cur = if (days[i] == days[i - 1].plusDays(1)) cur + 1 else 1
            if (cur > best) best = cur
        }
        return best
    }

    fun bestDay(rows: List<DailyRollupEntity>): DailyRollupEntity? =
        rows.maxWithOrNull(compareBy<DailyRollupEntity> { it.pages }.thenBy { it.totalMs })

    fun minutesNote(year: Int): String? =
        if (year == 2026) "Учёт минут начался 17 декабря 2026." else null

    fun bookMergeKey(title: String, authors: String): String =
        title.trim().lowercase() + "\u0000" + authors.trim().lowercase()

    fun mergeDuplicateBooks(books: List<YearBookStat>, limit: Int = 5): List<YearBookStat> {
        val merged = linkedMapOf<String, YearBookStat>()
        for (book in books) {
            val key = bookMergeKey(book.title, book.authors)
            val existing = merged[key]
            merged[key] = if (existing == null) {
                book
            } else {
                val keep = if (book.durationMs > existing.durationMs) book else existing
                keep.copy(
                    durationMs = existing.durationMs + book.durationMs,
                    coverPath = keep.coverPath ?: existing.coverPath ?: book.coverPath,
                )
            }
        }
        return merged.values.sortedByDescending { it.durationMs }.take(limit)
    }

    /** Keep year totals, but list only books that are still in the library. */
    fun visibleTopBooks(
        topBooks: List<YearBookStat>,
        knownIds: Set<String>,
        limit: Int = 5,
    ): List<YearBookStat> =
        mergeDuplicateBooks(topBooks.filter { it.id in knownIds }, limit)

    fun toJson(summary: YearSummary): String {
        val books = JSONArray()
        summary.topBooks.forEach { book ->
            books.put(
                JSONObject()
                    .put("id", book.id)
                    .put("title", book.title)
                    .put("authors", book.authors)
                    .put("coverPath", book.coverPath)
                    .put("durationMs", book.durationMs),
            )
        }
        val months = JSONArray()
        summary.monthMs.forEach { months.put(it) }
        return JSONObject()
            .put("year", summary.year)
            .put("totalMs", summary.totalMs)
            .put("daysWithReading", summary.daysWithReading)
            .put("streakDays", summary.streakDays)
            .put("bestStreak", summary.bestStreak)
            .put("bestDayDate", summary.bestDayDate)
            .put("bestDayPages", summary.bestDayPages)
            .put("bestDayMs", summary.bestDayMs)
            .put("pages", summary.pages)
            .put("sessions", summary.sessions)
            .put("booksOpened", summary.booksOpened)
            .put("topBooks", books)
            .put("highlights", summary.highlights)
            .put("notes", summary.notes)
            .put("bookmarks", summary.bookmarks)
            .put("booksAdded", summary.booksAdded)
            .put("readingNow", summary.readingNow)
            .put("monthMs", months)
            .put("includesAudio", summary.includesAudio)
            .put("minutesAccountingNote", summary.minutesAccountingNote)
            .toString()
    }

    fun fromJson(payload: String, frozen: Boolean, frozenAt: Long?): YearSummary {
        val o = JSONObject(payload)
        val books = mutableListOf<YearBookStat>()
        val arr = o.optJSONArray("topBooks") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val b = arr.getJSONObject(i)
            books += YearBookStat(
                id = b.optString("id"),
                title = b.optString("title"),
                authors = b.optString("authors"),
                coverPath = b.optString("coverPath").takeIf { it.isNotBlank() && it != "null" },
                durationMs = b.optLong("durationMs"),
            )
        }
        val months = MutableList(12) { 0L }
        val m = o.optJSONArray("monthMs")
        if (m != null) {
            for (i in 0 until minOf(12, m.length())) months[i] = m.optLong(i)
        }
        return YearSummary(
            year = o.getInt("year"),
            frozen = frozen,
            frozenAt = frozenAt,
            totalMs = o.optLong("totalMs"),
            daysWithReading = o.optInt("daysWithReading"),
            streakDays = o.optInt("streakDays"),
            bestStreak = o.optInt("bestStreak"),
            bestDayDate = o.optString("bestDayDate").takeIf { it.isNotBlank() && it != "null" },
            bestDayPages = o.optInt("bestDayPages"),
            bestDayMs = o.optLong("bestDayMs"),
            pages = o.optInt("pages"),
            sessions = o.optInt("sessions"),
            booksOpened = o.optInt("booksOpened"),
            topBooks = books,
            highlights = o.optInt("highlights"),
            notes = o.optInt("notes"),
            bookmarks = o.optInt("bookmarks"),
            booksAdded = o.optInt("booksAdded"),
            readingNow = o.optInt("readingNow"),
            monthMs = months,
            includesAudio = o.optBoolean("includesAudio", true),
            minutesAccountingNote = o.optString("minutesAccountingNote").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    fun localDateOf(epochMs: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
}

object ReadingQueueLogic {
    fun appendPosition(maxPosition: Int): Int = maxPosition + 1

    fun move(ids: List<String>, bookId: String, delta: Int): List<String> {
        val from = ids.indexOf(bookId)
        if (from < 0) return ids
        val to = (from + delta).coerceIn(0, ids.lastIndex)
        if (to == from) return ids
        val next = ids.toMutableList()
        val item = next.removeAt(from)
        next.add(to, item)
        return next
    }

    fun reorder(ids: List<String>, from: Int, to: Int): List<String> {
        if (from !in ids.indices || to !in ids.indices || from == to) return ids
        val next = ids.toMutableList()
        val item = next.removeAt(from)
        next.add(to, item)
        return next
    }
}
