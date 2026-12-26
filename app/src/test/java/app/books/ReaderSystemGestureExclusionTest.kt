package app.books

import app.books.reader.ReaderSystemGestureExclusion
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReaderSystemGestureExclusionTest {
    @Test
    fun bandsCoverBothEdgesWithinSystemLimit() {
        val density = 3f
        val bands = ReaderSystemGestureExclusion.bands(1280, 2856, density)
        assertThat(bands).hasSize(2)
        val left = bands[0]
        val right = bands[1]
        assertThat(left.left).isEqualTo(0)
        assertThat(left.right).isEqualTo((ReaderSystemGestureExclusion.EDGE_DP * density).toInt())
        assertThat(right.right).isEqualTo(1280)
        assertThat(right.left).isEqualTo(1280 - left.right)
        val bandPx = (ReaderSystemGestureExclusion.BAND_DP * density).toInt()
        assertThat(left.bottom - left.top).isEqualTo(bandPx)
        assertThat(right.bottom - right.top).isEqualTo(bandPx)
        assertThat(left.top).isEqualTo((2856 - bandPx) / 2)
    }
}
