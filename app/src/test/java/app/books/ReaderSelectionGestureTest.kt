package app.books

import app.books.reader.ReaderSelectionGesture
import app.books.reader.TextLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSelectionGestureTest {
    @Test
    fun longClickMustNotBeConsumed() {
        assertFalse(
            "WebView OnLongClickListener returning true blocks selection/copy",
            ReaderSelectionGesture.CONSUME_LONG_CLICK,
        )
    }

    @Test
    fun shortStationaryTapIsNotSuppressed() {
        assertFalse(
            ReaderSelectionGesture.suppressChromeOrTurn(
                dtMs = 120L,
                absDx = 4f,
                absDy = 2f,
                hasActiveSelection = false,
            ),
        )
    }

    @Test
    fun longPressStationaryIsSuppressed() {
        assertTrue(
            ReaderSelectionGesture.suppressChromeOrTurn(
                dtMs = ReaderSelectionGesture.LONG_PRESS_MS,
                absDx = 8f,
                absDy = 6f,
                hasActiveSelection = false,
            ),
        )
    }

    @Test
    fun activeSelectionSuppressesEvenShortTap() {
        assertTrue(
            ReaderSelectionGesture.suppressChromeOrTurn(
                dtMs = 80L,
                absDx = 1f,
                absDy = 1f,
                hasActiveSelection = true,
            ),
        )
    }

    @Test
    fun ghostClickAfterLongPressIsSuppressed() {
        // touchstart-based 500ms window would already have expired after a 1s press.
        assertTrue(
            ReaderSelectionGesture.suppressGhostClick(
                msSinceTouchEnd = 40L,
                wasLongPress = true,
                hasActiveSelection = false,
            ),
        )
        assertTrue(
            ReaderSelectionGesture.suppressGhostClick(
                msSinceTouchEnd = 100L,
                wasLongPress = false,
                hasActiveSelection = true,
            ),
        )
        assertFalse(
            ReaderSelectionGesture.suppressGhostClick(
                msSinceTouchEnd = 2000L,
                wasLongPress = false,
                hasActiveSelection = false,
            ),
        )
    }

    @Test
    fun selectionLocatorJsonRoundTrip() {
        // Shape produced by BooksReader.getSelectionLocator / BooksHost.onTextSelection
        val json =
            """{"spineIndex":1,"startOffset":10,"endOffset":22,"textQuote":"hello world","textPrefix":"aaa ","textSuffix":" bbb"}"""
        val loc = TextLocator.parse(json)
        assertNotNull(loc)
        assertEquals(1, loc!!.spineIndex)
        assertEquals(10, loc.startOffset)
        assertEquals(22, loc.endOffset)
        assertEquals("hello world", loc.textQuote)
        assertEquals("aaa ", loc.textPrefix)
        assertEquals(" bbb", loc.textSuffix)
    }
}
