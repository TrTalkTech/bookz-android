package app.books.reader

import java.io.File
import java.net.URLDecoder

/**
 * Resolves EPUB/HTML footnote and cross-chapter hrefs to a spine index + optional fragment.
 *
 * Handles:
 * - `#fragment` (same document)
 * - `../spine/0011.html#n_1` (rewritten package links)
 * - `file:///…/spine/0011.html#n_1`
 * - legacy import bugs: `../assets/contentnotes0.html#n_1` (notes stored as asset)
 */
data class ReaderLinkTarget(
    val spineIndex: Int,
    val fragment: String?,
)

object ReaderLinkResolver {

    fun resolve(
        href: String,
        currentSpineIndex: Int,
        packageDir: File,
        spineSize: Int,
    ): ReaderLinkTarget? {
        val raw = href.trim()
        if (raw.isEmpty() || raw.equals("about:blank", true)) return null
        if (raw.startsWith("javascript:", true) ||
            raw.startsWith("mailto:", true) ||
            raw.startsWith("http://", true) ||
            raw.startsWith("https://", true) ||
            raw.startsWith("tel:", true)
        ) {
            return null
        }

        val (pathPart, fragment) = splitHref(raw)
        val spineFromPath = spineIndexFromPath(pathPart)
        if (spineFromPath != null) {
            val idx = spineFromPath.coerceIn(0, (spineSize - 1).coerceAtLeast(0))
            return ReaderLinkTarget(idx, fragment)
        }

        if (pathPart.isEmpty()) {
            // Same-document fragment (or bare "#").
            return ReaderLinkTarget(currentSpineIndex, fragment)
        }

        // Legacy / relative doc name: try basename → spine file that owns the fragment,
        // then basename match against known spine HTML content.
        if (fragment != null) {
            findSpineByFragmentId(packageDir, spineSize, fragment)?.let { idx ->
                return ReaderLinkTarget(idx, fragment)
            }
        }

        val base = pathPart.substringAfterLast('/').substringBefore('?')
        if (base.isNotBlank()) {
            findSpineByBasenameHint(packageDir, spineSize, base)?.let { idx ->
                return ReaderLinkTarget(idx, fragment)
            }
        }

        // Path pointed at something we cannot map — still stay put on fragment if present.
        if (fragment != null) {
            return ReaderLinkTarget(currentSpineIndex, fragment)
        }
        return null
    }

    fun splitHref(href: String): Pair<String, String?> {
        val hash = href.indexOf('#')
        val path = if (hash >= 0) href.substring(0, hash) else href
        val frag = if (hash >= 0) {
            href.substring(hash + 1).ifBlank { null }?.let { decode(it) }
        } else {
            null
        }
        // Strip query from path
        val cleanPath = path.substringBefore('?').trim()
        return cleanPath to frag
    }

    fun spineIndexFromPath(path: String): Int? {
        if (path.isBlank()) return null
        val decoded = decode(path)
        // Match …/spine/0011.html or spine/0011.html
        val m = Regex("""(?:^|[/\\])spine[/\\](\d{4})\.html?$""", RegexOption.IGNORE_CASE)
            .find(decoded.replace('\\', '/'))
        return m?.groupValues?.get(1)?.toIntOrNull()
    }

    fun findSpineByFragmentId(packageDir: File, spineSize: Int, fragment: String): Int? {
        if (fragment.isBlank() || spineSize <= 0) return null
        val patterns = listOf(
            """id="$fragment"""",
            """id='$fragment'""",
            """name="$fragment"""",
            """name='$fragment'""",
        )
        for (i in 0 until spineSize) {
            val file = File(packageDir, "spine/%04d.html".format(i))
            if (!file.isFile) continue
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
            if (patterns.any { text.contains(it) }) return i
        }
        return null
    }

    private fun findSpineByBasenameHint(packageDir: File, spineSize: Int, basename: String): Int? {
        val stem = basename.substringBeforeLast('.').lowercase()
        if (stem.isBlank()) return null
        // Prefer scanning a small head of each spine for original title/path crumbs is fragile;
        // only use when the asset twin leaked into package/assets and spine has matching notes body.
        for (i in 0 until spineSize) {
            val file = File(packageDir, "spine/%04d.html".format(i))
            if (!file.isFile) continue
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
            // Notes pages often keep many id="n_*" anchors; content chapters keep back_n_*.
            if (stem.contains("note") && text.contains("""id="n_""")) return i
        }
        return null
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)
}
