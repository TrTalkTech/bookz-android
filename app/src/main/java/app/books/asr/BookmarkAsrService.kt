package app.books.asr

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import app.books.sync.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Runs bookmark clip extract + sherpa-onnx in process `:asr`.
 * A native crash or Whisper OOM kills only this process; the UI process keeps
 * the already-saved bookmark.
 */
class BookmarkAsrService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val bookmarkId = intent?.getStringExtra(BookmarkAsrJob.EXTRA_BOOKMARK_ID)
        val mediaPath = intent?.getStringExtra(BookmarkAsrJob.EXTRA_MEDIA_PATH)
        val positionMs = intent?.getLongExtra(BookmarkAsrJob.EXTRA_POSITION_MS, 0L) ?: 0L
        val language = when (intent?.getStringExtra(BookmarkAsrJob.EXTRA_LANGUAGE)?.uppercase()) {
            "EN" -> AsrLanguage.EN
            else -> AsrLanguage.RU
        }
        if (bookmarkId.isNullOrBlank() || mediaPath.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        scope.launch {
            mutex.withLock {
                val outcome = transcribeSafe(bookmarkId, File(mediaPath), positionMs, language)
                try {
                    BookmarkAsrJob.writeResult(applicationContext, outcome)
                    BookmarkAsrJob.notifyDone(applicationContext, bookmarkId)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to publish ASR result for $bookmarkId: ${t.message}", t)
                }
            }
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun transcribeSafe(
        bookmarkId: String,
        mediaFile: File,
        positionMs: Long,
        language: AsrLanguage,
    ): BookmarkAsrApply.Outcome {
        return try {
            val settings = AppSettings(applicationContext)
            val asr = BookmarkSnippetAsr(applicationContext, settings)
            val result = asr.transcribe(
                BookmarkSnippetAsr.Request(
                    mediaFile = mediaFile,
                    positionMs = positionMs,
                    language = language,
                ),
            )
            val clipStart = app.books.reader.BookmarkTextMark.clipStartMs(positionMs)
            val offsetSec = ((positionMs - clipStart).coerceAtLeast(0L) / 1000f)
            val snippet = result.text.replace(Regex("\\s+"), " ").trim().take(400)
            val mark = app.books.reader.BookmarkTextMark.spanFromTokens(
                text = snippet,
                tokens = result.tokens,
                timestamps = result.timestamps,
                bookmarkOffsetSec = offsetSec,
            ) ?: snippet.takeIf { it.isNotBlank() }?.let {
                app.books.reader.BookmarkTextMark.spanForClip(it, positionMs)
            }
            BookmarkAsrApply.Outcome(
                bookmarkId = bookmarkId,
                ok = true,
                text = result.text,
                tier = result.tier.name,
                latencyMs = result.latencyMs,
                markStart = mark?.start,
                markEnd = mark?.end,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Bookmark ASR failed for $bookmarkId: ${t.message}", t)
            BookmarkAsrApply.Outcome(
                bookmarkId = bookmarkId,
                ok = false,
                error = t.message ?: t::class.java.simpleName,
            )
        }
    }

    companion object {
        private const val TAG = "BookmarkAsrService"
    }
}
