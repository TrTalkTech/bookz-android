package app.books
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
class SeedBatchBTest {
  @Before fun setUp() {
    val c = ApplicationProvider.getApplicationContext<android.content.Context>()
    BooksDatabase.resetForTests(); c.getDatabasePath("books.db").delete()
    c.filesDir.resolve("books").deleteRecursively()
  }
  @Test fun seed() = runBlocking {
    val c = ApplicationProvider.getApplicationContext<android.content.Context>()
    val repo = LibraryRepository(c)
    val assets = InstrumentationRegistry.getInstrumentation().context.assets
    listOf(
      "fixtures/sample.epub",
      "fixtures/sample.fb2",
      "fixtures/sample.txt",
      "fixtures/sample.pdf",
    ).forEach { path ->
      val bytes = assets.open(path).use { it.readBytes() }
      val book = repo.importBytes(bytes, File(path).name)
      assertThat(repo.ensurePackageReady(book.id)).isNotNull()
    }
  }
}
