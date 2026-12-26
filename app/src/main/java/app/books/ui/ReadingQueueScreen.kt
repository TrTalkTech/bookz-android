package app.books.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.books.data.BookEntity
import app.books.data.BookLabels
import app.books.data.ReadingQueueLogic
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingQueueScreen(
    vm: BooksViewModel,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
) {
    val books by vm.books.collectAsState()
    val queue by vm.readingQueue.collectAsState()
    val byId = remember(books) { books.associateBy { it.id } }
    var order by remember { mutableStateOf(queue.map { it.bookId }) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    val rowHeightPx = with(LocalDensity.current) { 76.dp.toPx() }

    LaunchedEffect(queue) {
        if (draggingId == null) order = queue.map { it.bookId }
    }

    val queued = order.mapNotNull { byId[it] }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Очередь чтения", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        if (queued.isEmpty()) {
            Column(Modifier.padding(padding).padding(16.dp)) {
                Text(
                    "Добавьте книгу из библиотеки — она встанет в очередь. Место чтения сохранится.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    "Потяните строку, чтобы изменить порядок.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
            }
            itemsIndexed(queued, key = { _, book -> book.id }) { index, book ->
                val dragging = draggingId == book.id
                QueueListRow(
                    index = index,
                    book = book,
                    dragging = dragging,
                    dragOffset = if (dragging) dragOffset else 0f,
                    onOpen = { onOpenBook(book.id) },
                    onRemove = { vm.dequeueBook(book.id) },
                    onDragStart = {
                        draggingId = book.id
                        dragIndex = index
                        dragOffset = 0f
                    },
                    onDrag = { dy ->
                        dragOffset += dy
                        val shift = (dragOffset / rowHeightPx).roundToInt()
                        val target = (dragIndex + shift).coerceIn(0, order.lastIndex)
                        if (target != dragIndex) {
                            order = ReadingQueueLogic.reorder(order, dragIndex, target)
                            dragOffset -= (target - dragIndex) * rowHeightPx
                            dragIndex = target
                        }
                    },
                    onDragEnd = {
                        vm.reorderQueue(order)
                        draggingId = null
                        dragOffset = 0f
                        dragIndex = -1
                    },
                )
            }
        }
    }
}

@Composable
private fun QueueListRow(
    index: Int,
    book: BookEntity,
    dragging: Boolean,
    dragOffset: Float,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 1f else 0f)
            .offset { IntOffset(0, dragOffset.roundToInt()) }
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (dragging) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.background,
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .semantics { contentDescription = "Переставить" }
                .pointerInput(book.id) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDrag = { change, amount ->
                            change.consume()
                            onDrag(amount.y)
                        },
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd,
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(3) {
                    Box(
                        Modifier
                            .width(14.dp)
                            .height(1.5.dp)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                }
            }
        }
        Text(
            "${index + 1}",
            modifier = Modifier.width(22.dp),
            fontWeight = FontWeight.SemiBold,
        )
        CoverThumb(
            book,
            Modifier
                .width(36.dp)
                .height(52.dp),
            onOpen,
        )
        Spacer(Modifier.width(12.dp))
        Column(
            Modifier
                .weight(1f)
                .clickable(onClick = onOpen),
        ) {
            Text(
                BookLabels.displayTitle(book),
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val left = (100f - book.progressPercent).coerceAtLeast(0f).toInt()
            Text(
                if (book.progressPercent <= 0f) BookLabels.statusLabel(book.status)
                else "осталось ~$left%",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(onClick = onRemove) { Text("Убрать") }
    }
}
