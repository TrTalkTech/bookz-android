package app.books.reader

import kotlin.math.abs
import kotlin.math.min

/**
 * Maps an audiobook bookmark moment onto the recognized clip text.
 *
 * ASR stores about ±[WINDOW_MS] around the mark, so the bookmark is a point
 * inside that transcript, not the whole snippet. Existing bookmarks without
 * token times use the clip-time fraction; new ASR jobs can pass token stamps.
 */
object BookmarkTextMark {
    const val WINDOW_MS: Long = 8_000L

    data class Span(val start: Int, val end: Int) {
        fun coerceIn(text: String): Span {
            if (text.isEmpty()) return Span(0, 0)
            val s = start.coerceIn(0, text.length)
            val e = end.coerceIn(s, text.length)
            return if (e > s) Span(s, e) else BookmarkTextMark.wordSpanAt(
                text,
                if (text.isEmpty()) 0f else s.toFloat() / text.length,
            )
        }
    }

    fun clipStartMs(positionMs: Long): Long = (positionMs - WINDOW_MS).coerceAtLeast(0L)

    fun clipEndMs(positionMs: Long, durationMs: Long? = null): Long {
        val end = positionMs + WINDOW_MS
        return if (durationMs != null && durationMs > 0L) end.coerceAtMost(durationMs) else end
    }

    /** 0 at clip start, 1 at clip end. Near t=0 the clip is shorter on the left. */
    fun fractionInClip(positionMs: Long, durationMs: Long? = null): Float {
        val start = clipStartMs(positionMs)
        val end = clipEndMs(positionMs, durationMs)
        val span = (end - start).coerceAtLeast(1L)
        return ((positionMs - start).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    fun spanForClip(text: String, positionMs: Long, durationMs: Long? = null): Span {
        val clean = text.trim()
        if (clean.isEmpty()) return Span(0, 0)
        return wordSpanAt(clean, fractionInClip(positionMs, durationMs))
    }

    fun wordSpanAt(text: String, fraction: Float): Span {
        if (text.isEmpty()) return Span(0, 0)
        val last = text.lastIndex
        var idx = ((last) * fraction.coerceIn(0f, 1f)).toInt().coerceIn(0, last)
        if (text[idx].isWhitespace()) {
            val next = (idx + 1..last).firstOrNull { !text[it].isWhitespace() }
            val prev = (idx - 1 downTo 0).firstOrNull { !text[it].isWhitespace() }
            idx = next ?: prev ?: idx
        }
        var start = idx
        var end = (idx + 1).coerceAtMost(text.length)
        while (start > 0 && !text[start - 1].isWhitespace()) start--
        while (end < text.length && !text[end].isWhitespace()) end++
        return Span(start, end)
    }

    /**
     * Pick the token whose timestamp is closest to the bookmark inside the clip.
     * [bookmarkOffsetSec] is seconds from clip start. Returns null when stamps
     * cannot be aligned to [text].
     */
    fun spanFromTokens(
        text: String,
        tokens: Array<String>?,
        timestamps: FloatArray?,
        bookmarkOffsetSec: Float,
    ): Span? {
        val clean = text.trim()
        if (clean.isEmpty() || tokens.isNullOrEmpty() || timestamps == null || timestamps.isEmpty()) {
            return null
        }
        val n = min(tokens.size, timestamps.size)
        if (n == 0) return null
        val stampsLookLikeMs = timestamps.take(n).any { it > 120f }
        var best = 0
        var bestDist = Float.MAX_VALUE
        for (i in 0 until n) {
            val t = if (stampsLookLikeMs) timestamps[i] / 1000f else timestamps[i]
            val d = abs(t - bookmarkOffsetSec)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        val rebuilt = StringBuilder()
        val ranges = ArrayList<Span>(n)
        for (i in 0 until n) {
            val piece = normalizeToken(tokens[i])
            if (piece.isEmpty()) {
                ranges.add(Span(rebuilt.length, rebuilt.length))
                continue
            }
            if (rebuilt.isNotEmpty() && piece.first() != ' ' && rebuilt.last() != ' ') {
                rebuilt.append(' ')
            }
            val start = rebuilt.length
            rebuilt.append(piece.trim())
            ranges.add(Span(start, rebuilt.length))
        }
        val tokenSpan = ranges.getOrNull(best) ?: return null
        if (tokenSpan.end <= tokenSpan.start) return null
        val needle = rebuilt.substring(tokenSpan.start, tokenSpan.end).trim()
        if (needle.isEmpty()) return null
        val found = indexOfIgnoreCase(clean, needle)
        if (found >= 0) return Span(found, (found + needle.length).coerceAtMost(clean.length))
        // Tokens did not line up with the stored transcript; fall back to time fraction.
        return null
    }

    fun resolveSpan(
        text: String,
        positionMs: Long,
        storedStart: Int? = null,
        storedEnd: Int? = null,
        durationMs: Long? = null,
    ): Span {
        val clean = text.trim()
        if (clean.isEmpty()) return Span(0, 0)
        if (storedStart != null && storedEnd != null && storedEnd > storedStart) {
            return Span(storedStart, storedEnd).coerceIn(clean)
        }
        return spanForClip(clean, positionMs, durationMs)
    }

    fun timelineFraction(positionMs: Long, durationMs: Long): Float? {
        if (durationMs <= 0L) return null
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun nearestMarkIndex(
        tapFraction: Float,
        markFractions: List<Float>,
        hitSlop: Float,
    ): Int? {
        if (markFractions.isEmpty()) return null
        var best = -1
        var bestDist = Float.MAX_VALUE
        markFractions.forEachIndexed { index, fraction ->
            val d = abs(fraction - tapFraction)
            if (d < bestDist) {
                bestDist = d
                best = index
            }
        }
        return if (best >= 0 && bestDist <= hitSlop) best else null
    }

    private fun normalizeToken(raw: String): String =
        raw.replace('▁', ' ').replace('|', ' ').trim()

    private fun indexOfIgnoreCase(haystack: String, needle: String): Int {
        val h = haystack.lowercase()
        val n = needle.lowercase()
        return h.indexOf(n)
    }
}
