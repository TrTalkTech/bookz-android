package app.books

import app.books.reader.Pagination
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PaginationTest {
    @Test
    fun pageCountFromScrollWidthExceedsOneForLongChapter() {
        // Simulated CSS-column overflow: ~28 pages of content
        val pageW = 1080
        val scrollW = pageW * 28
        assertThat(Pagination.pageCount(scrollW, pageW)).isEqualTo(28)
        assertThat(Pagination.pageCount(scrollW, pageW)).isGreaterThan(12)
    }

    @Test
    fun pageCountSingleWhenFits() {
        assertThat(Pagination.pageCount(800, 1080)).isEqualTo(1)
        assertThat(Pagination.pageCount(1080, 1080)).isEqualTo(1)
    }

    @Test
    fun bookProgressUsesChapterFractionNotSpineAlone() {
        // Mid-chapter on spine 0 of 12 → not "1/12" (=8%) but ~4%
        val mid = Pagination.bookProgressPercent(
            spineIndex = 0,
            spineSize = 12,
            pageIndex = 14,
            pageCount = 28,
        )
        assertThat(mid).isGreaterThan(3f)
        assertThat(mid).isLessThan(8f)

        val endChapter = Pagination.bookProgressPercent(0, 12, 27, 28)
        assertThat(endChapter).isGreaterThan(mid)
        assertThat(endChapter).isLessThan(9f)
    }

    @Test
    fun formatLabelShowsRealPages() {
        val label = Pagination.formatChapterPageLabel(2, 28, "Что такое зеленый свет?")
        assertThat(label).contains("стр. 3/28")
        assertThat(label).contains("зеленый")
        assertThat(label).doesNotContain("3/12")
    }

    @Test
    fun formatLabelFallsBackToSpineWhenChapterIsSinglePage() {
        val label = Pagination.formatPageLabel(
            pageIndex = 0,
            pageCount = 1,
            spineIndex = 11,
            spineSize = 90,
            chapterTitle = "Page 12",
            scrollMode = false,
        )
        assertThat(label).isEqualTo("стр. 12/90")
    }

    @Test
    fun estimatePagesFromLongTextExceedsOne() {
        val text = "слово ".repeat(5000)
        assertThat(Pagination.estimatePagesFromText(text)).isAtLeast(10)
    }

    @Test
    fun pageCountCapRejectsInflatedSeventyFour() {
        // Mid-length chapter must not allow a 74 / 61 scrollWidth spike.
        val text = "слово ".repeat(800) // ~4800 chars → est ~6 @ 900
        val cap = Pagination.pageCountCapFromText(text)
        assertThat(cap).isLessThan(40)
        assertThat(cap).isAtLeast(6)
        assertThat(74.coerceAtMost(cap)).isEqualTo(cap)
    }

    @Test
    fun pageCountCapAllowsDenseSingleFileBook() {
        // Oppo layout of «Точка кипения»: ~829k chars, 1576 CSS columns.
        // chars/900 + 16 = 938 clipped the real count and mapped chapter 2
        // to a page before its heading.
        val text = "я".repeat(828_977)
        val cap = Pagination.pageCountCapFromText(text)
        assertThat(cap).isAtLeast(1576)
        assertThat(cap).isLessThan(2500)
        val bridge = java.io.File("src/main/assets/reader_bridge.js").readText()
        assertThat(bridge).contains("return Math.max(6, est * 2 + 4);")
        assertThat(bridge).doesNotContain("est + 16")
        assertThat(bridge).contains("CHAPTER_BREAK_CSS")
        assertThat(bridge).contains("break-before:column")
        assertThat(bridge).contains("-webkit-column-break-before:always")
        assertThat(bridge).doesNotContain("page-break-before:always")
        assertThat(bridge).contains("#books-page-inner h1+h2")
    }

    @Test
    fun settlePageCountRejectsSuddenInflation() {
        assertThat(Pagination.settlePageCount(14, 74)).isEqualTo(14)
        assertThat(Pagination.settlePageCount(14, 16)).isEqualTo(16)
        assertThat(Pagination.settlePageCount(1, 12)).isEqualTo(12)
    }

    @Test
    fun scrubberPageIndexRoundsAndClamps() {
        assertThat(Pagination.scrubberPageIndex(0f, 28)).isEqualTo(0)
        assertThat(Pagination.scrubberPageIndex(13.4f, 28)).isEqualTo(13)
        assertThat(Pagination.scrubberPageIndex(13.6f, 28)).isEqualTo(14)
        assertThat(Pagination.scrubberPageIndex(27f, 28)).isEqualTo(27)
        assertThat(Pagination.scrubberPageIndex(99f, 28)).isEqualTo(27)
        assertThat(Pagination.scrubberPageIndex(-1f, 28)).isEqualTo(0)
        assertThat(Pagination.scrubberPageIndex(0.5f, 1)).isEqualTo(0)
    }

    @Test
    fun wholeBookPagesSumEarlierChapters() {
        // Cover 1 + chapter 67 pages; in-chapter index 12 → book page 14 of 80.
        val counts = intArrayOf(1, 12, 67)
        assertThat(Pagination.wholeBookPageCount(counts)).isEqualTo(80)
        assertThat(Pagination.wholeBookPageNumber(counts, spineIndex = 2, pageIndex = 12))
            .isEqualTo(26)
        assertThat(Pagination.wholeBookPageNumber(counts, spineIndex = 0, pageIndex = 0))
            .isEqualTo(1)
        assertThat(Pagination.wholeBookPageNumber(counts, spineIndex = 1, pageIndex = 11))
            .isEqualTo(13)
    }

    @Test
    fun wholeBookLabelIsNotChapterOnly() {
        val counts = intArrayOf(8, 67, 40)
        val page = Pagination.wholeBookPageNumber(counts, spineIndex = 1, pageIndex = 12)
        val total = Pagination.wholeBookPageCount(counts)
        val label = Pagination.formatWholeBookPageLabel(
            bookPageNumber = page,
            bookPageCount = total,
            spineIndex = 1,
            spineSize = 3,
            chapterTitle = "Что такое зеленый свет?",
            scrollMode = false,
        )
        assertThat(page).isEqualTo(21)
        assertThat(total).isEqualTo(115)
        assertThat(label).contains("стр. 21/115")
        assertThat(label).doesNotContain("13/67")
        assertThat(label).contains("зеленый")
    }
}
