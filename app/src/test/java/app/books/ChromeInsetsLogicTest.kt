package app.books

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Mirrors reader_bridge.js chromeInsetsCss() after chrome-no-reflow:
 * Compose always passes fixed gutters (48dp top / 64dp bottom), independent
 * of chromeVisible, so toggle does not change contentH / pagination.
 * Top clears the running header and stays shorter than the glass bar.
 */
class ChromeInsetsLogicTest {
    private fun chromeInsetsCss(chromeTopPx: Int, chromeBottomPx: Int, dpr: Float): Pair<Int, Int> {
        val slack = 6
        val top =
            if (chromeTopPx > 0) max(8, (chromeTopPx / dpr).roundToInt() + slack) else 22
        val bottom =
            if (chromeBottomPx > 0) max(52, (chromeBottomPx / dpr).roundToInt() + slack) else 56
        return top to bottom
    }

    /** Host reserves — fixed, not branched on chromeVisible. */
    private fun reservePx(density: Float): Pair<Int, Int> {
        val top = (48f * density).roundToInt()
        val bottom = (64f * density).roundToInt()
        return top to bottom
    }

    @Test
    fun chromeOnAndOffShareSameReserves() {
        val density = 2.75f
        val (topOff, bottomOff) = reservePx(density)
        val (topOn, bottomOn) = reservePx(density)
        assertThat(topOff).isEqualTo(topOn)
        assertThat(bottomOff).isEqualTo(bottomOn)
        val cssOff = chromeInsetsCss(topOff, bottomOff, density)
        val cssOn = chromeInsetsCss(topOn, bottomOn, density)
        assertThat(cssOff).isEqualTo(cssOn)
    }

    @Test
    fun chromeSizedGuttersClearBarsAndCue() {
        // Host always: 48dp top / 64dp bottom @ 3x density
        val (top, bottom) = chromeInsetsCss(48 * 3, 64 * 3, 3f)
        assertThat(top).isAtLeast(8)
        assertThat(bottom).isAtLeast(52)
        assertThat(top).isLessThan(bottom)
        // Larger than old chrome-off reading gutter (56dp)
        assertThat(bottom).isGreaterThan(56)
        // Short enough that the taller top glass bar still covers the first lines
        assertThat(top).isLessThan(72)
    }

    @Test
    fun zeroHostPxFallsBackToReadingFloors() {
        val (top, bottom) = chromeInsetsCss(0, 0, 2.75f)
        assertThat(top).isEqualTo(22)
        assertThat(bottom).isEqualTo(56)
    }

    @Test
    fun measuredChromeAddsSlackAboveRawCss() {
        val (top, bottom) = chromeInsetsCss(180, 360, 2.75f)
        assertThat(top).isEqualTo((180 / 2.75f).roundToInt() + 6)
        assertThat(bottom).isEqualTo((360 / 2.75f).roundToInt() + 6)
        assertThat(bottom).isGreaterThan(56)
    }
}
