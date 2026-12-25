package app.books.reader

/**
 * Pure page math for CSS-column pagination (unit-tested).
 * Real page counts come from WebView scrollWidth / pageWidth after layout.
 */
object Pagination {
    fun pageCount(scrollWidthPx: Int, pageWidthPx: Int): Int {
        if (pageWidthPx <= 0) return 1
        if (scrollWidthPx <= pageWidthPx) return 1
        return ((scrollWidthPx + pageWidthPx - 1) / pageWidthPx).coerceAtLeast(1)
    }

    /** Rough page estimate from plain text (instrumented smoke without WebView). */
    fun estimatePagesFromText(plainText: String, charsPerPage: Int = 1100): Int {
        val n = plainText.replace(Regex("\\s+"), " ").trim().length
        if (n <= 0) return 1
        return ((n + charsPerPage - 1) / charsPerPage).coerceAtLeast(1)
    }

    /**
     * Soft ceiling mirroring reader_bridge.js pageCountCapFromText — rejects
     * absurd scrollWidth spikes (e.g. 6/74) while allowing sparse/image chapters
     * and dense single-file books whose real pages exceed chars/900.
     */
    fun pageCountCapFromText(plainText: String, charsPerPage: Int = 900): Int {
        val n = plainText.replace(Regex("\\s+"), " ").trim().length
        if (n <= 0) return 4
        val est = ((n + charsPerPage - 1) / charsPerPage).coerceAtLeast(1)
        return maxOf(6, est * 2 + 4)
    }

    /** Dampen one-frame measure spikes (14→74) until a later measure agrees. */
    fun settlePageCount(previousSettled: Int, measured: Int): Int {
        val prev = previousSettled.coerceAtLeast(1)
        val next = measured.coerceAtLeast(1)
        if (prev <= 1) return next
        if (next <= prev + 2 || next * 2 <= prev * 3) return next
        if (next > prev * 2 && next > prev + 6) return prev
        return next
    }

    /** Book progress from spine position + in-chapter page fraction. */
    fun bookProgressPercent(
        spineIndex: Int,
        spineSize: Int,
        pageIndex: Int,
        pageCount: Int,
    ): Float {
        if (spineSize <= 0) return 0f
        val chapterFrac = when {
            pageCount <= 1 -> 0f
            else -> pageIndex.toFloat() / pageCount.toFloat()
        }
        val raw = (spineIndex + chapterFrac) / spineSize.toFloat() * 100f
        return raw.coerceIn(0f, 100f)
    }

    /**
     * Prefer in-chapter CSS pages when a chapter reflows to many screens.
     * When each spine item is already ~one page (fixed-layout / short files),
     * fall back to book-level spine index as the page number.
     */
    fun formatPageLabel(
        pageIndex: Int,
        pageCount: Int,
        spineIndex: Int,
        spineSize: Int,
        chapterTitle: String?,
        scrollMode: Boolean,
    ): String {
        val chapter = chapterTitle?.trim()?.takeIf { it.isNotEmpty() }
        if (scrollMode) {
            val base = "глава ${spineIndex + 1}/$spineSize"
            return if (chapter != null) "$base · $chapter" else base
        }
        val useSpineAsPages = pageCount <= 1 && spineSize > 1
        val pages = if (useSpineAsPages) {
            "стр. ${spineIndex + 1}/$spineSize"
        } else {
            "стр. ${pageIndex + 1}/$pageCount"
        }
        return if (chapter != null && !useSpineAsPages) "$pages · $chapter" else pages
    }

    fun formatChapterPageLabel(
        pageIndex: Int,
        pageCount: Int,
        chapterTitle: String?,
    ): String = formatPageLabel(
        pageIndex = pageIndex,
        pageCount = pageCount,
        spineIndex = 0,
        spineSize = 1,
        chapterTitle = chapterTitle,
        scrollMode = false,
    )

    /** Clamp scrubber float → in-chapter page index for BooksReader.goPage / PDF spine. */
    fun scrubberPageIndex(value: Float, pageCount: Int): Int {
        val max = (pageCount - 1).coerceAtLeast(0)
        val rounded = if (value.isNaN()) 0 else kotlin.math.round(value).toInt()
        return rounded.coerceIn(0, max)
    }

    /**
     * 1-based page number in the whole book: pages of earlier spine items plus
     * the in-chapter page. [chapterPageCounts] is one entry per spine item.
     */
    fun wholeBookPageNumber(
        chapterPageCounts: IntArray,
        spineIndex: Int,
        pageIndex: Int,
    ): Int {
        if (chapterPageCounts.isEmpty()) return pageIndex.coerceAtLeast(0) + 1
        val spine = spineIndex.coerceIn(0, chapterPageCounts.lastIndex)
        var before = 0
        for (i in 0 until spine) {
            before += chapterPageCounts[i].coerceAtLeast(1)
        }
        val chapterPages = chapterPageCounts[spine].coerceAtLeast(1)
        val page = pageIndex.coerceIn(0, chapterPages - 1)
        return before + page + 1
    }

    /** Sum of per-spine page counts for the whole book. */
    fun wholeBookPageCount(chapterPageCounts: IntArray): Int {
        if (chapterPageCounts.isEmpty()) return 1
        var total = 0
        for (n in chapterPageCounts) total += n.coerceAtLeast(1)
        return total.coerceAtLeast(1)
    }

    /**
     * Footer label for paginated reading: current page and total for the whole book.
     * Scroll mode still shows chapter position. Single-page spine items keep the
     * existing book-level spine fallback when no chapter counts are supplied.
     */
    fun formatWholeBookPageLabel(
        bookPageNumber: Int,
        bookPageCount: Int,
        spineIndex: Int,
        spineSize: Int,
        chapterTitle: String?,
        scrollMode: Boolean,
    ): String {
        val chapter = chapterTitle?.trim()?.takeIf { it.isNotEmpty() }
        if (scrollMode) {
            val base = "глава ${spineIndex + 1}/$spineSize"
            return if (chapter != null) "$base · $chapter" else base
        }
        val total = bookPageCount.coerceAtLeast(1)
        val page = bookPageNumber.coerceIn(1, total)
        val pages = "стр. $page/$total"
        return if (chapter != null) "$pages · $chapter" else pages
    }
}
