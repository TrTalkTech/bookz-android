package app.books.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.books.BooksApp
import app.books.asr.AsrPackManager
import app.books.asr.AsrPackStatus
import app.books.asr.AsrPackStatusReader
import app.books.data.BookEntity
import app.books.data.BookStatus
import app.books.data.HighlightEntity
import app.books.data.ReadingNowStats
import app.books.data.ReadingQueueEntity
import app.books.data.YearSummary
import app.books.data.YearSummaryEntity
import app.books.reader.TextLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class BooksViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = BooksApp.instance.repository
    private val settings = BooksApp.instance.settings
    private val sync = BooksApp.instance.sync
    private val asrPacks = AsrPackManager(app)

    val books: StateFlow<List<BookEntity>> = repo.books.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )

    val readingQueue: StateFlow<List<ReadingQueueEntity>> = repo.readingQueue.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )

    val yearSummaries: StateFlow<List<YearSummaryEntity>> = repo.yearSummaries.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )

    val liveYearSummary = MutableStateFlow<YearSummary?>(null)
    val closedYearSummary = MutableStateFlow<YearSummary?>(null)
    val archiveYears = MutableStateFlow<List<YearSummary>>(emptyList())

    val statusMessage = MutableStateFlow<String?>(null)
    /** After share/picker import: open this book once Nav consumes it. */
    val pendingOpenBookId = MutableStateFlow<String?>(null)
    /** After multi-import: switch to library tab once Nav consumes it. */
    val pendingShowLibrary = MutableStateFlow(false)
    val exportFile = MutableStateFlow<File?>(null)
    private val _appTheme = MutableStateFlow(AppThemeMode.parse(settings.appTheme))
    val appTheme: StateFlow<AppThemeMode> = _appTheme
    val asrPackStatus = MutableStateFlow<AsrPackStatus?>(null)
    val asrDownloadBusy = MutableStateFlow(false)
    val asrDownloadLabel = MutableStateFlow<String?>(null)
    val asrDownloadFraction = MutableStateFlow<Float?>(null)
    val asrDownloadResult = MutableStateFlow<String?>(null)
    val readingStats = MutableStateFlow(
        ReadingNowStats(
            todayMs = 0,
            monthMs = 0,
            streakCurrent = 0,
            streakBest = 0,
            lastActiveDate = null,
            dailyGoalMs = settings.dailyGoalMinutes * 60_000L,
            monthDotsMs = emptyMap(),
            yearMonth = "",
            funFact = "Читайте спокойно — статистика появится сама",
        ),
    )

    private val bookmarkQuery = MutableStateFlow("")

    /** One-shot open from Bookmarks inbox → ReaderScreen restores spine+page. */
    private val pendingReaderJump = MutableStateFlow<TextLocator?>(null)

    /** EPUB bookmark jump JSON for sentence landing; kept off ReaderScreen locals. */
    private val pendingBookmarkJumpJson = MutableStateFlow<String?>(null)
    val readerBookmarkJumpJson: StateFlow<String?> = pendingBookmarkJumpJson

    /** One-shot open from Bookmarks inbox → AudioPlayerScreen seeks to this ms. */
    private val pendingAudioSeekMs = MutableStateFlow<Long?>(null)

    /** One-shot highlight id → BooksReader.jumpToHighlight after chapter load. */
    private val pendingJumpHighlightId = MutableStateFlow<String?>(null)

    /** Player timeline popup → expand this inbox bookmark on the Закладки tab. */
    val pendingExpandBookmarkId = MutableStateFlow<String?>(null)

    /**
     * Live jump while ReaderScreen may still be composed under the highlights
     * route (NavHost does not always dispose it).
     */
    private val _highlightJumpEvents =
        kotlinx.coroutines.flow.MutableSharedFlow<Pair<TextLocator, String>>(extraBufferCapacity = 1)
    val highlightJumpEvents: kotlinx.coroutines.flow.SharedFlow<Pair<TextLocator, String>> =
        _highlightJumpEvents

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val inboxHighlights: StateFlow<List<HighlightEntity>> = bookmarkQuery
        .flatMapLatest { q -> repo.allHighlights(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val inboxBookmarks = repo.allBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refreshReadingStats()
    }

    fun setBookmarkQuery(q: String) {
        bookmarkQuery.value = q
    }

    fun queueReaderJump(locator: TextLocator) {
        pendingAudioSeekMs.value = null
        pendingReaderJump.value = locator
        pendingBookmarkJumpJson.value = locator.toJson()
    }

    fun consumeBookmarkJumpJson(): String? {
        val json = pendingBookmarkJumpJson.value
        pendingBookmarkJumpJson.value = null
        return json
    }

    fun queueAudioSeek(positionMs: Long) {
        pendingReaderJump.value = null
        pendingAudioSeekMs.value = positionMs.coerceAtLeast(0)
    }

    fun consumePendingAudioSeek(): Long? {
        val ms = pendingAudioSeekMs.value
        pendingAudioSeekMs.value = null
        return ms
    }

    fun queueExpandBookmark(bookmarkId: String) {
        pendingExpandBookmarkId.value = bookmarkId
    }

    fun consumePendingExpandBookmarkId(): String? {
        val id = pendingExpandBookmarkId.value
        pendingExpandBookmarkId.value = null
        return id
    }

    fun queueHighlightJump(locator: TextLocator, highlightId: String) {
        pendingReaderJump.value = locator
        pendingBookmarkJumpJson.value = null
        pendingJumpHighlightId.value = highlightId
        _highlightJumpEvents.tryEmit(locator to highlightId)
    }

    fun consumePendingReaderJump(): TextLocator? {
        val loc = pendingReaderJump.value
        pendingReaderJump.value = null
        return loc
    }

    fun consumePendingJumpHighlightId(): String? {
        val id = pendingJumpHighlightId.value
        pendingJumpHighlightId.value = null
        return id
    }

    fun refreshReadingStats() = viewModelScope.launch {
        readingStats.value = repo.readingNowStats(settings.dailyGoalMinutes)
        refreshYearReview()
    }

    fun refreshYearReview() = viewModelScope.launch {
        repo.freezeEndedYears()
        val today = java.time.LocalDate.now()
        liveYearSummary.value = repo.yearSummaryForDisplay(today.year, today)
        closedYearSummary.value = repo.yearSummaryForDisplay(today.year - 1, today)
        archiveYears.value = repo.archivedYears()
    }

    suspend fun yearSummary(year: Int): YearSummary? = repo.yearSummaryForDisplay(year)

    fun enqueueBook(bookId: String) = viewModelScope.launch {
        repo.enqueueBook(bookId)
        statusMessage.value = "Добавлено в очередь чтения"
    }

    fun dequeueBook(bookId: String) = viewModelScope.launch {
        repo.dequeueBook(bookId)
    }

    fun moveQueueBook(bookId: String, delta: Int) = viewModelScope.launch {
        repo.moveQueueBook(bookId, delta)
    }

    fun reorderQueue(orderedIds: List<String>) = viewModelScope.launch {
        repo.reorderQueue(orderedIds)
    }

    suspend fun nextQueueBookId(): String? = repo.nextQueueBookId()

    fun importUri(uri: Uri, name: String? = null) = importUris(listOf(uri), name)

    fun importUris(uris: List<Uri>, singleName: String? = null) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val imported = mutableListOf<BookEntity>()
        var lastError: String? = null
        for (uri in uris) {
            val name = if (uris.size == 1) singleName else null
            runCatching { repo.importUri(uri, name) }
                .onSuccess { imported += it }
                .onFailure { lastError = it.message ?: "Ошибка импорта" }
        }
        when {
            imported.size == 1 && lastError == null -> {
                statusMessage.value = "Добавлено: ${imported[0].title}"
                pendingOpenBookId.value = imported[0].id
            }
            imported.isNotEmpty() -> {
                val suffix = if (lastError != null) " (часть с ошибкой)" else ""
                statusMessage.value = "Добавлено: ${imported.size}$suffix"
                pendingShowLibrary.value = true
            }
            else -> statusMessage.value = lastError ?: "Ошибка импорта"
        }
    }

    fun importBytes(bytes: ByteArray, name: String) = viewModelScope.launch {
        runCatching { repo.importBytes(bytes, name) }
            .onSuccess {
                statusMessage.value = "Добавлено: ${it.title}"
                pendingOpenBookId.value = it.id
            }
            .onFailure { statusMessage.value = it.message ?: "Ошибка импорта" }
    }

    fun consumeStatusMessage() {
        statusMessage.value = null
    }

    fun consumePendingOpenBookId(): String? {
        val id = pendingOpenBookId.value
        pendingOpenBookId.value = null
        return id
    }

    fun consumePendingShowLibrary(): Boolean {
        val show = pendingShowLibrary.value
        pendingShowLibrary.value = false
        return show
    }

    fun setStatus(bookId: String, status: BookStatus) = viewModelScope.launch {
        repo.setStatus(bookId, status)
    }

    fun deleteBook(bookId: String) = viewModelScope.launch {
        repo.deleteBook(bookId, deleteFiles = true)
    }

    fun openBook(bookId: String) = viewModelScope.launch {
        repo.ensurePackageReady(bookId)
        repo.markOpened(bookId)
    }

    fun saveProgress(bookId: String, locator: TextLocator, percent: Float) = viewModelScope.launch {
        repo.saveProgress(bookId, locator, percent)
    }

    fun recordSession(
        bookId: String,
        startedAt: Long,
        endedAt: Long,
        pagesDelta: Int = 0,
        format: String? = "TEXT",
    ) = viewModelScope.launch {
        repo.recordReadingSession(bookId, startedAt, endedAt, pagesDelta, format = format)
        refreshReadingStats()
    }

    fun addHighlight(
        bookId: String,
        color: String,
        underline: Boolean,
        locator: TextLocator,
        comment: String?,
        onCreated: ((HighlightEntity) -> Unit)? = null,
    ) = viewModelScope.launch {
        runCatching {
            repo.addHighlight(bookId, color, underline, locator, comment)
        }.onSuccess { entity ->
            onCreated?.invoke(entity)
            statusMessage.value = "Выделение сохранено"
            refreshReadingStats()
        }.onFailure {
            statusMessage.value = it.message ?: "Не удалось сохранить выделение"
        }
    }

    fun updateHighlightAppearance(
        id: String,
        color: String,
        underline: Boolean,
        comment: String? = null,
        updateComment: Boolean = false,
    ) = viewModelScope.launch {
        runCatching {
            repo.updateHighlightAppearance(id, color, underline, comment, updateComment)
        }.onSuccess {
            statusMessage.value = when {
                updateComment && !comment.isNullOrBlank() -> "Заметка сохранена"
                updateComment && comment.isNullOrBlank() -> "Заметка удалена"
                else -> "Выделение обновлено"
            }
        }.onFailure {
            statusMessage.value = it.message ?: "Не удалось обновить выделение"
        }
    }

    fun updateComment(id: String, comment: String?) = viewModelScope.launch {
        runCatching {
            repo.updateHighlightComment(id, comment)
        }.onSuccess {
            statusMessage.value =
                if (comment.isNullOrBlank()) "Заметка удалена" else "Заметка сохранена"
        }.onFailure {
            statusMessage.value = it.message ?: "Не удалось сохранить заметку"
        }
    }

    fun deleteHighlight(id: String) = viewModelScope.launch {
        runCatching { repo.deleteHighlight(id) }
            .onSuccess { statusMessage.value = "Выделение удалено" }
            .onFailure { statusMessage.value = it.message ?: "Не удалось удалить выделение" }
    }

    fun deleteBookmark(id: String) = viewModelScope.launch {
        runCatching { repo.deleteBookmark(id) }
            .onSuccess { statusMessage.value = "Закладка удалена" }
            .onFailure { statusMessage.value = it.message ?: "Не удалось удалить закладку" }
    }

    fun addBookmark(
        bookId: String,
        locator: TextLocator,
        label: String?,
        snippetText: String? = null,
    ) = viewModelScope.launch {
        runCatching { repo.addBookmark(bookId, locator, label, snippetText) }
            .onSuccess { statusMessage.value = "Закладка сохранена" }
            .onFailure { statusMessage.value = it.message ?: "Не удалось сохранить закладку" }
    }

    /**
     * Saves the audiobook mark immediately, then starts recognition in process `:asr`.
     * Returns as soon as Room has the bookmark; transcript arrives later.
     */
    suspend fun addAudiobookBookmark(
        bookId: String,
        mediaFile: java.io.File,
        positionMs: Long,
        languageHint: String? = "ru",
    ): app.books.data.BookmarkEntity {
        val language = when (languageHint?.lowercase()) {
            "en", "eng", "english" -> app.books.asr.AsrLanguage.EN
            else -> app.books.asr.AsrLanguage.RU
        }
        val entity = repo.addAudiobookBookmark(
            bookId = bookId,
            mediaFile = mediaFile,
            positionMs = positionMs,
            language = language,
            label = "Аудио ${formatAudioMs(positionMs)}",
        )
        app.books.asr.BookmarkAsrJob.enqueue(
            context = getApplication(),
            bookmarkId = entity.id,
            bookId = bookId,
            mediaFile = mediaFile,
            positionMs = positionMs,
            language = language,
        )
        return entity
    }

    private fun formatAudioMs(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(totalSec / 60, totalSec % 60)
    }

    fun highlightsFlow(bookId: String) = repo.highlights(bookId)

    /** Bookmarks for one book only — player list must not use the inbox. */
    fun bookmarksFlow(bookId: String) = repo.bookmarks(bookId)

    fun exportZip() = viewModelScope.launch {
        runCatching { repo.exportHighlightsZip() }
            .onSuccess {
                exportFile.value = it
                statusMessage.value = "ZIP: ${it.name}"
            }
            .onFailure { statusMessage.value = it.message }
    }

    fun testS3() = viewModelScope.launch {
        val result = sync.testConnection()
        statusMessage.value = result.fold({ it }, { it.message })
    }

    fun syncNow() = viewModelScope.launch {
        val result = sync.syncDirty()
        statusMessage.value = result.fold({ "Синхронизировано: $it" }, { it.message })
    }

    fun settings() = settings

    fun setAppTheme(mode: AppThemeMode) {
        settings.appTheme = mode.name
        _appTheme.value = mode
    }

    /** Reads pack presence only. Does not download. */
    fun refreshAsrPackStatus() {
        asrPackStatus.value = AsrPackStatusReader.read(
            context = getApplication(),
            preferenceRaw = settings.asrTier,
            packs = asrPacks,
        )
    }

    fun setAsrTier(value: String) {
        settings.asrTier = value
        refreshAsrPackStatus()
    }

    /** User-initiated download of packs the current ASR preference needs. */
    fun downloadNeededAsrPacks() {
        if (asrDownloadBusy.value) return
        viewModelScope.launch {
            asrDownloadBusy.value = true
            asrDownloadResult.value = null
            asrDownloadLabel.value = "Готовлю скачивание…"
            asrDownloadFraction.value = null
            val snapshot = AsrPackStatusReader.read(
                context = getApplication(),
                preferenceRaw = settings.asrTier,
                packs = asrPacks,
            )
            asrPackStatus.value = snapshot
            val missing = snapshot.needed.filter { !it.installed }
            if (missing.isEmpty()) {
                asrDownloadBusy.value = false
                asrDownloadLabel.value = null
                asrDownloadFraction.value = 1f
                asrDownloadResult.value = "Веса уже на устройстве"
                return@launch
            }
            val result = runCatching {
                missing.forEachIndexed { packIndex, line ->
                    asrPacks.ensureInstalled(line.spec) { bytes ->
                        val fileFrac = when {
                            bytes.bytesTotal > 0L ->
                                (bytes.bytesCopied.toDouble() / bytes.bytesTotal.toDouble())
                                    .coerceIn(0.0, 1.0)
                            else -> 0.0
                        }
                        val withinPack = ((bytes.fileIndex - 1) + fileFrac) / bytes.fileCount
                        val overall = (packIndex + withinPack) / missing.size
                        asrDownloadFraction.value = overall.toFloat().coerceIn(0f, 1f)
                        val size = formatDownloadSize(bytes.bytesCopied, bytes.bytesTotal)
                        asrDownloadLabel.value =
                            "Скачивание ${line.titleRu}: файл ${bytes.fileIndex}/${bytes.fileCount} $size"
                    }
                }
            }
            asrDownloadBusy.value = false
            asrDownloadLabel.value = null
            refreshAsrPackStatus()
            result.fold(
                onSuccess = {
                    asrDownloadFraction.value = 1f
                    asrDownloadResult.value = "Веса скачаны и сохранены"
                },
                onFailure = { err ->
                    asrDownloadFraction.value = null
                    asrDownloadResult.value = "Ошибка: ${err.message ?: err.javaClass.simpleName}"
                },
            )
        }
    }

    private fun formatDownloadSize(copied: Long, total: Long): String {
        fun mb(v: Long) = "%.1f МБ".format(v / (1024.0 * 1024.0))
        return if (total > 0L) "${mb(copied)} / ${mb(total)}" else mb(copied)
    }

    suspend fun getBook(id: String) = repo.ensurePackageReady(id) ?: repo.getBook(id)
    suspend fun listHighlights(id: String) = repo.listHighlights(id)
}
