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
fun ReadingNowScreen(
    vm: BooksViewModel,
    onOpenBook: (String) -> Unit,
    onSettings: () -> Unit,
    onOpenYear: (Int) -> Unit = {},
    onOpenArchive: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
) {
    val books by vm.books.collectAsState()
    val stats by vm.readingStats.collectAsState()
    val queue by vm.readingQueue.collectAsState()
    val liveYear by vm.liveYearSummary.collectAsState()
    val closedYear by vm.closedYearSummary.collectAsState()
    val archiveYears by vm.archiveYears.collectAsState()
    val continueBooks = continueReadingBooks(books)
    val queuedBooks = remember(books, queue) {
        val byId = books.associateBy { it.id }
        queue.mapNotNull { byId[it.bookId] }
    }
    var showQueueStrip by remember { mutableStateOf(false) }
    val today = remember { java.time.LocalDate.now() }
    val yearBanner = yearReviewBanner(today, liveYear, closedYear)
    LaunchedEffect(Unit) { vm.refreshReadingStats() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("Читаю сейчас", style = MaterialTheme.typography.headlineSmall)
                },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Настройки")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Продолжить",
                        modifier = Modifier.clickable { showQueueStrip = false },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (showQueueStrip) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Очередь чтения",
                        modifier = Modifier.clickable {
                            if (showQueueStrip) onOpenQueue() else showQueueStrip = true
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (showQueueStrip) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                val stripBooks = if (showQueueStrip) queuedBooks else continueBooks
                if (stripBooks.isEmpty()) {
                    Text(
                        if (showQueueStrip) {
                            "Добавьте книгу из библиотеки — она встанет в очередь. Место чтения сохранится."
                        } else {
                            "Откройте книгу из библиотеки — она появится здесь."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(stripBooks, key = { it.id }) { book ->
                            ContinueCard(book) { onOpenBook(book.id) }
                        }
                    }
                }
            }
            item {
                ReadingCalendar(stats.yearMonth, stats.monthDotsMs)
            }
            item {
                val streakLine = when {
                    stats.streakCurrent > 0 ->
                        "Серия ${stats.streakCurrent} дн. · лучшая ${stats.streakBest}"
                    stats.lastActiveDate != null ->
                        "Вчера не читали · лучшая ${stats.streakBest}"
                    else -> "Серия начнётся после пары минут чтения"
                }
                Text(streakLine, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Сегодня ${formatDuration(stats.todayMs)} · месяц ${formatDuration(stats.monthMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                val progress = (stats.todayMs.toFloat() / stats.dailyGoalMs.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outline,
                    strokeCap = StrokeCap.Round,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Цель дня · ${stats.dailyGoalMs / 60_000} мин",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (yearBanner != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        yearBanner.first,
                        modifier = Modifier.clickable { onOpenYear(yearBanner.second) },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            item {
                Text(
                    stats.funFact,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (archiveYears.isNotEmpty()) {
                item {
                    Text(
                        "Итоги прошлых лет",
                        modifier = Modifier.clickable(onClick = onOpenArchive),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(book: BookEntity, onClick: () -> Unit) {
    val coverAspect = if (BookLabels.isAudio(book)) 1f else 0.68f
    Column(
        Modifier
            .width(110.dp)
            .clickable(onClick = onClick),
    ) {
        CoverThumb(book, Modifier.fillMaxWidth().aspectRatio(coverAspect), onClick)
        Spacer(Modifier.height(6.dp))
        Text(
            BookLabels.displayTitle(book),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
        val left = (100f - book.progressPercent).coerceAtLeast(0f).toInt()
        Text(
            if (book.progressPercent <= 0f) "начать" else "осталось ~$left%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReadingCalendar(yearMonth: String, dots: Map<String, Long>) {
    val ym = runCatching { YearMonth.parse(yearMonth) }.getOrNull() ?: YearMonth.now()
    val first = ym.atDay(1)
    val days = ym.lengthOfMonth()
    val leadMon = first.dayOfWeek.value - 1
    val monthLabel = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale("ru"))
        .replaceFirstChar { it.titlecase(Locale("ru")) }
    Column {
        Text(
            "$monthLabel ${ym.year}",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("п", "в", "с", "ч", "п", "с", "в").forEach {
                Text(
                    it,
                    modifier = Modifier.width(36.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        val cells = List(leadMon) { null } + (1..days).map { it }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                week.forEach { day ->
                    Box(
                        Modifier
                            .size(36.dp)
                            .padding(2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (day != null) {
                            val key = ym.atDay(day).toString()
                            val ms = dots[key] ?: 0L
                            val level = when {
                                ms <= 0L -> 0
                                ms < 5 * 60_000L -> 1
                                ms < 20 * 60_000L -> 2
                                else -> 3
                            }
                            val ink = MaterialTheme.colorScheme.primary
                            Canvas(Modifier.size(10.dp)) {
                                if (level == 0) {
                                    drawCircle(color = ink.copy(alpha = 0.12f), radius = size.minDimension / 4f)
                                } else {
                                    drawCircle(
                                        color = ink.copy(alpha = 0.25f * level + 0.2f),
                                        radius = size.minDimension / 2f * (0.45f + 0.18f * level),
                                    )
                                }
                            }
                        }
                    }
                }
                repeat(7 - week.size) {
                    Spacer(Modifier.size(36.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    vm: BooksViewModel,
    onOpenBook: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val books by vm.books.collectAsState()
    var filter by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<BookEntity?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importUri(uri)
    }
    val filtered = books.filter { book ->
        val statusOk = BookLabels.matchesLibraryFilter(book, filter)
        val q = query.trim()
        val textOk = q.isEmpty() ||
            book.title.contains(q, true) ||
            book.authors.contains(q, true)
        statusOk && textOk
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Библиотека", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Настройки")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    pick.launch(
                        arrayOf(
                            "application/epub+zip",
                            "application/pdf",
                            "audio/*",
                            "audio/mp4",
                            "audio/mpeg",
                            "text/plain",
                            "text/html",
                            "application/xhtml+xml",
                            "application/zip",
                            "*/*",
                        ),
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
            ) { Icon(Icons.Default.Add, contentDescription = "Import") }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            if (books.isEmpty()) {
                Spacer(Modifier.height(48.dp))
                Text("Добавьте книги", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Импорт файлов или выбранная папка с книгами",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Поиск") },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "ALL" to "Все",
                        "READING" to "Читаю",
                        "BOOK" to "Книга",
                        "AUDIO" to "Аудио",
                        "FINISHED" to "Готово",
                    ).forEach { (id, label) ->
                        CompactLibraryFilterChip(
                            selected = filter == id,
                            label = label,
                            onClick = { filter = id },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    items(filtered, key = { it.id }) { book ->
                        LibrarySwipeDeleteRow(onRequestDelete = { pendingDelete = book }) {
                            BookRow(
                                book,
                                onOpen = { onOpenBook(book.id) },
                                onEnqueue = { vm.enqueueBook(book.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { book ->
        val title = BookLabels.displayTitle(book)
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить книгу?") },
            text = { Text(BookLabels.deleteBookDialogBody(title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteBook(book.id)
                        pendingDelete = null
                    },
                ) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Отмена") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksInboxScreen(
    vm: BooksViewModel,
    onOpenBook: (String) -> Unit,
    onOpenBookmark: (bookId: String, locatorJson: String) -> Unit = { id, _ -> onOpenBook(id) },
    onOpenHighlight: (HighlightEntity) -> Unit = { h -> onOpenBook(h.bookId) },
    onSettings: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var expandedBookmarkId by remember { mutableStateOf<String?>(null) }
    val highlights by vm.inboxHighlights.collectAsState()
    val bookmarks by vm.inboxBookmarks.collectAsState()
    val books by vm.books.collectAsState()
    val bookMap = remember(books) { books.associateBy { it.id } }
    val pendingExpand by vm.pendingExpandBookmarkId.collectAsState()
    val listState = rememberLazyListState()
    LaunchedEffect(query) { vm.setBookmarkQuery(query) }
    LaunchedEffect(pendingExpand, bookmarks, highlights) {
        val id = pendingExpand ?: return@LaunchedEffect
        if (bookmarks.none { it.id == id }) return@LaunchedEffect
        expandedBookmarkId = id
        vm.consumePendingExpandBookmarkId()
        val bmIndex = bookmarks.indexOfFirst { it.id == id }
        if (bmIndex >= 0) {
            val header = if (highlights.isEmpty() && bookmarks.isEmpty()) 1 else 0
            listState.animateScrollToItem(header + highlights.size + bmIndex)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Закладки", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Настройки")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Поиск по цитатам и заметкам") },
                singleLine = true,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (highlights.isEmpty() && bookmarks.isEmpty()) {
                    item {
                        Text(
                            "Здесь появятся выделения, цитаты и закладки.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(highlights, key = { it.id }) { h ->
                    val book = bookMap[h.bookId]
                    HighlightSwipeDeleteRow(onDelete = { vm.deleteHighlight(h.id) }) {
                        HighlightTintRow(
                            tint = highlightSwatch(HighlightColors.normalize(h.color)),
                            underline = h.underline,
                            quote = h.textQuote,
                            quoteMaxLines = 5,
                            comment = h.comment,
                            title = book?.title ?: h.bookId,
                            onClick = { onOpenHighlight(h) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = 14.dp,
                        )
                    }
                }
                items(bookmarks, key = { "bm-" + it.id }) { bm ->
                    val book = bookMap[bm.bookId]
                    val snippet = bm.snippetText?.takeIf { it.isNotBlank() }
                    val q = query.trim()
                    if (q.isNotEmpty() &&
                        !(bm.label?.contains(q, true) == true ||
                            book?.title?.contains(q, true) == true ||
                            snippet?.contains(q, true) == true)
                    ) {
                        return@items
                    }
                    val isAudio = book?.format == BookFormat.AUDIO.name
                    val expanded = isAudio && expandedBookmarkId == bm.id
                    HighlightSwipeDeleteRow(onDelete = { vm.deleteBookmark(bm.id) }) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isAudio) {
                                        expandedBookmarkId = if (expanded) null else bm.id
                                    } else {
                                        onOpenBookmark(bm.bookId, bm.locator)
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                Icons.Default.Bookmark,
                                contentDescription = if (isAudio) "Раскрыть закладку" else "Открыть закладку",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable {
                                    if (isAudio) {
                                        expandedBookmarkId = if (expanded) null else bm.id
                                    } else {
                                        onOpenBookmark(bm.bookId, bm.locator)
                                    }
                                },
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                // Text bookmarks still jump. Audio bookmarks expand; jump is a button.
                                Column(
                                    Modifier.clickable {
                                        if (isAudio) {
                                            expandedBookmarkId = if (expanded) null else bm.id
                                        } else {
                                            onOpenBookmark(bm.bookId, bm.locator)
                                        }
                                    },
                                ) {
                                    Text(book?.title ?: bm.bookId, fontWeight = FontWeight.Medium)
                                    Text(
                                        bm.label ?: "Закладка",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (snippet != null) {
                                    Spacer(Modifier.height(6.dp))
                                    if (expanded) {
                                        AudioBookmarkExpandedText(
                                            snippet = snippet,
                                            locatorJson = bm.locator,
                                        )
                                    } else {
                                        Text(
                                            snippet,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.clickable {
                                                if (isAudio) {
                                                    expandedBookmarkId = if (expanded) null else bm.id
                                                } else {
                                                    onOpenBookmark(bm.bookId, bm.locator)
                                                }
                                            },
                                        )
                                    }
                                }
                                if (expanded) {
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = { onOpenBookmark(bm.bookId, bm.locator) },
                                    ) {
                                        Text("К закладке в аудиокниге")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AudioBookmarkExpandedText(
    snippet: String,
    locatorJson: String,
) {
    val positionMs = AudioBookmark.positionMs(locatorJson) ?: 0L
    val stored = AudioBookmark.markSpan(locatorJson)
    val span = BookmarkTextMark.resolveSpan(
        text = snippet,
        positionMs = positionMs,
        storedStart = stored?.start,
        storedEnd = stored?.end,
    )
    val marked = remember(snippet, span) {
        audioBookmarkMarkedText(snippet, span)
    }
    SelectionContainer {
        Text(
            marked,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { contentDescription = "Текст закладки с меткой" },
        )
    }
}

internal fun audioBookmarkMarkedText(
    snippet: String,
    span: BookmarkTextMark.Span,
): AnnotatedString {
    val start = span.start.coerceIn(0, snippet.length)
    val end = span.end.coerceIn(start, snippet.length)
    return buildAnnotatedString {
        if (start > 0) append(snippet.substring(0, start))
        if (end > start) {
            withStyle(SpanStyle(background = Color(0xFFFFE678))) {
                append(snippet.substring(start, end))
            }
        }
        if (end < snippet.length) append(snippet.substring(end))
    }
}

@Composable
internal fun CoverThumb(book: BookEntity, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.primary
    val title = BookLabels.displayTitle(book)
    val audio = BookLabels.isAudio(book)
    Box(
        modifier
            .clip(RoundedCornerShape(if (audio) 12.dp else 6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (book.coverPath != null) {
            AsyncImage(
                model = File(book.coverPath),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            // Title tile fallback (legacy rows without cover.jpg) — not a gray headset.
            Text(
                title.take(1).uppercase(Locale("ru")),
                fontSize = if (audio) 26.sp else 28.sp,
                fontWeight = FontWeight.Medium,
                color = ink,
            )
        }
    }
}

@Composable
private fun CompactLibraryFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (selected) colors.secondaryContainer else colors.surface
    val content = if (selected) colors.onSecondaryContainer else colors.onSurface
    val border = if (selected) colors.secondaryContainer else colors.outline
    Row(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .border(BorderStroke(1.dp, border), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = content,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun BookRow(book: BookEntity, onOpen: () -> Unit, onEnqueue: () -> Unit) {
    val audio = BookLabels.isAudio(book)
    val thumb = if (audio) Modifier.size(72.dp) else Modifier.size(64.dp, 96.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverThumb(book, thumb, onOpen)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                BookLabels.displayTitle(book),
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (book.authors.isNotBlank()) {
                Text(
                    book.authors,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                BookLabels.libraryMeta(book),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onEnqueue) { Text("В очередь") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighlightsScreen(bookId: String, vm: BooksViewModel, onBack: () -> Unit, onJump: (HighlightEntity) -> Unit) {
    val highlights by vm.highlightsFlow(bookId).collectAsState(initial = emptyList())
    var noteEditId by remember { mutableStateOf<String?>(null) }
    val noteEdit = noteEditId?.let { id -> highlights.find { it.id == id } }
    var noteDraft by remember(noteEditId, noteEdit?.comment) {
        mutableStateOf(noteEdit?.comment.orEmpty())
    }
    val grouped = remember(highlights) {
        highlights
            .sortedByDescending { it.createdAt }
            .groupBy { highlightDayKey(it.createdAt) }
            .toList()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Выделения") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                grouped.forEach { (dayKey, dayItems) ->
                    item(key = "hdr-$dayKey") {
                        Text(
                            highlightDayLabel(dayKey),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                        )
                    }
                    items(dayItems, key = { it.id }) { h ->
                        HighlightSwipeDeleteRow(onDelete = { vm.deleteHighlight(h.id) }) {
                            HighlightTintRow(
                                tint = highlightSwatch(HighlightColors.normalize(h.color)),
                                underline = h.underline,
                                quote = h.textQuote,
                                quoteMaxLines = 4,
                                comment = h.comment,
                                title = null,
                                onClick = { onJump(h) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = 12.dp,
                                onNoteClick = {
                                    noteEditId = h.id
                                    noteDraft = h.comment.orEmpty()
                                },
                            )
                        }
                    }
                }
            }
            noteEdit?.let { h ->
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        )
                        .padding(16.dp),
                ) {
                    Text("Заметка", fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        h.textQuote,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { if (it.length <= 4000) noteDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Заметка…") },
                        minLines = 3,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { noteEditId = null }) { Text("Отмена") }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = {
                            vm.updateComment(h.id, noteDraft.ifBlank { null })
                            noteEditId = null
                        }) { Text("Готово") }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = {
                            vm.updateComment(h.id, null)
                            noteEditId = null
                        }) { Text("Удалить заметку") }
                        TextButton(onClick = {
                            vm.deleteHighlight(h.id)
                            noteEditId = null
                        }) { Text("Удалить выделение") }
                    }
                }
            }
        }
    }
}

/** Library swipe left asks before delete; the row snaps back until the dialog confirms. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibrarySwipeDeleteRow(
    onRequestDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    onRequestDelete()
                    false
                }
                SwipeToDismissBoxValue.StartToEnd -> false
                SwipeToDismissBoxValue.Settled -> true
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val end = state.targetValue == SwipeToDismissBoxValue.EndToStart
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (end) Color(0xFFC62828) else Color.Transparent)
                    .padding(horizontal = 20.dp),
            ) {
                if (end) {
                    Row(
                        Modifier.align(Alignment.CenterEnd),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Удалить", color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.White)
                    }
                }
            }
        },
    ) {
        content()
    }
}

/** NoteX-style swipe left (EndToStart) to delete; no StartToEnd action. */
@Composable
private fun HighlightSwipeDeleteRow(
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> true
                SwipeToDismissBoxValue.StartToEnd -> false
                SwipeToDismissBoxValue.Settled -> true
            }
        },
    )
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onDelete()
        }
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val end = state.targetValue == SwipeToDismissBoxValue.EndToStart
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (end) Color(0xFFC62828) else Color.Transparent)
                    .padding(horizontal = 20.dp),
            ) {
                if (end) {
                    Row(
                        Modifier.align(Alignment.CenterEnd),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Удалить", color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.White)
                    }
                }
            }
        },
    ) {
        content()
    }
}

/** Caret triangle on the color-strip pill, pointing toward the selection. */
private fun highlightDayKey(createdAt: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    return java.time.Instant.ofEpochMilli(createdAt).atZone(zone).toLocalDate().toString()
}

private fun highlightDayLabel(dayKey: String): String {
    val zone = java.time.ZoneId.systemDefault()
    val day = runCatching { java.time.LocalDate.parse(dayKey) }.getOrNull()
        ?: return dayKey
    val today = java.time.LocalDate.now(zone)
    return when (day) {
        today -> "Сегодня"
        today.minusDays(1) -> "Вчера"
        else -> day.format(
            java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")),
        )
    }
}

@Composable
private fun HighlightTintRow(
    tint: Color,
    underline: Boolean,
    quote: String,
    quoteMaxLines: Int,
    comment: String?,
    title: String?,
    onClick: () -> Unit,
    shape: RoundedCornerShape,
    contentPadding: Dp,
    onNoteClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, tint.copy(alpha = 0.45f), shape)
            .clickable(onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.Top,
    ) {
        // Leading color bar (Apple-ish) + quote wash below.
        Box(
            Modifier
                .padding(top = 2.dp)
                .width(4.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tint),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                quote,
                maxLines = quoteMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(tint.copy(alpha = 0.22f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                style = if (underline) {
                    MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
            )
            if (!comment.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = if (onNoteClick != null) {
                        Modifier.clickable(onClick = onNoteClick)
                    } else {
                        Modifier
                    },
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.StickyNote2,
                        contentDescription = "Заметка",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        comment,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: BooksViewModel, onBack: () -> Unit) {
    val settings = vm.settings()
    var goal by remember { mutableFloatStateOf(settings.dailyGoalMinutes.toFloat()) }
    val msg by vm.statusMessage.collectAsState()
    val export by vm.exportFile.collectAsState()
    val themeMode by vm.appTheme.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("Тема", fontWeight = FontWeight.SemiBold)
                Text(
                    "Оформление библиотеки, плеера, закладок и ридера.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                val themeOptions = listOf(
                    AppThemeMode.SYSTEM to "Система",
                    AppThemeMode.LIGHT to "Светлая",
                    AppThemeMode.DARK to "Тёмная",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    themeOptions.forEach { (mode, label) ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { vm.setAppTheme(mode) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            item {
                Text("Чтение", fontWeight = FontWeight.SemiBold)
                Text("Мягкая цель дня: ${goal.toInt()} мин")
                Slider(
                    value = goal,
                    onValueChange = {
                        goal = it
                        settings.dailyGoalMinutes = it.toInt()
                        vm.refreshReadingStats()
                    },
                    valueRange = 5f..60f,
                    steps = 10,
                )
                Spacer(Modifier.height(8.dp))
                var fontScale by remember { mutableFloatStateOf(settings.fontScale) }
                Text("Размер текста: ${(fontScale * 100).toInt()}%")
                Slider(
                    value = fontScale,
                    onValueChange = {
                        fontScale = it
                        settings.fontScale = it
                    },
                    valueRange = 0.8f..1.8f,
                )
            }
            item {
                Text("Распознавание аудиозакладок (ASR)", fontWeight = FontWeight.SemiBold)
                Text(
                    "Офлайн sherpa-onnx: Mid = Zipformer INT8, Flagship = Whisper-small. Auto по RAM ≥ 8 ГиБ.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                val asrOptions = listOf("AUTO" to "Auto", "MID" to "Mid", "FLAGSHIP" to "Flagship")
                var asrTier by remember { mutableStateOf(settings.asrTier) }
                val packStatus by vm.asrPackStatus.collectAsState()
                val downloadBusy by vm.asrDownloadBusy.collectAsState()
                val downloadLabel by vm.asrDownloadLabel.collectAsState()
                val downloadFraction by vm.asrDownloadFraction.collectAsState()
                val downloadResult by vm.asrDownloadResult.collectAsState()
                LaunchedEffect(Unit) { vm.refreshAsrPackStatus() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    asrOptions.forEach { (value, label) ->
                        FilterChip(
                            selected = asrTier.equals(value, ignoreCase = true),
                            onClick = {
                                asrTier = value
                                vm.setAsrTier(value)
                            },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                packStatus?.let { status ->
                    val ramGb = status.totalMemBytes / (1024.0 * 1024.0 * 1024.0)
                    Text(
                        "Auto сейчас: ${app.books.asr.AsrPackStatusReader.tierRu(status.autoTier)}" +
                            " (RAM ${"%.1f".format(ramGb)} ГиБ)",
                        fontSize = 13.sp,
                    )
                    Text(
                        "Пакет Auto: ${app.books.asr.AsrPackStatusReader.titleRu(status.autoPack)}",
                        fontSize = 13.sp,
                    )
                    Text(
                        status.autoPack.id,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (status.autoPackInstalled) {
                            "На устройстве: да"
                        } else {
                            "На устройстве: нет"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (status.preference != app.books.asr.AsrTierPreference.AUTO) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Текущий режим ${app.books.asr.AsrPackStatusReader.tierRu(status.currentTier)} нуждается в:",
                            fontSize = 13.sp,
                        )
                    } else {
                        Spacer(Modifier.height(4.dp))
                        Text("Для закладок нужны пакеты:", fontSize = 13.sp)
                    }
                    status.needed.forEach { line ->
                        Text(
                            "• ${line.titleRu}: ${if (line.installed) "есть" else "нет"}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { vm.downloadNeededAsrPacks() },
                    enabled = !downloadBusy && packStatus?.allNeededInstalled != true,
                    modifier = Modifier.semantics { contentDescription = "Скачать веса ASR" },
                ) {
                    Text(
                        when {
                            downloadBusy -> "Скачивание…"
                            packStatus?.allNeededInstalled == true -> "Веса уже на устройстве"
                            else -> "Скачать веса"
                        },
                    )
                }
                if (downloadBusy) {
                    Spacer(Modifier.height(8.dp))
                    val fraction = downloadFraction
                    if (fraction != null) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    downloadLabel?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, fontSize = 13.sp)
                    }
                }
                downloadResult?.let { result ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        result,
                        fontSize = 13.sp,
                        color = if (result.startsWith("Ошибка")) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
            item {
                Text("Папка книг", fontWeight = FontWeight.SemiBold)
                Text("Выберите папку с книгами через системный выбор и нажмите «Сканировать».")
            }
            // BZ-005: S3 Settings UI hidden; sync/ + AppSettings S3 fields kept for later.
            item {
                Text("Синхронизация", fontWeight = FontWeight.SemiBold)
                Text(
                    "S3 / MinIO UI скрыт в этой сборке. Код клиента сохранён.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            item {
                Button(onClick = { vm.exportZip() }) { Text("Export highlights ZIP") }
            }
            item {
                export?.let { file ->
                    Button(onClick = {
                        val uri = FileProvider.getUriForFile(context, "app.books.fileprovider", file)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share ZIP"))
                    }) { Text("Share ${file.name}") }
                }
            }
            item {
                msg?.let { Text(it) }
            }
            item {
                Spacer(Modifier.height(24.dp))
                AboutSection()
            }
        }
    }
}

@Composable
private fun AboutSection() {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    SettingsAboutCard {
        Text("О приложении", fontWeight = FontWeight.SemiBold)
        Text("BookZ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Читалка книг и аудиокниг",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "Только ваши файлы; приложение не обходит DRM.",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = {
            openAboutUri(context, Intent.ACTION_VIEW, "https://laktapp.ru/apps/bookz.html")
        }) { Text("Сайт — laktapp.ru/apps/bookz.html") }
        TextButton(onClick = {
            openAboutUri(context, Intent.ACTION_VIEW, "https://laktapp.ru/apps/bookz-privacy.html")
        }) { Text("Конфиденциальность") }
        TextButton(onClick = {
            openAboutUri(context, Intent.ACTION_SENDTO, "mailto:support@laktapp.ru")
        }) { Text("Email — support@laktapp.ru") }
    }
}

private fun openAboutUri(context: Context, action: String, uri: String) {
    try {
        context.startActivity(Intent(action, Uri.parse(uri)))
    } catch (_: ActivityNotFoundException) {
    }
}

@Composable
private fun SettingsAboutCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}
