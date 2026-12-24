package app.books

import app.books.data.BookEntity
import app.books.data.BookFormat
import app.books.data.BookStatus
import app.books.data.BookLabels
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BookLabelsTest {
    @Test
    fun humanizesFilenameStem() {
        assertThat(BookLabels.humanizeTitle("sample-ru-12s.wav"))
            .isEqualTo("Sample Ru 12s")
        assertThat(BookLabels.humanizeTitle("my_book_title"))
            .isEqualTo("My Book Title")
    }

    @Test
    fun localizesLibraryMeta() {
        val book = BookEntity(
            id = "1",
            title = "sample-ru-12s",
            authors = "",
            format = BookFormat.AUDIO.name,
            filePath = "",
            packagePath = "",
            coverPath = null,
            contentHash = "x",
            status = BookStatus.WANT.name,
            addedAt = 0L,
        )
        assertThat(BookLabels.displayTitle(book)).isEqualTo("Sample Ru 12s")
        assertThat(BookLabels.libraryMeta(book)).isEqualTo("аудио · 0% · хочу")
        assertThat(BookLabels.isAudio(book)).isTrue()
    }

    @Test
    fun leavesCuratedTitlesAlone() {
        val book = BookEntity(
            id = "2",
            title = "Учебная книга",
            authors = "Иван  Тестов",
            format = BookFormat.EPUB.name,
            filePath = "",
            packagePath = "",
            coverPath = null,
            contentHash = "y",
            status = BookStatus.WANT.name,
            addedAt = 0L,
        )
        assertThat(BookLabels.displayTitle(book)).isEqualTo("Учебная книга")
    }
}
