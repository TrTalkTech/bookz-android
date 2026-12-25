package app.books.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * ColorOS 17 Luminous Effect (凝光视效): Gaussian blur of the page behind the
 * bar, a light readable tint, contour hairline, and an inner highlight.
 */
internal data class ReaderGlassPalette(
    val dark: Boolean,
    val tint: Color,
    val sheenTop: Color,
    val sheenBottom: Color,
    val hairline: Color,
    val innerHighlight: Color,
    val glow: Color,
    val content: Color,
    val contentMuted: Color,
)

internal fun readerGlassPalette(cssTheme: String): ReaderGlassPalette {
    val dark = cssTheme == "night"
    return if (dark) {
        ReaderGlassPalette(
            dark = true,
            // Lifted charcoal so the panel stays off the #121212 page.
            tint = Color(0x5C323238),
            sheenTop = Color.White.copy(alpha = 0.10f),
            sheenBottom = Color.White.copy(alpha = 0.02f),
            hairline = Color.White.copy(alpha = 0.68f),
            innerHighlight = Color.White.copy(alpha = 0.28f),
            glow = Color.White.copy(alpha = 0.52f),
            content = Color.White,
            contentMuted = Color.White.copy(alpha = 0.78f),
        )
    } else {
        ReaderGlassPalette(
            dark = false,
            // Mid wash: darker than the cream page, lighter than the previous dark plate.
            tint = Color(0x403A342C),
            sheenTop = Color.White.copy(alpha = 0.10f),
            sheenBottom = Color.White.copy(alpha = 0.03f),
            hairline = Color.White.copy(alpha = 0.92f),
            innerHighlight = Color.White.copy(alpha = 0.62f),
            glow = Color.White.copy(alpha = 0.78f),
            content = Color(0xFF1A1A1A),
            contentMuted = Color(0xFF1A1A1A).copy(alpha = 0.70f),
        )
    }
}

@Composable
internal fun ReaderGlassBar(
    palette: ReaderGlassPalette,
    backdrop: Bitmap?,
    modifier: Modifier = Modifier,
    bottomGlow: Boolean = false,
    appear: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    val view = LocalView.current
    val shape = RoundedCornerShape(28.dp)
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var barRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var frost by remember { mutableStateOf<Bitmap?>(null) }
    val motionBlur = ((1f - appear).coerceIn(0f, 1f) * 28f)

    LaunchedEffect(backdrop, barSize, barRoot, palette.dark) {
        if (backdrop == null || backdrop.isRecycled || barSize.width < 2 || barSize.height < 2) {
            frost = null
            return@LaunchedEffect
        }
        val crop = cropWindowStrip(backdrop, view, barRoot.x, barRoot.y, barSize.width, barSize.height)
        frost = if (crop == null) {
            null
        } else {
            withContext(Dispatchers.Default) { frostBitmap(crop) }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .graphicsLayer {
                alpha = appear.coerceIn(0f, 1f)
                if (Build.VERSION.SDK_INT >= 31 && motionBlur > 0.4f) {
                    renderEffect = BlurEffect(motionBlur, motionBlur, TileMode.Decal)
                }
            }
            .shadow(
                elevation = 16.dp,
                shape = shape,
                ambientColor = palette.glow,
                spotColor = palette.glow,
            )
            .clip(shape)
            .border(1.5.dp, palette.hairline, shape)
            .onGloballyPositioned { coords ->
                barSize = coords.size
                val p = coords.positionInRoot()
                barRoot = androidx.compose.ui.geometry.Offset(p.x, p.y)
            },
    ) {
        val bmp = frost
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (Build.VERSION.SDK_INT >= 31) {
                            Modifier.graphicsLayer {
                                renderEffect = BlurEffect(42f, 42f, TileMode.Clamp)
                                clip = true
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentScale = ContentScale.FillBounds,
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .background(palette.tint),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = if (bottomGlow) {
                            listOf(palette.sheenBottom, palette.sheenTop)
                        } else {
                            listOf(palette.sheenTop, palette.sheenBottom)
                        },
                    ),
                ),
        )
        Box(
            Modifier
                .align(if (bottomGlow) Alignment.TopCenter else Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.5.dp)
                .background(palette.innerHighlight),
        )
        content()
    }
}

internal suspend fun captureReaderWindow(view: View): Bitmap? {
    val activity = view.context.findActivity() ?: return null
    val window = activity.window ?: return null
    val decor = window.decorView
    if (decor.width < 2 || decor.height < 2) return null
    val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(
                window,
                bmp,
                { result ->
                    if (!cont.isActive) {
                        if (!bmp.isRecycled) bmp.recycle()
                        return@request
                    }
                    if (result == PixelCopy.SUCCESS) {
                        cont.resume(bmp)
                    } else {
                        bmp.recycle()
                        cont.resume(null)
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        } catch (_: Throwable) {
            if (!bmp.isRecycled) bmp.recycle()
            if (cont.isActive) cont.resume(null)
        }
    }
}

private fun cropWindowStrip(
    full: Bitmap,
    view: View,
    rootX: Float,
    rootY: Float,
    width: Int,
    height: Int,
): Bitmap? {
    val loc = IntArray(2)
    view.getLocationInWindow(loc)
    val left = (rootX + loc[0]).roundToInt().coerceIn(0, full.width - 1)
    val top = (rootY + loc[1]).roundToInt().coerceIn(0, full.height - 1)
    val w = width.coerceAtMost(full.width - left).coerceAtLeast(1)
    val h = height.coerceAtMost(full.height - top).coerceAtLeast(1)
    return try {
        Bitmap.createBitmap(full, left, top, w, h)
    } catch (_: Throwable) {
        null
    }
}

private fun frostBitmap(src: Bitmap): Bitmap {
    // Two downsample passes. ColorOS image blur keeps wallpaper color and
    // drops readable detail; one weak pass still left page words under the bar.
    var bmp = src
    repeat(2) { pass ->
        val scale = if (pass == 0) 10 else 6
        val sw = (bmp.width / scale).coerceAtLeast(1)
        val sh = (bmp.height / scale).coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(bmp, sw, sh, true)
        val blurred = Bitmap.createScaledBitmap(small, src.width, src.height, true)
        if (small !== bmp && small !== blurred) small.recycle()
        if (bmp !== src && bmp !== blurred) bmp.recycle()
        bmp = blurred
    }
    if (src !== bmp) src.recycle()
    return bmp
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
