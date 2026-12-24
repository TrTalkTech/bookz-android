package app.books.ui

/**
 * App-wide appearance preference (Settings → Тема).
 * SYSTEM follows the OS; LIGHT / DARK force Material + reader CSS.
 */
enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    fun resolveDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun parse(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

/** Map reader Aa theme + resolved app dark into concrete CSS palette name. */
fun resolveReaderCssTheme(readerTheme: String, appDark: Boolean): String = when (readerTheme) {
    "sepia" -> "sepia"
    "night" -> "night"
    "day" -> "day"
    // "system" and unknown → follow app-wide resolved appearance
    else -> if (appDark) "night" else "day"
}
