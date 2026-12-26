package app.books.reader

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
fun PdfReaderView(
    pdfFile: File,
    pageIndex: Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
    onCenterTap: () -> Unit,
    onPageTurn: (next: Boolean) -> Unit,
    onPageInfo: (ReaderPageInfo) -> Unit,
) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var dragAcc by remember { mutableFloatStateOf(0f) }
    val hostView = LocalView.current
    DisposableEffect(hostView) {
        ReaderSystemGestureExclusion.apply(hostView)
        onDispose { ReaderSystemGestureExclusion.clear(hostView) }
    }

    DisposableEffect(pdfFile, pageIndex) {
        var renderer: PdfRenderer? = null
        var pfd: ParcelFileDescriptor? = null
        try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val idx = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            renderer.openPage(idx).use { page ->
                val scale = 2
                val bmp = Bitmap.createBitmap(
                    (page.width * scale).coerceAtLeast(1),
                    (page.height * scale).coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                // Keep the previous page bitmap alive until Compose has dropped it.
                // Recycling in onDispose races BitmapPainter and crashes with
                // "Canvas: trying to use a recycled bitmap".
                bitmap = bmp
            }
        } catch (_: Exception) {
            bitmap = null
        }
        onDispose {
            renderer?.close()
            pfd?.close()
        }
    }

    LaunchedEffect(pageIndex, pageCount) {
        val pct = if (pageCount <= 1) 0f else pageIndex.toFloat() / (pageCount - 1) * 100f
        onPageInfo(ReaderPageInfo(pageIndex, pageCount.coerceAtLeast(1), pct))
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Color(0xFF111111))
            .pointerInput(pageIndex, pageCount) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            SwipeTurnLogic.pdfShouldTurnForward(dragAcc) -> onPageTurn(true)
                            SwipeTurnLogic.pdfShouldTurnBackward(dragAcc) -> onPageTurn(false)
                            SwipeTurnLogic.pdfShouldCenterTap(dragAcc) -> onCenterTap()
                        }
                        dragAcc = 0f
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        dragAcc += dragAmount
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF стр. ${pageIndex + 1}",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

fun resolvePdfFile(packagePath: String): File? {
    val a = File(packagePath, "assets/book.pdf")
    if (a.exists()) return a
    return null
}
