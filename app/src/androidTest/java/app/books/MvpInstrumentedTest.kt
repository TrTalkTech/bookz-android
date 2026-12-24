package app.books

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.books.data.BooksDatabase
import app.books.data.LibraryRepository
import app.books.highlights.MarkdownSerializer
import app.books.reader.TextLocator
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class MvpInstrumentedTest {
    private lateinit var context: Context
    private lateinit var repo: LibraryRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BooksDatabase.resetForTests()
        context.getDatabasePath("books.db").delete()
        context.getDatabasePath("books.db-shm").delete()
        context.getDatabasePath("books.db-wal").delete()
        context.filesDir.resolve("books").deleteRecursively()
        repo = LibraryRepository(context)
    }

    @After
    fun tearDown() {
        BooksDatabase.resetForTests()
    }

    private fun fixture(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets
            .open("fixtures/$name")
            .use { it.readBytes() }

    @Test
    fun openAllFormats() = runBlocking {
        val names = listOf("sample.epub", "sample.txt", "sample.html", "sample.fb2", "sample.fb2.zip")
        val books = names.map { repo.importBytes(fixture(it), it) }
        assertThat(books).hasSize(5)
        assertThat(books.map { it.title }.toSet().size).isAtLeast(3)
        // dedupe
        val again = repo.importBytes(fixture("sample.txt"), "sample.txt")
        assertThat(again.id).isEqualTo(books.first { it.sourceName == "sample.txt" }.id)
    }

    @Test
    fun highlightCommentAndExportZip() = runBlocking {
        val book = repo.importBytes(fixture("sample.txt"), "sample.txt")
        val locator = TextLocator(
            spineIndex = 0,
            startOffset = 0,
            endOffset = 13,
            textQuote = "Первая строка",
            textPrefix = "",
            textSuffix = ".",
        )
        val hl = repo.addHighlight(book.id, "yellow", false, locator, "комментарий теста")
        assertThat(hl.comment).isEqualTo("комментарий теста")
        val list = repo.listHighlights(book.id)
        assertThat(list).hasSize(1)

        val zip = repo.exportHighlightsZip()
        assertThat(zip.exists()).isTrue()
        ZipFile(zip).use { zf ->
            val names = zf.entries().asSequence().map { it.name }.toList()
            assertThat(names.any { it.endsWith("manifest.json") }).isTrue()
            assertThat(names.any { it.endsWith("${book.id}.md") }).isTrue()
            val mdEntry = zf.entries().asSequence().first { it.name.endsWith("${book.id}.md") }
            val md = zf.getInputStream(mdEntry).bufferedReader().readText()
            assertThat(md).contains("Первая строка")
            assertThat(md).contains("комментарий теста")
            assertThat(md).contains("book_id: \"${book.id}\"")
            assertThat(MarkdownSerializer.remoteKey(book.id)).contains(book.id)
        }
    }

    @Test
    fun cyrillicFileNameImports() = runBlocking {
        val book = repo.importBytes(fixture("sample.fb2"), "Моя книга.fb2")
        assertThat(book.title).contains("FB2")
        assertThat(book.authors).contains("Иван")
    }
}
