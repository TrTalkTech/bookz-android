package app.books.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class AppSettings(context: Context) {
    private val prefs: SharedPreferences = try {
        val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context,
            "books_secure_prefs",
            master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (_: Exception) {
        context.getSharedPreferences("books_prefs", Context.MODE_PRIVATE)
    }

    private val plain = context.getSharedPreferences("books_ui_prefs", Context.MODE_PRIVATE)

    /** App-wide appearance: SYSTEM | LIGHT | DARK. */
    var appTheme: String
        get() = plain.getString("app_theme", "SYSTEM") ?: "SYSTEM"
        set(v) = plain.edit().putString("app_theme", v).apply()

    var readerTheme: String
        get() = plain.getString("reader_theme", "system") ?: "system"
        set(v) = plain.edit().putString("reader_theme", v).apply()

    var fontScale: Float
        get() = plain.getFloat("font_scale", 1f)
        set(v) = plain.edit().putFloat("font_scale", v).apply()

    var scrollMode: Boolean
        get() = plain.getBoolean("scroll_mode", false)
        set(v) = plain.edit().putBoolean("scroll_mode", v).apply()

    var lineHeight: Float
        get() = plain.getFloat("line_height", 1.6f)
        set(v) = plain.edit().putFloat("line_height", v).apply()

    var fontFamily: String
        get() = plain.getString("font_family", "serif") ?: "serif"
        set(v) = plain.edit().putString("font_family", v).apply()

    /** Last color chip used in the reader highlight sheet (yellow|green|blue|pink|purple). */
    var lastHighlightColor: String
        get() = plain.getString("last_highlight_color", "yellow") ?: "yellow"
        set(v) = plain.edit().putString("last_highlight_color", v).apply()

    var lastHighlightUnderline: Boolean
        get() = plain.getBoolean("last_highlight_underline", false)
        set(v) = plain.edit().putBoolean("last_highlight_underline", v).apply()

    var libraryFolderUri: String?
        get() = plain.getString("library_folder_uri", null)
        set(v) = plain.edit().putString("library_folder_uri", v).apply()

    var s3Endpoint: String
        get() = prefs.getString("s3_endpoint", "") ?: ""
        set(v) = prefs.edit().putString("s3_endpoint", v).apply()

    var s3Bucket: String
        get() = prefs.getString("s3_bucket", "") ?: ""
        set(v) = prefs.edit().putString("s3_bucket", v).apply()

    var s3Prefix: String
        get() = prefs.getString("s3_prefix", "Books/Highlights/") ?: "Books/Highlights/"
        set(v) = prefs.edit().putString("s3_prefix", v).apply()

    var s3AccessKey: String
        get() = prefs.getString("s3_access", "") ?: ""
        set(v) = prefs.edit().putString("s3_access", v).apply()

    var s3SecretKey: String
        get() = prefs.getString("s3_secret", "") ?: ""
        set(v) = prefs.edit().putString("s3_secret", v).apply()

    var s3Verified: Boolean
        get() = plain.getBoolean("s3_verified", false)
        set(v) = plain.edit().putBoolean("s3_verified", v).apply()

    var s3AutoSync: Boolean
        get() = plain.getBoolean("s3_auto", false)
        set(v) = plain.edit().putBoolean("s3_auto", v).apply()

    var s3WifiOnly: Boolean
        get() = plain.getBoolean("s3_wifi_only", true)
        set(v) = plain.edit().putBoolean("s3_wifi_only", v).apply()

    /** Soft daily reading goal in minutes (streak day threshold stays separate). */
    var dailyGoalMinutes: Int
        get() = plain.getInt("daily_goal_minutes", 15).coerceIn(5, 180)
        set(v) = plain.edit().putInt("daily_goal_minutes", v.coerceIn(5, 180)).apply()

    /**
     * Bookmark ASR tier preference: AUTO | MID | FLAGSHIP.
     * Auto resolves with RAM ≥ 8 GiB and API ≥ 31 → Flagship, else Mid.
     */
    var asrTier: String
        get() = plain.getString("asr_tier", "AUTO") ?: "AUTO"
        set(v) = plain.edit().putString("asr_tier", v).apply()

    /** Experimental Whisper Large V3 Turbo — never auto; opt-in only. */
    var asrMaxQuality: Boolean
        get() = plain.getBoolean("asr_max_quality", false)
        set(v) = plain.edit().putBoolean("asr_max_quality", v).apply()

    /** Last audiobook playback rate (0.75 / 1 / 1.25 / 1.5 / 2). */
    var playbackSpeed: Float
        get() = plain.getFloat("playback_speed", 1f)
        set(v) = plain.edit().putFloat("playback_speed", v).apply()

    fun markS3Verified(fingerprint: String) {
        plain.edit()
            .putBoolean("s3_verified", true)
            .putString("s3_fingerprint", fingerprint)
            .apply()
    }

    fun s3ConfigOrNull(): S3Config? {
        if (s3Endpoint.isBlank() || s3Bucket.isBlank() || s3AccessKey.isBlank() || s3SecretKey.isBlank()) {
            return null
        }
        return S3Config(
            endpoint = s3Endpoint,
            bucket = s3Bucket,
            prefix = s3Prefix,
            accessKey = s3AccessKey,
            secretKey = s3SecretKey,
            pathStyle = true,
        )
    }
}
