package app.books

import app.books.reader.BookPageIndex
import app.books.reader.BookPageLayoutKey
import app.books.reader.measureOrder
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class BookPageIndexTest {
    @Test
    fun cacheRoundTripKeepsSpineCounts() {
        val counts = intArrayOf(1, 67, 12, 4)
        val encoded = BookPageIndex.encode(counts)
        assertThat(BookPageIndex.decode(encoded, 4)!!.toList()).isEqualTo(counts.toList())
        assertThat(BookPageIndex.decode(encoded, 3)).isNull()
        assertThat(BookPageIndex.decode("1,0,3", 3)).isNull()
    }

    @Test
    fun layoutKeyChangesWithFontAndViewport() {
        val base = BookPageLayoutKey(1f, 1.4f, "serif", "day", 1080, 1920, 64, 132)
        val bigger = base.copy(fontScale = 1.2f)
        val rotated = base.copy(widthPx = 1920, heightPx = 1080)
        assertThat(base.cacheId()).isNotEqualTo(bigger.cacheId())
        assertThat(base.cacheId()).isNotEqualTo(rotated.cacheId())
        assertThat(base.isMeasurable()).isTrue()
        assertThat(base.copy(widthPx = 0).isMeasurable()).isFalse()
    }

    @Test
    fun estimateChapterPagesFromHtml() {
        val html = "<html><body><p>${"слово ".repeat(4000)}</p></body></html>"
        assertThat(BookPageIndex.estimateChapterPages(html)).isAtLeast(3)
        assertThat(BookPageIndex.estimateChapterPages("<html><body></body></html>")).isEqualTo(1)
    }

    @Test
    fun diskCacheLoadAndSave() {
        val dir = kotlin.io.path.createTempDirectory(prefix = "book-pages").toFile()
        try {
            val key = BookPageLayoutKey(1f, 1.5f, "serif", "night", 800, 1200, 10, 20)
            val file = BookPageIndex.cacheFile(dir, key)
            val counts = intArrayOf(2, 9, 1)
            BookPageIndex.save(file, counts)
            assertThat(BookPageIndex.load(file, 3)!!.toList()).isEqualTo(counts.toList())
            assertThat(file.parentFile?.name).isEqualTo("page-index")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun withChapterCountUpdatesOneSpine() {
        val next = BookPageIndex.withChapterCount(intArrayOf(3, 4, 5), 1, 67)
        assertThat(next.toList()).isEqualTo(listOf(3, 67, 5))
    }

    @Test
    fun measureOrderStartsAtCurrentThenEarlier() {
        assertThat(measureOrder(5, 2)).containsExactly(2, 0, 1, 3, 4).inOrder()
        assertThat(measureOrder(3, 0)).containsExactly(0, 1, 2).inOrder()
    }

    @Test
    fun readerFooterUsesWholeBookHelpers() {
        val screens = File("src/main/java/app/books/ui/ReaderScreen.kt").readText()
        assertThat(screens).contains("formatWholeBookPageLabel")
        assertThat(screens).contains("BookPageIndexer")
        assertThat(screens).contains("wholeBookPageNumber")
        val indexer = File("src/main/java/app/books/reader/BookPageIndexer.kt").readText()
        assertThat(indexer).contains("loadUrl")
        assertThat(indexer).doesNotContain("goPageIndex")
        val bridge = File("src/main/assets/reader_bridge.js").readText()
        assertThat(bridge).contains("layoutSettled: function")
        assertThat(bridge).contains("function windowBox()")
        assertThat(bridge).contains("window.innerHeight")
        assertThat(bridge).doesNotContain(
            "document.documentElement.clientHeight ||\n      window.innerHeight",
        )
    }
}
