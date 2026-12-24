package app.books.sync

import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.net.URI
import java.time.Instant
import java.util.concurrent.TimeUnit

data class S3Config(
    val endpoint: String,
    val bucket: String,
    val prefix: String = "Books/Highlights/",
    val accessKey: String,
    val secretKey: String,
    val region: String = "us-east-1",
    val pathStyle: Boolean = true,
)

data class RemoteObject(
    val key: String,
    val etag: String,
    val size: Long = 0,
)

class S3Client(
    private val config: S3Config,
    private val http: OkHttpClient = defaultHttp(),
    private val clock: () -> Instant = { Instant.now() },
) {
    fun put(key: String, bytes: ByteArray, contentType: String = "text/markdown; charset=utf-8"): RemoteObject {
        val response = execute("PUT", key, emptyMap(), bytes, mapOf("content-type" to contentType))
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) error(s3Error("Запись $key", response.code, body))
        val etag = stripEtag(response.header("ETag")).ifBlank { S3Signer.sha256Hex(bytes) }
        return RemoteObject(key, etag, bytes.size.toLong())
    }

    fun head(key: String): RemoteObject? {
        val response = execute("HEAD", key, emptyMap(), ByteArray(0), emptyMap())
        response.close()
        if (response.code == 404) return null
        if (!response.isSuccessful) error(s3Error("Проверка $key", response.code, ""))
        return RemoteObject(key, stripEtag(response.header("ETag")), response.header("Content-Length")?.toLongOrNull() ?: 0)
    }

    fun get(key: String): Pair<RemoteObject, ByteArray>? {
        val response = execute("GET", key, emptyMap(), ByteArray(0), emptyMap())
        if (response.code == 404) {
            response.close()
            return null
        }
        val bytes = response.body?.bytes() ?: ByteArray(0)
        if (!response.isSuccessful) error(s3Error("Чтение $key", response.code, bytes.decodeToString().take(200)))
        return RemoteObject(key, stripEtag(response.header("ETag")), bytes.size.toLong()) to bytes
    }

    fun putProbe(token: String): String {
        val key = normalizePrefix(config.prefix) + ".books/probe-$token.txt"
        put(key, "books-probe\n".toByteArray(), "text/plain")
        return key
    }

    private fun execute(
        method: String,
        key: String,
        query: Map<String, String>,
        payload: ByteArray,
        extraHeaders: Map<String, String>,
    ): Response {
        val target = targetUrl(key, query)
        val headers = mutableMapOf("host" to hostHeader(target))
        extraHeaders.forEach { (n, v) -> headers[n.lowercase()] = v }
        val signed = S3Signer.sign(
            method, canonicalUri(target), query, headers, payload,
            config.region, config.accessKey, config.secretKey, clock(),
        )
        val builder = Request.Builder().url(target)
            .header("Authorization", signed.authorization)
            .header("x-amz-date", signed.amzDate)
            .header("x-amz-content-sha256", signed.payloadHash)
        extraHeaders.forEach { (n, v) -> builder.header(n, v) }
        val body = if (method == "GET" || method == "HEAD" || method == "DELETE") null
        else payload.toRequestBody((extraHeaders["content-type"] ?: "application/octet-stream").toMediaType())
        builder.method(method, body)
        return http.newCall(builder.build()).execute()
    }

    private fun targetUrl(key: String, query: Map<String, String>): HttpUrl {
        val endpoint = parseEndpoint(config.endpoint)
        val builder = HttpUrl.Builder()
            .scheme(endpoint.scheme)
            .host(if (config.pathStyle) endpoint.host else "${config.bucket}.${endpoint.host}")
        if (endpoint.port != null) builder.port(endpoint.port)
        val segments = buildList {
            if (config.pathStyle) add(config.bucket)
            if (key.isNotEmpty()) addAll(key.split('/').filter { it.isNotEmpty() })
        }
        val path = if (segments.isEmpty()) "/" else "/" + segments.joinToString("/") {
            S3Signer.uriEncode(it, encodeSlash = true)
        }
        builder.encodedPath(path)
        val canonicalQuery = query.entries.sortedBy { it.key }.joinToString("&") { (n, v) ->
            "${S3Signer.uriEncode(n, true)}=${S3Signer.uriEncode(v, true)}"
        }
        if (canonicalQuery.isNotEmpty()) builder.encodedQuery(canonicalQuery)
        return builder.build()
    }

    private fun canonicalUri(url: HttpUrl): String = url.encodedPath.ifBlank { "/" }.let {
        if (it.startsWith("/")) it else "/$it"
    }

    private fun hostHeader(url: HttpUrl): String {
        val defaultPort = if (url.scheme == "https") 443 else 80
        return if (url.port == defaultPort) url.host else "${url.host}:${url.port}"
    }

    companion object {
        fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        data class Endpoint(val scheme: String, val host: String, val port: Int?)

        fun parseEndpoint(raw: String): Endpoint {
            val trimmed = raw.trim()
            require(trimmed.isNotBlank()) { "Адрес S3 пустой" }
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            val uri = URI(withScheme)
            val host = uri.host ?: error("Не удалось разобрать адрес S3")
            return Endpoint((uri.scheme ?: "https").lowercase(), host, if (uri.port > 0) uri.port else null)
        }

        fun normalizePrefix(prefix: String): String {
            val p = prefix.trim().trim('/')
            return if (p.isEmpty()) "" else "$p/"
        }

        fun stripEtag(raw: String?): String {
            var value = raw.orEmpty().trim()
            if (value.startsWith("W/", true)) value = value.substring(2).trim()
            return value.trim().trim('"')
        }

        fun s3Error(action: String, code: Int, body: String): String {
            val snippet = body.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().take(180)
            return if (snippet.isBlank()) "$action: HTTP $code" else "$action: HTTP $code, $snippet"
        }
    }
}
