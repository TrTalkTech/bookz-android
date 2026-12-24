package app.books

import android.content.Intent
import app.books.importing.ImportEntry
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ImportEntryTest {
    @Test
    fun viewActionUsesDataUri() {
        val uris = ImportEntry.uriStringsFrom(
            action = Intent.ACTION_VIEW,
            viewData = "content://com.android.providers/downloads/doc/book.epub",
            sendStream = "content://ignored",
        )
        assertThat(uris).containsExactly(
            "content://com.android.providers/downloads/doc/book.epub",
        )
    }

    @Test
    fun sendActionUsesStreamExtra() {
        val uris = ImportEntry.uriStringsFrom(
            action = Intent.ACTION_SEND,
            viewData = "file:///tmp/ignored.pdf",
            sendStream = "content://media/external/audio/123.m4b",
        )
        assertThat(uris).containsExactly("content://media/external/audio/123.m4b")
    }

    @Test
    fun sendMultipleKeepsOrderAndDedupes() {
        val uris = ImportEntry.uriStringsFrom(
            action = Intent.ACTION_SEND_MULTIPLE,
            sendMultiple = listOf(
                "content://a/one.epub",
                "  content://b/two.fb2  ",
                "content://a/one.epub",
                "",
                "   ",
            ),
        )
        assertThat(uris).containsExactly(
            "content://a/one.epub",
            "content://b/two.fb2",
        ).inOrder()
    }

    @Test
    fun unknownOrNullActionYieldsEmpty() {
        assertThat(ImportEntry.uriStringsFrom(action = null)).isEmpty()
        assertThat(ImportEntry.uriStringsFrom(action = Intent.ACTION_MAIN)).isEmpty()
        assertThat(ImportEntry.uriStringsFrom(action = Intent.ACTION_VIEW, viewData = null)).isEmpty()
        assertThat(ImportEntry.uriStringsFrom(action = Intent.ACTION_SEND, sendStream = "")).isEmpty()
        assertThat(
            ImportEntry.uriStringsFrom(action = Intent.ACTION_SEND_MULTIPLE, sendMultiple = emptyList()),
        ).isEmpty()
    }

    @Test
    fun nullIntentReturnsEmptyUriList() {
        assertThat(ImportEntry.urisFrom(null)).isEmpty()
    }
}
