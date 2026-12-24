package app.books

import app.books.audio.PlayerTimeFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerTimeFormatTest {
    @Test
    fun longDurationUsesDaysHoursMinutesNotRawMinutes() {
        val threeHours = 3 * 60 * 60 * 1000L
        assertThat(PlayerTimeFormat.duration(threeHours)).isEqualTo("3 ч")
        assertThat(PlayerTimeFormat.duration(threeHours)).doesNotContain("180")

        val dayAndBit = ((1 * 24 + 2) * 60 + 15) * 60 * 1000L
        assertThat(PlayerTimeFormat.duration(dayAndBit)).isEqualTo("1 д 2 ч 15 мин")
    }

    @Test
    fun elapsedKeepsSecondsOnLongPositions() {
        val pos = ((1 * 60 + 23) * 60 + 8) * 1000L
        assertThat(PlayerTimeFormat.elapsed(pos)).isEqualTo("1 ч 23 мин 8 с")
    }

    @Test
    fun shortDurationKeepsSeconds() {
        assertThat(PlayerTimeFormat.duration(12 * 60 * 1000L + 5_000L)).isEqualTo("12 мин 5 с")
        assertThat(PlayerTimeFormat.elapsed(45_000L)).isEqualTo("45 с")
    }

    @Test
    fun zeroAndUnset() {
        assertThat(PlayerTimeFormat.elapsed(0L)).isEqualTo("0 с")
        assertThat(PlayerTimeFormat.duration(0L)).isEqualTo("0 мин")
        assertThat(PlayerTimeFormat.duration(androidx.media3.common.C.TIME_UNSET)).isEqualTo("0 мин")
    }
}
