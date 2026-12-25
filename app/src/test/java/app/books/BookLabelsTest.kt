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
    fun deleteBookDialogNamesTheBook() {
        assertThat(BookLabels.deleteBookDialogBody("Точка кипения"))
            .isEqualTo("«Точка кипения» пропадёт из библиотеки. Файл книги, закладки и заметки будут стёрты с телефона. Отменить это будет нельзя.")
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

    @Test
    fun libraryFiltersSplitReadingBooksAudioAndFinished() {
        val readingBook = BookEntity(
            id = "r",
            title = "Читаю книгу",
            authors = "",
            format = BookFormat.EPUB.name,
            filePath = "",
            packagePath = "",
            coverPath = null,
            contentHash = "r",
            status = BookStatus.READING.name,
            addedAt = 0L,
        )
        val audio = readingBook.copy(
            id = "a",
            title = "Аудио",
            format = BookFormat.AUDIO.name,
            contentHash = "a",
        )
        val finished = readingBook.copy(
            id = "f",
            title = "Готово",
            status = BookStatus.FINISHED.name,
            contentHash = "f",
        )
        assertThat(BookLabels.matchesLibraryFilter(readingBook, "ALL")).isTrue()
        assertThat(BookLabels.matchesLibraryFilter(readingBook, "READING")).isTrue()
        assertThat(BookLabels.matchesLibraryFilter(readingBook, "BOOK")).isTrue()
        assertThat(BookLabels.matchesLibraryFilter(readingBook, "AUDIO")).isFalse()
        assertThat(BookLabels.matchesLibraryFilter(audio, "AUDIO")).isTrue()
        assertThat(BookLabels.matchesLibraryFilter(audio, "BOOK")).isFalse()
        assertThat(BookLabels.matchesLibraryFilter(finished, "FINISHED")).isTrue()
        assertThat(BookLabels.matchesLibraryFilter(finished, "READING")).isFalse()
    }
}
