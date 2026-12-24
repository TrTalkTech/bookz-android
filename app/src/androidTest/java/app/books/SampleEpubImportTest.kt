package app.books

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
class SampleEpubImportTest {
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
    fun sampleEpubImportsAndOpensSpine() = runBlocking {
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("fixtures/sample.epub").use { it.readBytes() }
        val book = repo.importBytes(bytes, "sample.epub")
        assertThat(book.title).isNotEmpty()

        val ready = repo.ensurePackageReady(book.id)!!
        val meta = BookPackageMeta.load(File(ready.packagePath))
        assertThat(meta.spine.size).isAtLeast(2)
        meta.spine.forEach { rel ->
            assertThat(File(ready.packagePath, rel).exists()).isTrue()
        }
    }
}
