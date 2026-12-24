package app.books

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.books.data.BooksDatabase
import app.books.data.LibraryRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Seeds library for manual/emulator screenshots. Does not wipe on exit. */
@RunWith(AndroidJUnit4::class)
class SeedLibraryForScreenshotsTest {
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

    @Test
    fun seedSampleBooks() = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val epub = assets.open("fixtures/sample.epub").use { it.readBytes() }
        val fb2 = assets.open("fixtures/sample.fb2").use { it.readBytes() }
        val b1 = repo.importBytes(epub, "sample.epub")
        val b2 = repo.importBytes(fb2, "sample.fb2")
        assertThat(repo.ensurePackageReady(b1.id)).isNotNull()
        assertThat(repo.ensurePackageReady(b2.id)).isNotNull()
        assertThat(b1.title).isNotEmpty()
        assertThat(b2.title).isNotEmpty()
    }
}
