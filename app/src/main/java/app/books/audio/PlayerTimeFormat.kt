package app.books.audio

import androidx.media3.common.C
import java.util.concurrent.TimeUnit

/**
 * Player clock labels. Long audiobook times read as days / hours / minutes
 * instead of a raw minute count (`180:00`). Seconds stay on the live elapsed
 * position, which the seek slider already tracks to the second.
 */
object PlayerTimeFormat {
    fun format(ms: Long, includeSeconds: Boolean): String {
        if (ms <= 0L || ms == C.TIME_UNSET) {
            return if (includeSeconds) "0 с" else "0 мин"
        }
        val totalSec = TimeUnit.MILLISECONDS.toSeconds(ms)
        val days = totalSec / 86_400
        val hours = (totalSec % 86_400) / 3_600
        val minutes = (totalSec % 3_600) / 60
        val seconds = totalSec % 60
        val parts = ArrayList<String>(4)
        if (days > 0) parts += "$days д"
        if (hours > 0) parts += "$hours ч"
        if (minutes > 0) parts += "$minutes мин"
        if (includeSeconds) {
            if (seconds > 0 || parts.isEmpty()) parts += "$seconds с"
        } else if (parts.isEmpty()) {
            parts += "0 мин"
        }
        return parts.joinToString(" ")
    }

    /** Live elapsed / bookmark position: keep seconds. */
    fun elapsed(ms: Long): String = format(ms, includeSeconds = true)

    /**
     * Total (and remaining/chapter if shown). Seconds only when the book is
     * shorter than one hour.
     */
    fun duration(ms: Long): String {
        if (ms <= 0L || ms == C.TIME_UNSET) return "0 мин"
        val underHour = ms < TimeUnit.HOURS.toMillis(1)
        return format(ms, includeSeconds = underHour)
    }
}
