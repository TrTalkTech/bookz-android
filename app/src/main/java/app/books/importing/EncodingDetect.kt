package app.books.importing

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

object EncodingDetect {
    private val candidates = listOf(
        StandardCharsets.UTF_8,
        Charset.forName("windows-1251"),
        Charset.forName("KOI8-R"),
        StandardCharsets.ISO_8859_1,
    )

    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        for (charset in candidates) {
            val text = runCatching { String(bytes, charset) }.getOrNull() ?: continue
            if (looksMoji(text)) continue
            if (charset == StandardCharsets.UTF_8 && hasInvalidUtf8(bytes)) continue
            return text
        }
        error("Не удалось определить кодировку текста")
    }

    private fun hasInvalidUtf8(bytes: ByteArray): Boolean {
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xff
            val len = when {
                b and 0x80 == 0 -> 1
                b and 0xE0 == 0xC0 -> 2
                b and 0xF0 == 0xE0 -> 3
                b and 0xF8 == 0xF0 -> 4
                else -> return true
            }
            if (i + len > bytes.size) return true
            for (j in 1 until len) {
                if (bytes[i + j].toInt() and 0xC0 != 0x80) return true
            }
            i += len
        }
        return false
    }

    private fun looksMoji(text: String): Boolean {
        val sample = text.take(4000)
        val replacement = sample.count { it == '\uFFFD' }
        if (replacement > 5) return true
        val cyr = sample.count { it in '\u0400'..'\u04FF' }
        val latin = sample.count { it in 'A'..'Z' || it in 'a'..'z' }
        // windows-1251 misread as latin1 often has many high-bit chars without cyrillic
        val high = sample.count { it.code in 0x80..0xFF }
        return cyr == 0 && high > sample.length / 8 && latin < high
    }
}
