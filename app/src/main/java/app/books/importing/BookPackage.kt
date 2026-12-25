package app.books.importing

import app.books.data.BookFormat
import java.io.File

data class TocEntry(
    val title: String,
    val spineIndex: Int,
    val fragment: String? = null,
)

data class ImportedBook(
    val meta: BookPackageMeta,
    val packageDir: File,
    val originalFile: File,
    val coverFile: File?,
    val contentHash: String,
    val sourceName: String,
)

data class BookPackageMeta(
    val title: String,
    val authors: List<String>,
    val format: BookFormat,
    val spine: List<String>,
    val toc: List<TocEntry>,
    val language: String? = null,
) {
    fun toJson(): String = buildString {
        append("{\n")
        append("  \"title\": ").append(q(title)).append(",\n")
        append("  \"authors\": ").append(stringArray(authors)).append(",\n")
        append("  \"format\": ").append(q(format.name)).append(",\n")
        append("  \"spine\": ").append(stringArray(spine)).append(",\n")
        append("  \"toc\": [\n")
        toc.forEachIndexed { i, e ->
            append("    {\"title\": ").append(q(e.title))
            append(", \"spineIndex\": ").append(e.spineIndex)
            val fragment = e.fragment?.takeIf { it.isNotBlank() }
            if (fragment != null) {
                append(", \"fragment\": ").append(q(fragment))
            }
            append("}")
            if (i < toc.lastIndex) append(",")
            append("\n")
        }
        append("  ]")
        if (language != null) {
            append(",\n  \"language\": ").append(q(language))
        }
        append("\n}\n")
    }

    companion object {
        fun fromJson(raw: String): BookPackageMeta {
            val title = stringField(raw, "title") ?: "Book"
            val format = BookFormat.valueOf(stringField(raw, "format") ?: "TXT")
            val authors = stringArrayField(raw, "authors")
            val spine = stringArrayField(raw, "spine")
            val toc = Regex(
                """\{[^{}]*"title"\s*:\s*"((?:\\.|[^"\\])*)"[^{}]*"spineIndex"\s*:\s*(\d+)[^{}]*\}""",
            ).findAll(raw).map {
                TocEntry(
                    unescape(it.groupValues[1]),
                    it.groupValues[2].toInt(),
                    fragmentField(it.value),
                )
            }.toList().ifEmpty {
                // alternate key order
                Regex(
                    """\{[^{}]*"spineIndex"\s*:\s*(\d+)[^{}]*"title"\s*:\s*"((?:\\.|[^"\\])*)"[^{}]*\}""",
                ).findAll(raw).map {
                    TocEntry(
                        unescape(it.groupValues[2]),
                        it.groupValues[1].toInt(),
                        fragmentField(it.value),
                    )
                }.toList()
            }
            val language = stringField(raw, "language")
            return BookPackageMeta(title, authors, format, spine, toc, language)
        }

        fun load(packageDir: File): BookPackageMeta =
            fromJson(File(packageDir, "meta.json").readText(Charsets.UTF_8))

        private fun q(value: String): String =
            "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\""

        private fun stringArray(values: List<String>): String =
            values.joinToString(prefix = "[", postfix = "]") { q(it) }

        private fun stringField(json: String, name: String): String? {
            val m = Regex(""""$name"\s*:\s*"((?:\\.|[^"\\])*)"""").find(json) ?: return null
            return unescape(m.groupValues[1])
        }

        private fun fragmentField(json: String): String? =
            stringField(json, "fragment")?.takeIf { it.isNotBlank() }

        private fun stringArrayField(json: String, name: String): List<String> {
            val m = Regex(""""$name"\s*:\s*\[(.*?)\]""", RegexOption.DOT_MATCHES_ALL).find(json)
                ?: return emptyList()
            return Regex(""""((?:\\.|[^"\\])*)"""").findAll(m.groupValues[1])
                .map { unescape(it.groupValues[1]) }
                .toList()
        }

        private fun unescape(raw: String): String =
            raw.replace("\\n", "\n").replace("\\r", "\r")
                .replace("\\\"", "\"").replace("\\\\", "\\")
    }
}
