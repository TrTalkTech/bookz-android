package app.books.importing

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.books.data.BookFormat
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Stores the PDF and builds a virtual spine (`pdf/0000` …) for page-turning.
 * Cover = raster of page 0. Rendering of pages happens in [app.books.reader.PdfReaderView].
 */
object PdfImporter {
    fun import(
        bytes: ByteArray,
        displayName: String,
        packageDir: File,
    ): Pair<BookPackageMeta, ByteArray?> {
        require(looksLikePdf(bytes)) { "Не PDF" }
        File(packageDir, "assets").mkdirs()
        val pdfFile = File(packageDir, "assets/book.pdf")
        pdfFile.writeBytes(bytes)

        val tmp = File.createTempFile("bookz-cover", ".pdf")
        try {
            tmp.writeBytes(bytes)
            val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
            PdfRenderer(pfd).use { renderer ->
                require(renderer.pageCount > 0) { "Пустой PDF" }
                val pageCount = renderer.pageCount.coerceAtMost(2000)
                var coverBytes: ByteArray? = null
                renderer.openPage(0).use { page ->
                    val scale = 2
                    val bmp = Bitmap.createBitmap(
                        (page.width * scale).coerceAtLeast(1),
                        (page.height * scale).coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    coverBytes = ByteArrayOutputStream().use { bos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 85, bos)
                        bos.toByteArray()
                    }
                    bmp.recycle()
                }
                val title = displayName.substringBeforeLast('.').ifBlank { "PDF" }
                val spine = (0 until pageCount).map { "pdf/%04d".format(it) }
                val toc = (0 until pageCount).map { TocEntry("Стр. ${it + 1}", it) }
                // Tiny stub HTML so package validators that expect spine/*.html still see files
                // for page 0 only; PdfReaderView reads assets/book.pdf directly.
                File(packageDir, "spine").mkdirs()
                File(packageDir, "spine/0000.html").writeText(
                    """<!DOCTYPE html><html><head><meta charset="utf-8"/><title>PDF</title></head>
                      <body><p>PDF · $pageCount стр.</p></body></html>""",
                    Charsets.UTF_8,
                )
                val meta = BookPackageMeta(
                    title = title,
                    authors = emptyList(),
                    format = BookFormat.PDF,
                    spine = spine,
                    toc = toc,
                )
                return meta to coverBytes
            }
        } finally {
            tmp.delete()
        }
    }

    fun looksLikePdf(bytes: ByteArray): Boolean {
        if (bytes.size < 5) return false
        return bytes[0] == '%'.code.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[4] == '-'.code.toByte()
    }
}
