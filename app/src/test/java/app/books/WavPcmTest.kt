package app.books

import app.books.asr.WavPcm
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.sin

class WavPcmTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun roundTripMono16() {
        val rate = 16_000
        val samples = FloatArray(rate) { i ->
            (0.2f * sin(2.0 * Math.PI * 440.0 * i / rate)).toFloat()
        }
        val file = tmp.newFile("tone.wav")
        WavPcm.writeMono16(file, samples, rate)
        val read = WavPcm.readFile(file)
        assertThat(read.sampleRate).isEqualTo(rate)
        assertThat(read.samples).hasLength(samples.size)
        assertThat(read.samples[100]).isWithin(0.02f).of(samples[100])
    }

    @Test
    fun resampleChangesLength() {
        val pcm = WavPcm.Pcm(FloatArray(32_000) { 0.1f }, 32_000)
        val out = WavPcm.resample(pcm, 16_000)
        assertThat(out.sampleRate).isEqualTo(16_000)
        assertThat(out.samples.size).isAtLeast(15_900)
        assertThat(out.samples.size).isAtMost(16_100)
    }
}
