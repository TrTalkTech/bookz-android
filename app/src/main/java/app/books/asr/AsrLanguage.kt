package app.books.asr

enum class AsrLanguage(val code: String) {
    RU("ru"),
    EN("en"),
    ;

    companion object {
        fun fromCode(raw: String?): AsrLanguage {
            val c = raw?.trim()?.lowercase().orEmpty()
            return when {
                c.startsWith("ru") -> RU
                c.startsWith("en") -> EN
                else -> RU
            }
        }
    }
}
