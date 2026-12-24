package app.books.ui

import app.books.data.BookEntity
import app.books.data.BookStatus

/** Books shown in «Читаю сейчас» → Продолжить. */
fun continueReadingBooks(books: List<BookEntity>): List<BookEntity> =
    books
        .filter { it.status == BookStatus.READING.name || (it.openedAt != null && it.progressPercent > 0f) }
        .sortedByDescending { it.openedAt ?: it.addedAt }
        .distinctBy { it.id }
        .take(12)
