package app.books.reader

/**
 * Viewport CSS-pixel bounds of the active WebView text selection,
 * used to park the floating highlight bubble near the selected text.
 */
data class SelectionAnchor(
    val top: Float,
    val left: Float,
    val bottom: Float,
    val right: Float,
) {
    val midX: Float get() = (left + right) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    companion object {
        fun parse(raw: String?): SelectionAnchor? {
            if (raw.isNullOrBlank()) return null
            val top = floatField(raw, "rectTop") ?: return null
            val left = floatField(raw, "rectLeft") ?: return null
            val bottom = floatField(raw, "rectBottom") ?: return null
            val right = floatField(raw, "rectRight") ?: return null
            if (!top.isFinite() || !left.isFinite() || !bottom.isFinite() || !right.isFinite()) {
                return null
            }
            return SelectionAnchor(top = top, left = left, bottom = bottom, right = right)
        }

        private fun floatField(json: String, name: String): Float? {
            val m = Regex(""""$name"\s*:\s*(-?\d+(?:\.\d+)?)(?:[eE][+-]?\d+)?""")
                .find(json) ?: return null
            return m.groupValues[1].toFloatOrNull()
        }
    }
}
