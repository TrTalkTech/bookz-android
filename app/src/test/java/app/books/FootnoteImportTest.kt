package app.books

import app.books.importing.FormatImporter
import app.books.reader.ReaderLinkResolver
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FootnoteImportTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun sampleFootnotesRewriteToSpineAndResolve() {
        val stream = javaClass.classLoader!!.getResourceAsStream("fixtures/footnotes.epub")
            ?: error("missing fixtures/footnotes.epub")
        val bytes = stream.use { it.readBytes() }
        val imported = FormatImporter().importBytes(bytes, "footnotes.epub", tmp.newFolder())
        val joined = imported.meta.spine.joinToString("\n") { rel ->
            File(imported.packageDir, rel).readText()
        }
        assertThat(joined).contains("n_1")
        val notesIdx = imported.meta.spine.indexOfLast { rel ->
            File(imported.packageDir, rel).readText().contains("""id="n_1"""")
        }
        assertThat(notesIdx).isAtLeast(1)
        val resolved = ReaderLinkResolver.resolve(
            "../spine/%04d.html#n_1".format(notesIdx),
            1,
            imported.packageDir,
            imported.meta.spine.size,
        )
        assertThat(resolved!!.spineIndex).isEqualTo(notesIdx)
        assertThat(resolved.fragment).isEqualTo("n_1")
    }
}
