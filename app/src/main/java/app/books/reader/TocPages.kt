package app.books.reader

import app.books.importing.TocEntry
import java.io.File

/**
 * Book-wide TOC page mapping. Reader chrome shows in-chapter CSS pages;
 * the contents list needs the 1-based page where each section starts.
 * Several TOC rows can share one spine file (NCX fragments dropped at import),
 * so start pages also use the heading offset inside that spine.
 */
object TocPages {
    data class TocAnchor(
        val charOffset: Int,
        val textLength: Int,
    )

    data class TocLayout(
        val spinePageCounts: IntArray,
        val spinePlain: List<String>,
        val anchors: List<TocAnchor>,
    )

    fun charsPerPage(fontScale: Float): Int {
        val scale = if (fontScale <= 0f) 1f else fontScale
        return (1100f / scale).toInt().coerceIn(400, 2200)
    }

    fun plainTextFromHtml(html: String): String =
        html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Last TOC row whose spine is at or before [spineIndex].
     * Used only when heading offsets are not available yet.
     */
    fun currentIndex(toc: List<TocEntry>, spineIndex: Int): Int {
        var best = -1
        toc.forEachIndexed { i, entry ->
            if (entry.spineIndex <= spineIndex) best = i
        }
        return best
    }

    /**
     * Section that contains [currentBookPage].
     * Several rows can share one start page (short headings on the same CSS page);
     * the check stays on the first of those until the next page.
     */
    fun currentIndexByPage(tocStartPages: IntArray, currentBookPage: Int): Int {
        var best = -1
        tocStartPages.forEachIndexed { i, start ->
            if (start < currentBookPage) {
                best = i
            } else if (start == currentBookPage &&
                (best < 0 || tocStartPages[best] < currentBookPage)
            ) {
                best = i
            }
        }
        return best
    }

    /** 1-based start page of [spineIndex] given per-spine page counts. */
    fun startPage(spinePageCounts: IntArray, spineIndex: Int): Int {
        if (spinePageCounts.isEmpty()) return 1
        val last = spinePageCounts.lastIndex
        val idx = spineIndex.coerceIn(0, last)
        var page = 1
        for (i in 0 until idx) {
            page += spinePageCounts[i].coerceAtLeast(1)
        }
        return page
    }

    fun pageInSpine(charOffset: Int, textLength: Int, pageCount: Int): Int {
        val pages = pageCount.coerceAtLeast(1)
        if (pages <= 1 || textLength <= 0) return 0
        val frac = charOffset.coerceIn(0, textLength).toDouble() / textLength.toDouble()
        return (frac * pages).toInt().coerceIn(0, pages - 1)
    }

    fun startPages(toc: List<TocEntry>, spinePageCounts: IntArray): IntArray =
        IntArray(toc.size) { i -> startPage(spinePageCounts, toc[i].spineIndex) }

    fun startPages(
        toc: List<TocEntry>,
        spinePageCounts: IntArray,
        anchors: List<TocAnchor>,
    ): IntArray = IntArray(toc.size) { i ->
        val spine = toc[i].spineIndex
        val spineStart = startPage(spinePageCounts, spine)
        val pages = spinePageCounts.getOrElse(spine) { 1 }.coerceAtLeast(1)
        val anchor = anchors.getOrNull(i)
        val within = if (anchor == null) {
            0
        } else {
            pageInSpine(anchor.charOffset, anchor.textLength, pages)
        }
        spineStart + within
    }

    /**
     * Replace estimated starts with live CSS pages of the heading.
     * [measuredInSpine] is 0-based within [spineIndex]; -1 keeps the estimate.
     */
    fun overlayMeasuredHeadingPages(
        toc: List<TocEntry>,
        spinePageCounts: IntArray,
        estimatedStarts: IntArray,
        spineIndex: Int,
        measuredInSpine: IntArray,
    ): IntArray {
        if (estimatedStarts.size != toc.size) return estimatedStarts
        if (measuredInSpine.size != toc.size) return estimatedStarts
        val spineStart = startPage(spinePageCounts, spineIndex)
        val pages = spinePageCounts.getOrElse(spineIndex) { 1 }.coerceAtLeast(1)
        return IntArray(toc.size) { i ->
            val measured = measuredInSpine[i]
            if (toc[i].spineIndex != spineIndex || measured < 0) {
                estimatedStarts[i]
            } else {
                spineStart + measured.coerceIn(0, pages - 1)
            }
        }
    }

    fun currentBookPage(
        spinePageCounts: IntArray,
        spineIndex: Int,
        pageIndex: Int,
    ): Int = startPage(spinePageCounts, spineIndex) + pageIndex.coerceAtLeast(0)

    /**
     * Overlay a settled WebView pageCount. Ignore 1 so an unsettled measure
     * does not collapse a longer chapter estimate.
     */
    fun withMeasured(counts: IntArray, spineIndex: Int, measured: Int): IntArray {
        if (spineIndex !in counts.indices) return counts
        if (measured <= 1) return counts
        if (counts[spineIndex] == measured) return counts
        val next = counts.copyOf()
        next[spineIndex] = measured
        return next
    }

    fun findTitleOffset(plain: String, title: String, fromIndex: Int = 0): Int {
        val needle = foldLetters(title)
        if (needle.isEmpty() || plain.isEmpty()) return 0
        val folded = StringBuilder()
        val origin = ArrayList<Int>(plain.length)
        var prevSpace = true
        plain.forEachIndexed { i, ch ->
            val c = ch.lowercaseChar()
            if (c.isLetterOrDigit()) {
                folded.append(c)
                origin.add(i)
                prevSpace = false
            } else if (!prevSpace) {
                folded.append(' ')
                origin.add(i)
                prevSpace = true
            }
        }
        val hay = folded.toString().trimEnd()
        var search = 0
        while (search <= hay.length - needle.length) {
            val at = hay.indexOf(needle, search)
            if (at < 0) return 0
            val orig = origin.getOrElse(at) { 0 }
            if (orig >= fromIndex) return orig
            search = at + 1
        }
        return 0
    }

    private fun foldLetters(value: String): String {
        val out = StringBuilder()
        var prevSpace = true
        value.forEach { ch ->
            val c = ch.lowercaseChar()
            if (c.isLetterOrDigit()) {
                out.append(c)
                prevSpace = false
            } else if (!prevSpace) {
                out.append(' ')
                prevSpace = true
            }
        }
        return out.toString().trim()
    }

    fun locateAnchors(
        toc: List<TocEntry>,
        spinePlain: List<String>,
        spineHtml: List<String> = emptyList(),
    ): List<TocAnchor> {
        val searchFrom = IntArray(spinePlain.size.coerceAtLeast(1))
        return toc.map { entry ->
            val spine = entry.spineIndex
            val plain = spinePlain.getOrNull(spine).orEmpty()
            val html = spineHtml.getOrNull(spine).orEmpty()
            val from = searchFrom.getOrElse(spine) { 0 }
            val offset = anchorOffset(entry, html, plain, from)
            if (spine in searchFrom.indices) {
                searchFrom[spine] = (offset + 1).coerceAtMost(plain.length)
            }
            TocAnchor(charOffset = offset, textLength = plain.length.coerceAtLeast(1))
        }
    }

    /**
     * Prefer the EPUB fragment id. Title search hits the in-book contents list
     * first on single-file books, which maps every early chapter to page 1.
     */
    fun anchorOffset(entry: TocEntry, html: String, plain: String, fromIndex: Int = 0): Int {
        val fragment = entry.fragment?.takeIf { it.isNotBlank() }
        if (fragment != null && html.isNotEmpty()) {
            plainOffsetForFragment(html, fragment)?.let { return it }
        }
        if (html.isNotEmpty()) {
            headingOffsetForTitle(html, entry.title)?.let { return it }
        }
        return findTitleOffset(plain, entry.title, fromIndex)
    }

    fun plainOffsetForFragment(html: String, fragment: String): Int? {
        val id = decodeFragment(fragment)
        if (html.isEmpty() || id.isEmpty()) return null
        val match = Regex(
            """(?i)\b(?:id|xml:id|name)\s*=\s*["']${Regex.escape(id)}["']""",
        ).find(html) ?: return null
        val tagEnd = html.indexOf('>', match.range.last)
        val cut = if (tagEnd >= 0) tagEnd + 1 else match.range.first
        return plainOffset(html, cut)
    }

    private fun plainOffset(html: String, htmlIndex: Int): Int {
        val prefix = plainTextFromHtml(html.substring(0, htmlIndex.coerceIn(0, html.length)))
        val full = plainTextFromHtml(html)
        var offset = prefix.length.coerceAtMost(full.length)
        while (offset < full.length && full[offset].isWhitespace()) offset++
        return offset
    }

    fun headingOffsetForTitle(html: String, title: String): Int? {
        if (html.isEmpty() || title.isBlank()) return null
        val headings = HEADING.findAll(html).toList()
        if (headings.isEmpty()) return null
        val want = foldLetters(title)
        headings.forEach { match ->
            val text = foldLetters(plainTextFromHtml(match.groupValues[2]))
            if (text == want) {
                return plainOffset(html, match.range.first)
            }
        }
        val numbered = Regex("""^(\d+)\s+(.+)$""").find(want) ?: return null
        val number = numbered.groupValues[1]
        val rest = numbered.groupValues[2]
        headings.forEachIndexed { index, match ->
            val text = foldLetters(plainTextFromHtml(match.groupValues[2]))
            if (text == number) {
                val next = headings.getOrNull(index + 1)
                val nextText = next?.let { foldLetters(plainTextFromHtml(it.groupValues[2])) }
                if (nextText == rest) {
                    return plainOffset(html, match.range.first)
                }
            }
            if (text == rest) {
                return plainOffset(html, match.range.first)
            }
        }
        return null
    }

    private fun decodeFragment(fragment: String): String {
        val trimmed = fragment.trim().removePrefix("#")
        if (trimmed.isEmpty()) return ""
        return runCatching { java.net.URLDecoder.decode(trimmed, Charsets.UTF_8.name()) }
            .getOrDefault(trimmed)
    }

    private val HEADING = Regex("""(?is)<h([1-6])\b[^>]*>(.*?)</h\1>""")

    fun readSpineHtml(packageDir: File, spine: List<String>): List<String> =
        spine.mapIndexed { i, rel ->
            val path = rel.ifBlank { "spine/%04d.html".format(i) }
            val file = File(packageDir, path)
            if (file.isFile) {
                runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
            } else {
                ""
            }
        }

    fun readSpinePlain(packageDir: File, spine: List<String>): List<String> =
        readSpineHtml(packageDir, spine).map { plainTextFromHtml(it) }

    fun estimateSpinePageCounts(
        packageDir: File,
        spine: List<String>,
        fontScale: Float,
        pdf: Boolean,
    ): IntArray {
        if (spine.isEmpty()) return IntArray(0)
        if (pdf) return IntArray(spine.size) { 1 }
        val cpp = charsPerPage(fontScale)
        return readSpinePlain(packageDir, spine).map { plain ->
            Pagination.estimatePagesFromText(plain, cpp)
        }.toIntArray()
    }

    fun buildLayout(
        packageDir: File,
        spine: List<String>,
        toc: List<TocEntry>,
        fontScale: Float,
        pdf: Boolean,
    ): TocLayout {
        if (pdf) {
            val counts = IntArray(spine.size.coerceAtLeast(0)) { 1 }
            val plain = List(spine.size) { "" }
            val anchors = toc.map { TocAnchor(0, 1) }
            return TocLayout(counts, plain, anchors)
        }
        val html = readSpineHtml(packageDir, spine)
        val plain = html.map { plainTextFromHtml(it) }
        val cpp = charsPerPage(fontScale)
        val counts = IntArray(plain.size) { i ->
            Pagination.estimatePagesFromText(plain[i], cpp)
        }
        return TocLayout(counts, plain, locateAnchors(toc, plain, html))
    }
}
