package app.books

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.books.data.BooksDatabase
import app.books.data.LibraryRepository
import app.books.importing.BookPackageMeta
import app.books.reader.Pagination
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PaginationEpubTest {
    private lateinit var context: Context
    private lateinit var repo: LibraryRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BooksDatabase.resetForTests()
        context.getDatabasePath("books.db").delete()
        context.filesDir.resolve("books").deleteRecursively()
        repo = LibraryRepository(context)
    }

    @After
    fun tearDown() {
        BooksDatabase.resetForTests()
    }

    @Test
    fun sampleEpubImportsSpineAndEstimatesPages() = runBlocking {
        val bytes = load("fixtures/sample.epub")
        val book = repo.importBytes(bytes, "sample.epub")
        val ready = repo.ensurePackageReady(book.id)!!
        val meta = BookPackageMeta.load(File(ready.packagePath))
        assertThat(meta.spine.size).isAtLeast(2)

        val first = File(ready.packagePath, meta.spine.first())
        assertThat(first.exists()).isTrue()
        val plain = first.readText(Charsets.UTF_8)
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
            .replace(Regex("<[^>]+>"), " ")
        val estimated = Pagination.estimatePagesFromText(plain)
        assertThat(estimated).isAtLeast(1)
        assertThat(Pagination.pageCount(estimated * 400, 400)).isEqualTo(estimated)
    }

    private fun load(assetPath: String): ByteArray {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        return assets.open(assetPath).use { it.readBytes() }
    }
}
