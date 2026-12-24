package app.books.sync

import app.books.data.BooksDatabase
import app.books.data.SyncStateEntity
import app.books.highlights.MarkdownSerializer
import java.util.UUID

class HighlightsSync(
    private val db: BooksDatabase,
    private val settings: AppSettings,
) {
    suspend fun syncDirty(): Result<Int> = runCatching {
        val cfg = settings.s3ConfigOrNull() ?: error("S3 не настроен")
        require(settings.s3Verified) { "Сначала Test / Enable S3" }
        val client = S3Client(cfg)
        var count = 0
        db.syncState().dirty().forEach { state ->
            val book = db.books().getById(state.bookId) ?: return@forEach
            val highlights = db.highlights().listForBook(book.id)
            val md = MarkdownSerializer.serialize(book, highlights)
            val key = MarkdownSerializer.remoteKey(book.id)
            val remote = client.head(key)
            if (remote != null && state.etag != null && remote.etag != state.etag && state.dirty) {
                // phone wins: write sibling conflict then overwrite
                val conflictKey = key.replace(".md", ".conflict-${System.currentTimeMillis()}.md")
                remote.let {
                    client.get(key)?.let { (_, bytes) ->
                        client.put(conflictKey, bytes)
                    }
                }
            }
            val put = client.put(key, md.toByteArray(Charsets.UTF_8))
            db.syncState().upsert(
                SyncStateEntity(
                    bookId = book.id,
                    remoteKey = key,
                    etag = put.etag,
                    lastSyncedAt = System.currentTimeMillis(),
                    dirty = false,
                ),
            )
            count++
        }
        count
    }

    fun testConnection(): Result<String> = runCatching {
        val cfg = settings.s3ConfigOrNull() ?: error("Заполните endpoint / bucket / keys")
        val client = S3Client(cfg)
        val token = UUID.randomUUID().toString().take(8)
        val key = client.putProbe(token)
        settings.markS3Verified(fingerprint = "${cfg.endpoint}|${cfg.bucket}|${cfg.prefix}")
        "OK: $key"
    }
}
