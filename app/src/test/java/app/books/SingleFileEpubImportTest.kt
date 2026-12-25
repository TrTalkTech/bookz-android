package app.books

import app.books.importing.FormatImporter
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SingleFileEpubImportTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun singleSpineBookKeepsChaptersAndNavToc() {
        val imported = FormatImporter().importBytes(
            singleFileEpub(),
            "single-file.epub",
            tmp.newFolder(),
        )
        assertThat(imported.meta.spine).hasSize(1)
        val html = File(imported.packageDir, imported.meta.spine.first()).readText()
        assertThat(html).contains("id=\"intro\"")
        assertThat(html).contains("Первая глава начинается здесь")
        assertThat(html).contains("id=\"ch1\"")
        assertThat(html).doesNotContain("alt=\"Обложка\"")
        assertThat(imported.meta.toc.map { it.title }).containsAtLeast("Введение", "Глава 1")
        assertThat(imported.meta.toc.map { it.title }).doesNotContain("Обложка")
        assertThat(imported.meta.toc.map { it.fragment }).containsAtLeast("intro", "ch1")
        val roundTrip = app.books.importing.BookPackageMeta.load(imported.packageDir)
        assertThat(roundTrip.toc.map { it.fragment }).containsAtLeast("intro", "ch1")
    }

    @Test
    fun dedicatedCoverPageIsStillReplaced() {
        val imported = FormatImporter().importBytes(
            coverThenChapterEpub(),
            "cover-then-chapter.epub",
            tmp.newFolder(),
        )
        assertThat(imported.meta.spine.size).isAtLeast(2)
        val first = File(imported.packageDir, imported.meta.spine.first()).readText()
        assertThat(first).contains("alt=\"Обложка\"")
        val second = File(imported.packageDir, imported.meta.spine[1]).readText()
        assertThat(second).contains("Текст главы")
    }

    private fun singleFileEpub(): ByteArray {
        val chapter = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml">
            <head><title>Single File</title></head>
            <body>
            <section class="cover-page"><img src="assets/cover.jpg" alt="Cover"/></section>
            <h1 id="intro">Введение</h1>
            <p>Первая глава начинается здесь и продолжается достаточно длинным текстом, чтобы страница не выглядела одной обложкой.</p>
            <h1 id="ch1">Глава 1</h1>
            <p>Дальше идёт основной текст книги, которого нет на странице обложки. ${"Текст главы. ".repeat(80)}</p>
            </body></html>
        """.trimIndent()
        val nav = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
            <head><title>Содержание</title></head>
            <body>
            <nav epub:type="toc"><ol>
            <li><a href="book.xhtml#intro">Введение</a></li>
            <li><a href="book.xhtml#ch1">Глава 1</a></li>
            </ol></nav>
            </body></html>
        """.trimIndent()
        val opf = """
            <?xml version="1.0" encoding="utf-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" unique-identifier="id" version="3.0">
            <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:identifier id="id">single-file</dc:identifier>
            <dc:title>Single File</dc:title>
            <dc:language>ru</dc:language>
            <meta name="cover" content="cover-image"/>
            </metadata>
            <manifest>
            <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
            <item id="book" href="book.xhtml" media-type="application/xhtml+xml"/>
            <item id="cover-image" href="assets/cover.jpg" media-type="image/jpeg" properties="cover-image"/>
            </manifest>
            <spine><itemref idref="book"/></spine>
            </package>
        """.trimIndent()
        return epubZip(
            "OEBPS/content.opf" to opf.toByteArray(),
            "OEBPS/nav.xhtml" to nav.toByteArray(),
            "OEBPS/book.xhtml" to chapter.toByteArray(),
            "OEBPS/assets/cover.jpg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()),
        )
    }

    private fun coverThenChapterEpub(): ByteArray {
        val cover = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml">
            <head><title>Cover</title></head>
            <body><img src="cover.jpg" alt="cover"/></body></html>
        """.trimIndent()
        val chapter = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml">
            <head><title>Chapter</title></head>
            <body><h1>Глава</h1><p>Текст главы</p></body></html>
        """.trimIndent()
        val opf = """
            <?xml version="1.0" encoding="utf-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" unique-identifier="id" version="2.0">
            <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:identifier id="id">cover-chapter</dc:identifier>
            <dc:title>Cover Chapter</dc:title>
            <dc:language>ru</dc:language>
            <meta name="cover" content="cover-image"/>
            </metadata>
            <manifest>
            <item id="cover" href="cover.xhtml" media-type="application/xhtml+xml"/>
            <item id="chap" href="chap.xhtml" media-type="application/xhtml+xml"/>
            <item id="cover-image" href="cover.jpg" media-type="image/jpeg"/>
            </manifest>
            <spine>
            <itemref idref="cover"/>
            <itemref idref="chap"/>
            </spine>
            </package>
        """.trimIndent()
        return epubZip(
            "OEBPS/content.opf" to opf.toByteArray(),
            "OEBPS/cover.xhtml" to cover.toByteArray(),
            "OEBPS/chap.xhtml" to chapter.toByteArray(),
            "OEBPS/cover.jpg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()),
        )
    }

    private fun epubZip(vararg files: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val mime = "application/epub+zip".toByteArray()
            val mimeEntry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                crc = CRC32().apply { update(mime) }.value
            }
            zip.putNextEntry(mimeEntry)
            zip.write(mime)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                <rootfiles>
                <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                </rootfiles>
                </container>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()
            files.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
