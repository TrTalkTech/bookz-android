package app.books

import app.books.data.BookFormat
import app.books.importing.ContentHash
import app.books.importing.FormatImporter
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FormatImporterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun fixture(name: String): ByteArray {
        val stream = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")
            ?: error("missing fixture $name")
        return stream.use { it.readBytes() }
    }

    @Test
    fun importsAllMvpFormats() {
        val importer = FormatImporter()
        val root = tmp.newFolder("books")
        listOf(
            "sample.epub" to BookFormat.EPUB,
            "sample.txt" to BookFormat.TXT,
            "sample.html" to BookFormat.HTML,
            "sample.fb2" to BookFormat.FB2,
            "sample.fb2.zip" to BookFormat.FB2,
        ).forEach { (name, format) ->
            val imported = importer.importBytes(fixture(name), name, root)
            assertThat(imported.meta.format).isEqualTo(format)
            assertThat(imported.meta.spine).isNotEmpty()
            assertThat(File(imported.packageDir, imported.meta.spine.first()).exists()).isTrue()
            assertThat(imported.contentHash).isEqualTo(ContentHash.sha256(fixture(name)))
        }
    }

    @Test
    fun sameBytesSameHash() {
        val a = fixture("sample.txt")
        assertThat(ContentHash.sha256(a)).isEqualTo(ContentHash.sha256(a.copyOf()))
    }

    @Test
    fun rejectsNonFb2Zip() {
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bos).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("readme.txt"))
            z.write("hi".toByteArray())
            z.closeEntry()
        }
        val err = runCatching {
            FormatImporter().importBytes(bos.toByteArray(), "other.zip", tmp.newFolder())
        }.exceptionOrNull()
        assertThat(err).isNotNull()
        assertThat(err!!.message!!.lowercase()).contains("fb2")
    }

    @Test
    fun epubFootnoteLinksRewriteToSpineNotAssets() {
        val imported = FormatImporter().importBytes(fixture("footnotes.epub"), "footnotes.epub", tmp.newFolder())
        val chap = File(imported.packageDir, imported.meta.spine.first()).readText()
        assertThat(chap).contains("../spine/")
        assertThat(chap).contains("#n_1")
        assertThat(chap).doesNotContain("../assets/notes")
        // Notes page should be in spine and keep backlink fragment
        val notesIdx = imported.meta.spine.indexOfLast { rel ->
            File(imported.packageDir, rel).readText().contains("""id="n_1"""")
        }
        assertThat(notesIdx).isAtLeast(0)
        val notes = File(imported.packageDir, imported.meta.spine[notesIdx]).readText()
        assertThat(notes).contains("#back_n_1")
        assertThat(notes).contains("../spine/")
    }
}
