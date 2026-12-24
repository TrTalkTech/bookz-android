package app.books.reader

/**
 * Pure contract for scrubber / bookmark / footnote-Back → [BooksReader.goPage].
 * Host bumps [token] whenever a new in-chapter page request must apply; WebView
 * remembers the last applied token so recomposition does not re-fire.
 */
object GoPageDispatch {
    fun shouldApply(pendingIndex: Int?, lastAppliedToken: Int?, token: Int): Boolean =
        pendingIndex != null && lastAppliedToken != token

    fun clampPageIndex(pageIndex: Int): Int = pageIndex.coerceAtLeast(0)

    /** Scrubber float → clamped page index (alias for [Pagination.scrubberPageIndex]). */
    fun fromScrubber(value: Float, pageCount: Int): Int =
        Pagination.scrubberPageIndex(value, pageCount)
}
