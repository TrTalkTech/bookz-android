package app.books.ui

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.books.BooksApp
import app.books.asr.BookmarkAsrApply
import app.books.audio.AudioProgress
import app.books.audio.AudiobookPlayerService
import app.books.audio.PlaybackSpeed
import app.books.audio.PlayerTimeFormat
import app.books.data.BookEntity
import app.books.data.BookLabels
import app.books.data.BookmarkEntity
import app.books.importing.AudioImporter
import app.books.reader.AudioBookmark
import app.books.reader.BookBookmarks
import app.books.reader.BookmarkTextMark
import coil.compose.AsyncImage
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    book: BookEntity,
    vm: BooksViewModel,
    onBack: () -> Unit,
    onOpenTextBookmark: (bookmarkId: String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audio = remember(book.packagePath) { AudioImporter.resolveAudioFile(book.packagePath) }
    val displayTitle = remember(book.title) { BookLabels.displayTitle(book) }
    val artist = book.authors.ifBlank { "BookZ" }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var asrNote by remember { mutableStateOf<String?>(null) }
    var pendingBookmarkId by remember { mutableStateOf<String?>(null) }
    var pendingBookmarkPos by remember { mutableLongStateOf(0L) }
    var slider by remember { mutableFloatStateOf(0f) }
    val settings = remember { BooksApp.instance.settings }
    var speed by remember {
        mutableFloatStateOf(PlaybackSpeed.sanitize(settings.playbackSpeed))
    }
    var speedMenu by remember { mutableStateOf(false) }
    val resumeMs = remember(book.id, book.progressLocator) {
        AudioProgress.positionMs(book.progressLocator)
    }
    var showBookmarks by remember { mutableStateOf(false) }
    var timelinePopup by remember { mutableStateOf<BookmarkEntity?>(null) }
    val storedBookmarks by remember(book.id) { vm.bookmarksFlow(book.id) }
        .collectAsState(initial = emptyList())
    val bookBookmarks = remember(storedBookmarks, book.id) {
        BookBookmarks.forBook(storedBookmarks, book.id)
    }

    fun seekToBookmark(locatorJson: String) {
        val seekMs = AudioBookmark.positionMs(locatorJson) ?: return
        val c = controller
        if (c != null) {
            val d = c.duration
            val target = if (d > 0L) seekMs.coerceAtMost(d) else seekMs
            c.seekTo(target)
            position = target
            if (d > 0L) {
                duration = d
                slider = (target.toFloat() / d.toFloat()).coerceIn(0f, 1f)
            }
        } else {
            vm.queueAudioSeek(seekMs)
        }
        showBookmarks = false
    }

    BackHandler(enabled = showBookmarks) { showBookmarks = false }

    fun applySpeed(next: Float) {
        val chosen = PlaybackSpeed.sanitize(next)
        speed = chosen
        settings.playbackSpeed = chosen
        controller?.setPlaybackSpeed(chosen)
    }

    fun persistProgress(pos: Long, dur: Long) {
        if (pos <= 0L) return
        vm.saveProgress(
            book.id,
            AudioProgress.locator(pos),
            AudioProgress.percent(pos, dur),
        )
    }

    LaunchedEffect(book.id) {
        vm.openBook(book.id)
    }

    LaunchedEffect(bookBookmarks, pendingBookmarkId) {
        val id = pendingBookmarkId ?: return@LaunchedEffect
        val bm = bookBookmarks.firstOrNull { it.id == id } ?: return@LaunchedEffect
        val snippet = bm.snippetText?.takeIf { it.isNotBlank() }
        asrNote = when {
            snippet != null -> snippet
            bm.asrTier == BookmarkAsrApply.TIER_FAILED ->
                "Закладка ${PlayerTimeFormat.elapsed(pendingBookmarkPos)} · текст не распознан"
            bm.asrTier == BookmarkAsrApply.TIER_PENDING ->
                "Закладка ${PlayerTimeFormat.elapsed(pendingBookmarkPos)} · распознаю…"
            else ->
                "Закладка ${PlayerTimeFormat.elapsed(pendingBookmarkPos)} · ${bm.asrTier ?: "ASR"}"
        }
    }

    DisposableEffect(book.id, audio) {
        val file = audio
        if (file == null) {
            onDispose { }
        } else {
            val coverUri = book.coverPath?.takeIf { File(it).isFile }?.let { Uri.fromFile(File(it)) }
            val svc = Intent(context, AudiobookPlayerService::class.java).apply {
                putExtra(AudiobookPlayerService.EXTRA_PATH, Uri.fromFile(file).toString())
                putExtra(AudiobookPlayerService.EXTRA_BOOK_ID, book.id)
                putExtra(AudiobookPlayerService.EXTRA_TITLE, displayTitle)
                putExtra(AudiobookPlayerService.EXTRA_ARTIST, artist)
                putExtra(AudiobookPlayerService.EXTRA_START_MS, resumeMs)
                if (coverUri != null) putExtra(AudiobookPlayerService.EXTRA_ARTWORK_URI, coverUri.toString())
            }
            ContextCompat.startForegroundService(context, svc)
            val token = SessionToken(context, ComponentName(context, AudiobookPlayerService::class.java))
            val future: ListenableFuture<MediaController> =
                MediaController.Builder(context, token).buildAsync()
            future.addListener(
                {
                    runCatching {
                        val c = future.get()
                        controller = c
                        c.addListener(object : Player.Listener {
                            override fun onIsPlayingChanged(isPlaying: Boolean) {
                                playing = isPlaying
                                if (!isPlaying) {
                                    persistProgress(c.currentPosition, c.duration.coerceAtLeast(0L))
                                }
                            }

                            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                                speed = PlaybackSpeed.sanitize(playbackParameters.speed)
                            }
                        })
                        val restored = PlaybackSpeed.sanitize(settings.playbackSpeed)
                        speed = restored
                        c.setPlaybackSpeed(restored)
                        if (c.mediaItemCount == 0) {
                            val meta = MediaMetadata.Builder()
                                .setTitle(displayTitle)
                                .setArtist(artist)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                            if (coverUri != null) meta.setArtworkUri(coverUri)
                            c.setMediaItem(
                                MediaItem.Builder()
                                    .setMediaId(book.id)
                                    .setUri(Uri.fromFile(file))
                                    .setMediaMetadata(meta.build())
                                    .build(),
                            )
                            c.prepare()
                        }
                        if (resumeMs > 0L && c.currentPosition < 1_500L) {
                            c.seekTo(resumeMs)
                        }
                    }
                },
                MoreExecutors.directExecutor(),
            )
            onDispose {
                val c = controller
                if (c != null) {
                    persistProgress(c.currentPosition, c.duration.coerceAtLeast(0L))
                } else if (position > 0L) {
                    persistProgress(position, duration)
                }
                controller = null
                MediaController.releaseFuture(future)
            }
        }
    }

    LaunchedEffect(controller) {
        var ticks = 0
        while (true) {
            val c = controller
            if (c != null) {
                position = c.currentPosition
                duration = c.duration.coerceAtLeast(0L)
                if (duration > 0) slider = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                playing = c.isPlaying
                ticks += 1
                if (ticks % 4 == 0) persistProgress(position, duration)
            }
            delay(500)
        }
    }

    // Inbox bookmark tap queues ms; player used to ignore it and start at 0.
    // Service prepare() can reset position after the first seek, so re-apply briefly.
    LaunchedEffect(controller, book.id) {
        val c = controller ?: return@LaunchedEffect
        val seekMs = vm.consumePendingAudioSeek() ?: return@LaunchedEffect
        repeat(50) { attempt ->
            val d = c.duration
            if (c.playbackState == Player.STATE_READY || d > 0L) {
                val target = if (d > 0L) seekMs.coerceAtMost(d) else seekMs
                if (kotlin.math.abs(c.currentPosition - target) > 750L) {
                    c.seekTo(target)
                }
                position = c.currentPosition
                duration = d.coerceAtLeast(0L)
                if (duration > 0L) {
                    slider = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                }
                if (attempt > 4 && kotlin.math.abs(c.currentPosition - target) <= 1_500L) {
                    return@LaunchedEffect
                }
            }
            delay(100)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showBookmarks) "Закладки" else "Аудиокнига") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (showBookmarks) showBookmarks = false else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (!showBookmarks) {
                        IconButton(onClick = { showBookmarks = true }) {
                            Icon(
                                Icons.Outlined.Bookmarks,
                                contentDescription = "Закладки этой книги",
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (showBookmarks) {
            InBookAudioBookmarks(
                bookTitle = displayTitle,
                bookmarks = bookBookmarks,
                onJump = { seekToBookmark(it.locator) },
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            )
            return@Scaffold
        }
        Column(
            Modifier
                .padding(padding)
                .padding(horizontal = 24.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (audio == null) {
                Spacer(Modifier.weight(1f))
                Text("Аудиофайл не найден")
                Spacer(Modifier.weight(1f))
                return@Column
            }

            Spacer(Modifier.height(8.dp))
            PlayerCover(book = book, title = displayTitle, modifier = Modifier.fillMaxWidth(0.72f))
            Spacer(Modifier.height(20.dp))
            Text(
                displayTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            if (book.authors.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    book.authors,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.weight(1f))

            val popupDensity = LocalDensity.current
            val timelinePopupGapPx = with(popupDensity) { 8.dp.roundToPx() }
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            PlayerTimeFormat.elapsed(position),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            PlayerTimeFormat.duration(duration),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BookmarkTimeline(
                        slider = slider,
                        durationMs = duration,
                        bookmarks = bookBookmarks,
                        onSliderChange = { slider = it },
                        onSliderFinished = {
                            val c = controller ?: return@BookmarkTimeline
                            if (duration > 0) c.seekTo((slider * duration).toLong())
                            timelinePopup = null
                        },
                        onMarkTap = { bm ->
                            seekToBookmark(bm.locator)
                            timelinePopup = bm
                        },
                    )
                }
                timelinePopup?.let { bm ->
                    BookmarkTextPopup(
                        bookmark = bm,
                        onTap = { onOpenTextBookmark(bm.id) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .zIndex(2f)
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                // Zero height: overlay above the timeline, do not reflow controls.
                                layout(placeable.width, 0) {
                                    placeable.place(0, -(placeable.height + timelinePopupGapPx))
                                }
                            },
                    )
                }
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = { speedMenu = true }) {
                    Text("Скорость ${PlaybackSpeed.label(speed)}")
                }
                DropdownMenu(
                    expanded = speedMenu,
                    onDismissRequest = { speedMenu = false },
                ) {
                    PlaybackSpeed.OPTIONS.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(PlaybackSpeed.label(option)) },
                            onClick = {
                                applySpeed(option)
                                speedMenu = false
                            },
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        controller?.seekTo((controller!!.currentPosition - 10_000).coerceAtLeast(0))
                    },
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        Icons.Default.Replay10,
                        contentDescription = "Назад на 10 секунд",
                        modifier = Modifier.size(32.dp),
                    )
                }
                FilledIconButton(
                    onClick = {
                        val c = controller ?: return@FilledIconButton
                        if (c.isPlaying) c.pause() else c.play()
                    },
                    modifier = Modifier.size(80.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playing) "Пауза" else "Воспроизведение",
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(
                    onClick = {
                        val c = controller ?: return@IconButton
                        val d = c.duration
                        val t = c.currentPosition + 30_000
                        c.seekTo(if (d > 0) t.coerceAtMost(d) else t)
                    },
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        Icons.Default.Forward30,
                        contentDescription = "Вперёд на 30 секунд",
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(
                    onClick = {
                        val c = controller ?: return@IconButton
                        val pos = c.currentPosition
                        pendingBookmarkPos = pos
                        asrNote = "Закладка ${PlayerTimeFormat.elapsed(pos)} · сохраняю…"
                        scope.launch {
                            runCatching {
                                vm.addAudiobookBookmark(
                                    bookId = book.id,
                                    mediaFile = audio,
                                    positionMs = pos,
                                    languageHint = "ru",
                                )
                            }.onSuccess { bm ->
                                pendingBookmarkId = bm.id
                                asrNote = "Закладка ${PlayerTimeFormat.elapsed(pos)} · распознаю…"
                            }.onFailure { e ->
                                pendingBookmarkId = null
                                asrNote = e.message ?: "Не удалось сохранить закладку"
                            }
                        }
                    },
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(Icons.Default.Bookmark, contentDescription = "Закладка + ASR")
                }
            }
            asrNote?.let { note ->
                Spacer(Modifier.height(8.dp))
                // Keep selectable so long-press can copy ASR snippet (bookmarks polish / BZ-011).
                SelectionContainer {
                    Text(
                        note.let { if (it.length > 120) it.take(117) + "…" else it },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            TextButton(onClick = { showBookmarks = true }) { Text("Закладки") }
            TextButton(onClick = onBack) { Text("К библиотеке") }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun BookmarkTimeline(
    slider: Float,
    durationMs: Long,
    bookmarks: List<BookmarkEntity>,
    onSliderChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    onMarkTap: (BookmarkEntity) -> Unit,
) {
    val marks = remember(bookmarks, durationMs) {
        bookmarks.mapNotNull { bm ->
            val ms = AudioBookmark.positionMs(bm.locator) ?: return@mapNotNull null
            val fraction = BookmarkTextMark.timelineFraction(ms, durationMs) ?: return@mapNotNull null
            bm to fraction
        }
    }
    val markColor = MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        val trackPad = 10.dp
        val trackWidth = (maxWidth - trackPad * 2).coerceAtLeast(1.dp)
        Slider(
            value = slider,
            onValueChange = onSliderChange,
            onValueChangeFinished = onSliderFinished,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = trackPad),
        ) {
            val cy = size.height / 2f
            marks.forEach { (_, fraction) ->
                val x = size.width * fraction
                drawLine(
                    color = markColor,
                    start = Offset(x, cy - 14.dp.toPx()),
                    end = Offset(x, cy + 14.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        marks.forEach { (bm, fraction) ->
            val xDp = trackPad + trackWidth * fraction
            val hit = 28.dp
            Box(
                Modifier
                    .offset(x = xDp - hit / 2, y = 10.dp)
                    .size(hit)
                    .zIndex(1f)
                    .semantics {
                        contentDescription = "Метка ${bm.label ?: "закладки"}"
                    }
                    .clickable { onMarkTap(bm) },
            )
        }
    }
}

@Composable
private fun BookmarkTextPopup(
    bookmark: BookmarkEntity,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snippet = bookmark.snippetText?.takeIf { it.isNotBlank() }
        ?: bookmark.label
        ?: "Закладка"
    Column(
        modifier
            .shadow(6.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .clickable(onClick = onTap)
            .semantics { contentDescription = "Текст закладки" }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            bookmark.label ?: "Закладка",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            snippet,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InBookAudioBookmarks(
    bookTitle: String,
    bookmarks: List<BookmarkEntity>,
    onJump: (BookmarkEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.padding(horizontal = 16.dp),
    ) {
        Text(
            bookTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
        )
        if (bookmarks.isEmpty()) {
            Text(
                "В этой книге пока нет закладок.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(bookmarks, key = { it.id }) { bm ->
                    val snippet = bm.snippetText?.takeIf { it.isNotBlank() }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Default.Bookmark,
                            contentDescription = "Закладка",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(bookTitle, fontWeight = FontWeight.Medium)
                            Text(
                                bm.label ?: "Закладка",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (snippet != null) {
                                Spacer(Modifier.height(6.dp))
                                AudioBookmarkExpandedText(
                                    snippet = snippet,
                                    locatorJson = bm.locator,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { onJump(bm) }) {
                                Text("К закладке в аудиокниге")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerCover(book: BookEntity, title: String, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val coverFile = book.coverPath?.let { File(it) }?.takeIf { it.isFile }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (coverFile != null) {
            AsyncImage(
                model = coverFile,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            // Legacy / missing cover.jpg — title initials, not a gray headset tile.
            Text(
                title.take(2).uppercase(),
                fontSize = 72.sp,
                fontWeight = FontWeight.SemiBold,
                color = ink.copy(alpha = 0.9f),
            )
        }
    }
}

