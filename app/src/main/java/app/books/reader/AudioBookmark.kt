package app.books.reader

/**
 * Audiobook bookmark locator. Playback position is stored as milliseconds in
 * [TextLocator.startOffset] / [TextLocator.endOffset]. [TextLocator.resolvedPageIndex]
 * must not be used here: after ASR the quote is non-blank, so that helper returns 0.
 */
object AudioBookmark {
    fun locator(positionMs: Long, transcript: String = ""): TextLocator {
        val ms = positionMs.coerceAtLeast(0).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return TextLocator(
            spineIndex = 0,
            startOffset = ms,
            endOffset = ms,
            textQuote = transcript.take(120),
        )
    }

    /** Locator JSON, optionally with the color-mark span inside the ASR snippet. */
    fun locatorJson(
        positionMs: Long,
        transcript: String = "",
        mark: BookmarkTextMark.Span? = null,
    ): String {
        val base = locator(positionMs, transcript).toJson()
        if (mark == null || mark.end <= mark.start) return base
        return base.dropLast(1) + ",\"markStart\":${mark.start},\"markEnd\":${mark.end}}"
    }

    /** Milliseconds into the audiobook, or null if [raw] is not an audio locator. */
    fun positionMs(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.startsWith(LEGACY_PREFIX)) {
            return trimmed.removePrefix(LEGACY_PREFIX).toLongOrNull()?.coerceAtLeast(0)
        }
        val loc = TextLocator.parse(trimmed) ?: return null
        return loc.startOffset.toLong().coerceAtLeast(0)
    }

    fun markSpan(raw: String?): BookmarkTextMark.Span? {
        if (raw.isNullOrBlank()) return null
        val start = intField(raw, "markStart") ?: return null
        val end = intField(raw, "markEnd") ?: return null
        if (end <= start) return null
        return BookmarkTextMark.Span(start, end)
    }

    private fun intField(json: String, name: String): Int? =
        Regex(""""$name"\s*:\s*(-?\d+)""").find(json)?.groupValues?.get(1)?.toIntOrNull()

    private const val LEGACY_PREFIX = "audio:"
}
