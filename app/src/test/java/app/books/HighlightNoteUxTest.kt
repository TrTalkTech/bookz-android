package app.books

import app.books.data.HighlightEntity
import app.books.reader.TextLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * iBooks-style note-on-highlight contract: hasNote from comment + bridge cue.
 * Avoids org.json — JVM unit tests use Android's incomplete JSON stubs.
 */
class HighlightNoteUxTest {
    @Test
    fun hasNoteDerivedFromComment() {
        assertTrue(hasNote(highlight(comment = "мысли")))
        assertFalse(hasNote(highlight(comment = null)))
        assertFalse(hasNote(highlight(comment = "  ")))
        assertFalse(hasNote(highlight(comment = "")))
    }

    @Test
    fun readerBridgeHasNoteBubbleCssAndTapHook() {
        val bridge = File("src/main/assets/reader_bridge.js").readText()
        assertTrue(bridge.contains("hl-note-bubble"))
        assertTrue(bridge.contains("data-hl-note"))
        assertTrue(bridge.contains("hasNote"))
        assertTrue(bridge.contains("closestHighlightId"))
        assertTrue(bridge.contains("onHighlightTap"))
        assertTrue(bridge.contains("data-has-note"))
    }

    @Test
    fun clearingCommentLeavesHighlightIdentity() {
        val h = highlight(comment = "было")
        val cleared = h.copy(comment = null, updatedAt = h.updatedAt + 1)
        assertEquals(h.id, cleared.id)
        assertEquals(h.textQuote, cleared.textQuote)
        assertTrue(cleared.comment.isNullOrBlank())
        assertFalse(hasNote(cleared))
    }

    private fun hasNote(h: HighlightEntity): Boolean = !h.comment.isNullOrBlank()

    private fun highlight(comment: String?) = HighlightEntity(
        id = "h_note",
        bookId = "b1",
        color = "yellow",
        underline = false,
        locator = TextLocator(0, 1, 5, "quote", null, null).toJson(),
        textQuote = "quote",
        comment = comment,
        createdAt = 1L,
        updatedAt = 1L,
    )
}
