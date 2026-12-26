package app.books

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.books.audio.MiniPlayerLogic
import app.books.data.BookEntity
import app.books.data.BookFormat
import app.books.importing.ImportEntry
import app.books.ui.AudioPlayerScreen
import app.books.ui.BookZTheme
import app.books.ui.BookmarksInboxScreen
import app.books.ui.BooksViewModel
import app.books.ui.HighlightsScreen
import app.books.ui.LibraryScreen
import app.books.ui.LocalBookZDarkTheme
import app.books.ui.LocalReaderBackground
import app.books.ui.MiniPlayerBar
import app.books.ui.ReaderScreen
import app.books.ui.ReadingNowScreen
import app.books.ui.SettingsScreen
import app.books.ui.persistMiniPlayerProgress
import app.books.ui.rememberAudiobookSession
import app.books.ui.resolveReaderCssTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: BooksViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Avoid re-import on configuration change; fresh launches and onNewIntent still run.
        if (savedInstanceState == null) {
            handleIncoming(intent)
        }
        setContent {
            val themeMode by vm.appTheme.collectAsState()
            BookZTheme(mode = themeMode) {
                BookZNav(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncoming(intent)
    }

    private fun handleIncoming(intent: Intent?) {
        val uris = ImportEntry.urisFrom(intent)
        if (uris.isNotEmpty()) {
            vm.importUris(uris)
        }
    }
}

private enum class BookZTab(val route: String, val label: String, val icon: ImageVector) {
    Reading("reading", "Читаю", Icons.Outlined.AutoStories),
    Library("library", "Библиотека", Icons.AutoMirrored.Outlined.MenuBook),
    Bookmarks("bookmarks", "Закладки", Icons.Outlined.BookmarkBorder),
}

@Composable
private fun BookZNav(vm: BooksViewModel) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val roots = BookZTab.entries.map { it.route }.toSet()
    val statusMessage by vm.statusMessage.collectAsState()
    val pendingOpenId by vm.pendingOpenBookId.collectAsState()
    val pendingLibrary by vm.pendingShowLibrary.collectAsState()
    val books by vm.books.collectAsState()
    val audioSession = rememberAudiobookSession(books)
    val onMainTab = route == null || route in roots
    val onReader = route?.startsWith("reader/") == true
    val onPlayerScreen = route?.startsWith("audio/") == true
    val appDark = LocalBookZDarkTheme.current
    val settings = (LocalContext.current.applicationContext as BooksApp).settings
    var readerBg by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(onReader) {
        if (!onReader) readerBg = null
    }
    val scaffoldBg = if (onReader) {
        readerBg ?: Color(
            android.graphics.Color.parseColor(
                app.books.reader.themeColors(
                    resolveReaderCssTheme(settings.readerTheme, appDark),
                ).bg,
            ),
        )
    } else {
        MaterialTheme.colorScheme.background
    }
    val showMiniPlayer = MiniPlayerLogic.stripVisible(
        onMainTab = onMainTab,
        onPlayerScreen = onPlayerScreen,
        sessionActive = audioSession.active,
    )

    fun openBook(id: String) {
        scope.launch {
            val book = vm.getBook(id)
            if (book?.format == BookFormat.AUDIO.name) {
                nav.navigate("audio/$id")
            } else {
                nav.navigate("reader/$id")
            }
        }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
        vm.consumeStatusMessage()
    }

    LaunchedEffect(pendingOpenId) {
        val id = pendingOpenId ?: return@LaunchedEffect
        vm.consumePendingOpenBookId()
        openBook(id)
    }

    LaunchedEffect(pendingLibrary) {
        if (!pendingLibrary) return@LaunchedEffect
        vm.consumePendingShowLibrary()
        nav.openTab(BookZTab.Library.route)
    }

    Scaffold(
        containerColor = scaffoldBg,
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (onMainTab) {
                Column {
                    if (showMiniPlayer) {
                        MiniPlayerBar(
                            title = audioSession.title,
                            playing = audioSession.playing,
                            positionMs = audioSession.positionMs,
                            durationMs = audioSession.durationMs,
                            onTogglePlay = {
                                val c = audioSession.controller
                                if (c != null) {
                                    if (c.isPlaying) {
                                        c.pause()
                                        persistMiniPlayerProgress(vm, audioSession)
                                    } else {
                                        c.play()
                                    }
                                }
                            },
                            onOpen = {
                                val id = audioSession.bookId
                                if (id != null) nav.navigate("audio/$id")
                            },
                        )
                    }
                    BookZBottomBar(
                        selected = BookZTab.entries.firstOrNull { it.route == route } ?: BookZTab.Reading,
                        onSelect = { nav.openTab(it.route) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = BookZTab.Reading.route,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
            enterTransition = { EnterTransition.None },
            exitTransition = { fadeOut(snap()) },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { fadeOut(snap()) },
        ) {
            composable(BookZTab.Reading.route) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ReadingNowScreen(
                        vm = vm,
                        onOpenBook = { id -> openBook(id) },
                        onSettings = { nav.navigate("settings") },
                        onOpenYear = { year -> nav.navigate("year/$year") },
                        onOpenArchive = { nav.navigate("years") },
                        onOpenQueue = { nav.navigate("queue") },
                    )
                }
            }
            composable(BookZTab.Library.route) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LibraryScreen(
                        vm = vm,
                        onOpenBook = { id -> openBook(id) },
                        onSettings = { nav.navigate("settings") },
                    )
                }
            }
            composable(BookZTab.Bookmarks.route) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BookmarksInboxScreen(
                        vm = vm,
                        onOpenBook = { id -> openBook(id) },
                        onOpenBookmark = { id, locatorJson ->
                            scope.launch {
                                val book = vm.getBook(id)
                                if (book?.format == BookFormat.AUDIO.name) {
                                    // Audio locators store ms in startOffset; do not use reader page jump.
                                    app.books.reader.AudioBookmark.positionMs(locatorJson)?.let {
                                        vm.queueAudioSeek(it)
                                    }
                                    nav.navigate("audio/$id")
                                } else {
                                    app.books.reader.TextLocator.parse(locatorJson)?.let {
                                        vm.queueReaderJump(it)
                                    }
                                    nav.navigate("reader/$id")
                                }
                            }
                        },
                        onOpenHighlight = { h ->
                            // Same path as ★ list: land on the mark, not last reading page.
                            app.books.reader.TextLocator.parse(h.locator)?.let { loc ->
                                vm.queueHighlightJump(loc, h.id)
                            }
                            openBook(h.bookId)
                        },
                        onSettings = { nav.navigate("settings") },
                    )
                }
            }
            composable("reader/{bookId}") { back ->
                val id = back.arguments?.getString("bookId") ?: return@composable
                CompositionLocalProvider(LocalReaderBackground provides { readerBg = it }) {
                    ReaderScreen(
                        bookId = id,
                        vm = vm,
                        onBack = { nav.popBackStack() },
                        onHighlights = { nav.navigate("highlights/$id") },
                    )
                }
            }
            composable("audio/{bookId}") { back ->
                val id = back.arguments?.getString("bookId") ?: return@composable
                var book by remember { mutableStateOf<BookEntity?>(null) }
                LaunchedEffect(id) { book = vm.getBook(id) }
                val b = book
                if (b != null) {
                    AudioPlayerScreen(
                        book = b,
                        vm = vm,
                        onBack = { nav.popBackStack() },
                        onOpenTextBookmark = { bookmarkId ->
                            vm.queueExpandBookmark(bookmarkId)
                            // restoreState would put the audio route back on top of Закладки.
                            nav.navigate(BookZTab.Bookmarks.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = false
                            }
                        },
                    )
                }
            }
            composable("highlights/{bookId}") { back ->
                val id = back.arguments?.getString("bookId") ?: return@composable
                HighlightsScreen(
                    bookId = id,
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onJump = { h ->
                        app.books.reader.TextLocator.parse(h.locator)?.let { loc ->
                            vm.queueHighlightJump(loc, h.id)
                        }
                        nav.popBackStack()
                    },
                )
            }
            composable("year/{year}") { back ->
                val year = back.arguments?.getString("year")?.toIntOrNull() ?: return@composable
                app.books.ui.YearReviewScreen(
                    year = year,
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenBook = { id -> openBook(id) },
                )
            }
            composable("years") {
                app.books.ui.YearArchiveScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenYear = { year -> nav.navigate("year/$year") },
                )
            }
            composable("queue") {
                app.books.ui.ReadingQueueScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenBook = { id -> openBook(id) },
                )
            }
            composable("settings") {
                SettingsScreen(vm = vm, onBack = { nav.popBackStack() })
            }
        }
    }
}

private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun BookZBottomBar(
    selected: BookZTab,
    onSelect: (BookZTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookZTab.entries.forEach { tab ->
            val tint = if (selected == tab) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(tab) }
                    .semantics { this.selected = selected == tab }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tab.icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(25.dp))
                Text(
                    tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected == tab) FontWeight.SemiBold else FontWeight.Normal,
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}
