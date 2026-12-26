package app.books.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import app.books.BooksApp
import app.books.MainActivity
import app.books.R
import app.books.data.BookFormat
import kotlinx.coroutines.runBlocking

/**
 * Media3 [MediaSessionService] for audiobooks.
 *
 * Callers use [androidx.core.content.ContextCompat.startForegroundService]; Android 8+
 * (strict on 14+/API 34–37) requires [startForeground] within the FGS timeout. We promote
 * immediately in [onCreate]/[onStartCommand] with type [ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK],
 * then let Media3 refresh the media-style notification / lock-screen session.
 */
class AudiobookPlayerService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var sessionActivity: PendingIntent? = null
    private val listeningClock = ListeningSessionClock()
    private var activeBookId: String = ""

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.audiobook_playback_channel)
                .setNotificationId(NOTIFICATION_ID)
                .build(),
        )
        val exo = ExoPlayer.Builder(this).build().also { p ->
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                true,
            )
            // Tempo only; Media3 keeps pitch natural.
            p.setPlaybackSpeed(PlaybackSpeed.sanitize(BooksApp.instance.settings.playbackSpeed))
            p.addListener(
                object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        val bookId = activeBookId.ifBlank { p.currentMediaItem?.mediaId.orEmpty() }
                        val now = System.currentTimeMillis()
                        if (isPlaying && bookId.isNotBlank()) {
                            listeningClock.onPlaying(bookId, now)?.let { flushListening(it) }
                        } else {
                            listeningClock.onStopped(now)?.let { flushListening(it) }
                        }
                    }
                },
            )
        }
        player = exo
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        sessionActivity = pi
        session = MediaSession.Builder(this, exo).setSessionActivity(pi).build()
        // startForegroundService already fired — enter FGS before any heavy work returns.
        promoteToForeground(getString(R.string.app_name))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val path = intent?.getStringExtra(EXTRA_PATH)
        val bookId = intent?.getStringExtra(EXTRA_BOOK_ID).orEmpty()
        if (bookId.isNotBlank()) activeBookId = bookId
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: getString(R.string.app_name)
        val artist = intent?.getStringExtra(EXTRA_ARTIST)?.takeIf { it.isNotBlank() }
            ?: getString(R.string.app_name)
        val artwork = intent?.getStringExtra(EXTRA_ARTWORK_URI)
        val startMs = intent?.getLongExtra(EXTRA_START_MS, 0L) ?: 0L
        // Re-assert before prepare/play; API 34+ kills if still not in foreground.
        promoteToForeground(title)
        if (path != null) {
            val p = player
            if (p != null) {
                val currentUri = p.currentMediaItem?.localConfiguration?.uri?.toString()
                val alreadyLoaded = currentUri == path && p.playbackState != Player.STATE_IDLE
                if (!alreadyLoaded) {
                    val meta = MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .setAlbumArtist(artist)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                    if (!artwork.isNullOrBlank()) {
                        meta.setArtworkUri(android.net.Uri.parse(artwork))
                    }
                    p.setMediaItem(
                        MediaItem.Builder()
                            .setMediaId(bookId)
                            .setUri(path)
                            .setMediaMetadata(meta.build())
                            .build(),
                    )
                    p.prepare()
                    if (startMs > 0L) p.seekTo(startMs)
                } else if (startMs > 0L && p.currentPosition < 1_500L) {
                    // Same file is loaded but prepare/open reset near the start.
                    p.seekTo(startMs)
                }
                p.setPlaybackSpeed(PlaybackSpeed.sanitize(BooksApp.instance.settings.playbackSpeed))
                p.play()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        // Media3 owns media actions / lock-screen metadata after the early FGS promote.
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onDestroy() {
        listeningClock.onStopped(System.currentTimeMillis())?.let { flushListening(it) }
        session?.release()
        session = null
        player?.release()
        player = null
        sessionActivity = null
        super.onDestroy()
    }

    private fun flushListening(session: ListeningSessionClock.Session) {
        if (!BooksApp.instance.isMainProcess) return
        runCatching {
            runBlocking {
                BooksApp.instance.repository.recordReadingSession(
                    bookId = session.bookId,
                    startedAt = session.startedAt,
                    endedAt = session.endedAt,
                    pagesDelta = 0,
                    format = BookFormat.AUDIO.name,
                )
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val existing = mgr.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        mgr.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.audiobook_playback_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.audiobook_playback_placeholder)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    private fun promoteToForeground(title: String) {
        val notification = buildBootstrapNotification(title)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    private fun buildBootstrapNotification(title: String): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(getString(R.string.audiobook_playback_placeholder))
            .setSmallIcon(R.drawable.ic_stat_audiobook)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(sessionActivity)
        val mediaSession = session
        if (mediaSession != null) {
            builder.setStyle(MediaStyleNotificationHelper.MediaStyle(mediaSession))
        }
        return builder.build()
    }

    companion object {
        const val EXTRA_PATH = "path"
        const val EXTRA_BOOK_ID = "book_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_ARTIST = "artist"
        const val EXTRA_ARTWORK_URI = "artwork_uri"
        const val EXTRA_START_MS = "start_ms"

        /** Shared with [DefaultMediaNotificationProvider] so Media3 replaces the same FGS notification. */
        const val CHANNEL_ID = "audiobook_playback"
        const val NOTIFICATION_ID = 1001
    }
}
