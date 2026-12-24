package app.books.asr

import android.content.Context
import android.util.Log
import app.books.sync.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Bookmark snippet path: resolve tier → ensure pack → extract ±window clip → ASR.
 * Degrades Flagship → Mid on OOM / load failure.
 */
class BookmarkSnippetAsr(
    context: Context,
    private val settings: AppSettings,
    private val packs: AsrPackManager = AsrPackManager(context),
    private val engine: AsrEngine = AsrEngine(),
) {
    private val appContext = context.applicationContext

    data class Request(
        val mediaFile: File,
        val positionMs: Long,
        val language: AsrLanguage = AsrLanguage.RU,
        val windowSeconds: Double = AudioClipExtractor.DEFAULT_WINDOW_SECONDS,
        /** Force a resolved tier (tests). Null → Settings preference + Auto heuristic. */
        val forceTier: AsrResolvedTier? = null,
        /** Optional host seed dir for packs (instrumented tests / adb push). */
        val seedDir: File? = null,
    )

    suspend fun transcribe(request: Request): AsrResult = withContext(Dispatchers.Default) {
        val preference = AsrTierPreference.parse(settings.asrTier)
        val preferred = request.forceTier
            ?: AsrTierResolver.resolve(appContext, preference)
        runWithDegrade(preferred, request)
    }

    /** Decode an already-extracted 16 kHz (or any) WAV / PCM clip. */
    suspend fun transcribePcm(
        pcm: WavPcm.Pcm,
        language: AsrLanguage,
        forceTier: AsrResolvedTier,
        seedDir: File? = null,
    ): AsrResult = withContext(Dispatchers.Default) {
        runWithDegrade(
            preferred = forceTier,
            request = Request(
                mediaFile = File(""), // unused
                positionMs = 0,
                language = language,
                forceTier = forceTier,
                seedDir = seedDir,
            ),
            pcmOverride = pcm,
        )
    }

    private suspend fun runWithDegrade(
        preferred: AsrResolvedTier,
        request: Request,
        pcmOverride: WavPcm.Pcm? = null,
    ): AsrResult {
        val order = when (preferred) {
            AsrResolvedTier.FLAGSHIP -> listOf(AsrResolvedTier.FLAGSHIP, AsrResolvedTier.MID)
            AsrResolvedTier.MID -> listOf(AsrResolvedTier.MID)
        }
        var lastError: Throwable? = null
        for ((index, tier) in order.withIndex()) {
            val pack = AsrPackCatalog.packFor(tier, request.language)
            try {
                val dir = packs.ensureInstalled(pack, seedDir = request.seedDir)
                val pcm = pcmOverride ?: AudioClipExtractor.extractAround(
                    mediaFile = request.mediaFile,
                    positionMs = request.positionMs,
                    windowSeconds = request.windowSeconds,
                )
                return engine.recognize(
                    packDir = dir,
                    pack = pack,
                    language = request.language,
                    pcm = pcm,
                    degradedFromFlagship = preferred == AsrResolvedTier.FLAGSHIP && tier == AsrResolvedTier.MID,
                )
            } catch (oom: OutOfMemoryError) {
                Log.w(TAG, "OOM on $tier, degrade if possible", oom)
                lastError = oom
                System.gc()
            } catch (t: Throwable) {
                Log.w(TAG, "ASR failed on $tier: ${t.message}", t)
                lastError = t
                // Only degrade Flagship→Mid on load/OOM-ish failures
                if (tier != AsrResolvedTier.FLAGSHIP) throw t
            }
            if (index == order.lastIndex) break
        }
        throw lastError ?: IllegalStateException("ASR failed")
    }

    companion object {
        private const val TAG = "BookmarkSnippetAsr"
    }
}
