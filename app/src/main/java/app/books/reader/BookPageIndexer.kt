package app.books.reader

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume

/**
 * Background whole-book paginator. A hidden WebView matching the reader
 * viewport measures each spine item with the same chrome/layout as the
 * visible reader. The live WebView is never asked to turn pages.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BookPageIndexer(
    packagePath: String,
    spine: List<String>,
    layoutKey: BookPageLayoutKey,
    enabled: Boolean,
    currentSpine: Int,
    liveChapterPageCount: Int,
    livePageIndex: Int,
    onCounts: (counts: IntArray, measured: BooleanArray) -> Unit,
) {
    val onCountsState = rememberUpdatedState(onCounts)
    val holder = remember { IndexerHolder() }
    var hostReady by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }
    val active = enabled && spine.isNotEmpty() && layoutKey.isMeasurable()

    DisposableEffect(Unit) {
        onDispose { holder.destroy() }
    }

    if (!active) return

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .alpha(0f),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                setBackgroundColor(Color.TRANSPARENT)
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                isFocusable = false
                isFocusableInTouchMode = false
                isClickable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                val js = ctx.assets.open("reader_bridge.js").bufferedReader().readText()
                holder.bridgeJs = js
                addJavascriptInterface(holder.host, "BooksHost")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.evaluateJavascript(js) {
                            holder.onDocumentReady()
                        }
                    }
                }
                holder.webView = this
            }
        },
        update = { web ->
            holder.webView = web
            if (hostReady == 0) hostReady = 1
        },
    )

    val spineKey = spine.joinToString("|")
    LaunchedEffect(packagePath, spineKey, layoutKey.cacheId(), enabled, hostReady) {
        if (hostReady == 0) return@LaunchedEffect
        val web = holder.webView ?: return@LaunchedEffect
        generation += 1
        val gen = generation
        val packageDir = File(packagePath)
        val cache = BookPageIndex.cacheFile(packageDir, layoutKey)
        val cached = withContext(Dispatchers.IO) { BookPageIndex.load(cache, spine.size) }
        val counts = cached ?: withContext(Dispatchers.IO) {
            BookPageIndex.estimateFromPackage(packageDir, spine)
        }
        val measured = BooleanArray(spine.size) { cached != null }
        onCountsState.value(counts.copyOf(), measured.copyOf())
        if (cached != null) {
            android.util.Log.i("BookZPages", "cache hit ${layoutKey.cacheId()} total=${Pagination.wholeBookPageCount(cached)}")
            return@LaunchedEffect
        }

        val order = measureOrder(spine.size, currentSpine)
        android.util.Log.i(
            "BookZPages",
            "index start spine=${spine.size} layout=${layoutKey.cacheId()} live=$currentSpine/$liveChapterPageCount page=$livePageIndex",
        )
        for (spineIndex in order) {
            if (gen != generation) return@LaunchedEffect
            if (measured[spineIndex]) continue
            val rel = spine.getOrNull(spineIndex) ?: continue
            val file = File(packageDir, rel)
            if (!file.isFile) {
                counts[spineIndex] = 1
                measured[spineIndex] = true
                onCountsState.value(counts.copyOf(), measured.copyOf())
                continue
            }
            val url = SpineUrl.fromFile(file)
            val pageCount = measureChapter(holder, web, url, spineIndex, layoutKey)
            if (gen != generation) return@LaunchedEffect
            counts[spineIndex] = pageCount.coerceAtLeast(1)
            measured[spineIndex] = true
            android.util.Log.i(
                "BookZPages",
                "chapter $spineIndex pages=${counts[spineIndex]} book=${Pagination.wholeBookPageCount(counts)}",
            )
            onCountsState.value(counts.copyOf(), measured.copyOf())
        }
        if (gen == generation && BookPageIndex.allMeasured(measured)) {
            withContext(Dispatchers.IO) { BookPageIndex.save(cache, counts) }
            android.util.Log.i(
                "BookZPages",
                "index done total=${Pagination.wholeBookPageCount(counts)}",
            )
        }
    }
}

/** Measure current chapter first, then earlier chapters, then the rest. */
internal fun measureOrder(spineSize: Int, currentSpine: Int): List<Int> {
    if (spineSize <= 0) return emptyList()
    val current = currentSpine.coerceIn(0, spineSize - 1)
    val out = ArrayList<Int>(spineSize)
    out.add(current)
    for (i in 0 until current) out.add(i)
    for (i in current + 1 until spineSize) out.add(i)
    return out
}

private class IndexerHolder {
    var webView: WebView? = null
    var bridgeJs: String = ""
    private val main = Handler(Looper.getMainLooper())
    @Volatile var documentReady: Boolean = false
    val host = object {
        @JavascriptInterface
        fun onTap(x: Float, y: Float, w: Float, h: Float) = Unit

        @JavascriptInterface
        fun onChapterTurn(next: Boolean) = Unit

        @JavascriptInterface
        fun onPageInfo(pageIndex: Int, pageCount: Int, chapterPercent: Float) = Unit

        @JavascriptInterface
        fun onInternalLink(href: String) = Unit

        @JavascriptInterface
        fun onExternalLink(href: String) = Unit

        @JavascriptInterface
        fun onTextSelection(json: String) = Unit

        @JavascriptInterface
        fun onHighlightTap(id: String) = Unit

        @JavascriptInterface
        fun onPageDebug(msg: String) = Unit

        @JavascriptInterface
        fun onScrollPercent(pct: Float) = Unit
    }

    fun onDocumentReady() {
        documentReady = true
    }

    fun destroy() {
        val web = webView
        webView = null
        if (web != null) {
            main.post {
                runCatching {
                    web.stopLoading()
                    (web.parent as? ViewGroup)?.removeView(web)
                    web.destroy()
                }
            }
        }
    }
}

private suspend fun measureChapter(
    holder: IndexerHolder,
    web: WebView,
    url: String,
    spineIndex: Int,
    key: BookPageLayoutKey,
): Int {
    holder.documentReady = false
    withContext(Dispatchers.Main) {
        web.loadUrl(url)
    }
    val deadline = System.currentTimeMillis() + 8_000L
    while (!holder.documentReady && System.currentTimeMillis() < deadline) {
        delay(40)
    }
    if (!holder.documentReady) {
        android.util.Log.w("BookZPages", "timeout load spine=$spineIndex")
        return 1
    }
    withContext(Dispatchers.Main) {
        applyIndexerChrome(web, key)
        web.evaluateJavascript("BooksReader && BooksReader.setSpineIndex($spineIndex)", null)
    }
    var last = 1
    var settledHits = 0
    while (System.currentTimeMillis() < deadline) {
        val snapshot = pollLayout(web)
        if (snapshot != null) {
            last = snapshot.pageCount
            if (snapshot.settled && snapshot.pageCount >= 1) {
                settledHits += 1
                if (settledHits >= 2) return snapshot.pageCount.coerceAtLeast(1)
            } else {
                settledHits = 0
            }
        }
        delay(80)
    }
    android.util.Log.w("BookZPages", "timeout measure spine=$spineIndex last=$last")
    return last.coerceAtLeast(1)
}

private data class LayoutSnapshot(val pageCount: Int, val settled: Boolean)

private suspend fun pollLayout(web: WebView): LayoutSnapshot? =
    suspendCancellableCoroutine { cont ->
        web.post {
            web.evaluateJavascript(
                """
                (function(){
                  if (!window.BooksReader) return '';
                  var settled = BooksReader.layoutSettled ? BooksReader.layoutSettled() : false;
                  return JSON.stringify({c:BooksReader.pageCount()|0,s:!!settled});
                })();
                """.trimIndent(),
            ) { raw ->
                if (!cont.isActive) return@evaluateJavascript
                val decoded = decodeJsJson(raw)
                if (decoded.isNullOrBlank()) {
                    cont.resume(null)
                    return@evaluateJavascript
                }
                val snap = runCatching {
                    val obj = JSONObject(decoded)
                    LayoutSnapshot(
                        pageCount = obj.optInt("c", 1).coerceAtLeast(1),
                        settled = obj.optBoolean("s", false),
                    )
                }.getOrNull()
                cont.resume(snap)
            }
        }
    }

private fun decodeJsJson(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    val trimmed = raw.trim()
    if (trimmed.length >= 2 && trimmed.first() == '"' && trimmed.last() == '"') {
        return trimmed.substring(1, trimmed.length - 1)
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }
    return trimmed
}

private fun applyIndexerChrome(web: WebView, key: BookPageLayoutKey) {
    val colors = themeColors(key.theme)
    val family = when (key.fontFamily) {
        "sans" -> "system-ui, sans-serif"
        "mono" -> "ui-monospace, monospace"
        else -> "Georgia, 'Noto Serif', serif"
    }
    val js = """
        (function(){
          var cover = document.querySelector('.wrap img[alt="Обложка"]')
            || document.querySelector('body > .wrap > img')
            || document.querySelector('#books-page-inner > .wrap > img');
          document.documentElement.style.setProperty('--bg','${colors.bg}');
          document.documentElement.style.setProperty('--fg','${colors.fg}');
          if (!cover) {
            document.body.style.background='${colors.bg}';
            document.body.style.color='${colors.fg}';
            var root = document.getElementById('books-page-inner') || document.body;
            root.style.fontSize='${(18f * key.fontScale)}px';
            root.style.lineHeight='${key.lineHeight}';
            root.style.fontFamily="$family";
          }
          if (window.BooksReader && BooksReader.setChromeInsets) {
            BooksReader.setChromeInsets(${key.chromeTopPx}, ${key.chromeBottomPx}, false);
          }
          if (window.BooksReader && BooksReader.layout) {
            BooksReader.layout(false);
          }
        })();
    """.trimIndent()
    web.evaluateJavascript(js, null)
}
