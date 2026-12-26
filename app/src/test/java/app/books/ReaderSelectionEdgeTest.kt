package app.books

import app.books.reader.ReaderSelectionEdge
import app.books.reader.SelectionAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReaderSelectionEdgeTest {
    @Test
    fun edgeZonesMatchBridgeThreshold() {
        // EDGE_PX=56 → next when y >= height-56 (e.g. 944 on 1000-tall viewport).
        assertEquals(true, ReaderSelectionEdge.turnDirection(950f, 1000f))
        assertEquals(true, ReaderSelectionEdge.turnDirection(944f, 1000f))
        assertNull(ReaderSelectionEdge.turnDirection(943f, 1000f))
        assertEquals(false, ReaderSelectionEdge.turnDirection(20f, 1000f))
        assertNull(ReaderSelectionEdge.turnDirection(500f, 1000f))
    }

    @Test
    fun cooldownBlocksRapidTurns() {
        assertTrue(ReaderSelectionEdge.canTurn(1000L, 0L))
        assertFalse(ReaderSelectionEdge.canTurn(400L, 0L))
        assertTrue(ReaderSelectionEdge.canTurn(ReaderSelectionEdge.COOLDOWN_MS, 0L))
    }

    @Test
    fun draggingEndPrefersCloserHandle() {
        assertTrue(
            ReaderSelectionEdge.draggingEndHandle(
                touchX = 100f,
                touchY = 200f,
                startX = 10f,
                startY = 10f,
                endX = 100f,
                endY = 200f,
            ),
        )
        assertFalse(
            ReaderSelectionEdge.draggingEndHandle(
                touchX = 10f,
                touchY = 10f,
                startX = 10f,
                startY = 10f,
                endX = 100f,
                endY = 200f,
            ),
        )
    }

    @Test
    fun selectionAnchorParsesRectFields() {
        val raw =
            """{"spineIndex":0,"startOffset":1,"endOffset":4,"textQuote":"ab",""" +
                """"rectTop":10.5,"rectLeft":20,"rectBottom":40,"rectRight":80}"""
        val a = SelectionAnchor.parse(raw)
        assertNotNull(a)
        assertEquals(10.5f, a!!.top, 0.01f)
        assertEquals(20f, a.left, 0.01f)
        assertEquals(40f, a.bottom, 0.01f)
        assertEquals(80f, a.right, 0.01f)
        assertEquals(50f, a.midX, 0.01f)
    }

    @Test
    fun readerBridgeHasFloatingSelectionHooks() {
        val bridge = File("src/main/assets/reader_bridge.js").readText()
        assertTrue(bridge.contains("rectTop"))
        assertTrue(bridge.contains("maybeEdgeTurnWhileSelecting"))
        assertTrue(bridge.contains("commitSelectionHighlight"))
        assertTrue(bridge.contains("extendSelectionAfterEdgeTurn"))
        assertTrue(bridge.contains("selectionClientRect"))
        assertTrue(bridge.contains("notifySelectionClearedToHost"))
        assertTrue(bridge.contains("selEdgeHoldUntil"))
        assertTrue(bridge.contains("restoreSelectionFromOffsets"))
        assertTrue(bridge.contains("promotePendingHighlight"))
        assertTrue(bridge.contains("aria-label\", \"Заметка\""))
        assertTrue(bridge.contains("border-radius:.15em"))
        assertTrue(bridge.contains("::selection"))
        assertTrue(bridge.contains("paintLiveSelection"))
        assertTrue(bridge.contains("snapViewportToPage"))
        assertTrue(bridge.contains("books-sel-paint"))
        assertTrue(bridge.contains("background-color:transparent!important"))
        assertTrue(bridge.contains("withPreservedPage"))
        assertTrue(bridge.contains("lastReadingPage"))
        assertTrue(bridge.contains("pageRestoreGen"))
        assertTrue(bridge.contains("snapSelectionToWordAtPoint"))
        assertTrue(bridge.contains("shouldSuppressGhostClick"))
        assertTrue(bridge.contains("touchWasLongPress"))
        assertTrue(bridge.contains("wantedPage"))
        assertTrue(bridge.contains("tryApplyWantedNav"))
        assertTrue(bridge.contains("layoutSettled"))
        assertTrue(bridge.contains("normWs"))
        assertTrue(bridge.contains("resolveQuoteOffsets"))
        // Snap must not run on touchend (removeAllRanges fights ActionMode).
        assertFalse(
            Regex("""touchWasLongPress\s*&&\s*hasActiveSelection\(\)[\s\S]{0,80}snapSelectionToWordAtPoint""")
                .containsMatchIn(bridge),
        )
        // jumpToElement must bump pageRestoreGen so withPreservedPage cannot undo ★ jumps.
        val jumpIdx = bridge.indexOf("function jumpToElement")
        assertTrue(jumpIdx >= 0)
        val jumpSlice = bridge.substring(jumpIdx, (jumpIdx + 900).coerceAtMost(bridge.length))
        assertTrue(jumpSlice.contains("pageRestoreGen"))
    }

    @Test
    fun selectionWebViewKeepsActionModeAlive() {
        // Regression: onCreateActionMode=false made Chromium drop the selection.
        // Empty menu.clear() + prepare=false ends floating mode on OxygenOS.
        val src = File("src/main/java/app/books/reader/ReaderWebView.kt").readText()
        assertTrue(src.contains("class SelectionWebView"))
        assertTrue(src.contains("ActionMode.Callback2"))
        assertTrue(src.contains("hideSystemMenuItems"))
        assertTrue(src.contains("TextClassifier.NO_OP"))
        assertTrue(src.contains("onGetContentRect"))
        assertTrue(src.contains("books_ime_hidden_for_selection"))
        assertFalse(
            Regex("""onCreateActionMode\([^)]*\):\s*Boolean\s*=\s*false""")
                .containsMatchIn(src),
        )
        // prepare must return true (keep mode); do not clear() the menu empty.
        assertTrue(src.contains("// true keeps the mode alive across selection expansion."))
        assertFalse(src.contains("menu?.clear()"))
        assertFalse(src.contains("postDelayed"))
    }

    @Test
    fun selectionDoesNotRequestSoftKeyboard() {
        val src = File("src/main/java/app/books/reader/ReaderWebView.kt").readText()
        assertTrue(src.contains("hideReaderIme"))
        // Aggressive InputConnection / isTextEditor overrides broke handles on OEM.
        assertFalse(src.contains("onCheckIsTextEditor(): Boolean = false"))
        assertFalse(
            Regex("""onCreateInputConnection\([^)]*\):\s*InputConnection\?\s*=\s*null""")
                .containsMatchIn(src),
        )
        val screens = File("src/main/java/app/books/ui/ReaderScreen.kt").readText()
        assertTrue(screens.contains("noteImeAllowed"))
        assertTrue(screens.contains("suppressSelectionIme"))
        assertTrue(screens.contains("LocalSoftwareKeyboardController"))
    }
}
