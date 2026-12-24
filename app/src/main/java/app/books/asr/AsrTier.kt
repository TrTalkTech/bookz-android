package app.books.asr

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * User preference + resolved runtime tier for bookmark ASR.
 * Auto → Flagship when totalMem ≥ 8 GiB and API ≥ 31; else Mid.
 */
enum class AsrTierPreference {
    AUTO,
    MID,
    FLAGSHIP,
    ;

    companion object {
        fun parse(raw: String?): AsrTierPreference =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class AsrResolvedTier {
    MID,
    FLAGSHIP,
}

object AsrTierResolver {
    /** 8 GiB in bytes (ActivityManager.MemoryInfo.totalMem). */
    const val FLAGSHIP_MIN_TOTAL_MEM_BYTES: Long = 8L * 1024L * 1024L * 1024L

    fun resolve(
        preference: AsrTierPreference,
        totalMemBytes: Long,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): AsrResolvedTier {
        return when (preference) {
            AsrTierPreference.MID -> AsrResolvedTier.MID
            AsrTierPreference.FLAGSHIP -> AsrResolvedTier.FLAGSHIP
            AsrTierPreference.AUTO -> {
                if (totalMemBytes >= FLAGSHIP_MIN_TOTAL_MEM_BYTES && sdkInt >= 31) {
                    AsrResolvedTier.FLAGSHIP
                } else {
                    AsrResolvedTier.MID
                }
            }
        }
    }

    fun resolve(context: Context, preference: AsrTierPreference): AsrResolvedTier {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return resolve(preference, info.totalMem, Build.VERSION.SDK_INT)
    }

    fun deviceTotalMemBytes(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem
    }
}
