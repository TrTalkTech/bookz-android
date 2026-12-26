package app.books.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle as ComposeTextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import android.app.Activity
import android.content.Context.INPUT_METHOD_SERVICE
import android.view.inputmethod.InputMethodManager
import app.books.BuildConfig
import app.books.data.BookEntity
import app.books.data.BookLabels
import app.books.data.BookStatus
import app.books.data.HighlightEntity
import app.books.data.formatDuration
import app.books.highlights.HighlightColors
import app.books.importing.BookPackageMeta
import app.books.importing.TocEntry
import app.books.data.BookFormat
import app.books.reader.BookPageIndex
import app.books.reader.BookPageIndexer
import app.books.reader.AudioBookmark
import app.books.reader.BookPageLayoutKey
import app.books.reader.BookmarkTextMark
import app.books.reader.ChromeTapGate
import app.books.reader.Pagination
import app.books.reader.PdfReaderView
import app.books.reader.ReaderLinkResolver
import app.books.reader.ReaderPageInfo
import app.books.reader.ReaderReturnFrame
import app.books.reader.ReaderReturnStack
import app.books.reader.ReaderWebView
import app.books.reader.SelectionAnchor
import app.books.reader.TextBookmark
import app.books.reader.TextLocator
import app.books.reader.TocPages
import app.books.reader.resolvePdfFile
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    bookId: String,
    vm: BooksViewModel,
    onBack: () -> Unit,
    onHighlights: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var book by remember { mutableStateOf<BookEntity?>(null) }
    var meta by remember { mutableStateOf<BookPackageMeta?>(null) }
    var spineIndex by remember { mutableIntStateOf(0) }
    var pageInfo by remember { mutableStateOf(ReaderPageInfo(0, 1, 0f)) }
    var chapterPageCounts by remember { mutableStateOf(intArrayOf()) }
    var readerSize by remember { mutableStateOf(IntSize.Zero) }
    var chrome by remember { mutableStateOf(false) }
    val chromeTapGate = remember { ChromeTapGate() }
    fun toggleChrome() {
        if (chromeTapGate.accept()) chrome = !chrome
    }
    val density = LocalDensity.current
    // Always reserve the same gutters — even when bars are hidden — so toggle is
    // overlay-only. Chrome-off reading gutters used to reflow / re-paginate text.
    // Fixed dp reserves (not live onSizeChanged) keep contentH stable when bars
    // first measure after chrome appears. Top clears the running header and stays
    // shorter than the glass bar, so page text runs under the bar.
    val reserveTopPx = with(density) { 48.dp.roundToPx() }
    val reserveBottomPx = with(density) { 64.dp.roundToPx() }
    var pendingLocator by remember { mutableStateOf<TextLocator?>(null) }
    var selectionAnchor by remember { mutableStateOf<SelectionAnchor?>(null) }
    /** Expand note field inside the floating selection bubble. */
    var selectionNoteOpen by remember { mutableStateOf(false) }
    /** Non-null fragment id queued for WebView jump; token forces re-apply. */
    var jumpFragment by remember { mutableStateOf<String?>(null) }
    var jumpToken by remember { mutableIntStateOf(0) }
    /** Bookmark / scrubber / footnote Back → BooksReader.goPage. */
    var goPageIndex by remember { mutableStateOf<Int?>(null) }
    var goPageToken by remember { mutableIntStateOf(0) }
    /** Highlights list / inbox → BooksReader.jumpToHighlight. */
    var jumpHighlightId by remember { mutableStateOf<String?>(null) }
    var jumpHighlightToken by remember { mutableIntStateOf(0) }
    var bookmarkCaptureToken by remember { mutableIntStateOf(0) }
    var pendingBookmarkLabel by remember { mutableStateOf<String?>(null) }
    var pendingBookmarkPage by remember { mutableStateOf<Int?>(null) }
    var bookmarkSavedFlash by remember { mutableStateOf(false) }
    var highlightSavedFlash by remember { mutableStateOf<String?>(null) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    var lastScrubPage by remember { mutableStateOf<Int?>(null) }
    val returnStack = remember { ReaderReturnStack() }
    var commentDraft by remember { mutableStateOf("") }
    val settings = vm.settings()
    var selectedColor by remember {
        mutableStateOf(HighlightColors.normalize(settings.lastHighlightColor))
    }
    var underline by remember { mutableStateOf(settings.lastHighlightUnderline) }
    /** When re-selecting an existing highlight, chip/save updates that row. */
    var editingHighlightId by remember { mutableStateOf<String?>(null) }
    /**
     * iBooks-style note sheet opened by tapping a mark / note bubble
     * (not text selection). Id of the highlight being edited.
     */
    var noteSheetId by remember { mutableStateOf<String?>(null) }
    /** Two-step delete chooser on the note card (note-only vs highlight+note). */
    var noteDeleteChooser by remember { mutableStateOf(false) }
    /**
     * After first color on a new selection, ignore WebView selection-cleared
     * briefly so the bubble stays open for recolor (P0-3).
     */
    var ignoreSelectionClearUntil by remember { mutableLongStateOf(0L) }
    /**
     * Ignore center-tap dismiss for a beat after selection appears — ghost click
     * after long-press must not clearSelection() the brand-new range.
     */
    var ignoreCenterDismissUntil by remember { mutableLongStateOf(0L) }
    var clearSelectionToken by remember { mutableIntStateOf(0) }
    var commitSelectionToken by remember { mutableIntStateOf(0) }
    var commitSelectionColor by remember { mutableStateOf("yellow") }
    var commitSelectionUnderline by remember { mutableStateOf(false) }
    var promotePendingToken by remember { mutableIntStateOf(0) }
    var promotePendingId by remember { mutableStateOf<String?>(null) }
    var promotePendingColor by remember { mutableStateOf("yellow") }
    var promotePendingUnderline by remember { mutableStateOf(false) }
    var promotePendingHasNote by remember { mutableStateOf(false) }
    var showAa by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var tocLayout by remember { mutableStateOf<TocPages.TocLayout?>(null) }
    var tocMeasuredPages by remember { mutableStateOf(IntArray(0)) }
    var tocMeasureToken by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val appDark = LocalBookZDarkTheme.current
    var theme by remember { mutableStateOf(settings.readerTheme) }
    val cssTheme = resolveReaderCssTheme(theme, appDark)
    ReaderWindowChrome(cssTheme = cssTheme, appDark = appDark)
    var fontScale by remember { mutableFloatStateOf(settings.fontScale) }
    var lineHeight by remember { mutableFloatStateOf(settings.lineHeight) }
    var fontFamily by remember { mutableStateOf(settings.fontFamily) }
    var scrollMode by remember { mutableStateOf(settings.scrollMode) }
    val highlights by vm.highlightsFlow(bookId).collectAsState(initial = emptyList())
    val bookmarks by vm.bookmarksFlow(bookId).collectAsState(initial = emptyList())
    var sessionStart by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pagesTurned by remember { mutableIntStateOf(0) }

    fun chapterTitleFor(m: BookPackageMeta, index: Int): String? =
        m.toc.firstOrNull { it.spineIndex == index }?.title
            ?: m.toc.lastOrNull { it.spineIndex <= index }?.title

    fun persistProgress(m: BookPackageMeta, spine: Int, page: ReaderPageInfo) {
        val pct = Pagination.bookProgressPercent(spine, m.spine.size, page.pageIndex, page.pageCount)
        scope.launch {
            // Keep pageIndex so remount (★ list → back) restores the in-chapter page.
            vm.saveProgress(
                bookId,
                TextLocator(
                    spineIndex = spine,
                    startOffset = 0,
                    endOffset = 0,
                    textQuote = "",
                    pageIndex = page.pageIndex.coerceAtLeast(0),
                ),
                pct,
            )
        }
    }

    fun turnChapter(m: BookPackageMeta, next: Boolean) {
        val max = m.spine.lastIndex
        val target = if (next) (spineIndex + 1).coerceAtMost(max) else (spineIndex - 1).coerceAtLeast(0)
        if (target == spineIndex) return
        spineIndex = target
        pageInfo = ReaderPageInfo(0, 1, 0f)
        pagesTurned += 1
        persistProgress(m, target, pageInfo)
    }

    fun restoreReturnFrame(frame: ReaderReturnFrame, m: BookPackageMeta) {
        android.util.Log.i(
            "BookZLink",
            "restore ← spine=${frame.spineIndex} page=${frame.pageIndex} frag=${frame.fragment}",
        )
        val frag = frame.fragment?.takeIf { it.isNotBlank() }
        if (frame.spineIndex != spineIndex) {
            spineIndex = frame.spineIndex.coerceIn(0, m.spine.lastIndex)
            pageInfo = ReaderPageInfo(frame.pageIndex.coerceAtLeast(0), 1, 0f)
            pagesTurned += 1
            persistProgress(m, spineIndex, pageInfo)
        }
        if (frag != null) {
            jumpFragment = frag
            jumpToken += 1
            goPageIndex = null
        } else {
            jumpFragment = null
            goPageIndex = frame.pageIndex.coerceAtLeast(0)
            goPageToken += 1
        }
    }

    fun handleReaderBack(m: BookPackageMeta?): Boolean {
        val frame = returnStack.pop() ?: return false
        if (m != null) restoreReturnFrame(frame, m)
        return true
    }

    fun openInternalLink(m: BookPackageMeta, packagePath: String, href: String) {
        val target = ReaderLinkResolver.resolve(
            href = href,
            currentSpineIndex = spineIndex,
            packageDir = File(packagePath),
            spineSize = m.spine.size,
        ) ?: return
        android.util.Log.i(
            "BookZLink",
            "href=$href → spine=${target.spineIndex} frag=${target.fragment}",
        )
        val moving =
            target.spineIndex != spineIndex ||
                !target.fragment.isNullOrBlank()
        if (moving) {
            returnStack.push(
                ReaderReturnFrame(
                    spineIndex = spineIndex,
                    pageIndex = pageInfo.pageIndex,
                    fragment = null,
                ),
            )
        }
        if (target.spineIndex != spineIndex) {
            spineIndex = target.spineIndex
            pageInfo = ReaderPageInfo(0, 1, 0f)
            pagesTurned += 1
            persistProgress(m, target.spineIndex, pageInfo)
        }
        jumpFragment = target.fragment
        jumpToken += 1
        goPageIndex = null
    }

    LaunchedEffect(bookId) {
        error = null
        runCatching {
            vm.openBook(bookId)
            val b = vm.getBook(bookId) ?: error("Книга не найдена")
            book = b
            val m = BookPackageMeta.load(File(b.packagePath))
            require(m.spine.isNotEmpty()) { "Пустой spine" }
            meta = m
            val jump = vm.consumePendingReaderJump()
            val hlJumpId = vm.consumePendingJumpHighlightId()
            if (jump != null) {
                val spine = jump.spineIndex.coerceIn(0, m.spine.lastIndex)
                spineIndex = spine
                pageInfo = ReaderPageInfo(0, 1, 0f)
                if (b.format == BookFormat.PDF.name) {
                    // PDF: spine index is the page.
                    spineIndex = jump.resolvedPageIndex().coerceIn(0, m.spine.lastIndex)
                } else if (!hlJumpId.isNullOrBlank()) {
                    // Land on the mark — not page 0 (highlight locators often lack pageIndex).
                    jumpHighlightId = hlJumpId
                    jumpHighlightToken += 1
                    goPageIndex = null
                } else if (vm.readerBookmarkJumpJson.value.isNullOrBlank()) {
                    goPageIndex = jump.resolvedPageIndex()
                    goPageToken += 1
                } else {
                    // Sentence landing uses jumpToBookmark; goPage would snap back to the page top.
                    goPageIndex = null
                }
            } else {
                val loc = TextLocator.parse(b.progressLocator)
                spineIndex = loc?.spineIndex?.coerceIn(0, m.spine.lastIndex) ?: 0
                val restorePage = loc?.pageIndex?.coerceAtLeast(0) ?: 0
                pageInfo = ReaderPageInfo(restorePage, 1, 0f)
                if (restorePage > 0) {
                    goPageIndex = restorePage
                    goPageToken += 1
                } else {
                    goPageIndex = null
                }
            }
            sessionStart = System.currentTimeMillis()
            pagesTurned = 0
            returnStack.clear()
            jumpFragment = null
        }.onFailure {
            error = it.message ?: "Не удалось открыть"
        }
    }

    // Chapter reload kills WebView selection; drop any orphaned floating bubble.
    LaunchedEffect(spineIndex) {
        pendingLocator = null
        selectionAnchor = null
        selectionNoteOpen = false
        noteSheetId = null
        noteDeleteChooser = false
        editingHighlightId = null
        commentDraft = ""
        ignoreSelectionClearUntil = 0L
    }

    // ★ list tap while this screen stayed composed under nav.
    LaunchedEffect(bookId) {
        vm.highlightJumpEvents.collect { (loc, hlId) ->
            val m = meta ?: return@collect
            val spine = loc.spineIndex.coerceIn(0, m.spine.lastIndex)
            if (spine != spineIndex) {
                spineIndex = spine
                pageInfo = ReaderPageInfo(0, 1, 0f)
            }
            jumpHighlightId = hlId
            jumpHighlightToken += 1
            goPageIndex = null
            // Consume one-shot slots so remount open path does not double-jump.
            vm.consumePendingReaderJump()
            vm.consumePendingJumpHighlightId()
        }
    }

    LaunchedEffect(bookmarkSavedFlash) {
        if (bookmarkSavedFlash) {
            delay(1600)
            bookmarkSavedFlash = false
        }
    }
    val statusMsg by vm.statusMessage.collectAsState()
    LaunchedEffect(statusMsg) {
        val msg = statusMsg ?: return@LaunchedEffect
        if (
            msg.contains("Выделение", ignoreCase = false) ||
            msg.contains("выделение") ||
            msg.contains("Заметка", ignoreCase = false) ||
            msg.contains("заметка")
        ) {
            highlightSavedFlash = msg
            delay(1600)
            if (highlightSavedFlash == msg) highlightSavedFlash = null
        }
    }

    LaunchedEffect(highlightSavedFlash) {
        val flash = highlightSavedFlash ?: return@LaunchedEffect
        delay(1600)
        if (highlightSavedFlash == flash) highlightSavedFlash = null
    }

    /** If WebView snippet capture stalls, still persist spine+page with the page label. */
    LaunchedEffect(bookmarkCaptureToken) {
        if (bookmarkCaptureToken == 0) return@LaunchedEffect
        delay(900)
        val label = pendingBookmarkLabel ?: return@LaunchedEffect
        val page = pendingBookmarkPage ?: pageInfo.pageIndex
        val loc = TextBookmark.locator(spineIndex, page)
        vm.addBookmark(
            bookId = bookId,
            locator = loc,
            label = TextBookmark.label(label, scrollMode),
            snippetText = chapterTitleFor(meta ?: return@LaunchedEffect, spineIndex),
        )
        pendingBookmarkLabel = null
        pendingBookmarkPage = null
        bookmarkSavedFlash = true
    }

    BackHandler(enabled = true) {
        if (!handleReaderBack(meta)) onBack()
    }

    DisposableEffect(bookId) {
        onDispose {
            val end = System.currentTimeMillis()
            vm.recordSession(bookId, sessionStart, end, pagesTurned.coerceAtLeast(0), format = "TEXT")
        }
    }

    if (error != null) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Не удалось открыть", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onBack) { Text("Назад") }
        }
        return
    }

    val b = book
    val m = meta
    if (b == null || m == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("…") }
        return
    }

    val isPdfBook = b.format == BookFormat.PDF.name
    LaunchedEffect(b.packagePath, m.spine, m.toc, fontScale, isPdfBook) {
        val layout = withContext(Dispatchers.IO) {
            TocPages.buildLayout(
                packageDir = File(b.packagePath),
                spine = m.spine,
                toc = m.toc,
                fontScale = fontScale,
                pdf = isPdfBook,
            )
        }
        tocLayout = layout
    }
    val displayChapterCounts = remember(chapterPageCounts, spineIndex, pageInfo.pageCount) {
        if (chapterPageCounts.isEmpty()) {
            chapterPageCounts
        } else if (pageInfo.pageCount > 1) {
            BookPageIndex.withChapterCount(chapterPageCounts, spineIndex, pageInfo.pageCount)
        } else {
            chapterPageCounts
        }
    }
    // Same per-spine counts as the whole-book footer, so TOC start pages match стр. N/total.
    val tocSpinePageCounts = remember(displayChapterCounts, tocLayout, m.spine.size, pageInfo.pageCount, spineIndex) {
        val layout = tocLayout
        when {
            displayChapterCounts.size == m.spine.size -> displayChapterCounts
            layout != null && layout.spinePageCounts.isNotEmpty() -> {
                TocPages.withMeasured(
                    layout.spinePageCounts,
                    spineIndex,
                    pageInfo.pageCount,
                )
            }
            else -> IntArray(0)
        }
    }
    val tocStartPages = remember(m.toc, tocLayout, tocSpinePageCounts, tocMeasuredPages, spineIndex) {
        val layout = tocLayout
        if (layout == null || tocSpinePageCounts.isEmpty()) {
            IntArray(0)
        } else {
            val estimated = TocPages.startPages(m.toc, tocSpinePageCounts, layout.anchors)
            TocPages.overlayMeasuredHeadingPages(
                toc = m.toc,
                spinePageCounts = tocSpinePageCounts,
                estimatedStarts = estimated,
                spineIndex = spineIndex,
                measuredInSpine = tocMeasuredPages,
            )
        }
    }
    val tocFragments = remember(m.toc, spineIndex) {
        m.toc.map { entry ->
            if (entry.spineIndex == spineIndex) entry.fragment.orEmpty() else ""
        }
    }
    LaunchedEffect(pageInfo.pageCount, spineIndex, fontScale, lineHeight, cssTheme, scrollMode, readerSize) {
        tocMeasuredPages = IntArray(0)
        if (pageInfo.pageCount <= 1 || scrollMode) return@LaunchedEffect
        delay(80)
        tocMeasureToken += 1
        delay(450)
        tocMeasureToken += 1
    }
    val currentTocIndex = run {
        if (tocStartPages.isNotEmpty() && tocSpinePageCounts.isNotEmpty()) {
            TocPages.currentIndexByPage(
                tocStartPages,
                Pagination.wholeBookPageNumber(
                    tocSpinePageCounts,
                    spineIndex,
                    pageInfo.pageIndex,
                ),
            )
        } else {
            TocPages.currentIndex(m.toc, spineIndex)
        }
    }
    val chapterTitle = if (currentTocIndex >= 0) {
        m.toc.getOrNull(currentTocIndex)?.title
    } else if (tocStartPages.isEmpty()) {
        chapterTitleFor(m, spineIndex)
    } else {
        null
    }
    val tocListState = rememberLazyListState()
    LaunchedEffect(showToc) {
        if (showToc && currentTocIndex >= 0) {
            tocListState.scrollToItem(currentTocIndex)
        }
        if (showToc && pageInfo.pageCount > 1 && !scrollMode) {
            tocMeasureToken += 1
        }
    }
    val pageLabel = if (!scrollMode && !isPdfBook && displayChapterCounts.size == m.spine.size) {
        Pagination.formatWholeBookPageLabel(
            bookPageNumber = Pagination.wholeBookPageNumber(
                displayChapterCounts,
                spineIndex,
                pageInfo.pageIndex,
            ),
            bookPageCount = Pagination.wholeBookPageCount(displayChapterCounts),
            spineIndex = spineIndex,
            spineSize = m.spine.size,
            chapterTitle = chapterTitle,
            scrollMode = false,
        )
    } else {
        Pagination.formatPageLabel(
            pageIndex = pageInfo.pageIndex,
            pageCount = pageInfo.pageCount,
            spineIndex = spineIndex,
            spineSize = m.spine.size,
            chapterTitle = chapterTitle,
            scrollMode = scrollMode,
        )
    }
    val pageCountLabel = if (!scrollMode && !isPdfBook && displayChapterCounts.size == m.spine.size) {
        Pagination.formatWholeBookPageLabel(
            bookPageNumber = Pagination.wholeBookPageNumber(
                displayChapterCounts,
                spineIndex,
                pageInfo.pageIndex,
            ),
            bookPageCount = Pagination.wholeBookPageCount(displayChapterCounts),
            spineIndex = spineIndex,
            spineSize = m.spine.size,
            chapterTitle = null,
            scrollMode = false,
        )
    } else {
        Pagination.formatPageLabel(
            pageIndex = pageInfo.pageIndex,
            pageCount = pageInfo.pageCount,
            spineIndex = spineIndex,
            spineSize = m.spine.size,
            chapterTitle = null,
            scrollMode = scrollMode,
        )
    }
    val readerFg = Color(
        android.graphics.Color.parseColor(
            app.books.reader.themeColors(cssTheme).fg,
        ),
    )
    fun seekReaderPage(page: Int, pdf: Boolean, metaNow: BookPackageMeta) {
        val maxPage = (pageInfo.pageCount - 1).coerceAtLeast(0)
        val target = page.coerceIn(0, maxPage)
        if (lastScrubPage == target) return
        lastScrubPage = target
        android.util.Log.i("BookZSeek", "scrub → page=$target (of ${pageInfo.pageCount}) pdf=$pdf")
        if (pdf) {
            if (target != spineIndex) {
                spineIndex = target
                pagesTurned += 1
                val info = ReaderPageInfo(
                    pageIndex = target,
                    pageCount = metaNow.spine.size.coerceAtLeast(1),
                    chapterPercent = if (maxPage == 0) {
                        0f
                    } else {
                        target.toFloat() / maxPage * 100f
                    },
                )
                pageInfo = info
                persistProgress(metaNow, target, info)
            }
        } else {
            goPageIndex = target
            goPageToken += 1
        }
    }

    val pageLayoutKey = BookPageLayoutKey(
        fontScale = fontScale,
        lineHeight = lineHeight,
        fontFamily = fontFamily,
        theme = cssTheme,
        widthPx = readerSize.width,
        heightPx = readerSize.height,
        chromeTopPx = reserveTopPx,
        chromeBottomPx = reserveBottomPx,
    )

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { readerSize = it.size }
            .background(
                Color(
                    android.graphics.Color.parseColor(
                        app.books.reader.themeColors(cssTheme).bg,
                    ),
                ),
            ),
    ) {
        val isPdf = isPdfBook
        val pdfFile = if (isPdf) resolvePdfFile(b.packagePath) else null
        if (isPdf && pdfFile != null) {
            PdfReaderView(
                pdfFile = pdfFile,
                pageIndex = spineIndex,
                pageCount = m.spine.size,
                modifier = Modifier.fillMaxSize(),
                onCenterTap = { toggleChrome() },
                onPageTurn = { next -> turnChapter(m, next) },
                onPageInfo = { info ->
                    // PDF: spineIndex == page index
                    if (info.pageIndex != spineIndex) {
                        spineIndex = info.pageIndex
                        pagesTurned += 1
                    }
                    pageInfo = info
                    persistProgress(m, spineIndex, info)
                },
            )
        } else {
            BookPageIndexer(
                packagePath = b.packagePath,
                spine = m.spine,
                layoutKey = pageLayoutKey,
                enabled = !scrollMode,
                currentSpine = spineIndex,
                liveChapterPageCount = pageInfo.pageCount,
                livePageIndex = pageInfo.pageIndex,
                onCounts = { counts, _ ->
                    chapterPageCounts = counts
                },
            )
            ReaderWebView(
                packagePath = b.packagePath,
                spineIndex = spineIndex,
                theme = cssTheme,
                fontScale = fontScale,
                lineHeight = lineHeight,
                fontFamily = fontFamily,
                scrollMode = scrollMode,
                highlights = highlights,
                chromeTopPx = reserveTopPx,
                chromeBottomPx = reserveBottomPx,
                jumpFragment = jumpFragment,
                jumpToken = jumpToken,
                goPageIndex = goPageIndex,
                goPageToken = goPageToken,
                jumpHighlightId = jumpHighlightId,
                jumpHighlightToken = jumpHighlightToken,
                tocFragments = tocFragments,
                tocMeasureToken = tocMeasureToken,
                onTocHeadingPages = { pages ->
                    if (pages.size == m.toc.size) tocMeasuredPages = pages
                },
                bookmarkCaptureToken = bookmarkCaptureToken,
                clearSelectionToken = clearSelectionToken,
                commitSelectionToken = commitSelectionToken,
                commitSelectionColor = commitSelectionColor,
                commitSelectionUnderline = commitSelectionUnderline,
                promotePendingToken = promotePendingToken,
                promotePendingId = promotePendingId,
                promotePendingColor = promotePendingColor,
                promotePendingUnderline = promotePendingUnderline,
                promotePendingHasNote = promotePendingHasNote,
                readingPageIndex = pageInfo.pageIndex,
                jumpBookmarkJson = vm.readerBookmarkJumpJson.collectAsState().value,
                jumpBookmarkToken = vm.readerBookmarkJumpJson.collectAsState().value?.hashCode() ?: 0,
                modifier = Modifier.fillMaxSize(),
                onCenterTap = {
                    // Tap-away: dismiss floating bubble / note card before chrome toggle.
                    // Skip briefly after selection settles — long-press lift can still
                    // deliver a ghost onTap that would clearSelection() the new range.
                    if (System.currentTimeMillis() < ignoreCenterDismissUntil) {
                        return@ReaderWebView
                    }
                    if (pendingLocator != null || noteSheetId != null || editingHighlightId != null) {
                        pendingLocator = null
                        selectionAnchor = null
                        selectionNoteOpen = false
                        noteSheetId = null
                        noteDeleteChooser = false
                        commentDraft = ""
                        editingHighlightId = null
                        ignoreSelectionClearUntil = 0L
                        clearSelectionToken += 1
                    } else {
                        toggleChrome()
                    }
                },
                onChapterTurn = { next -> turnChapter(m, next) },
                onPageInfo = { info ->
                    if (info.pageIndex != pageInfo.pageIndex) {
                        android.util.Log.i(
                            "BookZPage",
                            "onPageInfo ${pageInfo.pageIndex}->${info.pageIndex}/${info.pageCount}",
                        )
                        pagesTurned += 1
                        // F3/S15: after color tap the bubble stays in mark-edit mode;
                        // a page turn must dismiss it (unless a note draft is open).
                        val holdNoteDraft =
                            (selectionNoteOpen || noteSheetId != null) &&
                                commentDraft.isNotBlank()
                        if (!holdNoteDraft) {
                            pendingLocator = null
                            selectionAnchor = null
                            selectionNoteOpen = false
                            noteSheetId = null
                            noteDeleteChooser = false
                            editingHighlightId = null
                            commentDraft = ""
                            ignoreSelectionClearUntil = 0L
                        }
                    }
                    pageInfo = info
                    persistProgress(m, spineIndex, info)
                },
                onSelection = { loc, anchor ->
                    if (loc == null) {
                        // Selection collapsed (tap away / page turn / focus steal).
                        // During post-color recolor or note-editor open, keep the bubble.
                        if (System.currentTimeMillis() < ignoreSelectionClearUntil) {
                            return@ReaderWebView
                        }
                        // Note field / mark-bound sheet: TextField focus clears WebView
                        // selection — do NOT dismiss pendingLocator until noteSheetId is set,
                        // and never wipe the note editor on accidental clear.
                        if (selectionNoteOpen || noteSheetId != null) {
                            if (noteSheetId != null) {
                                pendingLocator = null
                                selectionAnchor = null
                            }
                            return@ReaderWebView
                        }
                        pendingLocator = null
                        selectionAnchor = null
                        selectionNoteOpen = false
                        noteDeleteChooser = false
                        editingHighlightId = null
                        commentDraft = ""
                        return@ReaderWebView
                    }
                    // New live selection replaces mark/note sheet only when not editing a note.
                    if (selectionNoteOpen && noteSheetId != null) {
                        return@ReaderWebView
                    }
                    noteSheetId = null
                    noteDeleteChooser = false
                    // Grace for IME-hide / ghost-click / ActionMode races after long-press.
                    ignoreSelectionClearUntil = System.currentTimeMillis() + 700L
                    ignoreCenterDismissUntil = System.currentTimeMillis() + 800L
                    pendingLocator = loc
                    selectionAnchor = anchor
                    selectionNoteOpen = false
                    // Keep chrome off so the bottom scrubber does not cover the selection.
                    chrome = false
                    val match = HighlightColors.findMatching(highlights, loc)
                    editingHighlightId = match?.id
                    if (match != null) {
                        selectedColor = HighlightColors.normalize(match.color)
                        underline = match.underline
                        commentDraft = match.comment.orEmpty()
                    } else {
                        commentDraft = ""
                    }
                    // Selection UI is colors-only until the user opens the note field —
                    // never leave IME up over the reader.
                },
                onHighlightTap = { id ->
                    val h = highlights.find { it.id == id } ?: return@ReaderWebView
                    pendingLocator = null
                    selectionAnchor = null
                    selectionNoteOpen = false
                    noteDeleteChooser = false
                    ignoreSelectionClearUntil = 0L
                    ignoreCenterDismissUntil = System.currentTimeMillis() + 450L
                    // P1-6: same sheet id; note card only when hasNote (see showNoteCard).
                    noteSheetId = h.id
                    editingHighlightId = h.id
                    selectedColor = HighlightColors.normalize(h.color)
                    underline = h.underline
                    commentDraft = h.comment.orEmpty()
                    chrome = false
                },
                onScrollPercent = { pct ->
                    if (scrollMode) {
                        scope.launch {
                            val bookPct = Pagination.bookProgressPercent(
                                spineIndex,
                                m.spine.size,
                                0,
                                1,
                            ).coerceAtLeast(pct / m.spine.size)
                            vm.saveProgress(
                                bookId,
                                TextLocator(
                                    spineIndex = spineIndex,
                                    startOffset = 0,
                                    endOffset = 0,
                                    textQuote = "",
                                    pageIndex = pageInfo.pageIndex.coerceAtLeast(0),
                                ),
                                bookPct,
                            )
                        }
                    }
                },
                onInternalLink = { href -> openInternalLink(m, b.packagePath, href) },
                onJumpHighlightConsumed = {
                    jumpHighlightId = null
                },
                onJumpFragmentConsumed = {
                    jumpFragment = null
                },
                onJumpBookmarkConsumed = {
                    vm.consumeBookmarkJumpJson()
                },
                onBookmarkSnippet = { snippet ->
                    val label = pendingBookmarkLabel ?: return@ReaderWebView
                    val page = pendingBookmarkPage ?: pageInfo.pageIndex
                    val loc = TextBookmark.locator(spineIndex, page, snippet)
                    vm.addBookmark(
                        bookId = bookId,
                        locator = loc,
                        label = TextBookmark.label(label, scrollMode),
                        snippetText = snippet.ifBlank { null },
                    )
                    pendingBookmarkLabel = null
                    pendingBookmarkPage = null
                    bookmarkSavedFlash = true
                },
                onBookmarkAnchor = { snippet, start, end ->
                    val label = pendingBookmarkLabel ?: return@ReaderWebView
                    val page = pendingBookmarkPage ?: pageInfo.pageIndex
                    val loc = TextBookmark.locator(
                        spineIndex,
                        page,
                        snippet,
                        startOffset = start,
                        endOffset = end,
                    )
                    vm.addBookmark(
                        bookId = bookId,
                        locator = loc,
                        label = TextBookmark.label(label, scrollMode),
                        snippetText = snippet.ifBlank { null },
                    )
                    pendingBookmarkLabel = null
                    pendingBookmarkPage = null
                    bookmarkSavedFlash = true
                },
            )
        }

        ReaderChromeOverlays(
            chrome = chrome,
            title = b.title,
            authors = b.authors,
            chapterTitle = chapterTitle,
            pageCountLabel = pageCountLabel,
            readerFg = readerFg,
            cssTheme = cssTheme,
            progressPercent = b.progressPercent,
            scrollMode = scrollMode,
            pageIndex = pageInfo.pageIndex,
            pageCount = pageInfo.pageCount,
            bookmarkSavedFlash = bookmarkSavedFlash,
            bookmarkActive = bookmarkSavedFlash || bookmarks.any { bm ->
                val loc = TextLocator.parse(bm.locator) ?: return@any false
                loc.spineIndex == spineIndex &&
                    loc.resolvedPageIndex() == pageInfo.pageIndex
            },
            highlightSavedFlash = highlightSavedFlash,
            scrubbing = scrubbing,
            scrubValue = scrubValue,
            onBack = {
                if (!handleReaderBack(m)) onBack()
            },
            onToc = { showToc = true },
            onHighlights = onHighlights,
            onAa = { showAa = true },
            onBookmark = {
                val label = TextBookmark.label(pageLabel, scrollMode)
                if (isPdfBook) {
                    val loc = TextBookmark.locator(spineIndex, spineIndex)
                    vm.addBookmark(
                        bookId = bookId,
                        locator = loc,
                        label = label,
                        snippetText = chapterTitle,
                    )
                    bookmarkSavedFlash = true
                } else {
                    pendingBookmarkLabel = label
                    pendingBookmarkPage = pageInfo.pageIndex
                    bookmarkCaptureToken += 1
                }
            },
            onScrub = { value ->
                scrubbing = true
                scrubValue = value
                seekReaderPage(Pagination.scrubberPageIndex(value, pageInfo.pageCount), isPdfBook, m)
            },
            onScrubFinished = {
                seekReaderPage(Pagination.scrubberPageIndex(scrubValue, pageInfo.pageCount), isPdfBook, m)
                scrubbing = false
                lastScrubPage = null
            },
        )

        run {
            val noteEntity = noteSheetId?.let { id -> highlights.find { it.id == id } }
            val loc = pendingLocator
            val showBubble = loc != null || noteEntity != null
            if (!showBubble) return@run
            val fromMarkTap = noteEntity != null && loc == null
            // P1-6: note card only when the mark already has a note.
            val showNoteCard = fromMarkTap && !noteEntity!!.comment.isNullOrBlank()
            val context = LocalContext.current
            val density = LocalDensity.current
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            val hostView = LocalView.current
            // Armed only by a pointer-down on the note field — blocks autofocus IME.
            var noteImeAllowed by remember(showNoteCard, selectionNoteOpen, noteSheetId) {
                mutableStateOf(false)
            }
            fun suppressSelectionIme() {
                noteImeAllowed = false
                // Do NOT clearFocus() — that collapses the WebView word selection
                // right after long-press (selectionchange → bubble → clearFocus → gone).
                keyboardController?.hide()
                val imm = context.getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(hostView.windowToken, InputMethodManager.HIDE_NOT_ALWAYS)
            }
            // Hide IME once when a selection bubble appears — not on every offset change
            // (that + adjustResize was unwrapPager'ing the live Range).
            LaunchedEffect(loc != null, selectionNoteOpen, showNoteCard) {
                if (loc != null && !selectionNoteOpen && !showNoteCard) {
                    suppressSelectionIme()
                }
            }
            // Note field may enter composition without a user tap — kill autofocus/IME.
            // Do NOT clearFocus(force) here: that blurs the WebView and drops the selection
            // before commitSelectionHighlight can paint _pending.
            LaunchedEffect(selectionNoteOpen, showNoteCard) {
                if (selectionNoteOpen || showNoteCard) {
                    noteImeAllowed = false
                    keyboardController?.hide()
                }
            }
            val pillBg = Color(0xFF2C2C2E)
            val onPill = Color(0xFFF2F2F7)
            val iconTint = if (showNoteCard) MaterialTheme.colorScheme.onSurface else onPill
            val selectedRing = if (showNoteCard) MaterialTheme.colorScheme.onSurface else Color.White
            val idleRing = if (showNoteCard) {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            } else {
                Color.White.copy(alpha = 0.25f)
            }
            var bubbleSize by remember { mutableStateOf(IntSize.Zero) }

            fun dismissSelectionUi() {
                pendingLocator = null
                selectionAnchor = null
                selectionNoteOpen = false
                noteSheetId = null
                noteDeleteChooser = false
                commentDraft = ""
                editingHighlightId = null
                ignoreSelectionClearUntil = 0L
            }

            fun copySelectionQuote() {
                val quote = loc?.textQuote?.takeIf { it.isNotBlank() }
                    ?: noteEntity?.textQuote?.takeIf { it.isNotBlank() }
                    ?: return
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("BookZ", quote))
                highlightSavedFlash = "Скопировано"
            }

            fun shareSelectionQuote() {
                val quote = loc?.textQuote?.takeIf { it.isNotBlank() }
                    ?: noteEntity?.textQuote?.takeIf { it.isNotBlank() }
                    ?: return
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, quote)
                }
                context.startActivity(Intent.createChooser(send, null))
            }

            fun persistAppearance(color: String, asUnderline: Boolean) {
                selectedColor = color
                underline = asUnderline
                settings.lastHighlightColor = color
                settings.lastHighlightUnderline = asUnderline
                val editId = editingHighlightId ?: noteEntity?.id
                // Edit path: keepOpen so recolor does not fight dismiss (P0-3).
                if (editId != null) {
                    vm.updateHighlightAppearance(editId, color, asUnderline)
                    highlightSavedFlash = HighlightColors.labelRu(color)
                    return
                }
                if (loc == null) return
                // Create path: paint immediately, keep bubble for recolor / tap-away.
                commitSelectionColor = color
                commitSelectionUnderline = asUnderline
                commitSelectionToken += 1
                ignoreSelectionClearUntil = System.currentTimeMillis() + 600L
                val createLoc = loc.copy(pageIndex = pageInfo.pageIndex.coerceAtLeast(0))
                vm.addHighlight(
                    bookId,
                    color,
                    asUnderline,
                    createLoc,
                    commentDraft.ifBlank { null },
                ) { entity ->
                    editingHighlightId = entity.id
                    noteSheetId = entity.id
                    pendingLocator = null
                    promotePendingId = entity.id
                    promotePendingColor = color
                    promotePendingUnderline = asUnderline
                    promotePendingHasNote = !entity.comment.isNullOrBlank()
                    promotePendingToken += 1
                    highlightSavedFlash = "Выделение сохранено"
                    ignoreSelectionClearUntil = System.currentTimeMillis() + 400L
                }
            }

            /**
             * Apple-style: bind note to a mark. Commit highlight first if needed,
             * then open the note field — never clearSelection / dismiss on open.
             * TextField focus will collapse WebView selection; UI stays via noteSheetId.
             */
            fun openNoteEditor() {
                if (selectionNoteOpen) {
                    selectionNoteOpen = false
                    return
                }
                selectionNoteOpen = true
                val holdUntil = System.currentTimeMillis() + 1_200L
                ignoreSelectionClearUntil = holdUntil
                ignoreCenterDismissUntil = holdUntil
                val existingId = editingHighlightId ?: noteEntity?.id
                if (existingId != null) {
                    noteSheetId = existingId
                    return
                }
                val createLoc = (loc ?: return).copy(
                    pageIndex = pageInfo.pageIndex.coerceAtLeast(0),
                )
                commitSelectionColor = selectedColor
                commitSelectionUnderline = underline
                commitSelectionToken += 1
                settings.lastHighlightColor = selectedColor
                settings.lastHighlightUnderline = underline
                vm.addHighlight(
                    bookId,
                    selectedColor,
                    underline,
                    createLoc,
                    null,
                ) { entity ->
                    editingHighlightId = entity.id
                    noteSheetId = entity.id
                    pendingLocator = null
                    promotePendingId = entity.id
                    promotePendingColor = selectedColor
                    promotePendingUnderline = underline
                    promotePendingHasNote = false
                    promotePendingToken += 1
                    ignoreSelectionClearUntil = System.currentTimeMillis() + 400L
                }
            }

            fun saveNoteAndClose() {
                val editId = editingHighlightId ?: noteEntity?.id
                if (editId != null) {
                    vm.updateHighlightAppearance(
                        editId,
                        selectedColor,
                        underline,
                        commentDraft.ifBlank { null },
                        updateComment = true,
                    )
                    highlightSavedFlash =
                        if (commentDraft.isBlank()) "Выделение обновлено"
                        else "Заметка сохранена"
                } else if (loc != null) {
                    commitSelectionColor = selectedColor
                    commitSelectionUnderline = underline
                    commitSelectionToken += 1
                    val noteLoc = loc.copy(pageIndex = pageInfo.pageIndex.coerceAtLeast(0))
                    vm.addHighlight(
                        bookId,
                        selectedColor,
                        underline,
                        noteLoc,
                        commentDraft.ifBlank { null },
                    ) { entity ->
                        promotePendingId = entity.id
                        promotePendingColor = selectedColor
                        promotePendingUnderline = underline
                        promotePendingHasNote = !entity.comment.isNullOrBlank()
                        promotePendingToken += 1
                    }
                    highlightSavedFlash =
                        if (commentDraft.isBlank()) null else "Заметка сохранена"
                }
                settings.lastHighlightColor = selectedColor
                settings.lastHighlightUnderline = underline
                clearSelectionToken += 1
                dismissSelectionUi()
            }

            BoxWithConstraints(Modifier.fillMaxSize()) {
                val maxWpx = with(density) { maxWidth.toPx() }
                val maxHpx = with(density) { maxHeight.toPx() }
                // Bridge already multiplies getBoundingClientRect by devicePixelRatio → view px.
                val noteOpen = showNoteCard || selectionNoteOpen
                // F2/S12b: dock note card above IME — floating Y from selection rect
                // leaves field+Save under the keyboard when the word is near the bottom.
                val dockNoteAboveIme = noteOpen
                val bubbleMaxWidth = if (showNoteCard) 320.dp else 300.dp
                val padPx = with(density) { 12.dp.toPx() }
                val gapPx = with(density) { 12.dp.toPx() }
                val caretH = with(density) { 8.dp.toPx() }
                val approxH = with(density) {
                    (when {
                        noteOpen -> 220.dp
                        else -> 48.dp
                    }).toPx()
                }
                val approxW = with(density) { bubbleMaxWidth.toPx() }.coerceAtMost(maxWpx - padPx * 2)
                val measuredH = if (bubbleSize.height > 0) bubbleSize.height.toFloat() else approxH
                val measuredW = if (bubbleSize.width > 0) bubbleSize.width.toFloat() else approxW
                val anchor = selectionAnchor
                val midX = anchor?.midX?.takeIf { it.isFinite() } ?: (maxWpx / 2f)
                val anchorTop = anchor?.top?.takeIf { it.isFinite() }
                val anchorBottom = anchor?.bottom?.takeIf { it.isFinite() }

                // P0-2: prefer above; flip when <12dp gap or past status bar / bottom.
                var above = (anchorTop ?: maxHpx) > measuredH + padPx * 2 + caretH
                if (anchorTop != null && anchorBottom != null) {
                    if (above) {
                        val yAbove = anchorTop - measuredH - padPx
                        if (yAbove < padPx || (anchorTop - (yAbove + measuredH)) < gapPx) {
                            above = false
                        }
                    }
                    if (!above) {
                        val yBelow = anchorBottom + padPx + caretH
                        if (yBelow + measuredH > maxHpx - padPx) {
                            val yAbove = anchorTop - measuredH - padPx
                            if (yAbove >= padPx) above = true
                        }
                    }
                }
                val rawY = when {
                    anchorTop == null || anchorBottom == null -> (maxHpx - measuredH) / 2f
                    above -> anchorTop - measuredH - padPx
                    else -> anchorBottom + padPx
                }.coerceIn(padPx, (maxHpx - measuredH - padPx).coerceAtLeast(padPx))
                val rawX = (midX - measuredW / 2f)
                    .coerceIn(padPx, (maxWpx - measuredW - padPx).coerceAtLeast(padPx))
                val caretXInBubble = (midX - rawX).coerceIn(
                    with(density) { 16.dp.toPx() },
                    (measuredW - with(density) { 16.dp.toPx() }).coerceAtLeast(with(density) { 16.dp.toPx() }),
                )

                Column(
                    Modifier
                        .then(
                            if (dockNoteAboveIme) {
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .imePadding()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            } else {
                                Modifier
                                    .align(Alignment.TopStart)
                                    .offset { IntOffset(rawX.roundToInt(), rawY.roundToInt()) }
                                    .widthIn(max = bubbleMaxWidth)
                            },
                        )
                        .onGloballyPositioned { coords ->
                            val sz = coords.size
                            if (sz != bubbleSize) bubbleSize = sz
                        },
                ) {
                    if (!dockNoteAboveIme && !above && !showNoteCard) {
                        SelectionBubbleCaret(
                            pointingUp = true,
                            color = pillBg,
                            tipX = caretXInBubble,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(
                        Modifier
                            .then(
                                if (dockNoteAboveIme) {
                                    Modifier.fillMaxWidth()
                                } else {
                                    Modifier
                                },
                            )
                            .shadow(8.dp, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (showNoteCard) MaterialTheme.colorScheme.surface else pillBg)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        if (showNoteCard) {
                            Text("Заметка", fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                noteEntity!!.textQuote,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HighlightColors.NAMES.forEach { c ->
                                val selected = !underline && selectedColor == c
                                Box(
                                    Modifier
                                        .size(26.dp)
                                        .semantics {
                                            contentDescription = HighlightColors.labelRu(c)
                                        }
                                        .clip(CircleShape)
                                        .background(highlightSwatch(c))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) selectedRing else idleRing,
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            persistAppearance(c, asUnderline = false)
                                        },
                                )
                            }
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .semantics { contentDescription = "Подчёркивание" }
                                    .clip(CircleShape)
                                    .background(
                                        if (underline) {
                                            iconTint.copy(alpha = 0.18f)
                                        } else {
                                            iconTint.copy(alpha = 0.08f)
                                        },
                                    )
                                    .border(
                                        width = if (underline) 2.5.dp else 1.dp,
                                        color = if (underline) selectedRing else idleRing,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        persistAppearance(selectedColor, asUnderline = true)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.FormatUnderlined,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            if (!showNoteCard) {
                                IconButton(
                                    onClick = { openNoteEditor() },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .semantics { contentDescription = "Добавить комментарий" },
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.StickyNote2,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { copySelectionQuote() },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Копировать",
                                        tint = iconTint,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { shareSelectionQuote() },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = "Поделиться",
                                        tint = iconTint,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                            if (editingHighlightId != null || fromMarkTap) {
                                IconButton(
                                    onClick = {
                                        if (showNoteCard) {
                                            noteDeleteChooser = !noteDeleteChooser
                                        } else {
                                            val targetId = editingHighlightId ?: noteEntity?.id
                                            if (targetId != null) {
                                                vm.deleteHighlight(targetId)
                                                clearSelectionToken += 1
                                                highlightSavedFlash = "Выделение удалено"
                                            }
                                            dismissSelectionUi()
                                        }
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Удалить",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (showNoteCard) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            Color(0xFFFF8A80)
                                        },
                                    )
                                }
                            }
                        }
                        if (showNoteCard && noteDeleteChooser) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Что удалить?",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = {
                                    val targetId = editingHighlightId ?: noteEntity?.id
                                    if (targetId != null) {
                                        vm.updateComment(targetId, null)
                                        commentDraft = ""
                                        highlightSavedFlash = "Заметка удалена"
                                    }
                                    noteDeleteChooser = false
                                    dismissSelectionUi()
                                },
                            ) { Text("Только заметку") }
                            TextButton(
                                onClick = {
                                    val targetId = editingHighlightId ?: noteEntity?.id
                                    if (targetId != null) {
                                        vm.deleteHighlight(targetId)
                                        clearSelectionToken += 1
                                        highlightSavedFlash = "Выделение удалено"
                                    }
                                    noteDeleteChooser = false
                                    dismissSelectionUi()
                                },
                            ) { Text("Выделение и заметку") }
                            TextButton(onClick = { noteDeleteChooser = false }) {
                                Text("Отмена")
                            }
                        }
                        if (noteOpen) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = commentDraft,
                                onValueChange = { if (it.length <= 4000) commentDraft = it },
                                modifier = Modifier
                                    .then(
                                        if (dockNoteAboveIme) {
                                            Modifier.fillMaxWidth()
                                        } else {
                                            Modifier.widthIn(max = bubbleMaxWidth - 8.dp)
                                        },
                                    )
                                    .fillMaxWidth()
                                    .pointerInput(selectionNoteOpen, showNoteCard) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            // User tapped the field — IME is allowed from here.
                                            noteImeAllowed = true
                                        }
                                    }
                                    .onFocusChanged { state ->
                                        if (state.isFocused && !noteImeAllowed) {
                                            // Reject composition autofocus; keep keyboard down.
                                            focusManager.clearFocus(force = true)
                                            keyboardController?.hide()
                                        } else if (!state.isFocused) {
                                            noteImeAllowed = false
                                            keyboardController?.hide()
                                        }
                                    },
                                placeholder = { Text("Заметка…") },
                                minLines = if (showNoteCard) 3 else 2,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    clearSelectionToken += 1
                                    dismissSelectionUi()
                                }) { Text("Отмена") }
                                Spacer(Modifier.weight(1f))
                                Button(onClick = { saveNoteAndClose() }) {
                                    Text(if (showNoteCard) "Готово" else "Сохранить")
                                }
                            }
                        }
                    }
                    if (!dockNoteAboveIme && above && !showNoteCard) {
                        SelectionBubbleCaret(
                            pointingUp = false,
                            color = pillBg,
                            tipX = caretXInBubble,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (showAa) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
            ) {
                Row {
                    Text("Оформление", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showAa = false }) { Icon(Icons.Default.Close, null) }
                }
                Text("Страница")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "day" to "День",
                        "sepia" to "Сепия",
                        "night" to "Ночь",
                        "system" to "Как приложение",
                    ).forEach { (t, label) ->
                        FilterChip(selected = theme == t, onClick = {
                            theme = t; settings.readerTheme = t
                        }, label = { Text(label) })
                    }
                }
                Text("Размер")
                Slider(value = fontScale, onValueChange = {
                    fontScale = it; settings.fontScale = it
                }, valueRange = 0.8f..1.8f)
                Text("Шрифт")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("serif", "sans", "mono").forEach { f ->
                        FilterChip(selected = fontFamily == f, onClick = {
                            fontFamily = f; settings.fontFamily = f
                        }, label = { Text(f) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Непрерывный scroll", modifier = Modifier.weight(1f))
                    Switch(
                        checked = scrollMode,
                        onCheckedChange = {
                            scrollMode = it
                            settings.scrollMode = it
                        },
                    )
                }
            }
        }

        if (showToc) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
            ) {
                Row {
                    Text("Оглавление", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showToc = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть оглавление")
                    }
                }
                LazyColumn(state = tocListState) {
                    itemsIndexed(m.toc) { index, entry: TocEntry ->
                        val current = index == currentTocIndex
                        val startPage = tocStartPages.getOrNull(index)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val target = entry.spineIndex.coerceIn(0, m.spine.lastIndex)
                                    val fragment = entry.fragment?.takeIf { it.isNotBlank() }
                                    val listed = tocStartPages.getOrNull(index)
                                    val measured = tocMeasuredPages.getOrNull(index) ?: -1
                                    val layout = tocLayout
                                    val within = when {
                                        listed != null && tocSpinePageCounts.isNotEmpty() -> {
                                            (listed - TocPages.startPage(tocSpinePageCounts, target))
                                                .coerceAtLeast(0)
                                        }
                                        layout != null -> {
                                            val anchor = layout.anchors.getOrNull(index)
                                            val pages = tocSpinePageCounts.getOrElse(target) {
                                                layout.spinePageCounts.getOrElse(target) { 1 }
                                            }
                                            if (anchor == null) {
                                                0
                                            } else {
                                                TocPages.pageInSpine(
                                                    anchor.charOffset,
                                                    anchor.textLength,
                                                    pages,
                                                )
                                            }
                                        }
                                        else -> 0
                                    }
                                    if (target != spineIndex) {
                                        spineIndex = target
                                        pageInfo = ReaderPageInfo(within, 1, 0f)
                                    }
                                    // Open the listed page itself once the heading page is known.
                                    if (measured >= 0 && target == spineIndex) {
                                        jumpFragment = null
                                        goPageIndex = within
                                        goPageToken += 1
                                    } else if (!fragment.isNullOrBlank()) {
                                        jumpFragment = fragment
                                        jumpToken += 1
                                        goPageIndex = null
                                    } else {
                                        val sameSpine = target == spineIndex
                                        spineIndex = target
                                        pageInfo = ReaderPageInfo(within, 1, 0f)
                                        if (within > 0 || sameSpine) {
                                            goPageIndex = within
                                            goPageToken += 1
                                        } else {
                                            goPageIndex = null
                                        }
                                    }
                                    showToc = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.width(28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (current) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Текущий раздел",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(
                                entry.title,
                                modifier = Modifier.weight(1f),
                                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (startPage != null) {
                                Text(
                                    startPage.toString(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun SelectionBubbleCaret(
    pointingUp: Boolean,
    color: Color,
    tipX: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier
            .height(8.dp)
            .fillMaxWidth(),
    ) {
        val w = 14.dp.toPx()
        val h = size.height
        val cx = tipX.coerceIn(w, size.width - w)
        val path = Path().apply {
            if (pointingUp) {
                moveTo(cx - w / 2f, h)
                lineTo(cx, 0f)
                lineTo(cx + w / 2f, h)
            } else {
                moveTo(cx - w / 2f, 0f)
                lineTo(cx, h)
                lineTo(cx + w / 2f, 0f)
            }
            close()
        }
        drawPath(path, color)
    }
}


@Composable
private fun BoxScope.ReaderChromeOverlays(
    chrome: Boolean,
    title: String,
    authors: String,
    chapterTitle: String?,
    pageCountLabel: String,
    readerFg: Color,
    cssTheme: String,
    progressPercent: Float,
    scrollMode: Boolean,
    pageIndex: Int,
    pageCount: Int,
    bookmarkSavedFlash: Boolean,
    bookmarkActive: Boolean,
    highlightSavedFlash: String?,
    scrubbing: Boolean,
    scrubValue: Float,
    onBack: () -> Unit,
    onToc: () -> Unit,
    onHighlights: () -> Unit,
    onAa: () -> Unit,
    onBookmark: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
) {
    // Running header sits in the reserved top gutter. Hide it before the glass
    // capture so the panels do not keep a second sharp or shifted copy of the title.
    val glass = readerGlassPalette(cssTheme)
    val captureKey = listOf(cssTheme, pageIndex, pageCount, title, chapterTitle, bookmarkSavedFlash, highlightSavedFlash)
    val view = LocalView.current
    var backdrop by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var barsReady by remember { mutableStateOf(false) }
    var panelsVisible by remember { mutableStateOf(false) }
    val panelAppear by animateFloatAsState(
        targetValue = if (panelsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 520),
        label = "readerGlassAppear",
    )
    LaunchedEffect(chrome, captureKey) {
        if (!chrome) {
            panelsVisible = false
            delay(540)
            barsReady = false
            backdrop = null
            return@LaunchedEffect
        }
        panelsVisible = false
        barsReady = false
        backdrop = null
        // Header and page cue are already hidden while chrome is on. Wait one
        // frame so PixelCopy sees the page, not those labels.
        delay(64)
        val shot = captureReaderWindow(view)
        backdrop = shot
        barsReady = true
        panelsVisible = true
    }

    if (!chrome && panelAppear < 0.02f) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                color = readerFg.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
            )
            if (authors.isNotBlank()) {
                Text(
                    authors,
                    color = readerFg.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }

    if (barsReady && (panelsVisible || panelAppear > 0.02f)) {
        ReaderGlassBar(
            palette = glass,
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.TopCenter),
            appear = panelAppear,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = glass.content)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            color = glass.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium,
                        )
                        if (!chapterTitle.isNullOrBlank() && chapterTitle != title) {
                            Text(
                                chapterTitle,
                                color = glass.contentMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    IconButton(onClick = onBookmark) {
                        Icon(
                            Icons.Default.Bookmark,
                            contentDescription = "Закладка",
                            tint = if (bookmarkActive) Color(0xFFE53935) else glass.content,
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onToc) {
                        Text("Оглавление", color = glass.content)
                    }
                    TextButton(onClick = onHighlights) { Text("★", color = glass.content) }
                    TextButton(onClick = onAa) { Text("Aa", color = glass.content) }
                }
                if (bookmarkSavedFlash) {
                    Text(
                        "Закладка сохранена",
                        color = glass.contentMuted,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 56.dp, bottom = 4.dp),
                    )
                }
                highlightSavedFlash?.let { flash ->
                    Text(
                        flash,
                        color = glass.contentMuted,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 56.dp, bottom = 4.dp),
                    )
                }
            }
        }

        ReaderGlassBar(
            palette = glass,
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.BottomCenter),
            bottomGlow = true,
            appear = panelAppear,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                ReaderPageChapterLine(
                    pageCountLabel = pageCountLabel,
                    chapterTitle = chapterTitle,
                    color = glass.content,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                if (!scrollMode && pageCount > 1) {
                    val maxPage = (pageCount - 1).coerceAtLeast(0)
                    Slider(
                        value = if (scrubbing) scrubValue else pageIndex.toFloat(),
                        onValueChange = { v ->
                            onScrub(v)
                        },
                        onValueChangeFinished = onScrubFinished,
                        valueRange = 0f..maxPage.toFloat(),
                        steps = (pageCount - 2).coerceAtLeast(0),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    )
                    Text(
                        "свайп ← → · ${progressPercent.toInt()}%",
                        color = glass.contentMuted,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                } else {
                    Text(
                        "${progressPercent.toInt()}% книги",
                        color = glass.contentMuted,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
    if (!chrome && panelAppear < 0.02f) {
        ReaderPageChapterLine(
            pageCountLabel = pageCountLabel,
            chapterTitle = chapterTitle,
            color = readerFg.copy(alpha = 0.45f),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun ReaderPageChapterLine(
    pageCountLabel: String,
    chapterTitle: String?,
    color: Color,
    style: ComposeTextStyle,
    modifier: Modifier = Modifier,
) {
    val chapter = chapterTitle?.trim()?.takeIf { it.isNotEmpty() }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pageCountLabel,
            color = color,
            style = style,
            maxLines = 1,
            softWrap = false,
        )
        if (chapter != null) {
            Text(
                " · ",
                color = color,
                style = style,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                chapter,
                color = color,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

internal val LocalReaderBackground = staticCompositionLocalOf<(Color) -> Unit> { {} }

@Composable
private fun ReaderWindowChrome(cssTheme: String, appDark: Boolean) {
    val readerBg = Color(
        android.graphics.Color.parseColor(
            app.books.reader.themeColors(cssTheme).bg,
        ),
    )
    val onBackground = LocalReaderBackground.current
    val barView = LocalView.current
    SideEffect {
        onBackground(readerBg)
        val window = (barView.context as Activity).window
        val lightBars = cssTheme != "night"
        WindowCompat.getInsetsController(window, barView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }
    DisposableEffect(appDark) {
        onDispose {
            val window = (barView.context as Activity).window
            WindowCompat.getInsetsController(window, barView).apply {
                isAppearanceLightStatusBars = !appDark
                isAppearanceLightNavigationBars = !appDark
            }
        }
    }
}

internal fun highlightSwatch(name: String): Color = when (name) {
    "green" -> Color(0xFFA0E6AA)
    "blue" -> Color(0xFFA0C8FF)
    "pink" -> Color(0xFFFFB4D2)
    "purple" -> Color(0xFFD2B4FF)
    else -> Color(0xFFFFE678)
}
