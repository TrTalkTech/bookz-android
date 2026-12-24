package app.books.reader

import java.io.File

/**
 * WebView reports `file:///path` while [File.toURI] often yields `file:/path`.
 * Treating those as different caused [android.webkit.WebView.loadUrl] on every
 * highlight save recomposition and reset the reader to page 0.
 */
object SpineUrl {
    fun fromFile(file: File): String {
        val path = file.absoluteFile.invariantSeparatorsPath
        return if (path.startsWith("/")) "file://$path" else "file:///$path"
    }

    fun sameDocument(current: String?, wanted: String): Boolean {
        if (current.isNullOrBlank()) return false
        return normalize(current) == normalize(wanted)
    }

    fun normalize(url: String): String {
        val noHash = url.substringBefore('#').substringBefore('?')
        return noHash.replaceFirst(Regex("^file:/+"), "file:///")
    }
}
