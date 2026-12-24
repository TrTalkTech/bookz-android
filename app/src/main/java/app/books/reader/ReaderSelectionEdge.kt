package app.books.reader

/**
 * Mirrors reader_bridge.js edge-turn rules while a text selection handle is dragged.
 * Kept in Kotlin so unit tests lock thresholds without a JS harness.
 */
object ReaderSelectionEdge {
    /** CSS px from top/bottom viewport edge that triggers a page turn. */
    const val EDGE_PX = 56f

    /** Minimum gap between auto page turns while dragging. */
    const val COOLDOWN_MS = 420L

    /**
     * @return true for next page, false for previous, null when not at an edge.
     */
    fun turnDirection(touchY: Float, viewportHeight: Float): Boolean? {
        if (viewportHeight <= 0f) return null
        if (touchY >= viewportHeight - EDGE_PX) return true
        if (touchY <= EDGE_PX) return false
        return null
    }

    fun canTurn(nowMs: Long, lastTurnMs: Long): Boolean =
        nowMs - lastTurnMs >= COOLDOWN_MS

    /**
     * Prefer the selection end handle when the touch is closer to the end
     * caret than the start caret (squared distances — no sqrt needed).
     */
    fun draggingEndHandle(
        touchX: Float,
        touchY: Float,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
    ): Boolean {
        val dStart = (touchX - startX) * (touchX - startX) + (touchY - startY) * (touchY - startY)
        val dEnd = (touchX - endX) * (touchX - endX) + (touchY - endY) * (touchY - endY)
        return dEnd <= dStart
    }
}
