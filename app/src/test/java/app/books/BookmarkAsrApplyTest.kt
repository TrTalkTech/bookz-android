package app.books

import app.books.asr.BookmarkAsrApply
import app.books.data.BookmarkEntity
import app.books.reader.AudioBookmark
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BookmarkAsrApplyTest {
    private fun pending(positionMs: Long = 3_711_167): BookmarkEntity =
        BookmarkEntity(
            id = "bm_test",
            bookId = "b_audio",
            locator = AudioBookmark.locator(positionMs).toJson(),
            label = "Аудио 61:51",
            createdAt = 1L,
            snippetText = null,
            asrTier = BookmarkAsrApply.TIER_PENDING,
        )

    @Test
    fun successKeepsPositionAndFillsSnippet() {
        val updated = BookmarkAsrApply.apply(
            pending(),
            BookmarkAsrApply.Outcome(
                bookmarkId = "bm_test",
                ok = true,
                text = "  ты с его часами  ",
                tier = "MID",
                latencyMs = 1051,
            ),
        )
        assertThat(AudioBookmark.positionMs(updated.locator)).isEqualTo(3_711_167)
        assertThat(updated.snippetText).isEqualTo("ты с его часами")
        assertThat(updated.asrTier).isEqualTo("MID")
        assertThat(updated.asrLatencyMs).isEqualTo(1051)
        assertThat(updated.label).isEqualTo("Аудио 61:51")
        val span = AudioBookmark.markSpan(updated.locator)
        assertThat(span).isNotNull()
        assertThat(span!!.end).isGreaterThan(span.start)
        assertThat(updated.snippetText!!.substring(span.start, span.end)).isNotEqualTo(updated.snippetText)
    }

    @Test
    fun failureKeepsBookmarkWithoutSnippet() {
        val updated = BookmarkAsrApply.apply(
            pending(),
            BookmarkAsrApply.Outcome(
                bookmarkId = "bm_test",
                ok = false,
                error = "Pack incomplete",
            ),
        )
        assertThat(AudioBookmark.positionMs(updated.locator)).isEqualTo(3_711_167)
        assertThat(updated.snippetText).isNull()
        assertThat(updated.asrTier).isEqualTo(BookmarkAsrApply.TIER_FAILED)
        assertThat(updated.id).isEqualTo("bm_test")
    }

    @Test
    fun emptyTranscriptStillKeepsPosition() {
        val updated = BookmarkAsrApply.apply(
            pending(2208228),
            BookmarkAsrApply.Outcome(
                bookmarkId = "bm_test",
                ok = true,
                text = "   ",
                tier = "FLAGSHIP",
                latencyMs = 12,
            ),
        )
        assertThat(AudioBookmark.positionMs(updated.locator)).isEqualTo(2208228)
        assertThat(updated.snippetText).isNull()
        assertThat(updated.asrTier).isEqualTo("FLAGSHIP")
    }
}
