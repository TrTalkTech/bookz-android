package app.books

import app.books.reader.LocatorRepair
import app.books.reader.QuoteMatch
import app.books.reader.TextLocator
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LocatorRepairTest {
    @Test
    fun repairsBrokenOffsetWithQuote() {
        val text = "aaa TARGET quote bbb"
        val broken = TextLocator(0, 99, 110, "TARGET quote", "aaa ", " bbb")
        val result = LocatorRepair.repair(broken, text)
        assertThat(result.orphan).isFalse()
        assertThat(result.locator.startOffset).isEqualTo(text.indexOf("TARGET quote"))
        assertThat(result.locator.endOffset).isEqualTo(result.locator.startOffset + "TARGET quote".length)
    }

    @Test
    fun orphanWithoutQuote() {
        val text = "hello world"
        val broken = TextLocator(0, 1, 2, "")
        val result = LocatorRepair.repair(broken, text)
        assertThat(result.orphan).isTrue()
    }

    @Test
    fun orphanWhenQuoteMissing() {
        val text = "hello world"
        val broken = TextLocator(0, 0, 5, "missing")
        val result = LocatorRepair.repair(broken, text)
        assertThat(result.orphan).isTrue()
    }

    @Test
    fun keepsOffsetsWhenRenderedQuoteMatchesRawWhitespace() {
        // EPUB raw text has newlines; Selection.toString() collapses them.
        val raw = "сказал\n      тихо: «иди», и "
        val rendered = "сказал тихо: «иди», и "
        val loc = TextLocator(0, 0, raw.length, rendered, "", "")
        val result = LocatorRepair.repair(loc, raw)
        assertThat(result.orphan).isFalse()
        assertThat(result.locator.startOffset).isEqualTo(0)
        assertThat(result.locator.endOffset).isEqualTo(raw.length)
    }

    @Test
    fun quoteMatchFindsAcrossSourceNewlines() {
        val text = "aaa сказал\n   тихо bbb"
        val range = QuoteMatch.resolve(
            plainText = text,
            quote = "сказал тихо",
            startOffset = 99,
            endOffset = 110,
            prefix = "aaa ",
            suffix = " bbb",
        )
        assertThat(range).isNotNull()
        assertThat(text.substring(range!!.start, range.end).replace(Regex("\\s+"), ""))
            .isEqualTo("сказалтихо")
    }
}
