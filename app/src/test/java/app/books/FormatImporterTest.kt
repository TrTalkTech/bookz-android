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
    fun importsFb2ZipIgnoringMacOsJunkEntries() {
        val fb2 = fixture("sample.fb2")
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bos).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("book.fb2"))
            z.write(fb2)
            z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("__MACOSX/._book.fb2"))
            z.write(byteArrayOf(0, 1, 2, 3))
            z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("notes.docx"))
            z.write("docx".toByteArray())
            z.closeEntry()
        }
        val imported = FormatImporter().importBytes(bos.toByteArray(), "bundle.zip", tmp.newFolder())
        assertThat(imported.meta.format).isEqualTo(BookFormat.FB2)
        assertThat(imported.meta.spine).isNotEmpty()
    }

    @Test
    fun fb2BinaryImagesStayOutOfChapterHtml() {
        val payload = java.util.Base64.getEncoder().encodeToString(ByteArray(48_000) { 7 })
        val fb2 = """
            <?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
              <description><title-info>
                <book-title>Картинки</book-title>
                <coverpage><image l:href="#cover.jpg"/></coverpage>
              </title-info></description>
              <body>
                <section>
                  <title><p>Глава 1</p></title>
                  <p>Текст главы с иллюстрацией.</p>
                  <p><image l:href="#img_1"/></p>
                </section>
              </body>
              <binary id="cover.jpg" content-type="image/jpeg">$payload</binary>
              <binary id="img_1" content-type="image/png">$payload</binary>
            </FictionBook>
        """.trimIndent().toByteArray()
        val imported = FormatImporter().importBytes(fb2, "images.fb2", tmp.newFolder())
        assertThat(imported.meta.spine.size).isAtLeast(2)
        val chapter = imported.meta.spine.last()
        val html = File(imported.packageDir, chapter).readText()
        assertThat(html).doesNotContain(payload.take(80))
        assertThat(html).contains("../assets/img_1.png")
        assertThat(File(imported.packageDir, "assets/img_1.png").exists()).isTrue()
        assertThat(File(imported.packageDir, "assets/cover.jpg").exists()).isTrue()
    }

    @Test
    fun expandsSelfClosingTitleSoChapterBodySurvivesHtmlParse() {
        val epub = selfClosingTitleEpub()
        val imported = FormatImporter().importBytes(epub, "fb2-export.epub", tmp.newFolder())
        val chapter = imported.meta.spine
            .map { File(imported.packageDir, it) }
            .first { it.readText().contains("Пароль") }
            .readText()
        assertThat(chapter).contains("<title></title>")
        assertThat(chapter).doesNotContain("<title/>")
        assertThat(chapter).contains("<body")
        assertThat(chapter).contains("Пароль")
    }

    @Test
    fun importsEpubWithNamespacedOpfTags() {
        val epub = namespacedOpfEpub()
        val imported = FormatImporter().importBytes(epub, "stanza.epub", tmp.newFolder())
        assertThat(imported.meta.format).isEqualTo(BookFormat.EPUB)
        assertThat(imported.meta.title).isEqualTo("Гимн")
        assertThat(imported.meta.spine).isNotEmpty()
        val body = imported.meta.spine.joinToString("\n") { rel ->
            File(imported.packageDir, rel).readText()
        }
        assertThat(body).contains("Мы есть")
        assertThat(imported.meta.toc.map { it.title }).contains("Глава")
    }

    @Test
    fun rejectsUnsupportedMobiInsteadOfPlainText() {
        val err = runCatching {
            FormatImporter().importBytes("BOOKMOBI".toByteArray(), "novel.mobi", tmp.newFolder())
        }.exceptionOrNull()
        assertThat(err).isNotNull()
        assertThat(err!!.message!!.lowercase()).contains("mobi")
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

    private fun selfClosingTitleEpub(): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bos).use { z ->
            fun put(name: String, text: String) {
                z.putNextEntry(java.util.zip.ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
            put("mimetype", "application/epub+zip")
            put(
                "META-INF/container.xml",
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent(),
            )
            put(
                "OPS/content.opf",
                """
                <?xml version="1.0"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>Невидимый</dc:title>
                  </metadata>
                  <manifest>
                    <item id="chap" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine>
                    <itemref idref="chap"/>
                  </spine>
                </package>
                """.trimIndent(),
            )
            put(
                "OPS/ch1.xhtml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml">
                <head>
                <title/>
                <link rel="stylesheet" href="style.css" type="text/css"/>
                </head>
                <body><p>Пароль можно взломать</p></body>
                </html>
                """.trimIndent(),
            )
        }
        return bos.toByteArray()
    }

    private fun namespacedOpfEpub(): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bos).use { z ->
            fun put(name: String, text: String) {
                z.putNextEntry(java.util.zip.ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
            put("mimetype", "application/epub+zip")
            put(
                "META-INF/container.xml",
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent(),
            )
            put(
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <opf:package version="2.0" xmlns:opf="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <opf:metadata>
                    <dc:title>Гимн</dc:title>
                    <dc:creator>Rand</dc:creator>
                  </opf:metadata>
                  <opf:manifest>
                    <opf:item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                    <opf:item id="chap" href="chap.xhtml" media-type="application/xhtml+xml"/>
                  </opf:manifest>
                  <opf:spine toc="ncx">
                    <opf:itemref idref="chap"/>
                  </opf:spine>
                </opf:package>
                """.trimIndent(),
            )
            put(
                "OEBPS/toc.ncx",
                """
                <?xml version="1.0"?>
                <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/">
                  <navMap>
                    <navPoint id="chap" playOrder="1">
                      <navLabel><text>Глава</text></navLabel>
                      <content src="chap.xhtml"/>
                    </navPoint>
                  </navMap>
                </ncx>
                """.trimIndent(),
            )
            put(
                "OEBPS/chap.xhtml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Глава</title></head>
                <body><p>Мы есть</p></body></html>
                """.trimIndent(),
            )
        }
        return bos.toByteArray()
    }
}
