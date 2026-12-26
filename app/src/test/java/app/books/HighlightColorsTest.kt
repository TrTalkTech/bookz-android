package app.books

import app.books.data.HighlightEntity
import app.books.highlights.HighlightColors
import app.books.reader.TextLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HighlightColorsTest {
    @Test
    fun normalizeFallsBackToYellow() {
        assertEquals("green", HighlightColors.normalize("green"))
        assertEquals("yellow", HighlightColors.normalize("nope"))
        assertEquals("yellow", HighlightColors.normalize(null))
    }

    @Test
    fun labelRuUsesRussianColorNames() {
        assertEquals("Жёлтый", HighlightColors.labelRu("yellow"))
        assertEquals("Зелёный", HighlightColors.labelRu("green"))
        assertEquals("Синий", HighlightColors.labelRu("blue"))
        assertEquals("Розовый", HighlightColors.labelRu("pink"))
        assertEquals("Фиолетовый", HighlightColors.labelRu("purple"))
        assertEquals("Жёлтый", HighlightColors.labelRu("nope"))
    }

    @Test
    fun findMatchingByOffsetsOrQuote() {
        val loc = TextLocator(0, 10, 20, "quote", "pre", "suf")
        val entity = HighlightEntity(
            id = "h_1",
            bookId = "b",
            color = "pink",
            underline = false,
            locator = loc.toJson(),
            textQuote = "quote",
            textPrefix = "pre",
            textSuffix = "suf",
            createdAt = 1L,
            updatedAt = 1L,
        )
        assertEquals("h_1", HighlightColors.findMatching(listOf(entity), loc)?.id)

        val shifted = loc.copy(startOffset = 99, endOffset = 109)
        assertEquals("h_1", HighlightColors.findMatching(listOf(entity), shifted)?.id)

        // Rendered vs raw whitespace still matches via QuoteMatch.normWs.
        val wsQuote = loc.copy(textQuote = "quo  te")
        val wsEntity = entity.copy(textQuote = "quo\nte")
        assertEquals("h_1", HighlightColors.findMatching(listOf(wsEntity), wsQuote)?.id)

        assertNull(
            HighlightColors.findMatching(
                listOf(entity.copy(orphan = true)),
                loc,
            ),
        )
    }

    @Test
    fun readerBridgeInjectsHighlightCss() {
        val bridge = File("src/main/assets/reader_bridge.js").readText()
        assertTrue(bridge.contains("HL_CSS"))
        assertTrue(bridge.contains("mark.hl-yellow"))
        assertTrue(bridge.contains("mark.hl-green"))
        assertTrue(bridge.contains("wrapRangeWithMark"))
        assertTrue(bridge.contains("collectTextSegmentsInRange"))
        assertTrue(bridge.contains("promoteAllPending"))
        assertTrue(bridge.contains("plainText()"))
        assertTrue(bridge.contains("hl-note-bubble"))
        assertTrue(bridge.contains("commitSelectionHighlight"))
        // F1/S7b: wrap per text node — never extractContents into inline <mark>.
        assertTrue(bridge.contains("splitText"))
        assertFalse(bridge.contains(".extractContents("))
        assertFalse(bridge.contains(".surroundContents("))
        // Night/Oppo: UA marktext paints solid black — must inherit body color.
        assertTrue(bridge.contains("color:inherit!important"))
        assertTrue(bridge.contains("-webkit-text-fill-color:inherit!important"))
        assertTrue(bridge.contains("forced-color-adjust:none"))
        // Column-safe paint: gradient image + no contain:paint (Oppo CDP).
        assertTrue(bridge.contains("background-image:linear-gradient(rgba(255,214,10,.78)"))
        assertTrue(bridge.contains("background-image:linear-gradient(rgba(72,220,120,.72)"))
        assertTrue(bridge.contains("background-image:linear-gradient(rgba(100,180,255,.75)"))
        assertTrue(bridge.contains("background-image:linear-gradient(rgba(255,130,190,.72)"))
        assertTrue(bridge.contains("background-image:linear-gradient(rgba(190,140,255,.75)"))
        assertTrue(bridge.contains("box-decoration-break:clone"))
        // Property must be gone from viewport CSS (comment may still mention it).
        assertFalse(bridge.contains("overflow:hidden!important;contain:paint"))
        assertTrue(bridge.contains("highlightClassName"))
        assertTrue(bridge.contains("text-decoration-thickness:.14em"))
    }

    @Test
    fun readerScreenDismissesBubbleOnPageChangeAndDocksNoteAboveIme() {
        val screens = File("src/main/java/app/books/ui/ReaderScreen.kt").readText()
        // F3/S15: page turn clears mark-edit pill.
        assertTrue(screens.contains("F3/S15"))
        assertTrue(screens.contains("info.pageIndex != pageInfo.pageIndex"))
        // F2/S12b: note card docks with imePadding above keyboard.
        assertTrue(screens.contains("imePadding()"))
        assertTrue(screens.contains("dockNoteAboveIme"))
        assertTrue(screens.contains("Alignment.BottomCenter"))
    }

    @Test
    fun locatorJsonRoundTripUnicode() {
        val loc = TextLocator(2, 5, 12, "Привет", "аа ", " бб")
        val round = TextLocator.parse(loc.toJson())
        assertNotNull(round)
        assertEquals(loc, round)
    }
}
