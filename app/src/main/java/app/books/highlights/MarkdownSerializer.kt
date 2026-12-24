package app.books.highlights

import app.books.data.BookEntity
import app.books.data.HighlightEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object MarkdownSerializer {
    private val zone = ZoneId.of("Europe/Moscow")
    private val fmt = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    fun remoteKey(bookId: String): String = "Books/Highlights/$bookId.md"

    fun serialize(
        book: BookEntity,
        highlights: List<HighlightEntity>,
        updatedAt: Instant = Instant.now(),
    ): String {
        val authors = book.authors.ifBlank { "—" }
        val updated = fmt.format(updatedAt.atZone(zone))
        val sb = StringBuilder()
        sb.append("---\n")
        sb.append("book_id: \"${escapeYaml(book.id)}\"\n")
        sb.append("title: \"${escapeYaml(book.title)}\"\n")
        sb.append("author: \"${escapeYaml(authors)}\"\n")
        sb.append("source_format: ${book.format.lowercase()}\n")
        sb.append("source_file: \"${escapeYaml(book.sourceName ?: "")}\"\n")
        sb.append("app: books\n")
        sb.append("updated: $updated\n")
        sb.append("---\n\n")
        sb.append("# ${book.title} — выделения\n\n")
        if (highlights.isEmpty()) {
            sb.append("нет выделений\n")
            return sb.toString()
        }
        highlights.sortedBy { it.createdAt }.forEach { h ->
            val colorLabel = if (h.underline) "underline" else h.color
            sb.append("## $colorLabel\n\n")
            sb.append("<!-- anchor: ${h.locator} -->\n\n")
            sb.append("> ${h.textQuote.replace("\n", "\n> ")}\n\n")
            val comment = h.comment?.trim().orEmpty()
            if (comment.isNotEmpty()) {
                sb.append(comment).append("\n\n")
            }
            sb.append("---\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    private fun escapeYaml(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")
}
