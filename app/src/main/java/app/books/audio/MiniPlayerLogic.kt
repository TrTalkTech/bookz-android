package app.books.audio

import androidx.media3.common.Player
import app.books.data.BookEntity
import app.books.data.BookLabels

/** Visibility and book matching for the compact audiobook strip. */
object MiniPlayerLogic {
    fun sessionActive(
        connected: Boolean,
        mediaItemCount: Int,
        playbackState: Int,
    ): Boolean {
        if (!connected || mediaItemCount <= 0) return false
        return playbackState == Player.STATE_BUFFERING ||
            playbackState == Player.STATE_READY
    }

    fun stripVisible(
        onMainTab: Boolean,
        onPlayerScreen: Boolean,
        sessionActive: Boolean,
    ): Boolean = onMainTab && !onPlayerScreen && sessionActive

    fun resolveBookId(
        mediaId: String?,
        title: String?,
        books: List<BookEntity>,
    ): String? {
        val id = mediaId?.trim().orEmpty()
        if (id.isNotEmpty() && books.any { it.id == id }) return id
        val needle = title?.trim().orEmpty()
        if (needle.isEmpty()) return id.takeIf { it.isNotEmpty() }
        val audio = books.filter { BookLabels.isAudio(it) }
        audio.firstOrNull { BookLabels.displayTitle(it) == needle }?.id?.let { return it }
        audio.firstOrNull { it.title.trim() == needle }?.id?.let { return it }
        return id.takeIf { it.isNotEmpty() }
    }

    /** 0f when duration is unknown; otherwise position/duration clamped to 0..1. */
    fun progressFraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
    }
}
