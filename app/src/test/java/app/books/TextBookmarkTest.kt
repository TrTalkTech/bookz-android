package app.books

import app.books.reader.TextBookmark
import app.books.reader.TextLocator
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TextBookmarkTest {
    @Test
    fun locatorEncodesSpineAndPage() {
        val loc = TextBookmark.locator(spineIndex = 3, pageIndex = 11, snippet = "  hello   world  ")
        assertThat(loc.spineIndex).isEqualTo(3)
        assertThat(loc.pageIndex).isEqualTo(11)
        assertThat(loc.startOffset).isEqualTo(11)
        assertThat(loc.textQuote).isEqualTo("hello world")
        val round = TextLocator.parse(loc.toJson())
        assertThat(round).isNotNull()
        assertThat(round!!.pageIndex).isEqualTo(11)
        assertThat(round.resolvedPageIndex()).isEqualTo(11)
        assertThat(round.textQuote).isEqualTo("hello world")
        assertThat(TextBookmark.hasSentenceOffsets(round)).isFalse()
    }

    @Test
    fun locatorKeepsSentenceOffsetsWhenPresent() {
        val loc = TextBookmark.locator(
            spineIndex = 2,
            pageIndex = 13,
            snippet = "Мы до сих пор обнимаемся",
            startOffset = 440,
            endOffset = 468,
        )
        assertThat(loc.pageIndex).isEqualTo(13)
        assertThat(loc.startOffset).isEqualTo(440)
        assertThat(loc.endOffset).isEqualTo(468)
        assertThat(loc.resolvedPageIndex()).isEqualTo(13)
        assertThat(TextBookmark.hasSentenceOffsets(loc)).isTrue()
        val round = TextLocator.parse(loc.toJson())!!
        assertThat(round.startOffset).isEqualTo(440)
        assertThat(TextBookmark.hasSentenceOffsets(round)).isTrue()
    }

    @Test
    fun resolvedPageIndexFallsBackToStartOffset() {
        val legacy = TextLocator(2, 7, 7, "bookmark")
        assertThat(legacy.resolvedPageIndex()).isEqualTo(7)
        val highlight = TextLocator(2, 10, 20, "quote")
        assertThat(highlight.resolvedPageIndex()).isEqualTo(0)
    }

    @Test
    fun labelUsesPageLabel() {
        assertThat(TextBookmark.label("стр. 3/12 · Глава")).isEqualTo("стр. 3/12 · Глава")
        assertThat(TextBookmark.label("  ", scrollMode = true)).isEqualTo("Позиция")
        assertThat(TextBookmark.label("")).isEqualTo("Страница")
    }
}
