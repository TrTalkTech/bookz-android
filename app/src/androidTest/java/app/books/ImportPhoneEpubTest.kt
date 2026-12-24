package app.books

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.books.data.LibraryRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ImportPhoneEpubTest {
    @Test
    fun importOptionalEpubFromAppFiles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val src = File(context.filesDir, "import/sample.epub")
        assumeTrue("optional phone import fixture missing", src.exists())
        val repo = LibraryRepository(context)
        val book = repo.importBytes(src.readBytes(), "sample.epub")
        assertThat(book.title).isNotEmpty()
        assertThat(File(book.filePath).exists()).isTrue()
        assertThat(File(book.packagePath, "meta.json").exists()).isTrue()
    }
}
