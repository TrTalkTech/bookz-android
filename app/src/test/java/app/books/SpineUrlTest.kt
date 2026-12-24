package app.books

import app.books.reader.SpineUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SpineUrlTest {
    @Test
    fun sameDocument_equatesFileSlashVariants() {
        val a = "file:///data/user/0/app.books/files/books/b/package/spine/0002.html"
        val b = "file:/data/user/0/app.books/files/books/b/package/spine/0002.html"
        assertTrue(SpineUrl.sameDocument(a, b))
        assertTrue(SpineUrl.sameDocument(b, a))
        assertEquals(
            "file:///data/user/0/app.books/files/books/b/package/spine/0002.html",
            SpineUrl.normalize(b),
        )
    }

    @Test
    fun sameDocument_ignoresHash() {
        val cur = "file:///tmp/spine/0001.html#n_2"
        val wanted = "file:///tmp/spine/0001.html"
        assertTrue(SpineUrl.sameDocument(cur, wanted))
    }

    @Test
    fun sameDocument_rejectsDifferentSpine() {
        assertFalse(
            SpineUrl.sameDocument(
                "file:///tmp/spine/0001.html",
                "file:///tmp/spine/0002.html",
            ),
        )
        assertFalse(SpineUrl.sameDocument(null, "file:///tmp/spine/0001.html"))
    }

    @Test
    fun fromFile_usesTripleSlash() {
        val url = SpineUrl.fromFile(File("/tmp/spine/0003.html"))
        assertTrue(url.startsWith("file:///"))
        assertTrue(url.endsWith("/tmp/spine/0003.html") || url.endsWith("tmp/spine/0003.html"))
    }
}
