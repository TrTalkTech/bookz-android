package app.books.asr

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal PCM WAV reader/writer (16-bit mono or stereo → float mono). */
object WavPcm {
    data class Pcm(
        val samples: FloatArray,
        val sampleRate: Int,
    )

    fun readFile(file: File): Pcm {
        RandomAccessFile(file, "r").use { raf ->
            val riff = ByteArray(4).also { raf.readFully(it) }
            require(String(riff) == "RIFF") { "Not RIFF: ${file.name}" }
            raf.skipBytes(4)
            val wave = ByteArray(4).also { raf.readFully(it) }
            require(String(wave) == "WAVE") { "Not WAVE: ${file.name}" }

            var audioFormat = 1
            var channels = 1
            var sampleRate = 16000
            var bitsPerSample = 16
            var dataOffset = -1L
            var dataSize = 0

            while (raf.filePointer < raf.length()) {
                val chunkId = ByteArray(4).also { raf.readFully(it) }
                val chunkSizeBuf = ByteArray(4).also { raf.readFully(it) }
                val chunkSize = ByteBuffer.wrap(chunkSizeBuf).order(ByteOrder.LITTLE_ENDIAN).int
                val id = String(chunkId)
                when (id) {
                    "fmt " -> {
                        val fmt = ByteArray(chunkSize).also { raf.readFully(it) }
                        val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        audioFormat = bb.short.toInt() and 0xffff
                        channels = bb.short.toInt() and 0xffff
                        sampleRate = bb.int
                        bb.int // byte rate
                        bb.short // block align
                        bitsPerSample = bb.short.toInt() and 0xffff
                    }
                    "data" -> {
                        dataOffset = raf.filePointer
                        dataSize = chunkSize
                        raf.skipBytes(chunkSize)
                    }
                    else -> raf.skipBytes(chunkSize)
                }
                // chunks are word-aligned
                if (chunkSize % 2 == 1) raf.skipBytes(1)
            }

            require(dataOffset >= 0) { "No data chunk in ${file.name}" }
            require(audioFormat == 1) { "Only PCM WAV supported (fmt=$audioFormat)" }
            require(bitsPerSample == 16) { "Only 16-bit PCM supported" }

            raf.seek(dataOffset)
            val bytes = ByteArray(dataSize)
            raf.readFully(bytes)
            val shorts = ShortArray(dataSize / 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)

            val frames = shorts.size / channels
            val samples = FloatArray(frames)
            for (i in 0 until frames) {
                var sum = 0f
                for (c in 0 until channels) {
                    sum += shorts[i * channels + c] / 32768f
                }
                samples[i] = sum / channels
            }
            return Pcm(samples, sampleRate)
        }
    }

    /** Resample with linear interpolation to [targetRate]. */
    fun resample(pcm: Pcm, targetRate: Int): Pcm {
        if (pcm.sampleRate == targetRate) return pcm
        val ratio = pcm.sampleRate.toDouble() / targetRate
        val outLen = (pcm.samples.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val src = i * ratio
            val i0 = src.toInt().coerceIn(0, pcm.samples.lastIndex)
            val i1 = (i0 + 1).coerceAtMost(pcm.samples.lastIndex)
            val frac = (src - i0).toFloat()
            out[i] = pcm.samples[i0] * (1f - frac) + pcm.samples[i1] * frac
        }
        return Pcm(out, targetRate)
    }

    fun writeMono16(file: File, samples: FloatArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1)
        header.putShort(1)
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(dataSize)
        file.outputStream().use { out ->
            out.write(header.array())
            val buf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                val v = (s.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                buf.putShort(v)
            }
            out.write(buf.array())
        }
    }
}
