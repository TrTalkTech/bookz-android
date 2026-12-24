package app.books

import app.books.reader.ChromeTapGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeTapGateTest {
    @Test
    fun acceptsFirstTap() {
        val gate = ChromeTapGate(minIntervalMs = 350L) { 1_000L }
        assertTrue(gate.accept(1_000L))
    }

    @Test
    fun rejectsGhostClickWithinInterval() {
        var now = 1_000L
        val gate = ChromeTapGate(minIntervalMs = 350L) { now }
        assertTrue(gate.accept())
        now = 1_200L // synthetic click ~200ms later
        assertFalse(gate.accept())
    }

    @Test
    fun acceptsSecondTapAfterInterval() {
        var now = 1_000L
        val gate = ChromeTapGate(minIntervalMs = 350L) { now }
        assertTrue(gate.accept())
        now = 1_350L
        assertTrue(gate.accept())
    }

    @Test
    fun appleBooksStyleToggleSequence() {
        // show → stay → hide on intentional second tap
        var chrome = false
        var now = 0L
        val gate = ChromeTapGate(minIntervalMs = 350L) { now }
        fun tap() {
            if (gate.accept()) chrome = !chrome
        }

        now = 10_000L
        tap()
        assertTrue(chrome)

        now = 10_150L // ghost click
        tap()
        assertTrue("chrome must stay visible after ghost click", chrome)

        now = 10_600L // real second tap
        tap()
        assertFalse(chrome)
    }
}
