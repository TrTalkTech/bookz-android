package app.books

import app.books.reader.SwipeTurnLogic
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Unit mirror of reader_bridge.js / PdfReaderView swipe thresholds (BZ-003). */
class SwipeTurnLogicTest {
    @Test
    fun epubBridgeSwipeTurnsOnHorizontalDominance() {
        assertThat(SwipeTurnLogic.epubShouldTurn(-72f, 12f)).isTrue()
        assertThat(SwipeTurnLogic.epubShouldTurn(72f, 12f)).isTrue()
        assertThat(SwipeTurnLogic.epubShouldTurn(-40f, 0f)).isFalse()
        assertThat(SwipeTurnLogic.epubShouldTurn(-100f, 90f)).isFalse()
    }

    @Test
    fun pdfDragAccumulatorThreshold() {
        assertThat(SwipeTurnLogic.pdfShouldTurnForward(-81f)).isTrue()
        assertThat(SwipeTurnLogic.pdfShouldTurnBackward(81f)).isTrue()
        assertThat(SwipeTurnLogic.pdfShouldTurnForward(-20f)).isFalse()
        assertThat(SwipeTurnLogic.pdfShouldTurnBackward(20f)).isFalse()
        assertThat(SwipeTurnLogic.pdfShouldCenterTap(-10f)).isTrue()
        assertThat(SwipeTurnLogic.pdfShouldCenterTap(-80f)).isFalse()
    }
}
