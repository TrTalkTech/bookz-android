package app.books

import app.books.data.BookEntity
import app.books.data.HighlightEntity
import app.books.highlights.MarkdownSerializer
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class MarkdownSerializerTest {
    @Test
    fun oneFilePerBookWithYamlAndQuote() {
        val book = BookEntity(
            id = "b_abc123",
            title = "Название",
            authors = "Автор",
            format = "EPUB",
            filePath = "/x",
            packagePath = "/p",
            coverPath = null,
            contentHash = "h",
            addedAt = 1L,
            sourceName = "book.epub",
        )
        val hl = HighlightEntity(
            id = "h1",
            bookId = book.id,
            color = "yellow",
            locator = """{"spineIndex":0,"startOffset":1,"endOffset":5,"textQuote":"цитата"}""",
            textQuote = "цитата",
            comment = "мой комментарий",
            createdAt = 1L,
            updatedAt = 1L,
        )
        val md = MarkdownSerializer.serialize(book, listOf(hl), Instant.parse("2026-12-17T16:40:00Z"))
        assertThat(md).contains("book_id: \"b_abc123\"")
        assertThat(md).contains("title: \"Название\"")
        assertThat(md).contains("> цитата")
        assertThat(md).contains("мой комментарий")
        assertThat(MarkdownSerializer.remoteKey(book.id)).isEqualTo("Books/Highlights/b_abc123.md")
    }

    @Test
    fun emptyHighlightsKeepsFrontmatter() {
        val book = BookEntity(
            id = "b_empty",
            title = "Пусто",
            authors = "",
            format = "TXT",
            filePath = "/x",
            packagePath = "/p",
            coverPath = null,
            contentHash = "h",
            addedAt = 1L,
        )
        val md = MarkdownSerializer.serialize(book, emptyList())
        assertThat(md).contains("нет выделений")
        assertThat(md).contains("book_id: \"b_empty\"")
    }
}
