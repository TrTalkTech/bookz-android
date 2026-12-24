package app.books

import app.books.audio.AudioProgress
import app.books.data.BookEntity
import app.books.data.BookFormat
import app.books.data.BookStatus
import app.books.ui.continueReadingBooks
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AudioProgressTest {
    @Test
    fun locatorRoundTripsMilliseconds() {
        val loc = AudioProgress.locator(23_410)
        assertThat(AudioProgress.positionMs(loc.toJson())).isEqualTo(23_410)
        assertThat(AudioProgress.percent(23_410, 9_437_000)).isGreaterThan(0f)
    }

    @Test
    fun startedAudiobookAppearsBesideStartedTextBook() {
        val text = book(
            id = "text",
            format = BookFormat.EPUB.name,
            status = BookStatus.READING.name,
            openedAt = 20L,
            progress = 16.6f,
        )
        val audio = book(
            id = "audio",
            format = BookFormat.AUDIO.name,
            status = BookStatus.READING.name,
            openedAt = 30L,
            progress = 0.25f,
        )
        val unreadAudio = book(
            id = "unread",
            format = BookFormat.AUDIO.name,
            status = BookStatus.WANT.name,
            openedAt = null,
            progress = 0f,
        )
        val ids = continueReadingBooks(listOf(text, audio, unreadAudio)).map { it.id }
        assertThat(ids).containsExactly("audio", "text").inOrder()
    }

    private fun book(
        id: String,
        format: String,
        status: String,
        openedAt: Long?,
        progress: Float,
    ) = BookEntity(
        id = id,
        title = id,
        authors = "",
        format = format,
        filePath = "",
        packagePath = "",
        coverPath = null,
        contentHash = id,
        status = status,
        progressPercent = progress,
        addedAt = 1L,
        openedAt = openedAt,
    )
}
