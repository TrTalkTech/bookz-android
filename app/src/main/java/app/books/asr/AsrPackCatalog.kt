package app.books.asr

/**
 * On-demand sherpa-onnx packs. Not shipped in the base APK.
 * Mid = Zipformer INT8; Flagship = Whisper-small INT8 (multilingual).
 */
data class AsrPackFile(
    val remoteName: String,
    val localName: String,
)

data class AsrPackSpec(
    val id: String,
    val tier: AsrResolvedTier,
    val language: AsrLanguage?,
    /** HuggingFace repo id under https://huggingface.co/ */
    val hfRepo: String,
    val files: List<AsrPackFile>,
    val kind: AsrPackKind,
    /** sherpa OnlineModelConfig.modelType: zipformer | zipformer2 | whisper | "" */
    val modelType: String = "",
)

enum class AsrPackKind {
    STREAMING_ZIPFORMER,
    WHISPER,
}

object AsrPackCatalog {
    val midRu = AsrPackSpec(
        id = "sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16",
        tier = AsrResolvedTier.MID,
        language = AsrLanguage.RU,
        hfRepo = "csukuangfj/sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16",
        files = listOf(
            AsrPackFile("encoder.int8.onnx", "encoder.int8.onnx"),
            AsrPackFile("decoder.onnx", "decoder.onnx"),
            AsrPackFile("joiner.int8.onnx", "joiner.int8.onnx"),
            AsrPackFile("tokens.txt", "tokens.txt"),
        ),
        kind = AsrPackKind.STREAMING_ZIPFORMER,
        modelType = "zipformer2",
    )

    val midEn = AsrPackSpec(
        id = "sherpa-onnx-streaming-zipformer-en-20M-2023-02-17",
        tier = AsrResolvedTier.MID,
        language = AsrLanguage.EN,
        hfRepo = "csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17",
        files = listOf(
            AsrPackFile("encoder-epoch-99-avg-1.int8.onnx", "encoder.int8.onnx"),
            AsrPackFile("decoder-epoch-99-avg-1.onnx", "decoder.onnx"),
            AsrPackFile("joiner-epoch-99-avg-1.int8.onnx", "joiner.int8.onnx"),
            AsrPackFile("tokens.txt", "tokens.txt"),
        ),
        kind = AsrPackKind.STREAMING_ZIPFORMER,
        // Older EN-20M graph is zipformer (v1), not zipformer2.
        modelType = "zipformer",
    )

    /** Multilingual Whisper-small INT8 — one pack for RU and EN. */
    val flagshipWhisperSmall = AsrPackSpec(
        id = "sherpa-onnx-whisper-small-int8",
        tier = AsrResolvedTier.FLAGSHIP,
        language = null,
        hfRepo = "csukuangfj/sherpa-onnx-whisper-small",
        files = listOf(
            AsrPackFile("small-encoder.int8.onnx", "small-encoder.int8.onnx"),
            AsrPackFile("small-decoder.int8.onnx", "small-decoder.int8.onnx"),
            AsrPackFile("small-tokens.txt", "small-tokens.txt"),
        ),
        kind = AsrPackKind.WHISPER,
        modelType = "whisper",
    )

    fun packFor(tier: AsrResolvedTier, language: AsrLanguage): AsrPackSpec =
        when (tier) {
            AsrResolvedTier.MID -> when (language) {
                AsrLanguage.RU -> midRu
                AsrLanguage.EN -> midEn
            }
            AsrResolvedTier.FLAGSHIP -> flagshipWhisperSmall
        }

    /**
     * Packs the bookmark path may need for [tier].
     * Mid has separate RU/EN Zipformer INT8 packs; Flagship uses one Whisper-small INT8 pack.
     * Player bookmarks currently pass RU, so Auto/Mid still lists RU first.
     */
    fun packsNeeded(tier: AsrResolvedTier): List<AsrPackSpec> =
        when (tier) {
            AsrResolvedTier.MID -> listOf(midRu, midEn)
            AsrResolvedTier.FLAGSHIP -> listOf(flagshipWhisperSmall)
        }

    fun all(): List<AsrPackSpec> = listOf(midRu, midEn, flagshipWhisperSmall)
}
