package app.books.asr

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads and caches ASR packs under filesDir/asr-packs/{packId}/.
 */
class AsrPackManager(
    context: Context,
    private val http: OkHttpClient = defaultClient(),
) {
    private val packsRoot = File(context.filesDir, "asr-packs").also { it.mkdirs() }

    fun packDir(spec: AsrPackSpec): File = File(packsRoot, spec.id)

    fun isInstalled(spec: AsrPackSpec): Boolean {
        val dir = packDir(spec)
        if (!dir.isDirectory) return false
        return spec.files.all { File(dir, it.localName).isFile && File(dir, it.localName).length() > 0 }
    }

    fun installedPath(spec: AsrPackSpec): File? =
        packDir(spec).takeIf { isInstalled(spec) }

    /**
     * Ensures [spec] is on disk. Copies from [seedDir] when present (host/adb pre-seed),
     * otherwise downloads from HuggingFace.
     */
    suspend fun ensureInstalled(
        spec: AsrPackSpec,
        seedDir: File? = null,
        onProgress: ((String) -> Unit)? = null,
        onBytes: ((AsrPackByteProgress) -> Unit)? = null,
    ): File = withContext(Dispatchers.IO) {
        val dest = packDir(spec)
        if (isInstalled(spec)) return@withContext dest

        dest.mkdirs()
        val seed = seedDir?.takeIf { it.isDirectory }
        spec.files.forEachIndexed { index, file ->
            val out = File(dest, file.localName)
            if (out.isFile && out.length() > 0) return@forEachIndexed
            val seeded = seed?.let { File(it, file.localName).takeIf { s -> s.isFile } }
                ?: seed?.let { File(it, file.remoteName).takeIf { s -> s.isFile } }
            if (seeded != null) {
                onProgress?.invoke("seed ${file.localName}")
                seeded.copyTo(out, overwrite = true)
                onBytes?.invoke(
                    AsrPackByteProgress(
                        packId = spec.id,
                        fileName = file.localName,
                        fileIndex = index + 1,
                        fileCount = spec.files.size,
                        bytesCopied = out.length(),
                        bytesTotal = out.length(),
                    ),
                )
                return@forEachIndexed
            }
            onProgress?.invoke("download ${file.remoteName}")
            downloadHf(spec, file, index, out, onBytes)
        }
        if (!isInstalled(spec)) {
            throw IOException("Pack incomplete: ${spec.id}")
        }
        dest
    }

    fun deletePack(spec: AsrPackSpec): Boolean {
        val dir = packDir(spec)
        return if (dir.exists()) dir.deleteRecursively() else true
    }

    fun deleteUnused(keep: Set<String>) {
        packsRoot.listFiles()?.forEach { child ->
            if (child.isDirectory && child.name !in keep) {
                child.deleteRecursively()
            }
        }
    }

    private fun downloadHf(
        spec: AsrPackSpec,
        file: AsrPackFile,
        fileIndex: Int,
        dest: File,
        onBytes: ((AsrPackByteProgress) -> Unit)?,
    ) {
        val url = "https://huggingface.co/${spec.hfRepo}/resolve/main/${file.remoteName}"
        val tmp = File(dest.absolutePath + ".part")
        val req = Request.Builder().url(url).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code} for $url")
            }
            val body = resp.body ?: throw IOException("Empty body for $url")
            val total = body.contentLength()
            tmp.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    var copied = 0L
                    onBytes?.invoke(
                        AsrPackByteProgress(
                            packId = spec.id,
                            fileName = file.remoteName,
                            fileIndex = fileIndex + 1,
                            fileCount = spec.files.size,
                            bytesCopied = 0L,
                            bytesTotal = total,
                        ),
                    )
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        copied += n
                        onBytes?.invoke(
                            AsrPackByteProgress(
                                packId = spec.id,
                                fileName = file.remoteName,
                                fileIndex = fileIndex + 1,
                                fileCount = spec.files.size,
                                bytesCopied = copied,
                                bytesTotal = total,
                            ),
                        )
                    }
                }
            }
        }
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.MINUTES)
                .writeTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
    }
}

/** Byte-level download progress for one pack file. [bytesTotal] is -1 when unknown. */
data class AsrPackByteProgress(
    val packId: String,
    val fileName: String,
    val fileIndex: Int,
    val fileCount: Int,
    val bytesCopied: Long,
    val bytesTotal: Long,
)
