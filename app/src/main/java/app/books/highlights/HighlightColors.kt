package app.books.highlights

import app.books.data.HighlightEntity
import app.books.reader.QuoteMatch
import app.books.reader.TextLocator

/** Named highlight colors shared by the sheet chips and reader CSS classes. */
object HighlightColors {
    val NAMES = listOf("yellow", "green", "blue", "pink", "purple")

    fun normalize(color: String?): String {
        val c = color?.lowercase()?.trim().orEmpty()
        return if (c in NAMES) c else "yellow"
    }

    /** TalkBack / contentDescription in Russian (not English color tokens). */
    fun labelRu(color: String?): String = when (normalize(color)) {
        "yellow" -> "Жёлтый"
        "green" -> "Зелёный"
        "blue" -> "Синий"
        "pink" -> "Розовый"
        "purple" -> "Фиолетовый"
        else -> "Жёлтый"
    }

    /**
     * Match a selection locator to an existing highlight so recoloring updates
     * that row instead of inserting a duplicate.
     */
    fun findMatching(highlights: List<HighlightEntity>, loc: TextLocator): HighlightEntity? {
        val quote = loc.textQuote
        val quoteNorm = QuoteMatch.normWs(quote)
        return highlights.firstOrNull { h ->
            if (h.orphan) return@firstOrNull false
            val hl = TextLocator.parse(h.locator) ?: return@firstOrNull false
            if (hl.spineIndex != loc.spineIndex) return@firstOrNull false
            if (hl.startOffset == loc.startOffset && hl.endOffset == loc.endOffset) return@firstOrNull true
            quoteNorm.isNotEmpty() && QuoteMatch.normWs(h.textQuote) == quoteNorm
        }
    }
}
