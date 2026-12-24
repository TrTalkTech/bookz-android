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
import java.io.File

@RunWith(AndroidJUnit4::class)
class SeedBatchCTest {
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
    fun seedSampleAudioAndEpub() = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val wav = assets.open("fixtures/russian_test_short.wav").use { it.readBytes() }
        val epub = assets.open("fixtures/sample.epub").use { it.readBytes() }
        val audio = repo.importBytes(wav, "russian_test_short.wav")
        val book = repo.importBytes(epub, "sample.epub")
        assertThat(audio.format).isEqualTo("AUDIO")
        assertThat(repo.ensurePackageReady(audio.id)).isNotNull()
        assertThat(repo.ensurePackageReady(book.id)).isNotNull()
    }
}
