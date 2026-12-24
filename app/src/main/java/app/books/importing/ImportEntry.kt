package app.books.importing

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Parcelable

/**
 * Extracts book/audiobook content URIs from system Share / VIEW intents
 * (ACTION_VIEW, ACTION_SEND, ACTION_SEND_MULTIPLE).
 */
object ImportEntry {

    fun urisFrom(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        val strings = uriStringsFrom(
            action = intent.action,
            viewData = intent.data?.toString(),
            sendStream = streamExtra(intent)?.toString(),
            sendMultiple = streamListExtra(intent).map { it.toString() },
        )
        return strings.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
    }

    /**
     * Pure action → URI-string core (JVM-unit friendly; no Intent stubs required).
     */
    fun uriStringsFrom(
        action: String?,
        viewData: String? = null,
        sendStream: String? = null,
        sendMultiple: List<String> = emptyList(),
    ): List<String> {
        val raw = when (action) {
            Intent.ACTION_VIEW -> listOfNotNull(viewData?.trim()?.takeIf { it.isNotEmpty() })
            Intent.ACTION_SEND -> listOfNotNull(sendStream?.trim()?.takeIf { it.isNotEmpty() })
            Intent.ACTION_SEND_MULTIPLE -> sendMultiple.mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
            else -> emptyList()
        }
        return raw.distinct()
    }

    private fun streamExtra(intent: Intent): Uri? =
        parcelableExtra(intent, Intent.EXTRA_STREAM)

    private fun streamListExtra(intent: Intent): List<Uri> {
        val list: ArrayList<out Parcelable>? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Parcelable::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }
        if (list.isNullOrEmpty()) return emptyList()
        return list.mapNotNull { it as? Uri }
    }

    private fun parcelableExtra(intent: Intent, key: String): Uri? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(key) as? Uri
        }
}
