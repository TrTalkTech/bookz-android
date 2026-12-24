package app.books

import androidx.media3.common.Player
import app.books.audio.MiniPlayerLogic
import app.books.data.BookEntity
import app.books.data.BookFormat
import app.books.data.BookStatus
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MiniPlayerLogicTest {
    @Test
    fun stripShowsOnMainTabsWhileSessionActive() {
        assertThat(
            MiniPlayerLogic.stripVisible(
                onMainTab = true,
                onPlayerScreen = false,
                sessionActive = true,
            ),
        ).isTrue()
    }

    @Test
    fun stripHiddenOnPlayerAndWhenIdle() {
        assertThat(
            MiniPlayerLogic.stripVisible(
                onMainTab = true,
                onPlayerScreen = true,
                sessionActive = true,
            ),
        ).isFalse()
        assertThat(
            MiniPlayerLogic.stripVisible(
                onMainTab = false,
                onPlayerScreen = false,
                sessionActive = true,
            ),
        ).isFalse()
        assertThat(
            MiniPlayerLogic.sessionActive(
                connected = true,
                mediaItemCount = 1,
                playbackState = Player.STATE_IDLE,
            ),
        ).isFalse()
        assertThat(
            MiniPlayerLogic.sessionActive(
                connected = true,
                mediaItemCount = 0,
                playbackState = Player.STATE_READY,
            ),
        ).isFalse()
    }

    @Test
    fun pausedReadySessionStaysActive() {
        assertThat(
            MiniPlayerLogic.sessionActive(
                connected = true,
                mediaItemCount = 1,
                playbackState = Player.STATE_READY,
            ),
        ).isTrue()
    }

    @Test
    fun resolvesBookByMediaIdThenTitle() {
        val audio = book("b_audio", "Учебная аудиокнига", BookFormat.AUDIO.name)
        val text = book("b_text", "Учебная книга", BookFormat.EPUB.name)
        val books = listOf(audio, text)
        assertThat(MiniPlayerLogic.resolveBookId("b_audio", "other", books)).isEqualTo("b_audio")
        assertThat(MiniPlayerLogic.resolveBookId("", "Учебная аудиокнига", books)).isEqualTo("b_audio")
        assertThat(MiniPlayerLogic.resolveBookId(null, "Учебная книга", books)).isNull()
    }

    @Test
    fun progressFillUsesPositionOverDuration() {
        assertThat(MiniPlayerLogic.progressFraction(0L, 0L)).isEqualTo(0f)
        assertThat(MiniPlayerLogic.progressFraction(1_000L, -1L)).isEqualTo(0f)
        assertThat(MiniPlayerLogic.progressFraction(2_500L, 10_000L)).isEqualTo(0.25f)
        assertThat(MiniPlayerLogic.progressFraction(12_000L, 10_000L)).isEqualTo(1f)
        assertThat(MiniPlayerLogic.progressFraction(-50L, 10_000L)).isEqualTo(0f)
    }

    private fun book(id: String, title: String, format: String) = BookEntity(
        id = id,
        title = title,
        authors = "",
        format = format,
        filePath = "",
        packagePath = "",
        coverPath = null,
        contentHash = id,
        status = BookStatus.READING.name,
        addedAt = 1L,
        openedAt = 1L,
    )
}
