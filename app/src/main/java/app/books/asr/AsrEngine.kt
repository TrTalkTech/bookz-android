package app.books.asr

import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File

data class AsrResult(
    val text: String,
    val tier: AsrResolvedTier,
    val language: AsrLanguage,
    val packId: String,
    val latencyMs: Long,
    val sampleCount: Int,
    val sampleRate: Int,
    val degradedFromFlagship: Boolean = false,
    val rssApproxKb: Long? = null,
    val tokens: Array<String> = emptyArray(),
    val timestamps: FloatArray = FloatArray(0),
)

/**
 * Runs sherpa-onnx recognition for a short PCM clip.
 * Mid = OnlineRecognizer (streaming Zipformer); Flagship = OfflineRecognizer (Whisper).
 */
class AsrEngine {
    fun recognize(
        packDir: File,
        pack: AsrPackSpec,
        language: AsrLanguage,
        pcm: WavPcm.Pcm,
        degradedFromFlagship: Boolean = false,
    ): AsrResult {
        val mono = WavPcm.resample(pcm, AudioClipExtractor.TARGET_RATE)
        val rssBefore = readRssKb()
        val t0 = System.nanoTime()
        val decoded = when (pack.kind) {
            AsrPackKind.STREAMING_ZIPFORMER -> decodeZipformer(packDir, pack.modelType, mono)
            AsrPackKind.WHISPER -> decodeWhisper(packDir, language, mono)
        }
        val latencyMs = (System.nanoTime() - t0) / 1_000_000L
        val rssAfter = readRssKb()
        return AsrResult(
            text = decoded.text.trim(),
            tier = pack.tier,
            language = language,
            packId = pack.id,
            latencyMs = latencyMs,
            sampleCount = mono.samples.size,
            sampleRate = mono.sampleRate,
            degradedFromFlagship = degradedFromFlagship,
            rssApproxKb = maxOf(rssBefore ?: 0L, rssAfter ?: 0L).takeIf { it > 0 },
            tokens = decoded.tokens,
            timestamps = decoded.timestamps,
        )
    }

    private data class DecodeOut(
        val text: String,
        val tokens: Array<String>,
        val timestamps: FloatArray,
    )

    private fun decodeZipformer(packDir: File, modelType: String, pcm: WavPcm.Pcm): DecodeOut {
        val encoder = File(packDir, "encoder.int8.onnx").absolutePath
        val decoder = File(packDir, "decoder.onnx").absolutePath
        val joiner = File(packDir, "joiner.int8.onnx").absolutePath
        val tokens = File(packDir, "tokens.txt").absolutePath
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = pcm.sampleRate, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = encoder,
                    decoder = decoder,
                    joiner = joiner,
                ),
                tokens = tokens,
                numThreads = 2,
                provider = "cpu",
                modelType = modelType.ifBlank { "zipformer2" },
            ),
            enableEndpoint = false,
            decodingMethod = "greedy_search",
        )
        val recognizer = OnlineRecognizer(config = config)
        try {
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(pcm.samples, pcm.sampleRate)
                // Tail padding helps streaming transducers flush.
                val tail = FloatArray(pcm.sampleRate / 2)
                stream.acceptWaveform(tail, pcm.sampleRate)
                stream.inputFinished()
                while (recognizer.isReady(stream)) {
                    recognizer.decode(stream)
                }
                val result = recognizer.getResult(stream)
                return DecodeOut(result.text, result.tokens, result.timestamps)
            } finally {
                stream.release()
            }
        } finally {
            recognizer.release()
        }
    }

    private fun decodeWhisper(packDir: File, language: AsrLanguage, pcm: WavPcm.Pcm): DecodeOut {
        val encoder = File(packDir, "small-encoder.int8.onnx").absolutePath
        val decoder = File(packDir, "small-decoder.int8.onnx").absolutePath
        val tokens = File(packDir, "small-tokens.txt").absolutePath
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = pcm.sampleRate, featureDim = 80),
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = encoder,
                    decoder = decoder,
                    language = language.code,
                    task = "transcribe",
                ),
                tokens = tokens,
                numThreads = 2,
                provider = "cpu",
                modelType = "whisper",
            ),
            decodingMethod = "greedy_search",
        )
        val recognizer = OfflineRecognizer(config = config)
        try {
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(pcm.samples, pcm.sampleRate)
                recognizer.decode(stream)
                val result = recognizer.getResult(stream)
                return DecodeOut(result.text, result.tokens, result.timestamps)
            } finally {
                stream.release()
            }
        } finally {
            recognizer.release()
        }
    }

    private fun readRssKb(): Long? = try {
        File("/proc/self/status").useLines { lines ->
            val line = lines.firstOrNull { it.startsWith("VmRSS:") } ?: return@useLines null
            line.split(Regex("\\s+")).getOrNull(1)?.toLongOrNull()
        }
    } catch (t: Throwable) {
        Log.d(TAG, "rss read failed: ${t.message}")
        null
    }

    companion object {
        private const val TAG = "AsrEngine"
    }
}
