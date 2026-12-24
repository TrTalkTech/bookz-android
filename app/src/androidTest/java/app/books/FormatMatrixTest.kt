package app.books

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.books.data.BookFormat
import app.books.data.BooksDatabase
import app.books.data.LibraryRepository
import app.books.importing.BookPackageMeta
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FormatMatrixTest {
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
    fun sampleFixturesOpenAsEpubFb2TxtPdf() = runBlocking {
        val cases = listOf(
            "fixtures/sample.epub" to BookFormat.EPUB,
            "fixtures/sample.fb2" to BookFormat.FB2,
            "fixtures/sample.txt" to BookFormat.TXT,
            "fixtures/sample.pdf" to BookFormat.PDF,
        )
        cases.forEach { (asset, format) ->
            val bytes = load(asset)
            val book = repo.importBytes(bytes, File(asset).name)
            assertThat(book.format).isEqualTo(format.name)
            val ready = repo.ensurePackageReady(book.id)!!
            val meta = BookPackageMeta.load(File(ready.packagePath))
            assertThat(meta.spine).isNotEmpty()
            if (format == BookFormat.PDF) {
                assertThat(File(ready.packagePath, "assets/book.pdf").exists()).isTrue()
                assertThat(meta.spine.size).isAtLeast(1)
            } else {
                val first = File(ready.packagePath, meta.spine.first())
                if (!meta.spine.first().startsWith("pdf/")) {
                    assertThat(first.exists()).isTrue()
                    assertThat(first.length()).isGreaterThan(20L)
                }
            }
        }
    }

    @Test
    fun settingsDoesNotExposeS3Labels() {
        val settings = app.books.sync.AppSettings(context)
        assertThat(settings.s3Endpoint).isEmpty()
        assertThat(settings.s3Bucket).isEmpty()
    }

    private fun load(asset: String): ByteArray {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        return assets.open(asset).use { it.readBytes() }
    }
}
