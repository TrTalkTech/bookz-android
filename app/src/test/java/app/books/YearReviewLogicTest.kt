package app.books

import app.books.audio.ListeningSessionClock
import app.books.data.DailyRollupEntity
import app.books.data.ReadingQueueLogic
import app.books.data.YearBookStat
import app.books.data.YearReviewLogic
import app.books.data.YearSummary
import app.books.ui.yearReviewBanner
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class YearReviewLogicTest {
    @Test
    fun liveEntryOnlyFromDecember15() {
        val summary = emptySummary(2026).copy(totalMs = 60_000)
        assertThat(YearReviewLogic.showLiveEntry(LocalDate.of(2026, 12, 14), summary)).isFalse()
        assertThat(YearReviewLogic.showLiveEntry(LocalDate.of(2026, 12, 15), summary)).isTrue()
        assertThat(YearReviewLogic.showLiveEntry(LocalDate.of(2026, 12, 31), summary)).isTrue()
        assertThat(YearReviewLogic.showLiveEntry(LocalDate.of(2027, 1, 1), summary)).isFalse()
    }

    @Test
    fun closedYearEntryOnlyInJanuary() {
        val summary = emptySummary(2026).copy(totalMs = 60_000)
        assertThat(YearReviewLogic.showClosedYearEntry(LocalDate.of(2027, 1, 1), summary)).isTrue()
        assertThat(YearReviewLogic.showClosedYearEntry(LocalDate.of(2027, 1, 31), summary)).isTrue()
        assertThat(YearReviewLogic.showClosedYearEntry(LocalDate.of(2027, 2, 1), summary)).isFalse()
    }

    @Test
    fun liveBannerNamesTheYear() {
        val live = emptySummary(2026).copy(totalMs = 60_000)
        val banner = yearReviewBanner(LocalDate.of(2026, 12, 26), live, null)
        assertThat(banner).isEqualTo("Итоги 2026" to 2026)
    }

    @Test
    fun bestStreakCountsConsecutiveDaysInsideYear() {
        val rows = listOf(
            DailyRollupEntity("2026-12-18", totalMs = 180_000),
            DailyRollupEntity("2026-12-19", totalMs = 180_000),
            DailyRollupEntity("2026-12-24", totalMs = 180_000),
            DailyRollupEntity("2026-12-25", totalMs = 180_000),
        )
        assertThat(YearReviewLogic.bestStreakInYear(rows)).isEqualTo(2)
    }

    @Test
    fun freezeOnlyEndedYears() {
        val years = YearReviewLogic.yearsToFreeze(
            today = LocalDate.of(2027, 1, 1),
            existing = emptySet(),
            candidateYears = setOf(2026, 2027),
        )
        assertThat(years).containsExactly(2026)
    }

    @Test
    fun listeningClockKeepsSessionsOfThirtySeconds() {
        val clock = ListeningSessionClock()
        assertThat(clock.onPlaying("b1", 1_000)).isNull()
        assertThat(clock.onStopped(20_000)).isNull()
        clock.onPlaying("b1", 30_000)
        val session = clock.onStopped(61_000)
        assertThat(session).isNotNull()
        assertThat(session!!.durationMs).isEqualTo(31_000)
        assertThat(session.bookId).isEqualTo("b1")
    }

    @Test
    fun queueMoveReordersWithoutDroppingBooks() {
        val ids = listOf("a", "b", "c")
        assertThat(ReadingQueueLogic.move(ids, "c", -1)).containsExactly("a", "c", "b").inOrder()
        assertThat(ReadingQueueLogic.move(ids, "a", -1)).containsExactly("a", "b", "c").inOrder()
        assertThat(ReadingQueueLogic.appendPosition(2)).isEqualTo(3)
        assertThat(ReadingQueueLogic.reorder(ids, 2, 0)).containsExactly("c", "a", "b").inOrder()
    }

    @Test
    fun duplicateYearBooksMergeByTitleAndAuthor() {
        val merged = YearReviewLogic.mergeDuplicateBooks(
            listOf(
                YearBookStat("a", "Точка кипения", "Кинзер", null, 60_000),
                YearBookStat("b", "Точка кипения", "Кинзер", "/cover.jpg", 30_000),
                YearBookStat("c", "Зеленый свет", "Макконахи", null, 40_000),
            ),
        )
        assertThat(merged).hasSize(2)
        assertThat(merged[0].title).isEqualTo("Точка кипения")
        assertThat(merged[0].durationMs).isEqualTo(90_000)
        assertThat(merged[0].coverPath).isEqualTo("/cover.jpg")
        assertThat(merged[1].title).isEqualTo("Зеленый свет")
    }

    @Test
    fun deletedBooksStayOutOfYearList() {
        val visible = YearReviewLogic.visibleTopBooks(
            listOf(
                YearBookStat("gone", "Книга удалена", "", null, 480_000),
                YearBookStat("live", "Зеленый свет", "Макконахи", null, 60_000),
            ),
            knownIds = setOf("live"),
        )
        assertThat(visible.map { it.id }).containsExactly("live")
        assertThat(visible.map { it.title }).containsExactly("Зеленый свет")
    }

    private fun emptySummary(year: Int) = YearSummary(
        year = year,
        frozen = false,
        totalMs = 0,
        daysWithReading = 0,
        streakDays = 0,
        bestStreak = 0,
        bestDayDate = null,
        bestDayPages = 0,
        bestDayMs = 0,
        pages = 0,
        sessions = 0,
        booksOpened = 0,
        topBooks = emptyList(),
        highlights = 0,
        notes = 0,
        bookmarks = 0,
        booksAdded = 0,
        readingNow = 0,
        monthMs = List(12) { 0L },
        includesAudio = true,
        minutesAccountingNote = null,
    )
}
