package app.books.asr

import android.content.Context

/**
 * Snapshot of which ASR pack Auto / the current Settings preference would use,
 * and whether those files are already under filesDir/asr-packs/.
 * Does not download.
 */
data class AsrPackLine(
    val spec: AsrPackSpec,
    val installed: Boolean,
    val titleRu: String,
)

data class AsrPackStatus(
    val preference: AsrTierPreference,
    val autoTier: AsrResolvedTier,
    val currentTier: AsrResolvedTier,
    val autoPack: AsrPackSpec,
    val autoPackInstalled: Boolean,
    val needed: List<AsrPackLine>,
    val totalMemBytes: Long,
) {
    val allNeededInstalled: Boolean get() = needed.all { it.installed }
}

object AsrPackStatusReader {
    /** Bookmark player currently passes RU. */
    val defaultLanguage: AsrLanguage = AsrLanguage.RU

    fun read(
        context: Context,
        preferenceRaw: String,
        packs: AsrPackManager = AsrPackManager(context),
        language: AsrLanguage = defaultLanguage,
    ): AsrPackStatus {
        val preference = AsrTierPreference.parse(preferenceRaw)
        val totalMem = AsrTierResolver.deviceTotalMemBytes(context)
        val autoTier = AsrTierResolver.resolve(preference = AsrTierPreference.AUTO, totalMemBytes = totalMem)
        val currentTier = AsrTierResolver.resolve(preference = preference, totalMemBytes = totalMem)
        val autoPack = AsrPackCatalog.packFor(autoTier, language)
        val needed = AsrPackCatalog.packsNeeded(currentTier).map { spec ->
            AsrPackLine(
                spec = spec,
                installed = packs.isInstalled(spec),
                titleRu = titleRu(spec),
            )
        }
        return AsrPackStatus(
            preference = preference,
            autoTier = autoTier,
            currentTier = currentTier,
            autoPack = autoPack,
            autoPackInstalled = packs.isInstalled(autoPack),
            needed = needed,
            totalMemBytes = totalMem,
        )
    }

    fun titleRu(spec: AsrPackSpec): String = when (spec.id) {
        AsrPackCatalog.midRu.id -> "Mid Zipformer INT8, русский"
        AsrPackCatalog.midEn.id -> "Mid Zipformer INT8, английский"
        AsrPackCatalog.flagshipWhisperSmall.id -> "Flagship Whisper small INT8"
        else -> spec.id
    }

    fun tierRu(tier: AsrResolvedTier): String = when (tier) {
        AsrResolvedTier.MID -> "Mid"
        AsrResolvedTier.FLAGSHIP -> "Flagship"
    }
}
