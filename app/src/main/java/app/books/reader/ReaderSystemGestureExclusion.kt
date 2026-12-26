package app.books.reader

import android.graphics.Rect
import android.os.Build
import android.view.View

/**
 * Keep side-edge swipes inside the reader so a page-turn pull is not treated as
 * system Back. Android honours at most 200 dp of exclusion on each edge.
 */
object ReaderSystemGestureExclusion {
    const val EDGE_DP = 64f
    const val BAND_DP = 200f

    data class Band(val left: Int, val top: Int, val right: Int, val bottom: Int)

    fun bands(widthPx: Int, heightPx: Int, density: Float): List<Band> {
        if (widthPx <= 0 || heightPx <= 0 || density <= 0f) return emptyList()
        val edge = (EDGE_DP * density).toInt().coerceAtLeast(1).coerceAtMost(widthPx / 2)
        val band = (BAND_DP * density).toInt().coerceAtMost(heightPx)
        val top = ((heightPx - band) / 2).coerceAtLeast(0)
        val bottom = (top + band).coerceAtMost(heightPx)
        return listOf(
            Band(0, top, edge, bottom),
            Band(widthPx - edge, top, widthPx, bottom),
        )
    }

    fun apply(view: View) {
        if (Build.VERSION.SDK_INT < 29) return
        val density = view.resources.displayMetrics.density
        view.systemGestureExclusionRects = bands(view.width, view.height, density).map {
            Rect(it.left, it.top, it.right, it.bottom)
        }
    }

    fun clear(view: View) {
        if (Build.VERSION.SDK_INT < 29) return
        view.systemGestureExclusionRects = emptyList()
    }
}
