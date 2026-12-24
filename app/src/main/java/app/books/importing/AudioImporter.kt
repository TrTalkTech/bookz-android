package app.books.importing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import app.books.data.BookFormat
import app.books.data.BookLabels
import java.io.ByteArrayOutputStream
import java.io.File

object AudioImporter {
    private val audioExt = setOf("m4b", "m4a", "mp3", "aac", "wav", "ogg", "opus", "flac")

    fun isAudioName(displayName: String): Boolean {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        return ext in audioExt
    }

    fun import(
        bytes: ByteArray,
        displayName: String,
        packageDir: File,
    ): Pair<BookPackageMeta, ByteArray?> {
        require(bytes.isNotEmpty()) { "Пустой аудиофайл" }
        File(packageDir, "assets").mkdirs()
        val ext = displayName.substringAfterLast('.', "m4b").lowercase().ifBlank { "m4b" }
        val audio = File(packageDir, "assets/audio.$ext")
        audio.writeBytes(bytes)

        val tags = readTags(audio)
        val title = tags.title?.takeIf { it.isNotBlank() }
            ?: BookLabels.humanizeTitle(displayName.substringBeforeLast('.').ifBlank { displayName })
        val authors = listOfNotNull(tags.artist?.takeIf { it.isNotBlank() })

        File(packageDir, "spine").mkdirs()
        File(packageDir, "spine/0000.html").writeText(
            """<!DOCTYPE html><html><head><meta charset="utf-8"/><title>${HtmlSanitize.escape(title)}</title></head>
            <body><p>Аудиокнига — откройте плеер.</p></body></html>""",
            Charsets.UTF_8,
        )
        val meta = BookPackageMeta(
            title = title,
            authors = authors,
            format = BookFormat.AUDIO,
            spine = listOf("audio/0"),
            toc = listOf(TocEntry("Аудио", 0)),
        )
        // Prefer embedded art (M4B/M4A/MP3/…); otherwise paint a title tile (WAV smoke fixtures).
        val cover = tags.artwork ?: generateTitleCover(title)
        return meta to cover
    }

    fun resolveAudioFile(packagePath: String): File? {
        val dir = File(packagePath, "assets")
        if (!dir.isDirectory) return null
        return dir.listFiles()?.firstOrNull { f ->
            val n = f.name.lowercase()
            n.startsWith("audio.") && f.isFile && f.length() > 0
        }
    }

    /** Embedded picture + tags via MediaMetadataRetriever (no-op on JVM unit tests). */
    fun readTags(audioFile: File): AudioTags {
        if (!audioFile.isFile || audioFile.length() == 0L) return AudioTags()
        return runCatching {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(audioFile.absolutePath)
                AudioTags(
                    title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                    artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR),
                    artwork = mmr.embeddedPicture?.takeIf { it.isNotEmpty() },
                )
            } finally {
                runCatching { mmr.release() }
            }
        }.getOrElse { AudioTags() }
    }

    /** Square JPEG cover generated from title (fallback when file has no embedded art). */
    fun generateTitleCover(title: String, size: Int = 512): ByteArray? = runCatching {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val hue = (title.hashCode().toLong() and 0x7fffffffL) % 360L
        val bg = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.42f, 0.78f))
        val fg = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.15f, 0.98f))
        canvas.drawColor(bg)

        val label = title.trim().ifBlank { "А" }
        val words = label.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val initials = when {
            words.size >= 2 -> words.take(2).joinToString("") { it.first().uppercaseChar().toString() }
            else -> label.take(2).uppercase()
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = size * 0.34f
        }
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(initials, size / 2f, y, paint)

        // subtle bottom title line
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textAlign = Paint.Align.CENTER
            textSize = size * 0.055f
        }
        val short = if (label.length > 28) label.take(27) + "…" else label
        canvas.drawText(short, size / 2f, size * 0.88f, sub)

        ByteArrayOutputStream().use { bos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, bos)
            bos.toByteArray()
        }.also { bitmap.recycle() }
    }.getOrNull()

    data class AudioTags(
        val title: String? = null,
        val artist: String? = null,
        val artwork: ByteArray? = null,
    )
}
