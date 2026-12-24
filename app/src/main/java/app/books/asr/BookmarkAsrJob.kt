package app.books.asr

import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.io.File

/**
 * Cross-process bookmark ASR job: extras for [BookmarkAsrService] and result
 * files under filesDir/asr-jobs/. The UI process owns Room writes.
 */
object BookmarkAsrJob {
    const val ACTION_DONE = "app.books.ASR_BOOKMARK_DONE"
    const val EXTRA_BOOKMARK_ID = "bookmarkId"
    const val EXTRA_BOOK_ID = "bookId"
    const val EXTRA_MEDIA_PATH = "mediaPath"
    const val EXTRA_POSITION_MS = "positionMs"
    const val EXTRA_LANGUAGE = "language"

    fun jobsDir(context: Context): File =
        File(context.filesDir, "asr-jobs").also { it.mkdirs() }

    fun resultFile(context: Context, bookmarkId: String): File =
        File(jobsDir(context), "$bookmarkId.json")

    fun enqueue(
        context: Context,
        bookmarkId: String,
        bookId: String,
        mediaFile: File,
        positionMs: Long,
        language: AsrLanguage,
    ) {
        val intent = Intent(context, BookmarkAsrService::class.java).apply {
            putExtra(EXTRA_BOOKMARK_ID, bookmarkId)
            putExtra(EXTRA_BOOK_ID, bookId)
            putExtra(EXTRA_MEDIA_PATH, mediaFile.absolutePath)
            putExtra(EXTRA_POSITION_MS, positionMs)
            putExtra(EXTRA_LANGUAGE, language.name)
        }
        context.startService(intent)
    }

    fun writeResult(context: Context, outcome: BookmarkAsrApply.Outcome) {
        val json = JSONObject()
            .put("bookmarkId", outcome.bookmarkId)
            .put("ok", outcome.ok)
            .put("text", outcome.text ?: JSONObject.NULL)
            .put("tier", outcome.tier ?: JSONObject.NULL)
            .put("latencyMs", outcome.latencyMs ?: JSONObject.NULL)
            .put("error", outcome.error ?: JSONObject.NULL)
            .put("markStart", outcome.markStart ?: JSONObject.NULL)
            .put("markEnd", outcome.markEnd ?: JSONObject.NULL)
        val dest = resultFile(context, outcome.bookmarkId)
        val tmp = File(dest.absolutePath + ".part")
        tmp.writeText(json.toString())
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }

    fun readResult(file: File): BookmarkAsrApply.Outcome? {
        if (!file.isFile) return null
        return try {
            val json = JSONObject(file.readText())
            BookmarkAsrApply.Outcome(
                bookmarkId = json.getString("bookmarkId"),
                ok = json.optBoolean("ok", false),
                text = json.optString("text").takeIf { it.isNotBlank() && it != "null" },
                tier = json.optString("tier").takeIf { it.isNotBlank() && it != "null" },
                latencyMs = json.optLong("latencyMs").takeIf { json.has("latencyMs") && !json.isNull("latencyMs") },
                error = json.optString("error").takeIf { it.isNotBlank() && it != "null" },
                markStart = json.optInt("markStart").takeIf { json.has("markStart") && !json.isNull("markStart") },
                markEnd = json.optInt("markEnd").takeIf { json.has("markEnd") && !json.isNull("markEnd") },
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun notifyDone(context: Context, bookmarkId: String) {
        val intent = Intent(ACTION_DONE).setPackage(context.packageName)
            .putExtra(EXTRA_BOOKMARK_ID, bookmarkId)
        context.sendBroadcast(intent)
    }
}
