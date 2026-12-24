package app.books.reader

import java.io.File
import java.util.Locale

/**
 * Layout fingerprint for whole-book page counts. Font, theme, and viewport
 * all change CSS-column pagination, so the cache is keyed on these values.
 */
data class BookPageLayoutKey(
    val fontScale: Float,
    val lineHeight: Float,
    val fontFamily: String,
    val theme: String,
    val widthPx: Int,
    val heightPx: Int,
    val chromeTopPx: Int,
    val chromeBottomPx: Int,
) {
    fun cacheId(): String = String.format(
        Locale.US,
        "fs%.3f_lh%.3f_%s_%s_%dx%d_t%d_b%d",
        fontScale,
        lineHeight,
        fontFamily.ifBlank { "serif" },
        theme.ifBlank { "day" },
        widthPx.coerceAtLeast(0),
        heightPx.coerceAtLeast(0),
        chromeTopPx.coerceAtLeast(0),
        chromeBottomPx.coerceAtLeast(0),
    )

    fun isMeasurable(): Boolean = widthPx >= 80 && heightPx >= 80
}

/**
 * Disk + in-memory cache of per-spine CSS page counts, plus text estimates
 * used until the hidden paginator finishes a chapter.
 */
object BookPageIndex {
    private const val CACHE_DIR = "page-index"

    fun cacheFile(packageDir: File, key: BookPageLayoutKey): File =
        File(File(packageDir, CACHE_DIR), "${key.cacheId()}.txt")

    fun load(file: File, spineSize: Int): IntArray? {
        if (!file.isFile || spineSize <= 0) return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        return decode(raw, spineSize)
    }

    fun save(file: File, counts: IntArray) {
        if (counts.isEmpty()) return
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(encode(counts), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(encode(counts), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun encode(counts: IntArray): String = counts.joinToString(separator = ",") { it.coerceAtLeast(1).toString() }

    fun decode(raw: String, spineSize: Int): IntArray? {
        val parts = raw.trim().split(',')
        if (parts.size != spineSize) return null
        val out = IntArray(spineSize)
        for (i in 0 until spineSize) {
            val n = parts[i].trim().toIntOrNull() ?: return null
            if (n < 1) return null
            out[i] = n
        }
        return out
    }

    fun plainTextFromHtml(html: String): String =
        html.replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun estimateChapterPages(html: String): Int {
        val plain = plainTextFromHtml(html)
        if (plain.isEmpty()) return 1
        return Pagination.estimatePagesFromText(plain)
    }

    fun estimateFromPackage(packageDir: File, spine: List<String>): IntArray {
        if (spine.isEmpty()) return intArrayOf(1)
        return IntArray(spine.size) { i ->
            val file = File(packageDir, spine[i])
            if (!file.isFile) 1
            else estimateChapterPages(runCatching { file.readText(Charsets.UTF_8) }.getOrDefault(""))
        }
    }

    fun copyCounts(src: IntArray, spineSize: Int): IntArray {
        val out = IntArray(spineSize.coerceAtLeast(1)) { 1 }
        val n = minOf(src.size, out.size)
        for (i in 0 until n) out[i] = src[i].coerceAtLeast(1)
        return out
    }

    fun withChapterCount(counts: IntArray, spineIndex: Int, pageCount: Int): IntArray {
        if (counts.isEmpty()) return counts
        val i = spineIndex.coerceIn(0, counts.lastIndex)
        val next = counts.copyOf()
        next[i] = pageCount.coerceAtLeast(1)
        return next
    }

    fun allMeasured(measured: BooleanArray): Boolean =
        measured.isNotEmpty() && measured.all { it }
}
