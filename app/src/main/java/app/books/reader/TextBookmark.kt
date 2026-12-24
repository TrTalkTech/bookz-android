package app.books.reader

/**
 * Pure helpers for EPUB/PDF chrome text bookmarks (not audiobook ASR marks).
 */
object TextBookmark {
    fun locator(
        spineIndex: Int,
        pageIndex: Int,
        snippet: String = "",
        startOffset: Int? = null,
        endOffset: Int? = null,
    ): TextLocator {
        val page = pageIndex.coerceAtLeast(0)
        val quote = snippet.replace(Regex("\\s+"), " ").trim().take(160)
        val start = startOffset?.coerceAtLeast(0)
        val end = endOffset?.coerceAtLeast(0)
        val hasSentence = start != null && end != null && end > start
        return TextLocator(
            spineIndex = spineIndex.coerceAtLeast(0),
            startOffset = if (hasSentence) start!! else page,
            endOffset = if (hasSentence) end!! else page,
            textQuote = quote,
            pageIndex = page,
        )
    }

    /**
     * Legacy EPUB bookmarks stored the page in [TextLocator.startOffset] /
     * [TextLocator.endOffset]. New marks keep character offsets for the sentence.
     */
    fun hasSentenceOffsets(locator: TextLocator): Boolean {
        if (locator.pageIndex == null) return false
        return locator.endOffset > locator.startOffset
    }

    fun label(
        pageLabel: String,
        scrollMode: Boolean = false,
    ): String {
        val base = pageLabel.trim().ifBlank {
            if (scrollMode) "Позиция" else "Страница"
        }
        return base.take(120)
    }
}
