package app.books

import app.books.reader.ReaderLinkResolver
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ReaderLinkResolverTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun sameDocumentFragment() {
        val dir = tmp.newFolder("pkg")
        val target = ReaderLinkResolver.resolve("#n_1", 3, dir, 12)
        assertThat(target).isNotNull()
        assertThat(target!!.spineIndex).isEqualTo(3)
        assertThat(target.fragment).isEqualTo("n_1")
    }

    @Test
    fun spinePathWithFragment() {
        val dir = tmp.newFolder("pkg")
        val target = ReaderLinkResolver.resolve(
            "../spine/0011.html#n_1",
            currentSpineIndex = 1,
            packageDir = dir,
            spineSize = 12,
        )
        assertThat(target!!.spineIndex).isEqualTo(11)
        assertThat(target.fragment).isEqualTo("n_1")
    }

    @Test
    fun fileUrlSpinePath() {
        val dir = tmp.newFolder("pkg")
        val url = "file:///data/user/0/app.books/files/books/b_x/package/spine/0005.html#back_n_2"
        val target = ReaderLinkResolver.resolve(url, 0, dir, 12)
        assertThat(target!!.spineIndex).isEqualTo(5)
        assertThat(target.fragment).isEqualTo("back_n_2")
    }

    @Test
    fun legacyAssetHrefFindsFragmentInSpine() {
        val dir = tmp.newFolder("pkg")
        File(dir, "spine").mkdirs()
        File(dir, "spine/0001.html").writeText("<p>chapter <a id=\"back_n_1\">1</a></p>")
        File(dir, "spine/0011.html").writeText("<p id=\"n_1\">Note one</p><p id=\"n_2\">Note two</p>")
        val target = ReaderLinkResolver.resolve(
            "../assets/contentnotes0.html#n_1",
            currentSpineIndex = 1,
            packageDir = dir,
            spineSize = 12,
        )
        assertThat(target!!.spineIndex).isEqualTo(11)
        assertThat(target.fragment).isEqualTo("n_1")
    }

    @Test
    fun ignoresExternalHttp() {
        val dir = tmp.newFolder("pkg")
        assertThat(
            ReaderLinkResolver.resolve("https://example.com/x", 0, dir, 3),
        ).isNull()
    }

    @Test
    fun spineIndexFromPath() {
        assertThat(ReaderLinkResolver.spineIndexFromPath("../spine/0007.html")).isEqualTo(7)
        assertThat(ReaderLinkResolver.spineIndexFromPath("spine/0000.html")).isEqualTo(0)
        assertThat(ReaderLinkResolver.spineIndexFromPath("../assets/contentnotes0.html")).isNull()
    }

    @Test
    fun clampsOutOfRangeSpineIndex() {
        val dir = tmp.newFolder("pkg")
        val target = ReaderLinkResolver.resolve(
            "../spine/0099.html#n_9",
            currentSpineIndex = 1,
            packageDir = dir,
            spineSize = 12,
        )
        assertThat(target!!.spineIndex).isEqualTo(11)
        assertThat(target.fragment).isEqualTo("n_9")
    }

    @Test
    fun legacyBacklinkFindsChapterFragment() {
        val dir = tmp.newFolder("pkg")
        File(dir, "spine").mkdirs()
        File(dir, "spine/0001.html").writeText("<p>chapter <a id=\"back_n_1\">1</a></p>")
        File(dir, "spine/0011.html").writeText("<p id=\"n_1\">Note one</p>")
        val target = ReaderLinkResolver.resolve(
            "../assets/content0.html#back_n_1",
            currentSpineIndex = 11,
            packageDir = dir,
            spineSize = 12,
        )
        assertThat(target!!.spineIndex).isEqualTo(1)
        assertThat(target.fragment).isEqualTo("back_n_1")
    }
}
