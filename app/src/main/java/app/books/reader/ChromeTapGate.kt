package app.books.reader

/**
 * Debounces chrome toggles so a single user tap cannot flip visibility twice
 * (e.g. WebView touchend + synthetic click both calling onCenterTap).
 */
class ChromeTapGate(
    private val minIntervalMs: Long = 350L,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private var lastAcceptedAt = Long.MIN_VALUE / 2

    /** @return true if this tap should toggle chrome. */
    fun accept(atMs: Long = nowMs()): Boolean {
        if (atMs - lastAcceptedAt < minIntervalMs) return false
        lastAcceptedAt = atMs
        return true
    }
}
