package app.books.asr

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * Extracts a ±windowSeconds PCM clip around [positionMs] from M4B/M4A/MP3/WAV.
 * Output is always 16 kHz mono float samples.
 */
object AudioClipExtractor {
    const val TARGET_RATE = 16_000
    const val DEFAULT_WINDOW_SECONDS = 8.0

    fun extractAround(
        mediaFile: File,
        positionMs: Long,
        windowSeconds: Double = DEFAULT_WINDOW_SECONDS,
    ): WavPcm.Pcm {
        require(mediaFile.isFile) { "Missing media: ${mediaFile.absolutePath}" }
        if (mediaFile.name.lowercase().endsWith(".wav")) {
            val full = WavPcm.readFile(mediaFile)
            val mono16 = WavPcm.resample(full, TARGET_RATE)
            return slicePcm(mono16, positionMs, windowSeconds)
        }
        return decodeWindow(mediaFile, positionMs, windowSeconds)
    }

    fun slicePcm(pcm: WavPcm.Pcm, positionMs: Long, windowSeconds: Double): WavPcm.Pcm {
        val half = (windowSeconds * pcm.sampleRate).toInt()
        val center = ((positionMs / 1000.0) * pcm.sampleRate).toInt()
        val start = max(0, center - half)
        val end = min(pcm.samples.size, center + half)
        require(end > start) { "Empty clip window" }
        return WavPcm.Pcm(pcm.samples.copyOfRange(start, end), pcm.sampleRate)
    }

    private fun decodeWindow(
        mediaFile: File,
        positionMs: Long,
        windowSeconds: Double,
    ): WavPcm.Pcm {
        val extractor = MediaExtractor()
        extractor.setDataSource(mediaFile.absolutePath)
        val track = (0 until extractor.trackCount).firstOrNull { i ->
            extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IllegalStateException("No audio track in ${mediaFile.name}")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val inputRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else {
            TARGET_RATE
        }
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else {
            1
        }

        val startUs = max(0L, (((positionMs / 1000.0) - windowSeconds) * 1_000_000.0).toLong())
        val endUs = ((positionMs / 1000.0) + windowSeconds) * 1_000_000.0
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val pcm = ArrayList<Float>(TARGET_RATE * (windowSeconds * 2).toInt() + 1024)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false

        while (!outputDone) {
            if (!inputDone) {
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val buf = codec.getInputBuffer(inIndex)!!
                    val sampleSize = extractor.readSampleData(buf, 0)
                    val pts = extractor.sampleTime
                    if (sampleSize < 0 || pts > endUs) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                        extractor.advance()
                    }
                }
            }

            val outIndex = codec.dequeueOutputBuffer(info, 10_000)
            when {
                outIndex >= 0 -> {
                    if (info.size > 0 && info.presentationTimeUs >= startUs) {
                        val outBuf = codec.getOutputBuffer(outIndex)!!
                        appendPcm16(outBuf, info.offset, info.size, channels, pcm)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }
        }

        codec.stop()
        codec.release()
        extractor.release()

        val samples = pcm.toFloatArray()
        return WavPcm.resample(WavPcm.Pcm(samples, inputRate), TARGET_RATE)
    }

    private fun appendPcm16(
        buf: ByteBuffer,
        offset: Int,
        size: Int,
        channels: Int,
        out: MutableList<Float>,
    ) {
        buf.order(ByteOrder.LITTLE_ENDIAN)
        buf.position(offset)
        val shorts = ShortArray(size / 2)
        buf.asShortBuffer().get(shorts)
        var i = 0
        while (i + channels <= shorts.size) {
            var sum = 0f
            for (c in 0 until channels) {
                sum += shorts[i + c] / 32768f
            }
            out.add(sum / channels)
            i += channels
        }
    }
}
