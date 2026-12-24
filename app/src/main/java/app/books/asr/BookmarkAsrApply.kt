package app.books.asr

import app.books.data.BookmarkEntity
import app.books.reader.AudioBookmark

/**
 * Pure merge of a finished ASR job into a bookmark that was already saved.
 * Position stays in the locator; transcript is optional.
 */
object BookmarkAsrApply {
    const val TIER_PENDING = "PENDING"
    const val TIER_FAILED = "FAILED"

    data class Outcome(
        val bookmarkId: String,
        val ok: Boolean,
        val text: String? = null,
        val tier: String? = null,
        val latencyMs: Long? = null,
        val error: String? = null,
        val markStart: Int? = null,
        val markEnd: Int? = null,
    )

    fun apply(entity: BookmarkEntity, outcome: Outcome): BookmarkEntity {
        if (!outcome.ok) {
            return entity.copy(asrTier = TIER_FAILED)
        }
        val text = outcome.text?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val snippet = text.takeIf { it.isNotBlank() }?.take(400)
        val positionMs = AudioBookmark.positionMs(entity.locator) ?: 0L
        val mark = snippet?.let { body ->
            app.books.reader.BookmarkTextMark.resolveSpan(
                text = body,
                positionMs = positionMs,
                storedStart = outcome.markStart,
                storedEnd = outcome.markEnd,
            )
        }
        return entity.copy(
            locator = AudioBookmark.locatorJson(positionMs, text, mark),
            snippetText = snippet,
            asrTier = outcome.tier,
            asrLatencyMs = outcome.latencyMs,
        )
    }
}
