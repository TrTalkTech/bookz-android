package app.books.reader

/**
 * Stable highlight locator for the internal HTML spine pipeline
 * (TZ §6 WebView fallback: spineIndex + offsets + textQuote).
 *
 * Encode/decode is pure Kotlin (no org.json) so JVM unit tests and device agree.
 */
data class TextLocator(
    val spineIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val textQuote: String,
    val textPrefix: String? = null,
    val textSuffix: String? = null,
    /** In-chapter CSS page (EPUB text bookmark / restore). Null for highlights & audio. */
    val pageIndex: Int? = null,
) {
    fun toJson(): String = buildString {
        append("{")
        append("\"spineIndex\":").append(spineIndex).append(',')
        append("\"startOffset\":").append(startOffset).append(',')
        append("\"endOffset\":").append(endOffset).append(',')
        append("\"textQuote\":").append(q(textQuote))
        if (textPrefix != null) append(",\"textPrefix\":").append(q(textPrefix))
        if (textSuffix != null) append(",\"textSuffix\":").append(q(textSuffix))
        if (pageIndex != null) append(",\"pageIndex\":").append(pageIndex)
        append("}")
    }

    /** Prefer explicit [pageIndex]; else treat [startOffset] as page when quote is blank (legacy). */
    fun resolvedPageIndex(): Int =
        pageIndex ?: if (textQuote.isBlank() || textQuote == "bookmark") startOffset.coerceAtLeast(0) else 0

    companion object {
        fun parse(raw: String?): TextLocator? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                TextLocator(
                    spineIndex = intField(raw, "spineIndex") ?: return null,
                    startOffset = intField(raw, "startOffset") ?: return null,
                    endOffset = intField(raw, "endOffset") ?: return null,
                    textQuote = stringField(raw, "textQuote").orEmpty(),
                    textPrefix = stringField(raw, "textPrefix"),
                    textSuffix = stringField(raw, "textSuffix"),
                    pageIndex = intField(raw, "pageIndex"),
                )
            }.getOrNull()
        }

        private fun q(value: String): String =
            "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\""

        private fun stringField(json: String, name: String): String? {
            val m = Regex(""""$name"\s*:\s*"((?:\\.|[^"\\])*)"""").find(json) ?: return null
            return unescapeJsonString(m.groupValues[1])
        }

        private fun intField(json: String, name: String): Int? =
            Regex(""""$name"\s*:\s*(-?\d+)""").find(json)?.groupValues?.get(1)?.toIntOrNull()

        /** Decode JSON string escapes including \\uXXXX from JS JSON.stringify. */
        private fun unescapeJsonString(raw: String): String {
            val out = StringBuilder(raw.length)
            var i = 0
            while (i < raw.length) {
                val ch = raw[i]
                if (ch == '\\' && i + 1 < raw.length) {
                    when (val n = raw[i + 1]) {
                        'n' -> { out.append('\n'); i += 2 }
                        'r' -> { out.append('\r'); i += 2 }
                        't' -> { out.append('\t'); i += 2 }
                        '"' -> { out.append('"'); i += 2 }
                        '\\' -> { out.append('\\'); i += 2 }
                        'u' -> if (i + 5 < raw.length) {
                            val hex = raw.substring(i + 2, i + 6)
                            out.append(hex.toIntOrNull(16)?.toChar() ?: '?')
                            i += 6
                        } else {
                            out.append(n); i += 2
                        }
                        else -> { out.append(n); i += 2 }
                    }
                } else {
                    out.append(ch)
                    i++
                }
            }
            return out.toString()
        }
    }
}

data class LocatorRepairResult(
    val locator: TextLocator,
    val orphan: Boolean,
)

/**
 * Whitespace-collapsed compare/search so rendered [Selection.toString] quotes
 * match raw EPUB text-node data (newlines + indentation inside `<p>`).
 */
object QuoteMatch {
    fun normWs(s: String?): String = (s ?: "").replace(Regex("\\s+"), "")

    data class Range(val start: Int, val end: Int)

    /**
     * Prefer stored offsets when the collapsed slice matches [quote]; else find
     * the nearest whitespace-tolerant occurrence (token regex).
     */
    fun resolve(
        plainText: String,
        quote: String,
        startOffset: Int,
        endOffset: Int,
        prefix: String? = null,
        suffix: String? = null,
    ): Range? {
        if (quote.isBlank()) return null
        val s = startOffset
        val e = endOffset
        if (s >= 0 && e > s && e <= plainText.length) {
            val slice = plainText.substring(s, e)
            if (normWs(slice) == normWs(quote)) return Range(s, e)
        }
        return findIgnoringWs(plainText, quote, preferredStart = s.coerceAtLeast(0), prefix, suffix)
    }

    fun findIgnoringWs(
        text: String,
        quote: String,
        preferredStart: Int = 0,
        prefix: String? = null,
        suffix: String? = null,
    ): Range? {
        val tokens = quote.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val pattern = tokens.joinToString("\\s*") { Regex.escape(it) }
        val re = runCatching { Regex(pattern) }.getOrNull() ?: return null
        val prefNorm = normWs(prefix)
        val sufNorm = normWs(suffix)
        var best: Range? = null
        var bestDist = Int.MAX_VALUE
        for (m in re.findAll(text)) {
            val ms = m.range.first
            val me = m.range.last + 1
            val prefixOk = prefNorm.isEmpty() ||
                normWs(text.substring(maxOf(0, ms - (prefix?.length ?: 0) - 8), ms)).contains(prefNorm)
            val suffixOk = sufNorm.isEmpty() ||
                normWs(
                    text.substring(me, minOf(text.length, me + (suffix?.length ?: 0) + 8)),
                ).contains(sufNorm)
            if (prefNorm.isNotEmpty() && sufNorm.isNotEmpty()) {
                if (!(prefixOk && suffixOk)) continue
            } else if (prefNorm.isNotEmpty() && !prefixOk) {
                continue
            } else if (sufNorm.isNotEmpty() && !suffixOk) {
                continue
            }
            val dist = kotlin.math.abs(ms - preferredStart)
            if (dist < bestDist) {
                bestDist = dist
                best = Range(ms, me)
                if (dist == 0) break
            }
        }
        return best
    }
}

object LocatorRepair {
    /**
     * If offsets no longer match [textQuote] inside [plainText], search for the quote.
     * Whitespace differences between rendered quotes and raw text are tolerated.
     * Without a usable quote → orphan.
     */
    fun repair(locator: TextLocator, plainText: String): LocatorRepairResult {
        val quote = locator.textQuote
        if (quote.isBlank()) {
            return LocatorRepairResult(locator, orphan = true)
        }
        val resolved = QuoteMatch.resolve(
            plainText = plainText,
            quote = quote,
            startOffset = locator.startOffset,
            endOffset = locator.endOffset,
            prefix = locator.textPrefix,
            suffix = locator.textSuffix,
        )
        if (resolved == null) {
            return LocatorRepairResult(locator.copy(startOffset = -1, endOffset = -1), orphan = true)
        }
        return LocatorRepairResult(
            locator.copy(startOffset = resolved.start, endOffset = resolved.end),
            orphan = false,
        )
    }
}
