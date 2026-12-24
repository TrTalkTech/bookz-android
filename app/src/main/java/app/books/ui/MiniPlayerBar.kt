package app.books.ui

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.books.audio.AudioProgress
import app.books.audio.AudiobookPlayerService
import app.books.audio.MiniPlayerLogic
import app.books.data.BookEntity
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay

data class AudiobookSessionUi(
    val controller: MediaController? = null,
    val active: Boolean = false,
    val playing: Boolean = false,
    val title: String = "",
    val bookId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

@Composable
fun rememberAudiobookSession(books: List<BookEntity>): AudiobookSessionUi {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var snapshot by remember { mutableStateOf(AudiobookSessionUi()) }
    val latestBooks = rememberUpdatedState(books)

    DisposableEffect(Unit) {
        onDispose {
            controller?.release()
            controller = null
        }
    }

    LaunchedEffect(Unit) {
        var pending: ListenableFuture<MediaController>? = null
        while (true) {
            val running = isAudiobookServiceRunning(context)
            val current = controller
            if (running && current == null && pending == null) {
                val token = SessionToken(
                    context,
                    ComponentName(context, AudiobookPlayerService::class.java),
                )
                val future = MediaController.Builder(context, token).buildAsync()
                pending = future
                future.addListener(
                    {
                        runCatching {
                            val connected = future.get()
                            controller = connected
                        }
                        pending = null
                    },
                    MoreExecutors.directExecutor(),
                )
            } else if (!running && current != null) {
                current.release()
                controller = null
                snapshot = AudiobookSessionUi()
            } else if (!running && pending != null) {
                MediaController.releaseFuture(pending!!)
                pending = null
            }
            val live = controller
            snapshot = if (live != null) {
                live.toSessionUi(latestBooks.value)
            } else {
                snapshot.copy(controller = null, active = false, playing = false)
            }
            delay(350)
        }
    }

    LaunchedEffect(books, controller) {
        val live = controller ?: return@LaunchedEffect
        snapshot = live.toSessionUi(books)
    }

    return snapshot.copy(controller = controller)
}

@Composable
fun MiniPlayerBar(
    title: String,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = title.ifBlank { "Аудиокнига" }
    val fraction = MiniPlayerLogic.progressFraction(positionMs, durationMs)
    val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    Box(
        modifier = modifier
            .padding(horizontal = 28.dp)
            .padding(top = 2.dp, bottom = 2.dp)
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onOpen)
            .semantics { contentDescription = "Миниплеер $label" },
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .background(fill),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Пауза" else "Воспроизведение",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

fun persistMiniPlayerProgress(vm: BooksViewModel, session: AudiobookSessionUi) {
    val bookId = session.bookId ?: return
    val pos = session.controller?.currentPosition ?: session.positionMs
    val dur = (session.controller?.duration ?: session.durationMs).coerceAtLeast(0L)
    if (pos <= 0L) return
    vm.saveProgress(bookId, AudioProgress.locator(pos), AudioProgress.percent(pos, dur))
}

private fun MediaController.toSessionUi(books: List<BookEntity>): AudiobookSessionUi {
    val item = currentMediaItem
    val title = mediaMetadata.title?.toString()
        ?: item?.mediaMetadata?.title?.toString()
        ?: ""
    val mediaId = item?.mediaId
    val bookId = MiniPlayerLogic.resolveBookId(mediaId, title, books)
    val active = MiniPlayerLogic.sessionActive(
        connected = true,
        mediaItemCount = mediaItemCount,
        playbackState = playbackState,
    )
    return AudiobookSessionUi(
        controller = this,
        active = active,
        playing = isPlaying,
        title = title,
        bookId = bookId,
        positionMs = currentPosition.coerceAtLeast(0L),
        durationMs = duration.coerceAtLeast(0L),
    )
}

@Suppress("DEPRECATION")
internal fun isAudiobookServiceRunning(context: Context): Boolean {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
    val name = AudiobookPlayerService::class.java.name
    return am.getRunningServices(64).any { it.service.className == name }
}
