package app.books.data

import android.content.Context
import android.net.Uri
import app.books.highlights.MarkdownSerializer
import app.books.importing.BookPackageMeta
import app.books.importing.FormatImporter
import app.books.importing.HtmlSanitize
import app.books.reader.AudioBookmark
import app.books.reader.TextLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class LibraryRepository(private val context: Context) {
    private val db = BooksDatabase.get(context)
    private val importer = FormatImporter()

    val books: Flow<List<BookEntity>> = db.books().observeAll()

    val readingQueue: Flow<List<ReadingQueueEntity>> = db.readingQueue().observeAll()

    val yearSummaries: Flow<List<YearSummaryEntity>> = db.yearSummaries().observeAll()

    fun highlights(bookId: String): Flow<List<HighlightEntity>> = db.highlights().observeForBook(bookId)

    fun bookmarks(bookId: String): Flow<List<BookmarkEntity>> = db.bookmarks().observeForBook(bookId)

    fun allHighlights(query: String): Flow<List<HighlightEntity>> =
        db.highlightInbox().observeAll(query.trim())

    fun allBookmarks(): Flow<List<BookmarkEntity>> = db.highlightInbox().observeAllBookmarks()

    suspend fun getBook(id: String): BookEntity? = db.books().getById(id)

    /** Re-extract EPUB/FB2 package when assets/cover page are missing (legacy imports). */
    suspend fun ensurePackageReady(bookId: String): BookEntity? = withContext(Dispatchers.IO) {
        val book = db.books().getById(bookId) ?: return@withContext null
        if (!packageNeedsRepair(book)) {
            repairSpineHtmlForWebView(book)
            return@withContext book
        }
        val original = File(book.filePath)
        if (!original.exists()) {
            repairSpineHtmlForWebView(book)
            return@withContext book
        }
        val bookDir = original.parentFile ?: return@withContext book
        val repaired = importer.repackage(
            originalFile = original,
            displayName = book.sourceName ?: original.name,
            bookDir = bookDir,
        )
        val updated = book.copy(
            packagePath = repaired.packageDir.absolutePath,
            coverPath = repaired.coverFile?.absolutePath ?: book.coverPath,
            title = repaired.meta.title.ifBlank { book.title },
            authors = repaired.meta.authors.joinToString(", ").ifBlank { book.authors },
        )
        db.books().upsert(updated)
        repairSpineHtmlForWebView(updated)
        updated
    }

    private fun repairSpineHtmlForWebView(book: BookEntity) {
        val spineDir = File(book.packagePath, "spine")
        val files = spineDir.listFiles() ?: return
        for (file in files) {
            if (!file.isFile) continue
            val html = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
            val fixed = HtmlSanitize.repairHtmlForWebView(html)
            if (fixed != html) file.writeText(fixed, Charsets.UTF_8)
        }
    }

    private fun packageNeedsRepair(book: BookEntity): Boolean {
        val packageDir = File(book.packagePath)
        val metaFile = File(packageDir, "meta.json")
        if (!metaFile.exists()) return true
        val meta = runCatching { BookPackageMeta.load(packageDir) }.getOrNull() ?: return true
        if (meta.spine.isEmpty()) return true
        if (book.format == BookFormat.PDF.name || meta.spine.first().startsWith("pdf/")) {
            return !File(packageDir, "assets/book.pdf").exists()
        }
        if (book.format == BookFormat.AUDIO.name || meta.spine.first().startsWith("audio/")) {
            return app.books.importing.AudioImporter.resolveAudioFile(book.packagePath) == null
        }
        val first = File(packageDir, meta.spine.first())
        if (!first.exists()) return true
        val html = runCatching { first.readText(Charsets.UTF_8) }.getOrNull() ?: return true
        val src = Regex("""(?i)src\s*=\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
        if (src != null && !src.startsWith("data:", true)) {
            val img = File(first.parentFile, src)
            if (!img.exists()) return true
        }
        // EPUB with cover file but first page has no image → repair
        if (book.format == BookFormat.EPUB.name &&
            !book.coverPath.isNullOrBlank() &&
            File(book.coverPath!!).exists() &&
            !html.contains("<img", ignoreCase = true)
        ) {
            return true
        }
        // Single-file EPUBs were imported as a generated cover page only.
        if (book.format == BookFormat.EPUB.name &&
            meta.spine.size == 1 &&
            html.contains("alt=\"Обложка\"") &&
            first.length() < 4000
        ) {
            val original = File(book.filePath)
            if (original.exists() && original.length() > first.length() * 4) return true
        }
        // Nav fragments were dropped, so every early TOC row resolved to page 1.
        if (book.format == BookFormat.EPUB.name &&
            meta.toc.isNotEmpty() &&
            meta.toc.all { it.fragment.isNullOrBlank() }
        ) {
            val original = File(book.filePath)
            if (original.exists() && epubNavHasFragments(original)) return true
        }
        return false
    }

    private fun epubNavHasFragments(original: File): Boolean =
        runCatching {
            ZipFile(original).use { zip ->
                zip.entries().asSequence().any { entry ->
                    val name = entry.name.lowercase()
                    val nav = name.endsWith("nav.xhtml") ||
                        name.endsWith("nav.html") ||
                        name.endsWith("toc.xhtml") ||
                        name.endsWith(".ncx")
                    if (!nav) return@any false
                    zip.getInputStream(entry).bufferedReader().use { reader ->
                        reader.readText().contains('#')
                    }
                }
            }
        }.getOrDefault(false)

    suspend fun importUri(uri: Uri, displayName: String? = null): BookEntity = withContext(Dispatchers.IO) {
        val name = displayName
            ?: context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
            }
            ?: uri.lastPathSegment
            ?: "book"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Не удалось прочитать файл")
        importBytes(bytes, name)
    }

    suspend fun importBytes(bytes: ByteArray, displayName: String): BookEntity = withContext(Dispatchers.IO) {
        val hash = app.books.importing.ContentHash.sha256(bytes)
        db.books().findByHash(hash)?.let { return@withContext it }

        val booksRoot = File(context.filesDir, "books").apply { mkdirs() }
        val imported = importer.importBytes(bytes, displayName, booksRoot)
        val id = "b_" + hash.take(12)
        // importer used hash-based folder; align id
        val bookDir = imported.originalFile.parentFile!!
        val entity = BookEntity(
            id = id,
            title = imported.meta.title,
            authors = imported.meta.authors.joinToString(", "),
            format = imported.meta.format.name,
            filePath = imported.originalFile.absolutePath,
            packagePath = imported.packageDir.absolutePath,
            coverPath = imported.coverFile?.absolutePath,
            contentHash = imported.contentHash,
            status = BookStatus.WANT.name,
            addedAt = System.currentTimeMillis(),
            sourceName = imported.sourceName,
        )
        // Ensure folder name matches id if importer created different folder
        if (bookDir.name != id) {
            val target = File(booksRoot, id)
            if (!bookDir.renameTo(target)) {
                // keep as-is; paths already absolute
            } else {
                return@withContext entity.copy(
                    filePath = File(target, imported.originalFile.name).absolutePath,
                    packagePath = File(target, "package").absolutePath,
                    coverPath = imported.coverFile?.let { File(target, it.name).absolutePath },
                ).also { db.books().upsert(it) }
            }
        }
        db.books().upsert(entity)
        entity
    }

    suspend fun setStatus(bookId: String, status: BookStatus) {
        val book = db.books().getById(bookId) ?: return
        val now = System.currentTimeMillis()
        db.books().update(
            book.copy(
                status = status.name,
                finishedAt = if (status == BookStatus.FINISHED) now else book.finishedAt,
            ),
        )
    }

    suspend fun markOpened(bookId: String) {
        val book = db.books().getById(bookId) ?: return
        val now = System.currentTimeMillis()
        db.books().update(
            book.copy(
                openedAt = now,
                status = if (book.status == BookStatus.WANT.name) BookStatus.READING.name else book.status,
            ),
        )
    }

    suspend fun saveProgress(bookId: String, locator: TextLocator, percent: Float) {
        val book = db.books().getById(bookId) ?: return
        db.books().update(
            book.copy(
                progressLocator = locator.toJson(),
                progressPercent = percent.coerceIn(0f, 100f),
                openedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteBook(bookId: String, deleteFiles: Boolean) = withContext(Dispatchers.IO) {
        val book = db.books().getById(bookId) ?: return@withContext
        db.books().delete(bookId)
        if (deleteFiles) {
            File(book.filePath).parentFile?.deleteRecursively()
            book.coverPath?.let { File(it).delete() }
        }
    }

    suspend fun addHighlight(
        bookId: String,
        color: String,
        underline: Boolean,
        locator: TextLocator,
        comment: String? = null,
    ): HighlightEntity = withContext(Dispatchers.IO) {
        // FK → books: refuse orphan inserts so failures surface instead of silent no-ops.
        require(db.books().getById(bookId) != null) { "Книга не найдена ($bookId)" }
        val now = System.currentTimeMillis()
        val entity = HighlightEntity(
            id = "h_" + UUID.randomUUID().toString().replace("-", "").take(12),
            bookId = bookId,
            color = color,
            underline = underline,
            locator = locator.toJson(),
            textQuote = locator.textQuote,
            textPrefix = locator.textPrefix,
            textSuffix = locator.textSuffix,
            comment = comment?.take(4000),
            createdAt = now,
            updatedAt = now,
            orphan = false,
        )
        db.highlights().upsert(entity)
        markDirty(bookId)
        entity
    }

    suspend fun updateHighlightComment(id: String, comment: String?) = withContext(Dispatchers.IO) {
        val h = db.highlights().getById(id) ?: return@withContext
        db.highlights().upsert(
            h.copy(comment = comment?.take(4000)?.ifBlank { null }, updatedAt = System.currentTimeMillis()),
        )
        markDirty(h.bookId)
    }

    suspend fun updateHighlightAppearance(
        id: String,
        color: String,
        underline: Boolean,
        comment: String? = null,
        updateComment: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val h = db.highlights().getById(id) ?: return@withContext
        db.highlights().upsert(
            h.copy(
                color = color,
                underline = underline,
                comment = if (updateComment) comment?.take(4000) else h.comment,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        markDirty(h.bookId)
    }

    suspend fun deleteHighlight(id: String) {
        val h = db.highlights().getById(id) ?: return
        db.highlights().delete(id)
        markDirty(h.bookId)
    }

    suspend fun deleteBookmark(id: String) {
        db.bookmarks().delete(id)
    }

    suspend fun listHighlights(bookId: String): List<HighlightEntity> = db.highlights().listForBook(bookId)

    suspend fun addBookmark(
        bookId: String,
        locator: TextLocator,
        label: String?,
        snippetText: String? = null,
    ): BookmarkEntity {
        val snippet = snippetText?.replace(Regex("\\s+"), " ")?.trim()?.take(400)
            ?: locator.textQuote.takeIf { it.isNotBlank() && it != "bookmark" }
        val entity = BookmarkEntity(
            id = "bm_" + UUID.randomUUID().toString().replace("-", "").take(10),
            bookId = bookId,
            locator = locator.toJson(),
            label = label,
            createdAt = System.currentTimeMillis(),
            snippetText = snippet,
        )
        db.bookmarks().upsert(entity)
        return entity
    }

    /**
     * Saves an audiobook bookmark immediately (position only). Transcript is filled
     * later by [applyAudiobookAsrResult] after the `:asr` process finishes.
     */
    suspend fun addAudiobookBookmark(
        bookId: String,
        mediaFile: java.io.File,
        positionMs: Long,
        language: app.books.asr.AsrLanguage = app.books.asr.AsrLanguage.RU,
        label: String? = "Аудиозакладка",
        windowSeconds: Double = app.books.asr.AudioClipExtractor.DEFAULT_WINDOW_SECONDS,
        forceTier: app.books.asr.AsrResolvedTier? = null,
        seedDir: java.io.File? = null,
    ): BookmarkEntity = withContext(Dispatchers.IO) {
        val locator = AudioBookmark.locator(positionMs)
        val entity = BookmarkEntity(
            id = "bm_" + UUID.randomUUID().toString().replace("-", "").take(10),
            bookId = bookId,
            locator = locator.toJson(),
            label = label,
            createdAt = System.currentTimeMillis(),
            snippetText = null,
            asrTier = app.books.asr.BookmarkAsrApply.TIER_PENDING,
            asrLatencyMs = null,
        )
        db.bookmarks().upsert(entity)
        entity
    }

    /** Apply a finished background ASR job. Missing bookmarks (deleted meanwhile) are ignored. */
    suspend fun applyAudiobookAsrResult(
        outcome: app.books.asr.BookmarkAsrApply.Outcome,
    ) = withContext(Dispatchers.IO) {
        val existing = db.bookmarks().getById(outcome.bookmarkId) ?: return@withContext
        db.bookmarks().upsert(app.books.asr.BookmarkAsrApply.apply(existing, outcome))
    }

    private suspend fun markDirty(bookId: String) {
        val existing = db.syncState().get(bookId)
        db.syncState().upsert(
            SyncStateEntity(
                bookId = bookId,
                remoteKey = MarkdownSerializer.remoteKey(bookId),
                etag = existing?.etag,
                lastSyncedAt = existing?.lastSyncedAt,
                dirty = true,
            ),
        )
    }

    suspend fun exportHighlightsZip(): File = withContext(Dispatchers.IO) {
        val stamp = java.time.LocalDate.now().toString().replace("-", "")
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val zipFile = File(outDir, "highlights-export-$stamp.zip")
        val bookIds = db.highlights().bookIdsWithHighlights()
        val manifestBooks = mutableListOf<Map<String, Any?>>()
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            bookIds.forEach { bookId ->
                val book = db.books().getById(bookId) ?: return@forEach
                val highlights = db.highlights().listForBook(bookId)
                val md = MarkdownSerializer.serialize(book, highlights)
                val entry = ZipEntry("highlights-export-$stamp/books/${book.id}.md")
                zos.putNextEntry(entry)
                zos.write(md.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                manifestBooks += mapOf(
                    "book_id" to book.id,
                    "title" to book.title,
                    "author" to book.authors,
                    "highlightCount" to highlights.size,
                )
            }
            val manifest = buildString {
                append("{\n")
                append("  \"schemaVersion\": 1,\n")
                append("  \"exportedAt\": \"${java.time.Instant.now()}\",\n")
                append("  \"books\": [\n")
                manifestBooks.forEachIndexed { i, m ->
                    append("    {")
                    append("\"book_id\":\"${m["book_id"]}\",")
                    append("\"title\":${jsonStr(m["title"] as String)},")
                    append("\"author\":${jsonStr(m["author"] as String)},")
                    append("\"highlightCount\":${m["highlightCount"]}")
                    append("}")
                    if (i < manifestBooks.lastIndex) append(",")
                    append("\n")
                }
                append("  ]\n}")
            }
            zos.putNextEntry(ZipEntry("highlights-export-$stamp/manifest.json"))
            zos.write(manifest.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        zipFile
    }

    private fun jsonStr(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    fun packageMeta(book: BookEntity) =
        BookPackageMeta.load(File(book.packagePath))

    suspend fun recordReadingSession(
        bookId: String,
        startedAt: Long,
        endedAt: Long,
        pagesDelta: Int = 0,
        minDurationMs: Long = 30_000L,
        dayThresholdMs: Long = 2 * 60_000L,
        format: String? = null,
    ) {
        val duration = (endedAt - startedAt).coerceAtLeast(0L)
        if (duration < minDurationMs) return
        val id = "rs_" + UUID.randomUUID().toString().replace("-", "").take(12)
        db.readingSessions().upsert(
            ReadingSessionEntity(
                id = id,
                bookId = bookId,
                startedAt = startedAt,
                endedAt = endedAt,
                durationMs = duration,
                pagesDelta = pagesDelta.coerceAtLeast(0),
                format = format,
            ),
        )
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(startedAt).atZone(zone).toLocalDate().toString()
        val existing = db.dailyRollups().get(date)
        val booksTouched = (existing?.booksTouched ?: 0) + 1
        val updated = DailyRollupEntity(
            date = date,
            totalMs = (existing?.totalMs ?: 0L) + duration,
            pages = (existing?.pages ?: 0) + pagesDelta.coerceAtLeast(0),
            booksTouched = booksTouched,
            sessionCount = (existing?.sessionCount ?: 0) + 1,
        )
        db.dailyRollups().upsert(updated)
        if (updated.totalMs >= dayThresholdMs || updated.pages >= 1) {
            updateStreak(date)
        }
    }

    private suspend fun updateStreak(activeDate: String) {
        val today = LocalDate.parse(activeDate)
        val prev = db.streakState().get()
        val last = prev?.lastActiveDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val current = when {
            last == null -> 1
            last == today -> prev?.current ?: 1
            last == today.minusDays(1) -> (prev?.current ?: 0) + 1
            else -> 1
        }
        val best = maxOf(prev?.best ?: 0, current)
        db.streakState().upsert(
            StreakStateEntity(
                id = 1,
                current = current,
                best = best,
                lastActiveDate = activeDate,
            ),
        )
    }

    suspend fun readingNowStats(
        dailyGoalMinutes: Int = 15,
    ): ReadingNowStats {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val month = YearMonth.from(today)
        val todayRow = db.dailyRollups().get(today.toString())
        val monthRows = db.dailyRollups().range(
            month.atDay(1).toString(),
            month.atEndOfMonth().toString(),
        )
        val monthMs = monthRows.sumOf { it.totalMs }
        val streak = db.streakState().get()
        val bestDay = db.dailyRollups().bestDay()
        val yesterday = db.dailyRollups().get(today.minusDays(1).toString())
        val monthStart = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val highlightsMonth = db.highlightInbox().countCreatedBetween(monthStart, monthEnd)
        val fact = buildFunFact(yesterday, bestDay, todayRow, highlightsMonth, month)
        val dots = monthRows.associate { it.date to it.totalMs }
        return ReadingNowStats(
            todayMs = todayRow?.totalMs ?: 0L,
            monthMs = monthMs,
            streakCurrent = streak?.current ?: 0,
            streakBest = streak?.best ?: 0,
            lastActiveDate = streak?.lastActiveDate,
            dailyGoalMs = dailyGoalMinutes.coerceAtLeast(1) * 60_000L,
            monthDotsMs = dots,
            yearMonth = month.toString(),
            funFact = fact,
        )
    }

    private fun buildFunFact(
        yesterday: DailyRollupEntity?,
        bestDay: DailyRollupEntity?,
        today: DailyRollupEntity?,
        highlightsMonth: Int,
        month: YearMonth,
    ): String {
        if (yesterday != null && yesterday.pages > 0 &&
            bestDay != null && yesterday.date == bestDay.date
        ) {
            return "Вчера вы прочитали ${yesterday.pages} стр. — лучший день"
        }
        if (yesterday != null && yesterday.totalMs >= 60_000L) {
            return "Вчера — ${formatDuration(yesterday.totalMs)}"
        }
        if (highlightsMonth > 0) {
            val label = month.month.name.lowercase().replaceFirstChar { it.titlecase() }
            return "В этом месяце выделено $highlightsMonth фрагментов"
        }
        if (today != null && today.totalMs >= 60_000L) {
            return "Сегодня уже ${formatDuration(today.totalMs)}"
        }
        return "Читайте спокойно — статистика появится сама"
    }

    suspend fun liveYearSummary(year: Int, zone: ZoneId = ZoneId.systemDefault()): YearSummary {
        val (fromMs, toMs) = YearReviewLogic.yearBounds(year, zone)
        val rows = db.dailyRollups().range("$year-01-01", "$year-12-31")
        val sessions = db.readingSessions().between(fromMs, toMs)
        val books = db.books().listAll().associateBy { it.id }
        val durationByBook = sessions.groupBy { it.bookId }.mapValues { (_, list) -> list.sumOf { it.durationMs } }
        val topBooks = YearReviewLogic.visibleTopBooks(
            durationByBook.entries
                .sortedByDescending { it.value }
                .mapNotNull { (id, ms) ->
                    val book = books[id] ?: return@mapNotNull null
                    YearBookStat(
                        id = id,
                        title = book.title,
                        authors = book.authors,
                        coverPath = book.coverPath,
                        durationMs = ms,
                    )
                },
            knownIds = books.keys,
        )
        val booksOpened = durationByBook.keys
            .map { id ->
                val book = books[id]
                YearReviewLogic.bookMergeKey(book?.title ?: id, book?.authors.orEmpty())
            }
            .toSet()
            .size
        val monthMs = MutableList(12) { 0L }
        rows.forEach { row ->
            val month = runCatching { LocalDate.parse(row.date).monthValue }.getOrNull() ?: return@forEach
            if (month in 1..12) monthMs[month - 1] += row.totalMs
        }
        val best = YearReviewLogic.bestDay(rows)
        val includesAudio = sessions.any { it.format == BookFormat.AUDIO.name } ||
            sessions.any { books[it.bookId]?.format == BookFormat.AUDIO.name }
        return YearSummary(
            year = year,
            frozen = false,
            totalMs = rows.sumOf { it.totalMs },
            daysWithReading = rows.count { it.totalMs > 0L || it.pages > 0 },
            streakDays = rows.count(YearReviewLogic::isStreakDay),
            bestStreak = YearReviewLogic.bestStreakInYear(rows),
            bestDayDate = best?.date,
            bestDayPages = best?.pages ?: 0,
            bestDayMs = best?.totalMs ?: 0L,
            pages = rows.sumOf { it.pages },
            sessions = if (sessions.isNotEmpty()) sessions.size else rows.sumOf { it.sessionCount },
            booksOpened = booksOpened,
            topBooks = topBooks,
            highlights = db.highlightInbox().countCreatedBetween(fromMs, toMs),
            notes = db.highlightInbox().countNotesBetween(fromMs, toMs),
            bookmarks = db.highlightInbox().countBookmarksBetween(fromMs, toMs),
            booksAdded = db.books().countAddedBetween(fromMs, toMs),
            readingNow = db.books().countByStatus(BookStatus.READING.name),
            monthMs = monthMs,
            includesAudio = true,
            minutesAccountingNote = YearReviewLogic.minutesNote(year),
        )
    }

    suspend fun freezeEndedYears(today: LocalDate = LocalDate.now()) {
        val existing = db.yearSummaries().listAll().map { it.year }.toSet()
        val candidates = mutableSetOf<Int>()
        db.dailyRollups().range("1970-01-01", "${today.year}-12-31").forEach { row ->
            runCatching { LocalDate.parse(row.date).year }.getOrNull()?.let { candidates += it }
        }
        db.books().listAll().forEach { book ->
            candidates += YearReviewLogic.localDateOf(book.addedAt, ZoneId.systemDefault()).year
        }
        for (year in YearReviewLogic.yearsToFreeze(today, existing, candidates)) {
            val live = liveYearSummary(year)
            if (!live.hasContent()) continue
            db.yearSummaries().insert(
                YearSummaryEntity(
                    year = year,
                    frozenAt = System.currentTimeMillis(),
                    payload = YearReviewLogic.toJson(live.copy(frozen = true)),
                    schema = YearReviewLogic.SCHEMA,
                ),
            )
        }
    }

    suspend fun yearSummaryForDisplay(year: Int, today: LocalDate = LocalDate.now()): YearSummary? {
        freezeEndedYears(today)
        if (year < today.year) {
            val frozen = db.yearSummaries().get(year) ?: return null
            val summary = YearReviewLogic.fromJson(frozen.payload, frozen = true, frozenAt = frozen.frozenAt)
            val knownIds = db.books().listAll().map { it.id }.toSet()
            return summary.copy(topBooks = YearReviewLogic.visibleTopBooks(summary.topBooks, knownIds))
        }
        val live = liveYearSummary(year)
        return live.takeIf { it.hasContent() }
    }

    suspend fun archivedYears(): List<YearSummary> {
        freezeEndedYears()
        return db.yearSummaries().listAll().map {
            YearReviewLogic.fromJson(it.payload, frozen = true, frozenAt = it.frozenAt)
        }
    }

    suspend fun enqueueBook(bookId: String) {
        if (db.books().getById(bookId) == null) return
        if (db.readingQueue().get(bookId) != null) return
        db.readingQueue().upsert(
            ReadingQueueEntity(bookId = bookId, position = ReadingQueueLogic.appendPosition(db.readingQueue().maxPosition())),
        )
    }

    suspend fun dequeueBook(bookId: String) {
        db.readingQueue().delete(bookId)
        renumberQueue()
    }

    suspend fun moveQueueBook(bookId: String, delta: Int) {
        val ids = db.readingQueue().listAll().map { it.bookId }
        val next = ReadingQueueLogic.move(ids, bookId, delta)
        writeQueueOrder(next)
    }

    suspend fun reorderQueue(orderedIds: List<String>) {
        val current = db.readingQueue().listAll().map { it.bookId }
        if (orderedIds.toSet() != current.toSet() || orderedIds.size != current.size) return
        writeQueueOrder(orderedIds)
    }

    private suspend fun writeQueueOrder(ids: List<String>) {
        ids.forEachIndexed { index, id ->
            db.readingQueue().upsert(ReadingQueueEntity(bookId = id, position = index + 1))
        }
    }

    suspend fun nextQueueBookId(): String? = db.readingQueue().listAll().firstOrNull()?.bookId

    private suspend fun renumberQueue() {
        db.readingQueue().listAll().forEachIndexed { index, row ->
            if (row.position != index + 1) {
                db.readingQueue().upsert(row.copy(position = index + 1))
            }
        }
    }
}

data class ReadingNowStats(
    val todayMs: Long,
    val monthMs: Long,
    val streakCurrent: Int,
    val streakBest: Int,
    val lastActiveDate: String?,
    val dailyGoalMs: Long,
    val monthDotsMs: Map<String, Long>,
    val yearMonth: String,
    val funFact: String,
)

fun formatDuration(ms: Long): String {
    val totalMin = (ms / 60_000L).toInt().coerceAtLeast(0)
    if (totalMin < 60) return "$totalMin мин"
    val h = totalMin / 60
    val m = totalMin % 60
    return if (m == 0) "$h ч" else "$h ч $m мин"
}
