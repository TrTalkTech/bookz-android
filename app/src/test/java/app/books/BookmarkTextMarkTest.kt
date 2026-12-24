package app.books

import app.books.reader.BookmarkTextMark
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BookmarkTextMarkTest {
    @Test
    fun midClipMarksMiddleWordNotWholeSnippet() {
        val text = "один два три четыре пять шесть семь восемь"
        val span = BookmarkTextMark.spanForClip(text, positionMs = 60_000)
        val marked = text.substring(span.start, span.end)
        assertThat(marked).isNotEqualTo(text)
        assertThat(span.end - span.start).isLessThan(text.length)
        assertThat(marked).isAnyOf("четыре", "пять")
        assertThat(BookmarkTextMark.fractionInClip(60_000)).isWithin(0.01f).of(0.5f)
    }

    @Test
    fun clipNearStartIsNotCentered() {
        val fraction = BookmarkTextMark.fractionInClip(3_000)
        assertThat(fraction).isWithin(0.02f).of(3_000f / 11_000f)
        val text = "аааа бббб вввв гггг дддд ееее жжжж зззз"
        val span = BookmarkTextMark.spanForClip(text, 3_000)
        assertThat(span.start).isLessThan(text.length / 2)
    }

    @Test
    fun tokenTimestampPicksBookmarkWord() {
        val text = "план битвы начинается с сопротивления"
        val tokens = arrayOf("план", "битвы", "начинается", "с", "сопротивления")
        val stamps = floatArrayOf(0.4f, 1.2f, 2.0f, 7.8f, 8.4f)
        val span = BookmarkTextMark.spanFromTokens(text, tokens, stamps, bookmarkOffsetSec = 8.0f)
        assertThat(span).isNotNull()
        assertThat(text.substring(span!!.start, span.end)).isEqualTo("с")
    }

    @Test
    fun storedSpanWinsOverClipGuess() {
        val text = "один два три четыре"
        val span = BookmarkTextMark.resolveSpan(
            text = text,
            positionMs = 60_000,
            storedStart = 0,
            storedEnd = 4,
        )
        assertThat(text.substring(span.start, span.end)).isEqualTo("один")
    }

    @Test
    fun timelineFractionAndHitTest() {
        assertThat(BookmarkTextMark.timelineFraction(30_000, 120_000)).isWithin(0.001f).of(0.25f)
        assertThat(BookmarkTextMark.timelineFraction(1_000, 0)).isNull()
        val marks = listOf(0.10f, 0.50f, 0.90f)
        assertThat(BookmarkTextMark.nearestMarkIndex(0.51f, marks, 0.04f)).isEqualTo(1)
        assertThat(BookmarkTextMark.nearestMarkIndex(0.30f, marks, 0.04f)).isNull()
    }
}
