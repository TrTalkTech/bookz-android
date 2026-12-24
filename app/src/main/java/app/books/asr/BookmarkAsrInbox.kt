package app.books.asr

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import app.books.BooksApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Main-process listener: apply `:asr` result files to Room.
 * Survives a missed broadcast by scanning leftover files on start.
 */
object BookmarkAsrInbox {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var started = false

    fun start(app: BooksApp) {
        if (started) return
        started = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent?) {
                val id = intent?.getStringExtra(BookmarkAsrJob.EXTRA_BOOKMARK_ID)
                scope.launch { applyPending(app, id) }
            }
        }
        ContextCompat.registerReceiver(
            app,
            receiver,
            IntentFilter(BookmarkAsrJob.ACTION_DONE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch { applyPending(app, bookmarkId = null) }
    }

    suspend fun applyPending(app: BooksApp, bookmarkId: String?) {
        val files = if (bookmarkId.isNullOrBlank()) {
            BookmarkAsrJob.jobsDir(app).listFiles { f -> f.isFile && f.name.endsWith(".json") }
                ?.toList()
                .orEmpty()
        } else {
            listOf(BookmarkAsrJob.resultFile(app, bookmarkId))
        }
        for (file in files) {
            val outcome = BookmarkAsrJob.readResult(file) ?: continue
            try {
                app.repository.applyAudiobookAsrResult(outcome)
                file.delete()
            } catch (t: Throwable) {
                Log.w(TAG, "Could not apply ASR result ${outcome.bookmarkId}: ${t.message}", t)
            }
        }
    }

    private const val TAG = "BookmarkAsrInbox"
}
