package app.books

import app.books.reader.AudioBookmark
import app.books.reader.TextLocator
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AudioBookmarkTest {
    @Test
    fun locatorStoresPositionMsNotPage() {
        val loc = AudioBookmark.locator(3_711_167, "ты с его часами")
        assertThat(loc.startOffset).isEqualTo(3_711_167)
        assertThat(loc.endOffset).isEqualTo(3_711_167)
        assertThat(loc.pageIndex).isNull()
        assertThat(AudioBookmark.positionMs(loc.toJson())).isEqualTo(3_711_167)
    }

    @Test
    fun asrQuoteDoesNotClearOffset() {
        val json = AudioBookmark.locator(3_711_167, "распознанный текст закладки").toJson()
        val parsed = TextLocator.parse(json)
        assertThat(parsed).isNotNull()
        // resolvedPageIndex() is 0 once ASR fills textQuote — audio jump must use startOffset ms.
        assertThat(parsed!!.resolvedPageIndex()).isEqualTo(0)
        assertThat(parsed.startOffset).isEqualTo(3_711_167)
        assertThat(AudioBookmark.positionMs(json)).isEqualTo(3_711_167)
    }

    @Test
    fun legacyAudioPrefixStillReadsMs() {
        assertThat(AudioBookmark.positionMs("audio:3000")).isEqualTo(3000)
    }

    @Test
    fun locatorJsonKeepsMarkSpanWithoutLosingMs() {
        val json = AudioBookmark.locatorJson(
            3_711_167,
            "ты с его часами",
            app.books.reader.BookmarkTextMark.Span(3, 8),
        )
        assertThat(AudioBookmark.positionMs(json)).isEqualTo(3_711_167)
        val span = AudioBookmark.markSpan(json)
        assertThat(span).isNotNull()
        assertThat(span!!.start).isEqualTo(3)
        assertThat(span.end).isEqualTo(8)
    }
}
