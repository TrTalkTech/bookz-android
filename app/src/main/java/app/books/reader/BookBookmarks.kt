package app.books.reader

import app.books.data.BookmarkEntity

/** Player / in-book list: keep only marks that belong to [bookId]. */
object BookBookmarks {
    fun forBook(bookmarks: List<BookmarkEntity>, bookId: String): List<BookmarkEntity> =
        bookmarks.filter { it.bookId == bookId }
}
