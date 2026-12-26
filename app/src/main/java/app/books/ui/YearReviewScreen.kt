package app.books.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.books.data.YearBookStat
import app.books.data.YearReviewLogic
import app.books.data.YearSummary
import app.books.data.formatDuration
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearReviewScreen(
    year: Int,
    vm: BooksViewModel,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
) {
    var summary by remember { mutableStateOf<YearSummary?>(null) }
    LaunchedEffect(year) { summary = vm.yearSummary(year) }
    val books by vm.books.collectAsState()
    val known = remember(books) { books.map { it.id }.toSet() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Итоги $year", style = MaterialTheme.typography.headlineSmall) },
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
        val s = summary
        if (s == null) {
            Column(Modifier.padding(padding).padding(16.dp)) {
                Text("За этот год пока нечего показать.")
            }
            return@Scaffold
        }
        val listedBooks = remember(s.topBooks, known) {
            YearReviewLogic.visibleTopBooks(s.topBooks, known)
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item { YearSummaryHeader(s) }
            item { YearMonthStrip(s.monthMs) }
            item { YearFactGrid(s) }
            if (listedBooks.isNotEmpty()) {
                item {
                    Text("Дольше всего", style = MaterialTheme.typography.titleMedium)
                }
                items(listedBooks, key = { it.id + it.title }) { book ->
                    YearBookRow(
                        book = book,
                        canOpen = book.id in known,
                        onOpen = { onOpenBook(book.id) },
                    )
                }
            }
            item { YearCountGrid(s) }
        }
    }
}

@Composable
private fun YearSummaryHeader(s: YearSummary) {
    Column {
        Text(
            if (s.frozen) "Снимок года" else "Пока год не закрыт",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            formatDuration(s.totalMs),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "${s.daysWithReading} ${dayWord(s.daysWithReading)} с чтением",
            style = MaterialTheme.typography.titleMedium,
        )
        s.minutesAccountingNote?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (s.includesAudio) {
            Spacer(Modifier.height(4.dp))
            Text(
                "В минуты входят чтение и прослушивание.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun YearMonthStrip(monthMs: List<Long>) {
    val max = (monthMs.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Column {
        Text("Месяцы", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            monthMs.forEachIndexed { index, ms ->
                val fraction = if (ms <= 0L) 0.06f else (ms.toFloat() / max.toFloat()).coerceIn(0.12f, 1f)
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (ms > 0L) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        Month.of(index + 1)
                            .getDisplayName(TextStyle.SHORT_STANDALONE, Locale("ru"))
                            .replaceFirstChar { it.titlecase(Locale("ru")) }
                            .take(3),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ms > 0L) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
        val active = monthMs.mapIndexedNotNull { index, ms ->
            if (ms <= 0L) null
            else {
                val label = Month.of(index + 1)
                    .getDisplayName(TextStyle.FULL_STANDALONE, Locale("ru"))
                    .replaceFirstChar { it.titlecase(Locale("ru")) }
                "$label · ${formatDuration(ms)}"
            }
        }
        if (active.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                active.joinToString("   "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun YearFactGrid(s: YearSummary) {
    val bestDay = s.bestDayDate?.let { formatBestDay(it) } ?: "—"
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            YearStatCell("Лучшая серия", "${s.bestStreak} дн.", Modifier.weight(1f))
            YearStatCell("Лучший день", "$bestDay · ${formatDuration(s.bestDayMs)}", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            YearStatCell("Листания", s.pages.toString(), Modifier.weight(1f))
            YearStatCell("Сессии", s.sessions.toString(), Modifier.weight(1f))
            YearStatCell("Открывали", s.booksOpened.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun YearCountGrid(s: YearSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            YearStatCell("Выделения", s.highlights.toString(), Modifier.weight(1f))
            YearStatCell("Заметки", s.notes.toString(), Modifier.weight(1f))
            YearStatCell("Закладки", s.bookmarks.toString(), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            YearStatCell("Добавлено", s.booksAdded.toString(), Modifier.weight(1f))
            YearStatCell("Сейчас читаю", s.readingNow.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun YearStatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun YearBookRow(
    book: YearBookStat,
    canOpen: Boolean,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (canOpen) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YearCover(book, Modifier.width(44.dp).aspectRatio(0.68f))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                book.title,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (book.authors.isNotBlank()) {
                Text(
                    book.authors,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            formatDuration(book.durationMs),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun YearCover(book: YearBookStat, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val path = book.coverPath
        if (!path.isNullOrBlank() && File(path).exists()) {
            AsyncImage(
                model = File(path),
                contentDescription = book.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                book.title.take(1).uppercase(Locale("ru")),
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearArchiveScreen(
    vm: BooksViewModel,
    onBack: () -> Unit,
    onOpenYear: (Int) -> Unit,
) {
    val years by vm.archiveYears.collectAsState()
    LaunchedEffect(Unit) { vm.refreshYearReview() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Итоги прошлых лет", style = MaterialTheme.typography.headlineSmall) },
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
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (years.isEmpty()) {
                item { Text("Закрытых лет пока нет.") }
            }
            items(years, key = { it.year }) { summary ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenYear(summary.year) }
                        .padding(vertical = 8.dp),
                ) {
                    Text("Итоги ${summary.year}", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${formatDuration(summary.totalMs)} · ${summary.daysWithReading} дн.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

fun yearReviewBanner(today: LocalDate, live: YearSummary?, closed: YearSummary?): Pair<String, Int>? {
    if (YearReviewLogic.showLiveEntry(today, live) && live != null) {
        return "Итоги ${live.year}" to live.year
    }
    if (YearReviewLogic.showClosedYearEntry(today, closed) && closed != null) {
        return "Итоги ${closed.year}" to closed.year
    }
    return null
}

private fun dayWord(count: Int): String {
    val n = count % 100
    val n1 = n % 10
    return when {
        n in 11..14 -> "дней"
        n1 == 1 -> "день"
        n1 in 2..4 -> "дня"
        else -> "дней"
    }
}

private fun formatBestDay(iso: String): String {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val month = date.month.getDisplayName(TextStyle.SHORT_STANDALONE, Locale("ru"))
    return "${date.dayOfMonth} $month"
}
