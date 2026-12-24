package app.books.audio

import android.content.Context
import app.books.asr.AsrLanguage
import app.books.asr.BookmarkSnippetAsr
import app.books.sync.AppSettings
import java.io.File

/**
 * Thin adapter over sibling [BookmarkSnippetAsr] / AsrTier (Zipformer mid + Whisper-small).
 * Do not reimplement ASR here — packs and engines live in `app.books.asr`.
 */
interface AsrSnippetTranscriber {
    data class Request(
        val audioFile: File,
        val positionMs: Long,
        val windowBeforeMs: Long = 7_000,
        val windowAfterMs: Long = 7_000,
        val languageHint: String? = null, // "ru" / "en"
    )

    data class Result(
        val text: String?,
        val engine: String,
        val note: String? = null,
        val latencyMs: Long? = null,
    )

    suspend fun transcribe(request: Request): Result
}

/** Wraps [BookmarkSnippetAsr] from `cursor/bookz-asr-tiers-e325`. */
class TierAsrSnippetTranscriber(
    context: Context,
    settings: AppSettings = AppSettings(context),
) : AsrSnippetTranscriber {
    private val asr = BookmarkSnippetAsr(context.applicationContext, settings)

    override suspend fun transcribe(request: AsrSnippetTranscriber.Request): AsrSnippetTranscriber.Result {
        val language = when (request.languageHint?.lowercase()) {
            "en", "eng", "english" -> AsrLanguage.EN
            else -> AsrLanguage.RU
        }
        val windowSeconds = ((request.windowBeforeMs + request.windowAfterMs) / 2.0) / 1000.0
        return runCatching {
            val r = asr.transcribe(
                BookmarkSnippetAsr.Request(
                    mediaFile = request.audioFile,
                    positionMs = request.positionMs,
                    language = language,
                    windowSeconds = windowSeconds.coerceAtLeast(1.0),
                ),
            )
            AsrSnippetTranscriber.Result(
                text = r.text.ifBlank { null },
                engine = r.tier.name,
                note = if (r.degradedFromFlagship) "degraded Flagship→Mid" else null,
                latencyMs = r.latencyMs,
            )
        }.getOrElse { e ->
            AsrSnippetTranscriber.Result(
                text = null,
                engine = "error",
                note = e.message ?: e::class.java.simpleName,
            )
        }
    }
}

object AsrSnippet {
    @Volatile
    private var cached: AsrSnippetTranscriber? = null

    fun transcriber(context: Context): AsrSnippetTranscriber {
        cached?.let { return it }
        return TierAsrSnippetTranscriber(context).also { cached = it }
    }
}
