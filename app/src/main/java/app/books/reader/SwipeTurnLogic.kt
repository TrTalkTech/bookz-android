package app.books.reader

import kotlin.math.abs

/**
 * Page-turn / center-tap thresholds mirrored from `reader_bridge.js` (EPUB)
 * and [PdfReaderView] (PDF). Kept in Kotlin so JVM unit tests lock the contract.
 */
object SwipeTurnLogic {
    const val EPUB_MIN_DX_PX = 48f
    const val EPUB_DX_OVER_DY = 1.4f
    const val PDF_TURN_THRESHOLD_PX = 80f
    const val PDF_CENTER_TAP_MAX_PX = 20f

    /** EPUB bridge: horizontal dominance → page turn. */
    fun epubShouldTurn(dx: Float, dy: Float): Boolean =
        abs(dx) > EPUB_MIN_DX_PX && abs(dx) > abs(dy) * EPUB_DX_OVER_DY

    /** PDF drag accumulator at finger-up. */
    fun pdfShouldTurnForward(dragAcc: Float): Boolean = dragAcc < -PDF_TURN_THRESHOLD_PX

    fun pdfShouldTurnBackward(dragAcc: Float): Boolean = dragAcc > PDF_TURN_THRESHOLD_PX

    fun pdfShouldCenterTap(dragAcc: Float): Boolean = abs(dragAcc) < PDF_CENTER_TAP_MAX_PX
}
