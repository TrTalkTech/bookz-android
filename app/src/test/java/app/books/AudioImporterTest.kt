package app.books

import app.books.data.BookFormat
import app.books.importing.AudioImporter
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioImporterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun detectsAudioExtensions() {
        assertThat(AudioImporter.isAudioName("book.m4b")).isTrue()
        assertThat(AudioImporter.isAudioName("clip.WAV")).isTrue()
        assertThat(AudioImporter.isAudioName("note.epub")).isFalse()
    }

    @Test
    fun importsBytesIntoPackage() {
        val dir = tmp.newFolder("pkg")
        val (meta, cover) = AudioImporter.import(
            bytes = ByteArray(64) { 1 },
            displayName = "Sample.m4b",
            packageDir = dir,
        )
        // JVM unit tests: MediaMetadataRetriever / Bitmap unavailable → cover stays null.
        // On-device import extracts embedded art or generates a title tile.
        assertThat(cover).isNull()
        assertThat(meta.format).isEqualTo(BookFormat.AUDIO)
        assertThat(meta.title).isEqualTo("Sample")
        assertThat(meta.spine).containsExactly("audio/0")
        val audio = AudioImporter.resolveAudioFile(dir.absolutePath)
        assertThat(audio).isNotNull()
        assertThat(audio!!.name).isEqualTo("audio.m4b")
        assertThat(audio.length()).isEqualTo(64)
    }
}
