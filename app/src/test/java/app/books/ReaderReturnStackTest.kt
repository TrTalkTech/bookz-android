package app.books

import app.books.reader.ReaderReturnFrame
import app.books.reader.ReaderReturnStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderReturnStackTest {
    @Test
    fun pushPopLifoRestoresExactPage() {
        val stack = ReaderReturnStack()
        stack.push(ReaderReturnFrame(spineIndex = 1, pageIndex = 7))
        stack.push(ReaderReturnFrame(spineIndex = 11, pageIndex = 0, fragment = "n_1"))
        assertEquals(2, stack.size)
        assertEquals(
            ReaderReturnFrame(spineIndex = 11, pageIndex = 0, fragment = "n_1"),
            stack.pop(),
        )
        assertEquals(
            ReaderReturnFrame(spineIndex = 1, pageIndex = 7),
            stack.pop(),
        )
        assertTrue(stack.isEmpty())
        assertNull(stack.pop())
    }

    @Test
    fun peekDoesNotRemove() {
        val stack = ReaderReturnStack()
        stack.push(ReaderReturnFrame(3, 2))
        assertEquals(ReaderReturnFrame(3, 2), stack.peek())
        assertEquals(1, stack.size)
        assertFalse(stack.isEmpty())
    }

    @Test
    fun clearEmptiesStack() {
        val stack = ReaderReturnStack()
        stack.push(ReaderReturnFrame(0, 0))
        stack.push(ReaderReturnFrame(1, 4, "back_n_1"))
        stack.clear()
        assertTrue(stack.isEmpty())
        assertNull(stack.peek())
    }

    @Test
    fun nestedFootnoteBackRestoresReadingPageNotChapterStart() {
        // chapter spine1 p7 → notes → nested endnote → Back → notes → Back → p7
        val stack = ReaderReturnStack()
        stack.push(ReaderReturnFrame(spineIndex = 1, pageIndex = 7))
        stack.push(ReaderReturnFrame(spineIndex = 11, pageIndex = 0, fragment = "n_1"))
        val nested = stack.pop()
        assertEquals(ReaderReturnFrame(11, 0, "n_1"), nested)
        val origin = stack.pop()
        assertEquals(7, origin!!.pageIndex)
        assertEquals(1, origin.spineIndex)
        assertNull(origin.fragment)
        assertTrue(stack.isEmpty())
    }
}
