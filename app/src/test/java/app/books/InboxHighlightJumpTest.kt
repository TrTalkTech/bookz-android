package app.books

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Third tab (Закладки) must jump to the tapped highlight, same as the in-book ★ list.
 */
class InboxHighlightJumpTest {
    @Test
    fun inboxHighlightTapQueuesMarkJump() {
        val screens = File("src/main/java/app/books/ui/Screens.kt").readText()
        val nav = File("src/main/java/app/books/MainActivity.kt").readText()
        assertTrue(screens.contains("onOpenHighlight: (HighlightEntity) -> Unit"))
        assertTrue(screens.contains("onClick = { onOpenHighlight(h) }"))
        assertFalse(screens.contains("onClick = { onOpenBook(h.bookId) }"))
        assertTrue(nav.contains("onOpenHighlight = { h ->"))
        assertTrue(nav.contains("vm.queueHighlightJump(loc, h.id)"))
    }
}
