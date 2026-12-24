package app.books

import app.books.audio.PlaybackSpeed
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackSpeedTest {
    @Test
    fun offersSlowerAndFasterThanNormal() {
        assertThat(PlaybackSpeed.OPTIONS).containsExactly(0.75f, 1f, 1.25f, 1.5f, 2f).inOrder()
    }

    @Test
    fun sanitizeSnapsUnknownAndInvalidToNearestOrDefault() {
        assertThat(PlaybackSpeed.sanitize(1f)).isEqualTo(1f)
        assertThat(PlaybackSpeed.sanitize(1.5f)).isEqualTo(1.5f)
        assertThat(PlaybackSpeed.sanitize(1.4f)).isEqualTo(1.5f)
        assertThat(PlaybackSpeed.sanitize(0f)).isEqualTo(1f)
        assertThat(PlaybackSpeed.sanitize(Float.NaN)).isEqualTo(1f)
        assertThat(PlaybackSpeed.sanitize(3f)).isEqualTo(2f)
    }

    @Test
    fun labelsUseRussianDecimalComma() {
        assertThat(PlaybackSpeed.label(0.75f)).isEqualTo("0,75×")
        assertThat(PlaybackSpeed.label(1f)).isEqualTo("1×")
        assertThat(PlaybackSpeed.label(1.25f)).isEqualTo("1,25×")
        assertThat(PlaybackSpeed.label(1.5f)).isEqualTo("1,5×")
        assertThat(PlaybackSpeed.label(2f)).isEqualTo("2×")
    }

    @Test
    fun nextCyclesThroughOptions() {
        assertThat(PlaybackSpeed.next(0.75f)).isEqualTo(1f)
        assertThat(PlaybackSpeed.next(1f)).isEqualTo(1.25f)
        assertThat(PlaybackSpeed.next(2f)).isEqualTo(0.75f)
    }
}
