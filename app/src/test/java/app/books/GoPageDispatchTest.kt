package app.books

import app.books.reader.GoPageDispatch
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GoPageDispatchTest {
    @Test
    fun firstTokenAppliesWhenIndexPresent() {
        assertThat(GoPageDispatch.shouldApply(pendingIndex = 7, lastAppliedToken = null, token = 1))
            .isTrue()
        assertThat(GoPageDispatch.shouldApply(pendingIndex = 0, lastAppliedToken = null, token = 0))
            .isTrue()
    }

    @Test
    fun sameTokenDoesNotReFire() {
        assertThat(GoPageDispatch.shouldApply(pendingIndex = 7, lastAppliedToken = 3, token = 3))
            .isFalse()
    }

    @Test
    fun tokenBumpReappliesEvenSamePage() {
        // Scrubber can seek back to the same index after swipe; token must force goPage.
        assertThat(GoPageDispatch.shouldApply(pendingIndex = 7, lastAppliedToken = 3, token = 4))
            .isTrue()
    }

    @Test
    fun nullPendingNeverApplies() {
        assertThat(GoPageDispatch.shouldApply(pendingIndex = null, lastAppliedToken = null, token = 1))
            .isFalse()
        assertThat(GoPageDispatch.shouldApply(pendingIndex = null, lastAppliedToken = 2, token = 3))
            .isFalse()
    }

    @Test
    fun clampRejectsNegative() {
        assertThat(GoPageDispatch.clampPageIndex(-3)).isEqualTo(0)
        assertThat(GoPageDispatch.clampPageIndex(12)).isEqualTo(12)
    }

    @Test
    fun fromScrubberMatchesPaginationClamp() {
        assertThat(GoPageDispatch.fromScrubber(13.6f, 28)).isEqualTo(14)
        assertThat(GoPageDispatch.fromScrubber(99f, 28)).isEqualTo(27)
        assertThat(GoPageDispatch.fromScrubber(-1f, 28)).isEqualTo(0)
    }
}
