package app.books.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.view.textclassifier.TextClassifier
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.books.data.HighlightEntity
import app.books.highlights.HighlightColors
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ReaderThemeColors(
    val bg: String,
    val fg: String,
)

fun themeColors(name: String): ReaderThemeColors = when (name) {
    "sepia" -> ReaderThemeColors("#F4ECD8", "#5B4636")
    "night" -> ReaderThemeColors("#121212", "#E0E0E0")
    // "day" and resolved "system" → light paper
    else -> ReaderThemeColors("#FAF7F2", "#1A1A1A")
}

data class ReaderPageInfo(
    val pageIndex: Int,
    val pageCount: Int,
    val chapterPercent: Float,
)

private data class ChromeKey(
    val theme: String,
    val fontScale: Float,
    val lineHeight: Float,
    val fontFamily: String,
    val scrollMode: Boolean,
    val spineIndex: Int,
    val chromeTopPx: Int,
    val chromeBottomPx: Int,
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReaderWebView(
    packagePath: String,
    spineIndex: Int,
    theme: String,
    fontScale: Float,
    lineHeight: Float,
    fontFamily: String,
    scrollMode: Boolean,
    highlights: List<HighlightEntity>,
    /** Android px — fixed top gutter (stable across chrome toggle). */
    chromeTopPx: Int = 0,
    /** Android px — fixed bottom gutter matching top (stable; clears cue too). */
    chromeBottomPx: Int = 0,
    /** Fragment id to scroll/page-jump to after load (footnotes). */
    jumpFragment: String? = null,
    /** Bumps when the same fragment must be re-applied. */
    jumpToken: Int = 0,
    /** In-chapter page index (bookmark / scrubber / footnote Back) → BooksReader.goPage. */
    goPageIndex: Int? = null,
    /** Bumps when the same page must be re-applied after chapter load. */
    goPageToken: Int = 0,
    /** EPUB bookmark locator JSON → BooksReader.jumpToBookmark (sentence, not only page). */
    jumpBookmarkJson: String? = null,
    /** Bumps when the same bookmark jump must be re-applied. */
    jumpBookmarkToken: Int = 0,
    /** Bumps to capture visible-page text for a chrome text bookmark. */
    bookmarkCaptureToken: Int = 0,
    /** Bumps after highlight save to clear the WebView selection / ActionMode. */
    clearSelectionToken: Int = 0,
    /** Bumps to paint the live selection as a colored mark immediately. */
    commitSelectionToken: Int = 0,
    commitSelectionColor: String = "yellow",
    commitSelectionUnderline: Boolean = false,
    /** Bumps to map `_pending` mark → real Room id without rebuild flash. */
    promotePendingToken: Int = 0,
    promotePendingId: String? = null,
    promotePendingColor: String = "yellow",
    promotePendingUnderline: Boolean = false,
    promotePendingHasNote: Boolean = false,
    /** Current in-chapter page — restored if the spine document is reloaded. */
    readingPageIndex: Int = 0,
    modifier: Modifier = Modifier,
    onCenterTap: () -> Unit,
    onChapterTurn: (next: Boolean) -> Unit,
    onPageInfo: (ReaderPageInfo) -> Unit,
    /** Non-null locator opens the floating bubble; null means selection cleared → dismiss. */
    onSelection: (TextLocator?, SelectionAnchor?) -> Unit,
    onScrollPercent: (Float) -> Unit,
    onInternalLink: (href: String) -> Unit = {},
    onJumpFragmentConsumed: () -> Unit = {},
    onJumpHighlightConsumed: () -> Unit = {},
    onJumpBookmarkConsumed: () -> Unit = {},
    onBookmarkSnippet: (String) -> Unit = {},
    onBookmarkAnchor: (snippet: String, startOffset: Int, endOffset: Int) -> Unit = { snippet, _, _ ->
        onBookmarkSnippet(snippet)
    },
    /** Tap on existing mark / note bubble → open note sheet (iBooks-style). */
    onHighlightTap: (highlightId: String) -> Unit = {},
    /** Highlight id to scroll/page-jump to after marks are painted. */
    jumpHighlightId: String? = null,
    /** Bumps when the same highlight id must be re-applied. */
    jumpHighlightToken: Int = 0,
    /** TOC fragment ids for the current spine; empty slots are skipped. */
    tocFragments: List<String> = emptyList(),
    /** Bumps to remeasure heading pages after pagination settles. */
    tocMeasureToken: Int = 0,
    /** 0-based in-spine heading pages aligned with [tocFragments]; -1 if unknown. */
    onTocHeadingPages: (IntArray) -> Unit = {},
) {
    val bridgeJs = remember { null as String? }
    val callbacks = remember { ReaderWebCallbacks() }
    callbacks.onCenterTap = onCenterTap
    callbacks.onChapterTurn = onChapterTurn
    callbacks.onPageInfo = onPageInfo
    callbacks.onInternalLink = onInternalLink
    callbacks.onJumpFragmentConsumed = onJumpFragmentConsumed
    callbacks.onJumpHighlightConsumed = onJumpHighlightConsumed
    callbacks.onJumpBookmarkConsumed = onJumpBookmarkConsumed
    callbacks.onSelection = onSelection
    callbacks.onScrollPercent = onScrollPercent
    callbacks.onBookmarkSnippet = onBookmarkSnippet
    callbacks.onBookmarkAnchor = onBookmarkAnchor
    callbacks.onHighlightTap = onHighlightTap
    callbacks.onTocHeadingPages = onTocHeadingPages
    callbacks.packagePath = packagePath
    AndroidView(
        modifier = modifier,
        factory = { context ->
            // SelectionWebView suppresses system ActionMode (Copy/Share) so the
            // Compose color-strip bubble is the single annotation chrome (P0-1 A).
            SelectionWebView(context).apply {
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
                overScrollMode = android.view.View.OVER_SCROLL_NEVER
                isLongClickable = true
                isHapticFeedbackEnabled = true
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    ReaderSystemGestureExclusion.apply(v)
                }
                val js = context.assets.open("reader_bridge.js").bufferedReader().readText()
                setTag(R.id.books_callbacks, callbacks)
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onTap(x: Float, y: Float, w: Float, h: Float) {
                            post { callbacks.onCenterTap() }
                        }

                        @JavascriptInterface
                        fun onChapterTurn(next: Boolean) {
                            post { callbacks.onChapterTurn(next) }
                        }

                        @JavascriptInterface
                        fun onPageInfo(pageIndex: Int, pageCount: Int, chapterPercent: Float) {
                            post {
                                callbacks.onPageInfo(
                                    ReaderPageInfo(
                                        pageIndex = pageIndex.coerceAtLeast(0),
                                        pageCount = pageCount.coerceAtLeast(1),
                                        chapterPercent = chapterPercent.coerceIn(0f, 100f),
                                    ),
                                )
                            }
                        }

                        @JavascriptInterface
                        fun onInternalLink(href: String) {
                            post { callbacks.onInternalLink(href) }
                        }

                        @JavascriptInterface
                        fun onExternalLink(href: String) {
                            // External http(s) — ignore in-reader (remote already stripped on import).
                        }

                        /**
                         * Selection payload from reader_bridge.js (JSON locator + rect).
                         * Empty / blank string = selection cleared → dismiss floating bubble.
                         */
                        @JavascriptInterface
                        fun onTextSelection(json: String) {
                            post {
                                if (json.isBlank() || json == "null" || json == "\"\"") {
                                    // Allow a fresh IME-hide on the next new selection.
                                    setTag(R.id.books_ime_hidden_for_selection, false)
                                    callbacks.onSelection(null, null)
                                    return@post
                                }
                                // Hide IME once per selection session — every selectionchange
                                // + adjustResize was calling layout()/unwrapPager and killing
                                // the range / jumping the page.
                                val alreadyHidden =
                                    getTag(R.id.books_ime_hidden_for_selection) as? Boolean == true
                                if (!alreadyHidden) {
                                    hideReaderIme(this@apply)
                                    setTag(R.id.books_ime_hidden_for_selection, true)
                                }
                                val loc = TextLocator.parse(json)
                                if (loc == null) {
                                    callbacks.onSelection(null, null)
                                    return@post
                                }
                                callbacks.onSelection(loc, SelectionAnchor.parse(json))
                            }
                        }

                        /** Tap on mark or sticky note bubble. */
                        @JavascriptInterface
                        fun onHighlightTap(id: String) {
                            if (id.isBlank()) return
                            post { callbacks.onHighlightTap(id) }
                        }

                        @JavascriptInterface
                        fun onPageDebug(msg: String) {
                            android.util.Log.i("BookZPage", "js $msg")
                        }
                    },
                    "BooksHost",
                )
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        android.util.Log.i(
                            "BookZPage",
                            "onPageFinished url=$url pendingGo=${view.getTag(R.id.books_pending_go_page)}",
                        )
                        view.evaluateJavascript(js, null)
                        val key = (view.getTag(R.id.books_chrome_key) as? ChromeKey)
                            ?: ChromeKey(
                                theme,
                                fontScale,
                                lineHeight,
                                fontFamily,
                                scrollMode,
                                spineIndex,
                                chromeTopPx,
                                chromeBottomPx,
                            )
                        view.setTag(R.id.books_chrome_key, key)
                        applyChrome(view, key, forceLayout = true)
                        // Never use factory-captured [highlights]/onPageFinished races the
                        // Room Flow and would paint an empty list, wiping marks after save.
                        @Suppress("UNCHECKED_CAST")
                        val liveHighlights =
                            (view.getTag(R.id.books_highlights) as? List<HighlightEntity>)
                                ?: emptyList()
                        val liveSpine =
                            (view.getTag(R.id.books_spine_index) as? Int) ?: spineIndex
                        view.evaluateJavascript(
                            "BooksReader && BooksReader.setSpineIndex($liveSpine)",
                            null,
                        )
                        applyHighlights(view, liveHighlights, liveSpine)
                        val pendingHl = view.getTag(R.id.books_pending_jump_highlight) as? String
                        val frag = view.getTag(R.id.books_jump_fragment) as? String
                        val pendingBm = view.getTag(R.id.books_pending_jump_bookmark) as? String
                        val pendingGo = view.getTag(R.id.books_pending_go_page) as? Int
                        // Queue into JS wanted* slots — applied after measurePages
                        // (no 80/120ms timers that clamp goPage while pageCount===1).
                        if (!pendingHl.isNullOrBlank()) {
                            view.setTag(R.id.books_pending_jump_highlight, null)
                            view.setTag(R.id.books_pending_go_page, null)
                            jumpToHighlight(view, pendingHl)
                            callbacks.onJumpHighlightConsumed()
                        } else if (!frag.isNullOrBlank()) {
                            view.setTag(R.id.books_jump_fragment, null)
                            view.setTag(R.id.books_pending_go_page, null)
                            jumpToFragment(view, frag)
                            callbacks.onJumpFragmentConsumed()
                        } else if (!pendingBm.isNullOrBlank()) {
                            view.setTag(R.id.books_pending_jump_bookmark, null)
                            view.setTag(R.id.books_pending_go_page, null)
                            jumpToBookmark(view, pendingBm)
                            callbacks.onJumpBookmarkConsumed()
                        } else if (pendingGo != null) {
                            view.setTag(R.id.books_pending_go_page, null)
                            goToPage(view, pendingGo)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                        if (url.isNullOrBlank()) return false
                        return interceptNavigation(url)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val url = request?.url?.toString() ?: return false
                        return interceptNavigation(url)
                    }

                    private fun interceptNavigation(url: String): Boolean {
                        // Stay on the managed spine/*.html document; route link intents to host.
                        val wantedPrefix = SpineUrl.normalize(
                            SpineUrl.fromFile(File(callbacks.packagePath, "spine")),
                        ) + "/"
                        val norm = SpineUrl.normalize(url)
                        if (norm.startsWith(wantedPrefix) && !url.contains('#')) {
                            // Initial load / chapter turn via Compose — allow.
                            return false
                        }
                        // Any other navigation (assets HTML, fragment on other file, epub:) → host.
                        post { callbacks.onInternalLink(url) }
                        return true
                    }
                }
                tag = js
            }
        },
        update = { web ->
            val file = File(packagePath, "spine/%04d.html".format(spineIndex))
            val wanted = SpineUrl.fromFile(file)
            val key = ChromeKey(
                theme,
                fontScale,
                lineHeight,
                fontFamily,
                scrollMode,
                spineIndex,
                chromeTopPx,
                chromeBottomPx,
            )
            // Always keep latest chrome key so onPageFinished sees current prefs.
            val prev = web.getTag(R.id.books_chrome_key) as? ChromeKey
            web.setTag(R.id.books_chrome_key, key)
            web.setTag(R.id.books_callbacks, callbacks)
            ReaderSystemGestureExclusion.apply(web)
            // Fresh snapshot for onPageFinished (factory closures go stale).
            web.setTag(R.id.books_highlights, highlights)
            web.setTag(R.id.books_spine_index, spineIndex)
            val pendingFrag = jumpFragment?.takeIf { it.isNotBlank() }
            val lastJumpToken = web.getTag(R.id.books_jump_token) as? Int
            val shouldJump = pendingFrag != null && lastJumpToken != jumpToken
            if (shouldJump) {
                web.setTag(R.id.books_jump_token, jumpToken)
                web.setTag(R.id.books_jump_fragment, pendingFrag)
            }
            val pendingHlId = jumpHighlightId?.takeIf { it.isNotBlank() }
            val lastHlToken = web.getTag(R.id.books_jump_highlight_token) as? Int
            val shouldJumpHighlight = pendingHlId != null && lastHlToken != jumpHighlightToken
            if (shouldJumpHighlight) {
                web.setTag(R.id.books_jump_highlight_token, jumpHighlightToken)
                web.setTag(R.id.books_pending_jump_highlight, pendingHlId)
            }
            val pendingBmJson = jumpBookmarkJson?.takeIf { it.isNotBlank() }
            val lastBmToken = web.getTag(R.id.books_jump_bookmark_token) as? Int
            val shouldJumpBookmark = pendingBmJson != null && lastBmToken != jumpBookmarkToken
            if (shouldJumpBookmark) {
                web.setTag(R.id.books_jump_bookmark_token, jumpBookmarkToken)
                web.setTag(R.id.books_pending_jump_bookmark, pendingBmJson)
            }
            val pendingGoPage = goPageIndex
            val lastGoToken = web.getTag(R.id.books_go_page_token) as? Int
            val shouldGoPage = GoPageDispatch.shouldApply(pendingGoPage, lastGoToken, goPageToken)
            if (shouldGoPage) {
                web.setTag(R.id.books_go_page_token, goPageToken)
                // Stash for post-load apply when chapter URL is changing.
                web.setTag(R.id.books_pending_go_page, pendingGoPage)
            }
            val lastCapture = web.getTag(R.id.books_bookmark_capture_token) as? Int
            val shouldCapture = bookmarkCaptureToken != 0 && lastCapture != bookmarkCaptureToken
            if (shouldCapture) {
                web.setTag(R.id.books_bookmark_capture_token, bookmarkCaptureToken)
            }
            if (!SpineUrl.sameDocument(web.url, wanted)) {
                // Keep the reading page across chapter reload (and any accidental rematch).
                val restorePage = pendingGoPage ?: readingPageIndex.takeIf { it > 0 }
                if (restorePage != null && web.getTag(R.id.books_pending_go_page) == null) {
                    web.setTag(R.id.books_pending_go_page, restorePage)
                }
                android.util.Log.i(
                    "BookZPage",
                    "loadUrl spine=$spineIndex cur=${web.url} wanted=$wanted " +
                        "go=$pendingGoPage/$shouldGoPage restore=$restorePage",
                )
                web.loadUrl(wanted)
            } else {
                if (prev != key) {
                    // Inset-only changes: avoid full theme re-layout flash when possible.
                    val insetOnly = prev != null &&
                        prev.copy(chromeTopPx = key.chromeTopPx, chromeBottomPx = key.chromeBottomPx) == key &&
                        (prev.chromeTopPx != key.chromeTopPx || prev.chromeBottomPx != key.chromeBottomPx)
                    android.util.Log.i(
                        "BookZPage",
                        "chromeKeyChanged insetOnly=$insetOnly forceLayout=${!insetOnly} spine=$spineIndex",
                    )
                    if (insetOnly) {
                        web.evaluateJavascript(
                            "BooksReader && BooksReader.setChromeInsets(${key.chromeTopPx},${key.chromeBottomPx})",
                            null,
                        )
                    } else {
                        applyChrome(web, key, forceLayout = true)
                    }
                }
                web.evaluateJavascript(
                    "BooksReader && BooksReader.setSpineIndex($spineIndex)",
                    null,
                )
                android.util.Log.i(
                    "BookZPage",
                    "applyHighlights n=${highlights.size} spine=$spineIndex commit=$commitSelectionToken promote=$promotePendingToken go=$pendingGoPage/$shouldGoPage",
                )
                applyHighlights(web, highlights, spineIndex)
                if (shouldJumpHighlight) {
                    val hlId = pendingHlId!!
                    web.setTag(R.id.books_pending_jump_highlight, null)
                    web.setTag(R.id.books_pending_go_page, null)
                    web.post {
                        jumpToHighlight(web, hlId)
                        callbacks.onJumpHighlightConsumed()
                    }
                } else if (shouldJump) {
                    pendingFrag?.let { frag ->
                        web.setTag(R.id.books_jump_fragment, null)
                        web.setTag(R.id.books_pending_go_page, null)
                        web.post {
                            jumpToFragment(web, frag)
                            callbacks.onJumpFragmentConsumed()
                        }
                    }
                } else if (shouldJumpBookmark) {
                    val bm = pendingBmJson!!
                    web.setTag(R.id.books_pending_jump_bookmark, null)
                    web.setTag(R.id.books_pending_go_page, null)
                    web.post {
                        jumpToBookmark(web, bm)
                        callbacks.onJumpBookmarkConsumed()
                    }
                } else {
                    val goIdx = pendingGoPage
                    if (shouldGoPage && goIdx != null) {
                        web.setTag(R.id.books_pending_go_page, null)
                        web.post {
                            goToPage(web, goIdx)
                        }
                    }
                }
            }
            if (shouldCapture) {
                web.evaluateJavascript("BooksReader && BooksReader.visiblePageAnchor(160)") { raw ->
                    val anchor = parseBookmarkAnchor(raw)
                    if (anchor != null) {
                        callbacks.onBookmarkAnchor(anchor.first, anchor.second, anchor.third)
                    } else {
                        callbacks.onBookmarkSnippet(decodeJsString(raw).orEmpty())
                    }
                }
            }
            val lastClear = web.getTag(R.id.books_clear_selection_token) as? Int
            if (clearSelectionToken != 0 && lastClear != clearSelectionToken) {
                web.setTag(R.id.books_clear_selection_token, clearSelectionToken)
                web.evaluateJavascript("BooksReader && BooksReader.clearSelection()", null)
            }
            val lastCommit = web.getTag(R.id.books_commit_selection_token) as? Int
            if (commitSelectionToken != 0 && lastCommit != commitSelectionToken) {
                web.setTag(R.id.books_commit_selection_token, commitSelectionToken)
                val colorJson = JSONObject.quote(commitSelectionColor)
                val underlineJs = if (commitSelectionUnderline) "true" else "false"
                android.util.Log.i(
                    "BookZPage",
                    "commitSelection token=$commitSelectionToken color=$commitSelectionColor",
                )
                web.evaluateJavascript(
                    """
                    (function(){
                      var vp=document.getElementById('books-page-viewport');
                      var before=window.BooksReader?BooksReader.pageIndex():-1;
                      var sl0=vp?vp.scrollLeft:-1;
                      var loc=window.BooksReader?BooksReader.commitSelectionHighlight($colorJson,$underlineJs):null;
                      var after=window.BooksReader?BooksReader.pageIndex():-1;
                      var sl1=vp?vp.scrollLeft:-1;
                      return JSON.stringify({before:before,after:after,sl0:sl0,sl1:sl1,loc:!!loc});
                    })();
                    """.trimIndent(),
                ) { raw ->
                    android.util.Log.i("BookZPage", "commitSelection result=$raw")
                }
            }
            val lastPromote = web.getTag(R.id.books_promote_pending_token) as? Int
            val promoteId = promotePendingId
            if (promotePendingToken != 0 &&
                lastPromote != promotePendingToken &&
                !promoteId.isNullOrBlank()
            ) {
                web.setTag(R.id.books_promote_pending_token, promotePendingToken)
                val idJson = JSONObject.quote(promoteId)
                val colorJson = JSONObject.quote(promotePendingColor)
                val underlineJs = if (promotePendingUnderline) "true" else "false"
                val hasNoteJs = if (promotePendingHasNote) "true" else "false"
                web.evaluateJavascript(
                    "BooksReader && BooksReader.promotePendingHighlight(" +
                        "$idJson,$colorJson,$underlineJs,$hasNoteJs)",
                    null,
                )
            }
            // Do NOT setOnLongClickListener { true } — that ate the gesture and
            // blocked native WebView text selection. Selection locators arrive via
            // BooksHost.onTextSelection (selectionchange). ActionMode stays suppressed
            // by SelectionWebView.startActionMode overrides.
            web.setOnLongClickListener(null)
            web.isLongClickable = true
            web.evaluateJavascript("BooksReader && BooksReader.scrollPercent()") { raw ->
                raw?.toFloatOrNull()?.let(callbacks.onScrollPercent)
            }
            val lastTocMeasure = web.getTag(R.id.books_toc_measure_token) as? Int
            if (tocMeasureToken != 0 && lastTocMeasure != tocMeasureToken && tocFragments.isNotEmpty()) {
                web.setTag(R.id.books_toc_measure_token, tocMeasureToken)
                val payload = JSONArray(tocFragments).toString()
                web.evaluateJavascript(
                    "BooksReader && BooksReader.pagesForFragments(${JSONObject.quote(payload)})",
                ) { raw ->
                    parseTocHeadingPages(raw, tocFragments.size)?.let(callbacks.onTocHeadingPages)
                }
            }
            @Suppress("UNUSED_VARIABLE")
            val _b = bridgeJs
        },
    )
}

/**
 * WebView that keeps long-press text selection but hides system Copy/Share items.
 *
 * Chromium clears the selection when [ActionMode.Callback.onCreateActionMode] returns
 * false — that was killing every new selection on device. Return true with an empty
 * menu instead so handles + Compose color bubble stay; Copy/Share live on the bubble.
 */
private class SelectionWebView(context: Context) : WebView(context) {
    init {
        // Disable Android System Intelligence smart selection (word→sentence).
        // API 27+; minSdk is 26. Without this, OEM classifiers expand long-press
        // asynchronously after touchend and break sticky word selection.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setTextClassifier(TextClassifier.NO_OP)
        }
    }

    /**
     * Hide system Copy/Share without emptying the menu (empty menu + prepare=false
     * ends floating ActionMode on OxygenOS and clears the selection).
     */
    private fun hideSystemMenuItems(menu: Menu?) {
        if (menu == null) return
        for (i in 0 until menu.size()) {
            menu.getItem(i).isVisible = false
            menu.getItem(i).isEnabled = false
        }
    }

    private fun wrap(callback: ActionMode.Callback?): ActionMode.Callback {
        // Callback2 keeps onGetContentRect so the framework rect tracks the range
        // when smart selection / handle drag expands word → sentence.
        return object : ActionMode.Callback2() {
            override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
                callback?.onCreateActionMode(mode, menu)
                hideSystemMenuItems(menu)
                // One IME hide when the mode first appears — not on every prepare.
                val already =
                    getTag(R.id.books_ime_hidden_for_selection) as? Boolean == true
                if (!already) {
                    post {
                        hideReaderIme(this@SelectionWebView)
                        setTag(R.id.books_ime_hidden_for_selection, true)
                    }
                }
                return true
            }

            override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
                callback?.onPrepareActionMode(mode, menu)
                hideSystemMenuItems(menu)
                // true keeps the mode alive across selection expansion.
                return true
            }

            override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false

            override fun onDestroyActionMode(mode: ActionMode?) {
                // Do not forward to Chromium's callback — that clears the selection
                // when OEM dismisses an empty/invalid floating toolbar.
            }

            override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: Rect) {
                val c2 = callback as? ActionMode.Callback2
                if (c2 != null) {
                    c2.onGetContentRect(mode, view, outRect)
                } else {
                    super.onGetContentRect(mode, view, outRect)
                }
            }
        }
    }

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? =
        super.startActionMode(wrap(callback))

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
        super.startActionMode(wrap(callback), type)
}

private fun hideReaderIme(view: android.view.View) {
    // Do not clearFocus() here — that collapses the WebView selection/handles.
    val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        ?: return
    imm.hideSoftInputFromWindow(view.windowToken, InputMethodManager.HIDE_NOT_ALWAYS)
}

/** Mutable callback holder so WebView factory JS bridges always see latest Compose lambdas. */
private class ReaderWebCallbacks {
    var onCenterTap: () -> Unit = {}
    var onChapterTurn: (Boolean) -> Unit = {}
    var onPageInfo: (ReaderPageInfo) -> Unit = {}
    var onInternalLink: (String) -> Unit = {}
    var onJumpFragmentConsumed: () -> Unit = {}
    var onJumpHighlightConsumed: () -> Unit = {}
    var onJumpBookmarkConsumed: () -> Unit = {}
    var onSelection: (TextLocator?, SelectionAnchor?) -> Unit = { _, _ -> }
    var onScrollPercent: (Float) -> Unit = {}
    var onBookmarkSnippet: (String) -> Unit = {}
    var onBookmarkAnchor: (String, Int, Int) -> Unit = { _, _, _ -> }
    var onHighlightTap: (String) -> Unit = {}
    var onTocHeadingPages: (IntArray) -> Unit = {}
    var packagePath: String = ""
}

/** Stable id for WebView chrome-key tag (avoids colliding with unrelated tags). */
private object R {
    object id {
        const val books_chrome_key = 0x62f11c01
        const val books_jump_fragment = 0x62f11c02
        const val books_jump_token = 0x62f11c03
        const val books_callbacks = 0x62f11c04
        const val books_go_page_token = 0x62f11c05
        const val books_pending_go_page = 0x62f11c06
        const val books_bookmark_capture_token = 0x62f11c07
        const val books_highlights = 0x62f11c08
        const val books_spine_index = 0x62f11c09
        const val books_clear_selection_token = 0x62f11c0a
        const val books_commit_selection_token = 0x62f11c0b
        const val books_promote_pending_token = 0x62f11c0c
        const val books_highlights_payload = 0x62f11c0d
        const val books_jump_highlight_token = 0x62f11c0e
        const val books_pending_jump_highlight = 0x62f11c0f
        const val books_ime_hidden_for_selection = 0x62f11c10
        const val books_jump_bookmark_token = 0x62f11c11
        const val books_pending_jump_bookmark = 0x62f11c12
        const val books_toc_measure_token = 0x62f11c13
    }
}

internal fun parseTocHeadingPages(raw: String?, expected: Int): IntArray? {
    if (raw.isNullOrBlank() || raw == "null" || expected <= 0) return null
    val decoded = decodeJsString(raw) ?: raw
    val arr = runCatching { JSONArray(decoded) }.getOrNull() ?: return null
    if (arr.length() != expected) return null
    return IntArray(expected) { i -> arr.optInt(i, -1) }
}

private fun decodeJsString(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    val trimmed = raw.trim()
    if (trimmed.length >= 2 && trimmed.first() == '"' && trimmed.last() == '"') {
        return trimmed.substring(1, trimmed.length - 1)
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }
    return trimmed
}

private fun jumpToFragment(web: WebView, fragment: String) {
    val safe = JSONObject.quote(fragment)
    web.evaluateJavascript(
        "BooksReader && BooksReader.jumpToFragment($safe)",
        null,
    )
}

private fun jumpToHighlight(web: WebView, highlightId: String) {
    val safe = JSONObject.quote(highlightId)
    android.util.Log.i("BookZPage", "jumpToHighlight id=$highlightId")
    web.evaluateJavascript(
        "BooksReader && BooksReader.jumpToHighlight($safe)",
        null,
    )
}

private fun jumpToBookmark(web: WebView, locatorJson: String) {
    val loc = TextLocator.parse(locatorJson) ?: return
    val quote = JSONObject.quote(loc.textQuote)
    android.util.Log.i(
        "BookZPage",
        "jumpToBookmark page=${loc.resolvedPageIndex()} start=${loc.startOffset} end=${loc.endOffset}",
    )
    web.evaluateJavascript(
        "BooksReader && BooksReader.jumpToBookmark(${loc.resolvedPageIndex()},$quote,${loc.startOffset},${loc.endOffset})",
        null,
    )
}

private fun parseBookmarkAnchor(raw: String?): Triple<String, Int, Int>? {
    if (raw.isNullOrBlank() || raw == "null") return null
    val candidates = listOfNotNull(raw, decodeJsString(raw))
    for (json in candidates) {
        val parsed = runCatching {
            val obj = JSONObject(json)
            Triple(
                obj.optString("text"),
                obj.optInt("start"),
                obj.optInt("end"),
            )
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

private fun goToPage(web: WebView, pageIndex: Int) {
    val clamped = GoPageDispatch.clampPageIndex(pageIndex)
    android.util.Log.i("BookZPage", "goToPage raw=$pageIndex clamped=$clamped")
    web.evaluateJavascript(
        "BooksReader && BooksReader.goPage($clamped)",
        null,
    )
}

private fun applyChrome(web: WebView, key: ChromeKey, forceLayout: Boolean) {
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
            // relayout=false: applyChrome follows with a single layout()
            BooksReader.setChromeInsets(${key.chromeTopPx}, ${key.chromeBottomPx}, false);
          }
          if (${forceLayout} && window.BooksReader && BooksReader.layout) {
            BooksReader.layout(${if (key.scrollMode) "true" else "false"});
          }
        })();
    """.trimIndent()
    web.evaluateJavascript(js, null)
}

private fun applyHighlights(web: WebView, highlights: List<HighlightEntity>, spineIndex: Int) {
    val arr = JSONArray()
    highlights.forEach { h ->
        val loc = TextLocator.parse(h.locator) ?: return@forEach
        if (loc.spineIndex != spineIndex) return@forEach
        arr.put(
            JSONObject()
                .put("id", h.id)
                .put("color", HighlightColors.normalize(h.color))
                .put("underline", h.underline)
                .put("startOffset", loc.startOffset)
                .put("endOffset", loc.endOffset)
                .put("textQuote", h.textQuote)
                .put("textPrefix", h.textPrefix ?: loc.textPrefix.orEmpty())
                .put("textSuffix", h.textSuffix ?: loc.textSuffix.orEmpty())
                .put("orphan", h.orphan)
                .put("hasNote", !h.comment.isNullOrBlank()),
        )
    }
    val rawJson = arr.toString()
    val lastPayload = web.getTag(R.id.books_highlights_payload) as? String
    if (lastPayload == rawJson) return
    web.setTag(R.id.books_highlights_payload, rawJson)
    val payload = JSONObject.quote(rawJson)
    web.evaluateJavascript(
        """
        (function(){
          var vp=document.getElementById('books-page-viewport');
          var before=window.BooksReader?BooksReader.pageIndex():-1;
          var sl0=vp?vp.scrollLeft:-1;
          if(window.BooksReader) BooksReader.applyHighlights($payload);
          var after=window.BooksReader?BooksReader.pageIndex():-1;
          var sl1=vp?vp.scrollLeft:-1;
          return JSON.stringify({before:before,after:after,sl0:sl0,sl1:sl1,n:${arr.length()}});
        })();
        """.trimIndent(),
    ) { result ->
        android.util.Log.i("BookZPage", "applyHighlights result=$result")
    }
}
