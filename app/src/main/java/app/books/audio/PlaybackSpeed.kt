package app.books.audio

/**
 * Audiobook playback rates. Media3 [androidx.media3.common.Player.setPlaybackSpeed]
 * changes tempo and keeps pitch at 1.0.
 */
object PlaybackSpeed {
    val OPTIONS: List<Float> = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
    const val DEFAULT: Float = 1f

    fun sanitize(value: Float): Float {
        if (!value.isFinite() || value <= 0f) return DEFAULT
        return OPTIONS.minBy { kotlin.math.abs(it - value) }
    }

    fun label(speed: Float): String {
        val s = sanitize(speed)
        val body = when (s) {
            0.75f -> "0,75"
            1f -> "1"
            1.25f -> "1,25"
            1.5f -> "1,5"
            2f -> "2"
            else -> s.toString().replace('.', ',')
        }
        return "$body×"
    }

    fun next(current: Float): Float {
        val s = sanitize(current)
        val i = OPTIONS.indexOf(s).let { if (it < 0) OPTIONS.indexOf(DEFAULT) else it }
        return OPTIONS[(i + 1) % OPTIONS.size]
    }
}
