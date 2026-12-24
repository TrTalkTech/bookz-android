package app.books

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.books.data.BookFormat
import app.books.data.BooksDatabase
import app.books.data.LibraryRepository
import app.books.importing.AudioImporter
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AudioImportSmokeTest {
    private lateinit var repo: LibraryRepository

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        BooksDatabase.resetForTests()
        ctx.getDatabasePath("books.db").delete()
        repo = LibraryRepository(ctx)
    }

    @After
    fun tearDown() {
        BooksDatabase.resetForTests()
    }

    @Test
    fun importsWavAsAudioBook() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("fixtures/russian_test_short.wav")
            .use { it.readBytes() }
        val pkg = File(ctx.filesDir, "packages/audio_smoke").also {
            it.deleteRecursively()
            it.mkdirs()
        }
        val (meta, _) = AudioImporter.import(bytes, "russian_test_short.wav", pkg)
        assertThat(meta.format).isEqualTo(BookFormat.AUDIO)
        assertThat(AudioImporter.resolveAudioFile(pkg.absolutePath)).isNotNull()
    }
}
