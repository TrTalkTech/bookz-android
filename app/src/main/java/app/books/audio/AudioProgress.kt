package app.books.audio

import app.books.reader.TextLocator

/** Persist and restore audiobook playback position in [BookEntity.progressLocator]. */
object AudioProgress {
    fun locator(positionMs: Long): TextLocator {
        val ms = positionMs.coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return TextLocator(
            spineIndex = 0,
            startOffset = ms,
            endOffset = ms,
            textQuote = "",
        )
    }

    fun positionMs(progressLocator: String?): Long {
        val loc = TextLocator.parse(progressLocator) ?: return 0L
        return loc.startOffset.toLong().coerceAtLeast(0L)
    }

    fun percent(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return ((positionMs.toDouble() / durationMs.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
    }
}
