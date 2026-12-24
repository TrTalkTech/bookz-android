package app.books

import app.books.data.BookmarkEntity
import app.books.reader.BookBookmarks
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BookBookmarksTest {
    @Test
    fun forBookKeepsOnlyThatAudiobook() {
        val war = mark("bm-war", "b_war", "Аудио 61:51")
        val otherAudio = mark("bm-other-audio", "b_other_audio", "Аудио 0:18")
        val text = mark("bm-text", "b_green", "стр. 16/355")
        val kept = BookBookmarks.forBook(listOf(war, otherAudio, text), "b_war")
        assertThat(kept.map { it.id }).containsExactly("bm-war")
        assertThat(kept.single().bookId).isEqualTo("b_war")
    }

    @Test
    fun forBookEmptyWhenOnlyOtherBooks() {
        val other = mark("bm-other", "b_other", "Аудио 1:00")
        assertThat(BookBookmarks.forBook(listOf(other), "b_war")).isEmpty()
    }

    private fun mark(id: String, bookId: String, label: String) = BookmarkEntity(
        id = id,
        bookId = bookId,
        locator = """{"spineIndex":0,"startOffset":1000,"endOffset":1000}""",
        label = label,
        createdAt = 1L,
    )
}
