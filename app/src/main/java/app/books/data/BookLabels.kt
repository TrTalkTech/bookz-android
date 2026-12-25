package app.books.data

import app.books.data.BookEntity
import app.books.data.BookFormat
import app.books.data.BookStatus
import java.util.Locale

/** UI copy helpers for library / player (Russian chrome, humanized titles). */
object BookLabels {
    private val ru = Locale("ru")

    fun displayTitle(book: BookEntity): String {
        val raw = book.title.trim()
        // Only rewrite filename-like stems (hyphens/underscores / all-lowercase slugs).
        // Leave curated titles with spaces or capitals untouched.
        val filenameLike = raw.contains('-') || raw.contains('_') ||
            (raw.any { it.isLetter() } && raw.none { it.isUpperCase() })
        return if (filenameLike) humanizeTitle(raw) else raw
    }

    fun humanizeTitle(raw: String): String {
        val stem = raw.trim()
            .substringBeforeLast('.')
            .replace(Regex("""[_\-.]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (stem.isEmpty()) return "Аудиокнига"
        return stem.split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.lowercase(ru).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(ru) else ch.toString()
                }
            }
    }

    fun formatLabel(format: String): String = when (format.uppercase(Locale.ROOT)) {
        BookFormat.AUDIO.name -> "аудио"
        BookFormat.EPUB.name -> "epub"
        BookFormat.PDF.name -> "pdf"
        BookFormat.FB2.name -> "fb2"
        BookFormat.TXT.name -> "текст"
        BookFormat.HTML.name -> "html"
        else -> format.lowercase(ru)
    }

    fun statusLabel(status: String): String = when (status.uppercase(Locale.ROOT)) {
        BookStatus.WANT.name -> "хочу"
        BookStatus.READING.name -> "читаю"
        BookStatus.FINISHED.name -> "готово"
        else -> status.lowercase(ru)
    }

    fun libraryMeta(book: BookEntity): String =
        "${formatLabel(book.format)} · ${book.progressPercent.toInt()}% · ${statusLabel(book.status)}"

    fun deleteBookDialogBody(title: String): String =
        "«$title» пропадёт из библиотеки. Файл книги, закладки и заметки будут стёрты с телефона. Отменить это будет нельзя."

    fun isAudio(book: BookEntity): Boolean =
        book.format.equals(BookFormat.AUDIO.name, ignoreCase = true)

    /** Library chips: ALL, READING, BOOK, AUDIO, FINISHED. */
    fun matchesLibraryFilter(book: BookEntity, filter: String): Boolean = when (filter) {
        "READING" -> book.status == BookStatus.READING.name
        "FINISHED" -> book.status == BookStatus.FINISHED.name
        "BOOK" -> !isAudio(book)
        "AUDIO" -> isAudio(book)
        else -> true
    }
}
