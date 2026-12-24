package app.books

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.books.asr.AsrLanguage
import app.books.asr.AsrPackCatalog
import app.books.asr.AsrPackManager
import app.books.asr.AsrResolvedTier
import app.books.asr.AsrTierPreference
import app.books.asr.AsrTierResolver
import app.books.asr.BookmarkSnippetAsr
import app.books.asr.WavPcm
import app.books.sync.AppSettings
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs mid (Zipformer RU/EN) and flagship (Whisper-small) on the same short clips.
 * Prefers host-seeded packs under filesDir/asr-seed/ (adb push), else downloads.
 */
@RunWith(AndroidJUnit4::class)
class AsrTierInstrumentedTest {
    private lateinit var context: android.content.Context
    private lateinit var settings: AppSettings
    private lateinit var packs: AsrPackManager
    private lateinit var asr: BookmarkSnippetAsr
    private lateinit var seedRoot: File

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        settings = AppSettings(context)
        packs = AsrPackManager(context)
        asr = BookmarkSnippetAsr(context, settings, packs)
        // Prefer durable host push path; fall back to app-private seed dir.
        val tmpSeed = File("/data/local/tmp/asr-seed")
        seedRoot = when {
            tmpSeed.isDirectory -> tmpSeed
            else -> File(context.filesDir, "asr-seed").also { it.mkdirs() }
        }
        Log.i(TAG, "seedRoot=${seedRoot.absolutePath} exists=${seedRoot.isDirectory}")
    }

    @Test
    fun autoHeuristicOnEmulator() {
        val total = AsrTierResolver.deviceTotalMemBytes(context)
        val resolved = AsrTierResolver.resolve(context, AsrTierPreference.AUTO)
        Log.i(TAG, "totalMemBytes=$total (${total / (1024.0 * 1024 * 1024)} GiB) auto=$resolved sdk=${android.os.Build.VERSION.SDK_INT}")
        // Typical emulator ~4 GiB → Mid
        if (total < AsrTierResolver.FLAGSHIP_MIN_TOTAL_MEM_BYTES) {
            assertThat(resolved).isEqualTo(AsrResolvedTier.MID)
        } else {
            assertThat(resolved).isEqualTo(AsrResolvedTier.FLAGSHIP)
        }
    }

    @Test
    fun midRuDecodesFixture() = runBlocking {
        val wav = copyAsset("fixtures/russian_test_short.wav")
        val seed = File(seedRoot, "mid-ru")
        val result = asr.transcribe(
            BookmarkSnippetAsr.Request(
                mediaFile = wav,
                positionMs = 3_000,
                language = AsrLanguage.RU,
                windowSeconds = 6.0,
                forceTier = AsrResolvedTier.MID,
                seedDir = seed.takeIf { it.isDirectory },
            ),
        )
        Log.i(
            TAG,
            "MID_RU latencyMs=${result.latencyMs} rssKb=${result.rssApproxKb} pack=${result.packId} text=${result.text}",
        )
        assertThat(result.tier).isEqualTo(AsrResolvedTier.MID)
        assertThat(result.packId).isEqualTo(AsrPackCatalog.midRu.id)
        assertThat(result.text).isNotEmpty()
        writeReportLine("MID_RU", result.latencyMs, result.rssApproxKb, result.text)
    }

    @Test
    fun flagshipRuDecodesSameFixture() = runBlocking {
        val wav = copyAsset("fixtures/russian_test_short.wav")
        val seed = File(seedRoot, "flagship-whisper")
        val result = asr.transcribe(
            BookmarkSnippetAsr.Request(
                mediaFile = wav,
                positionMs = 3_000,
                language = AsrLanguage.RU,
                windowSeconds = 6.0,
                forceTier = AsrResolvedTier.FLAGSHIP,
                seedDir = seed.takeIf { it.isDirectory },
            ),
        )
        Log.i(
            TAG,
            "FLAGSHIP_RU latencyMs=${result.latencyMs} rssKb=${result.rssApproxKb} degraded=${result.degradedFromFlagship} pack=${result.packId} text=${result.text}",
        )
        assertThat(result.text).isNotEmpty()
        // May degrade to Mid on OOM; still a pass if non-empty text
        writeReportLine(
            "FLAGSHIP_RU",
            result.latencyMs,
            result.rssApproxKb,
            result.text,
            extra = "tier=${result.tier} degraded=${result.degradedFromFlagship}",
        )
    }

    @Test
    fun midEnDecodesFixture() = runBlocking {
        val wav = copyAsset("fixtures/en-0.wav")
        val seed = File(seedRoot, "mid-en")
        val pcm = WavPcm.readFile(wav)
        val result = asr.transcribePcm(
            pcm = pcm,
            language = AsrLanguage.EN,
            forceTier = AsrResolvedTier.MID,
            seedDir = seed.takeIf { it.isDirectory },
        )
        Log.i(
            TAG,
            "MID_EN latencyMs=${result.latencyMs} rssKb=${result.rssApproxKb} pack=${result.packId} text=${result.text}",
        )
        assertThat(result.tier).isEqualTo(AsrResolvedTier.MID)
        assertThat(result.text).isNotEmpty()
        writeReportLine("MID_EN", result.latencyMs, result.rssApproxKb, result.text)
    }

    @Test
    fun flagshipEnDecodesSameFixture() = runBlocking {
        val wav = copyAsset("fixtures/en-0.wav")
        val seed = File(seedRoot, "flagship-whisper")
        val pcm = WavPcm.readFile(wav)
        val result = asr.transcribePcm(
            pcm = pcm,
            language = AsrLanguage.EN,
            forceTier = AsrResolvedTier.FLAGSHIP,
            seedDir = seed.takeIf { it.isDirectory },
        )
        Log.i(
            TAG,
            "FLAGSHIP_EN latencyMs=${result.latencyMs} rssKb=${result.rssApproxKb} degraded=${result.degradedFromFlagship} pack=${result.packId} text=${result.text}",
        )
        assertThat(result.text).isNotEmpty()
        writeReportLine(
            "FLAGSHIP_EN",
            result.latencyMs,
            result.rssApproxKb,
            result.text,
            extra = "tier=${result.tier} degraded=${result.degradedFromFlagship}",
        )
    }

    private fun copyAsset(path: String): File {
        val name = path.substringAfterLast('/')
        val out = File(context.cacheDir, name)
        InstrumentationRegistry.getInstrumentation().context.assets.open(path).use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        return out
    }

    private fun writeReportLine(
        label: String,
        latencyMs: Long,
        rssKb: Long?,
        text: String,
        extra: String = "",
    ) {
        val report = File(context.getExternalFilesDir(null) ?: context.filesDir, "asr-tier-results.txt")
        report.appendText(
            "$label latencyMs=$latencyMs rssKb=$rssKb $extra text=${text.replace('\n', ' ').take(200)}\n",
        )
    }

    companion object {
        private const val TAG = "AsrTierTest"
    }
}
