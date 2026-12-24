package app.books

import app.books.importing.TocEntry
import app.books.reader.TocPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class TocPagesTest {
    private val toc = listOf(
        TocEntry("Обложка", 0),
        TocEntry("Глава 1", 1),
        TocEntry("Глава 2", 3),
        TocEntry("Глава 2b", 3),
        TocEntry("Глава 3", 5),
    )

    @Test
    fun currentIndexPicksLastSectionAtOrBeforeSpine() {
        assertEquals(0, TocPages.currentIndex(toc, 0))
        assertEquals(1, TocPages.currentIndex(toc, 1))
        assertEquals(1, TocPages.currentIndex(toc, 2))
        assertEquals(3, TocPages.currentIndex(toc, 3))
        assertEquals(3, TocPages.currentIndex(toc, 4))
        assertEquals(4, TocPages.currentIndex(toc, 5))
        assertEquals(4, TocPages.currentIndex(toc, 99))
    }

    @Test
    fun currentIndexNoneWhenSpineBeforeFirstEntry() {
        val later = listOf(TocEntry("Глава 1", 2), TocEntry("Глава 2", 4))
        assertEquals(-1, TocPages.currentIndex(later, 0))
        assertEquals(-1, TocPages.currentIndex(later, 1))
        assertEquals(0, TocPages.currentIndex(later, 2))
        assertEquals(-1, TocPages.currentIndex(emptyList(), 0))
    }

    @Test
    fun startPageSumsPreviousSpineCounts() {
        val counts = intArrayOf(1, 12, 3, 8, 1, 4)
        assertEquals(1, TocPages.startPage(counts, 0))
        assertEquals(2, TocPages.startPage(counts, 1))
        assertEquals(14, TocPages.startPage(counts, 2))
        assertEquals(17, TocPages.startPage(counts, 3))
        assertEquals(25, TocPages.startPage(counts, 4))
        assertEquals(26, TocPages.startPage(counts, 5))
        assertEquals(26, TocPages.startPage(counts, 50))
    }

    @Test
    fun startPagesFollowTocSpineNotRowOrderGaps() {
        val counts = intArrayOf(1, 12, 3, 8, 1, 4)
        val pages = TocPages.startPages(toc, counts)
        assertEquals(1, pages[0])
        assertEquals(2, pages[1])
        assertEquals(17, pages[2])
        assertEquals(17, pages[3])
        assertEquals(26, pages[4])
    }

    @Test
    fun headingOffsetMovesStartPageInsideSharedSpine() {
        val shared = listOf(
            TocEntry("Что такое зеленый свет?", 2),
            TocEntry("Часть первая. Логика вольнодумцев", 2),
        )
        val counts = intArrayOf(1, 8, 67)
        val essay = "Что такое зеленый свет? " + "слово ".repeat(200)
        val part = "Часть первая Логика вольнодумцев " + "текст ".repeat(800)
        val plain = essay + part
        val anchors = TocPages.locateAnchors(shared, listOf("", "", plain))
        assertEquals(0, anchors[0].charOffset)
        assertTrue(anchors[1].charOffset > anchors[0].charOffset)
        val pages = TocPages.startPages(shared, counts, anchors)
        assertEquals(10, pages[0])
        assertTrue(pages[1] > pages[0])
        val midBookPage = TocPages.currentBookPage(counts, spineIndex = 2, pageIndex = 20)
        assertEquals(1, TocPages.currentIndexByPage(pages, midBookPage))
        val earlyBookPage = TocPages.currentBookPage(counts, spineIndex = 2, pageIndex = 0)
        assertEquals(0, TocPages.currentIndexByPage(pages, earlyBookPage))
    }

    @Test
    fun currentIndexByPageKeepsFirstSectionWhenStartPagesMatch() {
        val pages = intArrayOf(2, 6, 10, 301, 301, 302)
        assertEquals(1, TocPages.currentIndexByPage(pages, 8))
        assertEquals(2, TocPages.currentIndexByPage(pages, 10))
        assertEquals(2, TocPages.currentIndexByPage(pages, 21))
        assertEquals(3, TocPages.currentIndexByPage(pages, 301))
        assertEquals(5, TocPages.currentIndexByPage(pages, 302))
        assertEquals(-1, TocPages.currentIndexByPage(pages, 1))
    }

    @Test
    fun pdfLikeUnitCountsArePageNumbers() {
        val counts = IntArray(10) { 1 }
        val pdfToc = (0 until 10).map { TocEntry("Стр. ${it + 1}", it) }
        val pages = TocPages.startPages(pdfToc, counts)
        assertEquals(1, pages[0])
        assertEquals(7, pages[6])
        assertEquals(10, pages[9])
    }

    @Test
    fun withMeasuredIgnoresUnsettledOneAndUpdatesLongChapter() {
        val counts = intArrayOf(1, 10, 4)
        val kept = TocPages.withMeasured(counts, 1, 1)
        assertEquals(10, kept[1])
        val updated = TocPages.withMeasured(counts, 1, 14)
        assertEquals(14, updated[1])
        assertEquals(1, updated[0])
        assertEquals(4, updated[2])
        assertEquals(16, TocPages.startPage(updated, 2))
    }

    @Test
    fun estimateReadsSpineHtmlAndScalesWithFont() {
        val dir = createTempDirectory("toc-pages").toFile()
        try {
            val spineDir = File(dir, "spine").apply { mkdirs() }
            File(spineDir, "0000.html").writeText("<html><body><p>cover</p></body></html>")
            val long = "слово ".repeat(2500)
            File(spineDir, "0001.html").writeText("<html><body><p>$long</p></body></html>")
            val spine = listOf("spine/0000.html", "spine/0001.html")
            val normal = TocPages.estimateSpinePageCounts(dir, spine, 1f, pdf = false)
            val large = TocPages.estimateSpinePageCounts(dir, spine, 1.6f, pdf = false)
            assertEquals(1, normal[0])
            assertTrue(normal[1] >= 10)
            assertTrue(large[1] > normal[1])
            val pdf = TocPages.estimateSpinePageCounts(dir, spine, 1f, pdf = true)
            assertEquals(1, pdf[0])
            assertEquals(1, pdf[1])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun findTitleOffsetIgnoresPunctuationDifferences() {
        val plain = "Вступление. Часть первая Логика вольнодумцев 1974 г. Среда, вечер дальше"
        val offset = TocPages.findTitleOffset(
            plain,
            "Часть первая. Логика вольнодумцев. 1974 г. Среда, вечер",
        )
        assertTrue(offset > 0)
        assertTrue(plain.substring(offset).startsWith("Часть первая"))
    }

    @Test
    fun plainTextStripsTagsAndScripts() {
        val html = "<html><style>p{color:red}</style><script>x()</script><p>Привет&nbsp;мир</p></html>"
        assertEquals("Привет мир", TocPages.plainTextFromHtml(html))
    }
}
