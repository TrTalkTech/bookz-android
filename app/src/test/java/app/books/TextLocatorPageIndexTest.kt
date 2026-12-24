package app.books

import app.books.reader.TextLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextLocatorPageIndexTest {
    @Test
    fun progressLocatorRoundTripsPageIndex() {
        val loc = TextLocator(
            spineIndex = 2,
            startOffset = 0,
            endOffset = 0,
            textQuote = "",
            pageIndex = 8,
        )
        val parsed = TextLocator.parse(loc.toJson())!!
        assertEquals(2, parsed.spineIndex)
        assertEquals(8, parsed.pageIndex)
        assertEquals(8, parsed.resolvedPageIndex())
    }

    @Test
    fun highlightWithoutPageIndexResolvesToZero() {
        val loc = TextLocator(1, 10, 20, "hello")
        assertNull(loc.pageIndex)
        assertEquals(0, loc.resolvedPageIndex())
    }

    @Test
    fun bookmarkBlankQuoteUsesStartOffsetAsPage() {
        val loc = TextLocator(0, 5, 5, "bookmark", pageIndex = null)
        assertEquals(5, loc.resolvedPageIndex())
    }
}
