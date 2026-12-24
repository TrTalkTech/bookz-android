package app.books

import app.books.asr.AsrLanguage
import app.books.asr.AsrPackCatalog
import app.books.asr.AsrPackKind
import app.books.asr.AsrResolvedTier
import app.books.asr.AsrTierPreference
import app.books.asr.AsrTierResolver
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AsrTierTest {
    @Test
    fun autoUsesMidBelow8GiB() {
        val sevenGiB = 7L * 1024 * 1024 * 1024
        assertThat(
            AsrTierResolver.resolve(AsrTierPreference.AUTO, sevenGiB, sdkInt = 34),
        ).isEqualTo(AsrResolvedTier.MID)
    }

    @Test
    fun autoUsesFlagshipAt8GiBOnApi31() {
        val eightGiB = 8L * 1024 * 1024 * 1024
        assertThat(
            AsrTierResolver.resolve(AsrTierPreference.AUTO, eightGiB, sdkInt = 31),
        ).isEqualTo(AsrResolvedTier.FLAGSHIP)
    }

    @Test
    fun autoKeepsMidOnOldApiEvenWith8GiB() {
        val eightGiB = 8L * 1024 * 1024 * 1024
        assertThat(
            AsrTierResolver.resolve(AsrTierPreference.AUTO, eightGiB, sdkInt = 30),
        ).isEqualTo(AsrResolvedTier.MID)
    }

    @Test
    fun stickyOverridesWin() {
        val eightGiB = 8L * 1024 * 1024 * 1024
        assertThat(
            AsrTierResolver.resolve(AsrTierPreference.MID, eightGiB, sdkInt = 34),
        ).isEqualTo(AsrResolvedTier.MID)
        assertThat(
            AsrTierResolver.resolve(AsrTierPreference.FLAGSHIP, 1_000_000L, sdkInt = 26),
        ).isEqualTo(AsrResolvedTier.FLAGSHIP)
    }

    @Test
    fun preferenceParseDefaultsToAuto() {
        assertThat(AsrTierPreference.parse(null)).isEqualTo(AsrTierPreference.AUTO)
        assertThat(AsrTierPreference.parse("flagship")).isEqualTo(AsrTierPreference.FLAGSHIP)
    }

    @Test
    fun catalogPacksMatchLockedDecision() {
        assertThat(AsrPackCatalog.midRu.id)
            .isEqualTo("sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16")
        assertThat(AsrPackCatalog.midEn.id)
            .isEqualTo("sherpa-onnx-streaming-zipformer-en-20M-2023-02-17")
        assertThat(AsrPackCatalog.flagshipWhisperSmall.kind).isEqualTo(AsrPackKind.WHISPER)
        assertThat(AsrPackCatalog.packFor(AsrResolvedTier.MID, AsrLanguage.RU).id)
            .isEqualTo(AsrPackCatalog.midRu.id)
        assertThat(AsrPackCatalog.packFor(AsrResolvedTier.FLAGSHIP, AsrLanguage.EN).id)
            .isEqualTo(AsrPackCatalog.flagshipWhisperSmall.id)
        assertThat(AsrPackCatalog.packsNeeded(AsrResolvedTier.MID).map { it.id })
            .containsExactly(AsrPackCatalog.midRu.id, AsrPackCatalog.midEn.id)
        assertThat(AsrPackCatalog.packsNeeded(AsrResolvedTier.FLAGSHIP).map { it.id })
            .containsExactly(AsrPackCatalog.flagshipWhisperSmall.id)
    }

    @Test
    fun autoPackTitlesStayOnLockedModels() {
        assertThat(app.books.asr.AsrPackStatusReader.titleRu(AsrPackCatalog.midRu))
            .contains("Zipformer INT8")
        assertThat(app.books.asr.AsrPackStatusReader.titleRu(AsrPackCatalog.flagshipWhisperSmall))
            .contains("Whisper small INT8")
        assertThat(AsrPackCatalog.packFor(AsrResolvedTier.MID, AsrLanguage.RU).hfRepo)
            .isEqualTo("csukuangfj/sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16")
        assertThat(AsrPackCatalog.flagshipWhisperSmall.hfRepo)
            .isEqualTo("csukuangfj/sherpa-onnx-whisper-small")
    }

    @Test
    fun languageFromCode() {
        assertThat(AsrLanguage.fromCode("ru-RU")).isEqualTo(AsrLanguage.RU)
        assertThat(AsrLanguage.fromCode("en")).isEqualTo(AsrLanguage.EN)
    }
}
