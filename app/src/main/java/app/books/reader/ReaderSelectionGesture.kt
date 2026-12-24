package app.books.reader

/**
 * Mirrors reader_bridge.js touchend rules for text selection vs chrome tap / swipe.
 * Kept in Kotlin so unit tests lock the thresholds without a JS harness.
 */
object ReaderSelectionGesture {
    /** Stationary press at/above this duration starts WebView selection — not a chrome tap. */
    const val LONG_PRESS_MS = 350L

    /** Absolute dx/dy under this count as "stationary" for long-press. */
    const val STATIONARY_SLOP_PX = 24f

    /** Ghost click after touchend (incl. long-press lift) must not clear selection. */
    const val GHOST_CLICK_MS = 600L

    /**
     * @return true when touchend must not toggle chrome or turn the page
     * (active selection, or long-press that is starting ActionMode).
     */
    fun suppressChromeOrTurn(
        dtMs: Long,
        absDx: Float,
        absDy: Float,
        hasActiveSelection: Boolean,
    ): Boolean {
        if (hasActiveSelection) return true
        if (dtMs >= LONG_PRESS_MS && absDx < STATIONARY_SLOP_PX && absDy < STATIONARY_SLOP_PX) {
            return true
        }
        return false
    }

    /**
     * Synthetic click after touchend: use time-since-touchend, not touchstart.
     * Long-press touchstart is older than 500ms, so the old guard let onTap clear
     * the brand-new word selection.
     */
    fun suppressGhostClick(
        msSinceTouchEnd: Long,
        wasLongPress: Boolean,
        hasActiveSelection: Boolean,
    ): Boolean {
        if (hasActiveSelection) return true
        if (msSinceTouchEnd in 0 until GHOST_CLICK_MS) return true
        if (wasLongPress && msSinceTouchEnd in 0 until 1000L) return true
        return false
    }

    /**
     * Host OnLongClickListener must never consume the event — returning true
     * blocks WebView's native selection / Copy ActionMode.
     */
    const val CONSUME_LONG_CLICK = false
}
