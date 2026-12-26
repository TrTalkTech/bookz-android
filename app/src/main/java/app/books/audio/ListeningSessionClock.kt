package app.books.audio

/**
 * Wall-clock listening session, same 30 s floor as the text reader.
 * Pause ends the current session; resume starts a new one.
 */
class ListeningSessionClock(
    private val minDurationMs: Long = 30_000L,
) {
    data class Session(
        val bookId: String,
        val startedAt: Long,
        val endedAt: Long,
    ) {
        val durationMs: Long get() = (endedAt - startedAt).coerceAtLeast(0L)
    }

    private var bookId: String? = null
    private var startedAt: Long = 0L
    private var playing: Boolean = false

    fun onPlaying(bookId: String, now: Long): Session? {
        val flushed = if (playing && this.bookId != null && this.bookId != bookId) {
            stop(now)
        } else {
            null
        }
        if (!playing || this.bookId != bookId) {
            this.bookId = bookId
            this.startedAt = now
            this.playing = true
        }
        return flushed
    }

    fun onStopped(now: Long): Session? = stop(now)

    private fun stop(now: Long): Session? {
        if (!playing) return null
        val id = bookId
        val start = startedAt
        playing = false
        bookId = null
        startedAt = 0L
        if (id.isNullOrBlank()) return null
        val session = Session(id, start, now)
        return session.takeIf { it.durationMs >= minDurationMs }
    }
}
