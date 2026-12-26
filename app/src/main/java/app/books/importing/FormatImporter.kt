package app.books.importing

import app.books.data.BookFormat
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class FormatImporter {

    fun importBytes(
        bytes: ByteArray,
        displayName: String,
        workRoot: File,
    ): ImportedBook {
        require(bytes.isNotEmpty()) { "Пустой файл" }
        val format = detectFormat(bytes, displayName)
        val hash = ContentHash.sha256(bytes)
        val bookId = "b_" + hash.take(12)
        val bookDir = File(workRoot, bookId).apply { mkdirs() }
        val packageDir = File(bookDir, "package").apply {
            deleteRecursively()
            mkdirs()
            File(this, "spine").mkdirs()
            File(this, "assets").mkdirs()
        }
        val ext = when (format) {
            BookFormat.EPUB -> "epub"
            BookFormat.TXT -> "txt"
            BookFormat.HTML -> "html"
            BookFormat.FB2 -> if (displayName.endsWith(".zip", true) || isZip(bytes)) "fb2.zip" else "fb2"
            BookFormat.PDF -> "pdf"
            BookFormat.AUDIO -> displayName.substringAfterLast('.', "m4b").lowercase().ifBlank { "m4b" }
        }
        val original = File(bookDir, "original.$ext")
        original.writeBytes(bytes)
        val imported = when (format) {
            BookFormat.TXT -> importTxt(bytes, displayName, packageDir)
            BookFormat.HTML -> importHtml(bytes, displayName, packageDir)
            BookFormat.FB2 -> importFb2(bytes, displayName, packageDir)
            BookFormat.EPUB -> importEpub(bytes, displayName, packageDir)
            BookFormat.PDF -> importPdf(bytes, displayName, packageDir)
            BookFormat.AUDIO -> {
                val (meta, cover) = AudioImporter.import(bytes, displayName, packageDir)
                Parsed(meta, coverBytes = cover)
            }
        }
        val cover = imported.coverBytes?.let { coverBytes ->
            File(bookDir, "cover.jpg").also { it.writeBytes(coverBytes) }
        }
        val meta = imported.meta
        File(packageDir, "meta.json").writeText(meta.toJson(), Charsets.UTF_8)
        return ImportedBook(
            meta = meta,
            packageDir = packageDir,
            originalFile = original,
            coverFile = cover,
            contentHash = hash,
            sourceName = displayName,
        )
    }

    /** Re-extract package for an already-imported book (fixes missing assets / cover page). */
    fun repackage(originalFile: File, displayName: String, bookDir: File): ImportedBook {
        val bytes = originalFile.readBytes()
        val workRoot = bookDir.parentFile ?: error("bookDir без родителя")
        // importBytes uses hash folder name — force into existing bookDir by importing then moving
        val imported = importBytes(bytes, displayName, workRoot)
        if (imported.packageDir.parentFile?.absolutePath != bookDir.absolutePath) {
            // Should be same hash → same folder; if not, copy package into bookDir
            val targetPackage = File(bookDir, "package")
            targetPackage.deleteRecursively()
            imported.packageDir.copyRecursively(targetPackage, overwrite = true)
            imported.coverFile?.let { src ->
                val dest = File(bookDir, "cover.jpg")
                src.copyTo(dest, overwrite = true)
            }
            return imported.copy(
                packageDir = targetPackage,
                coverFile = imported.coverFile?.let { File(bookDir, "cover.jpg") },
                originalFile = File(bookDir, originalFile.name).also {
                    if (!it.exists()) originalFile.copyTo(it, overwrite = true)
                },
            )
        }
        return imported
    }

    fun detectFormat(bytes: ByteArray, displayName: String): BookFormat {
        val lower = displayName.lowercase()
        when {
            lower.endsWith(".epub") || lower.endsWith(".ibooks") -> {
                if (!isZip(bytes)) error("Повреждённый EPUB")
                return BookFormat.EPUB
            }
            lower.endsWith(".fb2") -> return BookFormat.FB2
            lower.endsWith(".fb2.zip") || (lower.endsWith(".zip") && looksLikeFb2Zip(bytes)) ->
                return BookFormat.FB2
            lower.endsWith(".txt") -> return BookFormat.TXT
            lower.endsWith(".html") || lower.endsWith(".htm") -> return BookFormat.HTML
            lower.endsWith(".pdf") -> {
                if (!looksLikePdf(bytes)) error("Повреждённый PDF")
                return BookFormat.PDF
            }
            AudioImporter.isAudioName(lower) -> return BookFormat.AUDIO
        }
        val unsupported = UNSUPPORTED_EXTENSIONS.firstOrNull { lower.endsWith(it) }
        if (unsupported != null) {
            error("Формат $unsupported не поддерживается")
        }
        return when {
            looksLikePdf(bytes) -> BookFormat.PDF
            isZip(bytes) && looksLikeEpub(bytes) -> BookFormat.EPUB
            isZip(bytes) && looksLikeFb2Zip(bytes) -> BookFormat.FB2
            looksLikeXmlFb2(bytes) -> BookFormat.FB2
            looksLikeHtml(bytes) -> BookFormat.HTML
            else -> BookFormat.TXT
        }.also { format ->
            if (isZip(bytes) && format != BookFormat.EPUB && format != BookFormat.FB2) {
                error("ZIP поддерживается только как fb2.zip")
            }
        }
    }

    private fun importPdf(bytes: ByteArray, name: String, packageDir: File): Parsed {
        val (meta, cover) = PdfImporter.import(bytes, name, packageDir)
        return Parsed(meta, coverBytes = cover)
    }

    private fun looksLikePdf(bytes: ByteArray): Boolean = PdfImporter.looksLikePdf(bytes)

    private data class Parsed(
        val meta: BookPackageMeta,
        val coverBytes: ByteArray? = null,
    )

    private fun importTxt(bytes: ByteArray, name: String, packageDir: File): Parsed {
        val text = EncodingDetect.decode(bytes)
        val title = name.substringBeforeLast('.').ifBlank { "Текст" }
        val html = HtmlSanitize.wrapDocument(HtmlSanitize.plainToParagraphs(text), title)
        File(packageDir, "spine/0000.html").writeText(html, Charsets.UTF_8)
        return Parsed(
            BookPackageMeta(
                title = title,
                authors = emptyList(),
                format = BookFormat.TXT,
                spine = listOf("spine/0000.html"),
                toc = listOf(TocEntry(title, 0)),
            ),
        )
    }

    private fun importHtml(bytes: ByteArray, name: String, packageDir: File): Parsed {
        val text = EncodingDetect.decode(bytes)
        val sanitized = HtmlSanitize.stripScriptsAndRemote(text)
        val title = Regex("(?is)<title[^>]*>(.*?)</title>").find(sanitized)
            ?.groupValues?.get(1)?.trim()?.ifBlank { null }
            ?: name.substringBeforeLast('.').ifBlank { "HTML" }
        val body = Regex("(?is)<body[^>]*>(.*?)</body>").find(sanitized)?.groupValues?.get(1)
            ?: sanitized
        val html = HtmlSanitize.wrapDocument(body, title)
        File(packageDir, "spine/0000.html").writeText(html, Charsets.UTF_8)
        return Parsed(
            BookPackageMeta(
                title = title.replace(Regex("<[^>]+>"), ""),
                authors = emptyList(),
                format = BookFormat.HTML,
                spine = listOf("spine/0000.html"),
                toc = listOf(TocEntry(title, 0)),
            ),
        )
    }

    private fun importFb2(bytes: ByteArray, name: String, packageDir: File): Parsed {
        val xmlBytes = if (isZip(bytes)) extractSingleFb2FromZip(bytes) else bytes
        val decoded = EncodingDetect.decode(xmlBytes)
        val assetsDir = File(packageDir, "assets").apply { mkdirs() }
        // Calibre PDF→FB2 files keep hundreds of base64 images in <binary> blocks.
        // Holding those payloads in the working XML makes regex scans fail and can
        // push a 20 MB string into WebView, which the emulator kills for memory.
        val (xml, imageAssets) = extractFb2Binaries(decoded, assetsDir)
        val title = Regex("(?is)<book-title[^>]*>(.*?)</book-title>").find(xml)
            ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()
            ?.ifBlank { null }
            ?: name.substringBeforeLast('.').substringBeforeLast('.').ifBlank { "FB2" }
        val authors = Regex("(?is)<author>(.*?)</author>").findAll(xml).mapNotNull { match ->
            val chunk = match.groupValues[1]
            val first = Regex("(?is)<first-name[^>]*>(.*?)</first-name>").find(chunk)
                ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty()
            val last = Regex("(?is)<last-name[^>]*>(.*?)</last-name>").find(chunk)
                ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty()
            listOf(first, last).filter { it.isNotBlank() }.joinToString(" ").ifBlank { null }
        }.toList()

        val coverId = Regex("""(?is)<coverpage>.*?<image[^>]+(?:l:href|href)\s*=\s*"#?([^"]+)"""")
            .find(xml)?.groupValues?.get(1)
        val coverBytes = coverId?.let { id ->
            imageAssets[id]?.let { asset -> File(assetsDir, asset).takeIf { it.exists() }?.readBytes() }
        }

        val body = extractFb2Body(xml)
        val sections = topLevelFb2Sections(body)
        val chapterHtml = if (sections.isEmpty()) {
            listOf(title to extractFb2BodyHtml(body, imageAssets))
        } else {
            sections.mapIndexed { index, sectionXml ->
                val secTitle = Regex("(?is)<title[^>]*>(.*?)</title>").find(sectionXml)
                    ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()
                    ?.ifBlank { null }
                    ?: "Глава ${index + 1}"
                secTitle to extractFb2BodyHtml(sectionXml, imageAssets)
            }
        }

        val spine = mutableListOf<String>()
        val toc = mutableListOf<TocEntry>()
        var index = 0
        if (coverBytes != null) {
            val assetName = "cover.jpg"
            File(packageDir, "assets/$assetName").writeBytes(coverBytes)
            val coverHtml = coverPageHtml(title, "../assets/$assetName")
            val rel = "spine/%04d.html".format(index++)
            File(packageDir, rel).writeText(coverHtml, Charsets.UTF_8)
            spine += rel
            toc += TocEntry("Обложка", 0)
        }
        chapterHtml.forEach { (secTitle, bodyHtml) ->
            val spineIndex = index
            val rel = "spine/%04d.html".format(index++)
            File(packageDir, rel).writeText(
                HtmlSanitize.wrapDocument(bodyHtml.ifBlank { "<p></p>" }, secTitle),
                Charsets.UTF_8,
            )
            spine += rel
            toc += TocEntry(secTitle, spineIndex)
        }
        return Parsed(
            BookPackageMeta(
                title = title,
                authors = authors,
                format = BookFormat.FB2,
                spine = spine,
                toc = toc,
            ),
            coverBytes = coverBytes,
        )
    }

    private fun extractFb2Binaries(xml: String, assetsDir: File): Pair<String, Map<String, String>> {
        val assets = linkedMapOf<String, String>()
        val out = StringBuilder(xml.length.coerceAtMost(1_000_000))
        var i = 0
        while (i < xml.length) {
            val start = xml.indexOf("<binary", i, ignoreCase = true)
            if (start < 0) {
                out.append(xml, i, xml.length)
                break
            }
            out.append(xml, i, start)
            val tagEnd = xml.indexOf('>', start)
            val close = if (tagEnd >= 0) xml.indexOf("</binary>", tagEnd, ignoreCase = true) else -1
            if (tagEnd < 0 || close < 0) {
                out.append(xml, start, xml.length)
                break
            }
            val tag = xml.substring(start, tagEnd + 1)
            val id = Regex("""(?i)\bid\s*=\s*"([^"]+)"""").find(tag)?.groupValues?.get(1)
            val ctype = Regex("""(?i)\bcontent-type\s*=\s*"([^"]+)"""").find(tag)
                ?.groupValues?.get(1).orEmpty()
            if (!id.isNullOrBlank()) {
                val ext = when {
                    ctype.contains("png", ignoreCase = true) -> "png"
                    ctype.contains("gif", ignoreCase = true) -> "gif"
                    ctype.contains("webp", ignoreCase = true) -> "webp"
                    else -> "jpg"
                }
                val safe = id.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "img" } + ".$ext"
                val payload = xml.substring(tagEnd + 1, close).replace(Regex("\\s+"), "")
                val decoded = runCatching { java.util.Base64.getDecoder().decode(payload) }.getOrNull()
                if (decoded != null && decoded.isNotEmpty()) {
                    File(assetsDir, safe).writeBytes(decoded)
                    assets[id] = safe
                }
            }
            i = close + "</binary>".length
        }
        return out.toString() to assets
    }

    private fun extractFb2Body(xml: String): String {
        val open = xml.indexOf("<body", ignoreCase = true)
        if (open < 0) return xml
        val openEnd = xml.indexOf('>', open)
        if (openEnd < 0) return xml
        val close = xml.lastIndexOf("</body>", ignoreCase = true)
        if (close <= openEnd) return xml.substring(openEnd + 1)
        return xml.substring(openEnd + 1, close)
    }

    private fun topLevelFb2Sections(body: String): List<String> {
        val sections = mutableListOf<String>()
        var i = 0
        while (i < body.length) {
            val start = indexOfFb2SectionOpen(body, i) ?: break
            val openEnd = body.indexOf('>', start)
            if (openEnd < 0) break
            var depth = 1
            var cursor = openEnd + 1
            var close = -1
            while (cursor < body.length && depth > 0) {
                val nextOpen = indexOfFb2SectionOpen(body, cursor)
                val nextClose = body.indexOf("</section>", cursor, ignoreCase = true)
                if (nextClose < 0) break
                if (nextOpen != null && nextOpen < nextClose) {
                    depth++
                    val nestedEnd = body.indexOf('>', nextOpen)
                    cursor = if (nestedEnd >= 0) nestedEnd + 1 else nextOpen + 8
                } else {
                    depth--
                    if (depth == 0) close = nextClose
                    cursor = nextClose + "</section>".length
                }
            }
            if (close < 0) break
            sections += body.substring(openEnd + 1, close)
            i = close + "</section>".length
        }
        return sections
    }

    private fun indexOfFb2SectionOpen(xml: String, from: Int): Int? {
        var i = from
        while (i < xml.length) {
            val at = xml.indexOf("<section", i, ignoreCase = true)
            if (at < 0) return null
            val after = at + "<section".length
            val ch = xml.getOrNull(after)
            if (ch == null || ch == '>' || ch.isWhitespace() || ch == '/') return at
            i = after
        }
        return null
    }

    private fun extractFb2BodyHtml(xml: String, imageAssets: Map<String, String> = emptyMap()): String {
        var html = xml
            .replace(Regex("(?is)<title[^>]*>"), "<h2>")
            .replace(Regex("(?is)</title>"), "</h2>")
            .replace(Regex("(?is)<empty-line\\s*/>"), "<br/>")
            .replace(Regex("(?is)<emphasis>"), "<em>")
            .replace(Regex("(?is)</emphasis>"), "</em>")
            .replace(Regex("(?is)<strong>"), "<strong>")
            .replace(Regex("(?is)</strong>"), "</strong>")
        html = html.replace(Regex("(?is)</?section[^>]*>"), "")
        html = html.replace(Regex("(?is)</?epigraph[^>]*>"), "")
        html = Regex("""(?is)<image\b[^>]*/?>""").replace(html) { match ->
            val href = Regex("""(?i)(?:l:href|href)\s*=\s*"#?([^"]+)"""")
                .find(match.value)?.groupValues?.get(1)
            val asset = href?.let { imageAssets[it] }
            if (asset != null) """<img alt="" src="../assets/$asset"/>""" else ""
        }
        return HtmlSanitize.stripScriptsAndRemote(html)
    }

    private fun importEpub(bytes: ByteArray, name: String, packageDir: File): Parsed {
        val tmp = File.createTempFile("epub", ".zip")
        try {
            tmp.writeBytes(bytes)
            ZipFile(tmp).use { zip ->
                val container = zip.getEntry("META-INF/container.xml")
                    ?: error("Некорректный EPUB: нет container.xml")
                val containerXml = zip.getInputStream(container).readBytes().toString(Charsets.UTF_8)
                val opfPath = Regex("""full-path\s*=\s*"([^"]+)"""")
                    .find(containerXml)?.groupValues?.get(1)
                    ?: error("Некорректный EPUB: нет OPF")
                val opfEntry = zip.getEntry(opfPath) ?: error("OPF не найден: $opfPath")
                val opfXml = zip.getInputStream(opfEntry).readBytes().toString(Charsets.UTF_8)
                // Fixed-layout / Apple Pages EPUBs: still extract spine (often one XHTML per
                // print page). Reader injects CSS to neutralize absolute positioning.
                val fixedLayout = (
                    opfXml.contains("rendition:layout") && opfXml.contains("pre-paginated")
                    ) || (
                    containerXml.contains("rendition:layout") && containerXml.contains("pre-paginated")
                    )
                @Suppress("UNUSED_VARIABLE")
                val _fixedLayoutHint = fixedLayout
                val opfDir = opfPath.substringBeforeLast('/', missingDelimiterValue = "")
                fun resolve(rel: String): String {
                    val cleaned = rel.trim().trimStart('/')
                    if (opfDir.isEmpty()) return cleaned
                    return ("$opfDir/$cleaned").replace(Regex("/+"), "/")
                }

                val title = Regex("(?is)<dc:title[^>]*>(.*?)</dc:title>").find(opfXml)
                    ?.groupValues?.get(1)?.trim()?.ifBlank { null }
                    ?: name.substringBeforeLast('.').ifBlank { "EPUB" }
                val authors = Regex("(?is)<dc:creator[^>]*>(.*?)</dc:creator>")
                    .findAll(opfXml)
                    .map { it.groupValues[1].trim() }
                    .filter { it.isNotEmpty() }
                    .toList()

                val manifest = OPF_ITEM.findAll(opfXml).associate { match ->
                        val attrs = match.groupValues[1]
                        val id = attr(attrs, "id") ?: return@associate "" to ""
                        val href = attr(attrs, "href") ?: return@associate id to ""
                        id to href
                    }.filterKeys { it.isNotBlank() }

                val spineIds = OPF_ITEMREF.findAll(opfXml)
                    .mapNotNull { attr(it.groupValues[1], "idref") }
                    .toList()
                require(spineIds.isNotEmpty()) { "EPUB без spine" }

                val assetsDir = File(packageDir, "assets").apply { mkdirs() }
                val hrefToAsset = linkedMapOf<String, String>()
                val usedNames = mutableSetOf<String>()

                fun storeAsset(href: String, data: ByteArray): String {
                    hrefToAsset[href]?.let { return it }
                    val base = href.substringAfterLast('/').ifBlank { "asset.bin" }
                    var safe = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    if (safe in usedNames) {
                        val stem = safe.substringBeforeLast('.', safe)
                        val extPart = if (safe.contains('.')) "." + safe.substringAfterLast('.') else ""
                        var n = 2
                        while ("$stem-$n$extPart" in usedNames) n++
                        safe = "$stem-$n$extPart"
                    }
                    usedNames += safe
                    File(assetsDir, safe).writeBytes(data)
                    val rel = "assets/$safe"
                    hrefToAsset[href] = rel
                    hrefToAsset[href.substringAfterLast('/')] = rel
                    return rel
                }

                fun readZip(path: String): ByteArray? {
                    val entry = zip.getEntry(path) ?: zip.getEntry(path.trimStart('/')) ?: return null
                    return zip.getInputStream(entry).readBytes()
                }

                // Extract CSS / fonts / images referenced by the package
                manifest.forEach { (_, href) ->
                    val lower = href.lowercase()
                    val isDoc = lower.endsWith(".html") || lower.endsWith(".xhtml") ||
                        lower.endsWith(".htm") || lower.endsWith(".ncx") ||
                        lower.endsWith(".opf")
                    if (isDoc) return@forEach
                    val data = readZip(resolve(href)) ?: return@forEach
                    val assetRel = storeAsset(href, data)
                    if (lower.endsWith(".css")) {
                        val rewritten = rewriteCssUrls(data.toString(Charsets.UTF_8)) { ref ->
                            val target = resolveRelative(href, ref)
                            val bytes = readZip(resolve(target)) ?: readZip(target) ?: return@rewriteCssUrls null
                            // CSS lives in assets/, so peer assets are same-dir names
                            storeAsset(target, bytes).substringAfterLast('/')
                        }
                        File(packageDir, assetRel).writeText(rewritten, Charsets.UTF_8)
                    }
                }

                var coverBytes: ByteArray? = null
                val coverId = Regex("""name\s*=\s*"cover"\s+content\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                    .find(opfXml)?.groupValues?.get(1)
                    ?: Regex("""name\s*=\s*"cover-image"\s+content\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                        .find(opfXml)?.groupValues?.get(1)
                val coverHref = coverId?.let { manifest[it] }
                    ?: manifest.entries.firstOrNull { (_, href) ->
                        href.contains("cover", true) &&
                            href.matches(Regex(".*\\.(jpe?g|png|webp|gif)$", RegexOption.IGNORE_CASE))
                    }?.value
                    ?: manifest.entries.firstOrNull { (id, href) ->
                        id.contains("cover", true) &&
                            href.matches(Regex(".*\\.(jpe?g|png|webp|gif)$", RegexOption.IGNORE_CASE))
                    }?.value
                if (coverHref != null) {
                    coverBytes = readZip(resolve(coverHref)) ?: readZip(coverHref)
                    if (coverBytes != null) storeAsset(coverHref, coverBytes)
                }

                val spineFiles = mutableListOf<String>()
                val autoToc = mutableListOf<TocEntry>()
                val hrefToSpineIndex = mutableMapOf<String, Int>()

                fun isDocumentRef(ref: String): Boolean {
                    val lower = ref.lowercase().substringBefore('?').substringBefore('#')
                    return lower.endsWith(".html") || lower.endsWith(".xhtml") ||
                        lower.endsWith(".htm") || lower.endsWith(".xml")
                }

                fun rewriteDoc(html: String, docHref: String): String {
                    var out = HtmlSanitize.repairHtmlForWebView(HtmlSanitize.stripScriptsAndRemote(html))
                    out = rewriteHtmlRefs(out) { ref ->
                        val target = resolveRelative(docHref, ref)
                        // Defer chapter/footnote document links — rewritten to spine paths
                        // after cover insert/shift so indices stay correct.
                        if (isDocumentRef(target)) return@rewriteHtmlRefs null
                        val asset = hrefToAsset[target]
                            ?: hrefToAsset[target.substringAfterLast('/')]
                            ?: run {
                                val data = readZip(resolve(target)) ?: readZip(target) ?: return@rewriteHtmlRefs null
                                storeAsset(target, data)
                            }
                        "../$asset"
                    }
                    if (!out.contains("<html", ignoreCase = true)) {
                        out = HtmlSanitize.wrapDocument(out, title)
                    } else {
                        if (!out.contains("charset", ignoreCase = true)) {
                            out = out.replace(
                                Regex("(?is)<head([^>]*)>"),
                                "<head$1><meta charset=\"utf-8\"/>",
                            )
                        }
                        if (!out.contains("name=\"viewport\"", ignoreCase = true) &&
                            !out.contains("name='viewport'", ignoreCase = true)
                        ) {
                            out = out.replace(
                                Regex("(?is)<head([^>]*)>"),
                                "<head$1><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"/>",
                            )
                        }
                    }
                    return out
                }

                // Pre-index spine hrefs so deferred link rewrite can resolve footnotes
                // (e.g. contentnotes0.html) even before files are written.
                spineIds.forEachIndexed { index, id ->
                    val href = manifest[id] ?: return@forEachIndexed
                    hrefToSpineIndex[href] = index
                    hrefToSpineIndex[href.substringAfterLast('/')] = index
                }

                spineIds.forEachIndexed { index, id ->
                    val href = manifest[id] ?: return@forEachIndexed
                    val entryPath = resolve(href)
                    val data = readZip(entryPath) ?: readZip(href) ?: return@forEachIndexed
                    var html = HtmlSanitize.repairHtmlForWebView(data.toString(Charsets.UTF_8))
                    html = rewriteDoc(html, href)
                    val rel = "spine/%04d.html".format(index)
                    File(packageDir, rel).writeText(html, Charsets.UTF_8)
                    spineFiles += rel
                    val chapterTitle = Regex("(?is)<title[^>]*>(.*?)</title>").find(html)
                        ?.groupValues?.get(1)?.trim()?.ifBlank { null }
                        ?: "Глава ${index + 1}"
                    autoToc += TocEntry(chapterTitle, index)
                }
                require(spineFiles.isNotEmpty()) { "Не удалось извлечь главы EPUB" }

                // A dedicated cover page is short. A single-file book can start
                // with a cover image and still hold every chapter after it.
                val firstHtml = spineFiles.firstOrNull()?.let { rel ->
                    File(packageDir, rel).readText(Charsets.UTF_8)
                }.orEmpty()
                val firstIsCoverOnly = looksLikeCoverOnlyPage(firstHtml)
                val firstAlreadyHasCover = firstHtml.contains("<img", ignoreCase = true) &&
                    (firstIsCoverOnly || firstHtml.contains("cover", ignoreCase = true))
                if (coverBytes != null && !firstAlreadyHasCover) {
                    val coverAsset = coverHref?.let { hrefToAsset[it] }
                        ?: hrefToAsset["cover.jpg"]
                        ?: storeAsset("cover.jpg", coverBytes)
                    // Shift existing spine files up by rewriting indices in meta only —
                    // physically rename files from high to low.
                    for (i in spineFiles.indices.reversed()) {
                        val from = File(packageDir, "spine/%04d.html".format(i))
                        val to = File(packageDir, "spine/%04d.html".format(i + 1))
                        from.renameTo(to)
                    }
                    File(packageDir, "spine/0000.html").writeText(
                        coverPageHtml(title, "../$coverAsset"),
                        Charsets.UTF_8,
                    )
                    val shifted = listOf("spine/0000.html") +
                        spineFiles.indices.map { "spine/%04d.html".format(it + 1) }
                    spineFiles.clear()
                    spineFiles.addAll(shifted)
                    autoToc.forEachIndexed { i, e -> autoToc[i] = e.copy(spineIndex = e.spineIndex + 1) }
                    autoToc.add(0, TocEntry("Обложка", 0))
                    hrefToSpineIndex.replaceAll { _, v -> v + 1 }
                } else if (coverBytes != null && firstIsCoverOnly) {
                    // Replace first spine with a full-viewport cover page pointing at extracted asset
                    val coverAsset = coverHref?.let { hrefToAsset[it] }
                        ?: hrefToAsset.values.firstOrNull { it.contains("cover", true) }
                        ?: storeAsset("cover.jpg", coverBytes)
                    File(packageDir, spineFiles.first()).writeText(
                        coverPageHtml(title, "../$coverAsset"),
                        Charsets.UTF_8,
                    )
                    if (autoToc.isNotEmpty()) {
                        autoToc[0] = TocEntry("Обложка", 0)
                    }
                }

                // Rewrite chapter / footnote document hrefs → ../spine/NNNN.html (keep #fragment).
                // Runs after cover insert/shift so indices match final spine files.
                spineFiles.forEach { rel ->
                    val file = File(packageDir, rel)
                    if (!file.isFile) return@forEach
                    val rewritten = rewriteHtmlRefs(file.readText(Charsets.UTF_8)) { ref ->
                        if (!isDocumentRef(ref)) return@rewriteHtmlRefs null
                        val target = ref.replace('\\', '/')
                        val idx = hrefToSpineIndex[target]
                            ?: hrefToSpineIndex[target.substringAfterLast('/')]
                            ?: return@rewriteHtmlRefs null
                        "../spine/%04d.html".format(idx)
                    }
                    file.writeText(rewritten, Charsets.UTF_8)
                }

                val ncxHref = manifest.entries.firstOrNull { (_, href) ->
                    href.endsWith(".ncx", ignoreCase = true)
                }?.value
                val ncxToc = ncxHref?.let { href ->
                    val ncx = readZip(resolve(href))?.toString(Charsets.UTF_8) ?: return@let null
                    parseNcx(ncx, hrefToSpineIndex)
                }.orEmpty()

                val navHref = findNavHref(opfXml, manifest)
                val navToc = navHref?.let { href ->
                    val nav = readZip(resolve(href))?.toString(Charsets.UTF_8) ?: return@let null
                    parseNav(nav, href, hrefToSpineIndex)
                }.orEmpty()

                val toc = when {
                    ncxToc.size >= 2 -> ncxToc
                    navToc.size >= 2 -> navToc
                    else -> autoToc
                }

                return Parsed(
                    BookPackageMeta(
                        title = title,
                        authors = authors,
                        format = BookFormat.EPUB,
                        spine = spineFiles.toList(),
                        toc = toc,
                    ),
                    coverBytes = coverBytes,
                )
            }
        } finally {
            tmp.delete()
        }
    }

    private fun coverPageHtml(title: String, imgSrc: String): String = """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8"/>
        <meta name="viewport" content="width=device-width, initial-scale=1"/>
        <title>${HtmlSanitize.escape(title)} — обложка</title>
        <style>
          html,body{margin:0;padding:0;height:100%;background:#111;color:#fff;}
          .wrap{min-height:100%;display:flex;align-items:center;justify-content:center;padding:12px;box-sizing:border-box;}
          img{max-width:100%;max-height:100vh;height:auto;object-fit:contain;}
        </style></head>
        <body><div class="wrap"><img alt="Обложка" src="$imgSrc"/></div></body></html>
    """.trimIndent()

    private fun looksLikeCoverOnlyPage(html: String): Boolean {
        if (!html.contains("<img", ignoreCase = true)) return false
        val text = html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return text.length < 200
    }

    private fun findNavHref(opfXml: String, manifest: Map<String, String>): String? {
        OPF_ITEM.findAll(opfXml).forEach { match ->
            val attrs = match.groupValues[1]
            val props = attr(attrs, "properties").orEmpty()
            if (props.split(Regex("\\s+")).any { it.equals("nav", ignoreCase = true) }) {
                return attr(attrs, "href")
            }
        }
        return manifest.values.firstOrNull { href ->
            val name = href.substringAfterLast('/').lowercase()
            name == "nav.xhtml" || name == "nav.html" || name == "toc.xhtml"
        }
    }

    private fun parseNav(
        navHtml: String,
        navHref: String,
        hrefToSpineIndex: Map<String, Int>,
    ): List<TocEntry> {
        val tocBlock = Regex(
            """(?is)<nav\b[^>]*(?:epub:type|type)\s*=\s*["'][^"']*\btoc\b[^"']*["'][^>]*>(.*?)</nav>""",
        ).find(navHtml)?.groupValues?.get(1) ?: navHtml
        val out = mutableListOf<TocEntry>()
        Regex("""(?is)<a\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""")
            .findAll(tocBlock)
            .forEach { match ->
                val label = unescapeXml(match.groupValues[2].replace(Regex("<[^>]+>"), " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .ifBlank { return@forEach }
                val rawHref = unescapeXml(match.groupValues[1]).trim()
                if (rawHref.startsWith("#")) return@forEach
                val path = rawHref.substringBefore('#').substringBefore('?')
                val decoded = runCatching { java.net.URLDecoder.decode(path, Charsets.UTF_8.name()) }
                    .getOrDefault(path)
                val resolved = resolveRelative(navHref, decoded)
                val idx = hrefToSpineIndex[resolved]
                    ?: hrefToSpineIndex[decoded]
                    ?: hrefToSpineIndex[decoded.substringAfterLast('/')]
                    ?: hrefToSpineIndex[resolved.substringAfterLast('/')]
                    ?: return@forEach
                out += TocEntry(label, idx, fragmentFromHref(rawHref))
            }
        return out.distinctBy { it.spineIndex to it.title }
    }

    private fun fragmentFromHref(href: String): String? {
        val raw = href.substringAfter('#', missingDelimiterValue = "").substringBefore('?').trim()
        if (raw.isEmpty()) return null
        return runCatching { java.net.URLDecoder.decode(raw, Charsets.UTF_8.name()) }
            .getOrDefault(raw)
            .takeIf { it.isNotBlank() }
    }

    private fun unescapeXml(raw: String): String =
        raw.replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")

    private fun parseNcx(ncx: String, hrefToSpineIndex: Map<String, Int>): List<TocEntry> {
        val out = mutableListOf<TocEntry>()
        val navPoints = Regex("(?is)<(?:[\\w.-]+:)?navPoint\\b[^>]*>(.*?)</(?:[\\w.-]+:)?navPoint>").findAll(ncx)
        navPoints.forEach { np ->
            val chunk = np.groupValues[1]
            val label = Regex("(?is)<(?:[\\w.-]+:)?text[^>]*>(.*?)</(?:[\\w.-]+:)?text>").find(chunk)
                ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()
                ?.ifBlank { null } ?: return@forEach
            val srcRaw = Regex("""(?is)<(?:[\w.-]+:)?content[^>]+src\s*=\s*"([^"]+)"""")
                .find(chunk)?.groupValues?.get(1) ?: return@forEach
            val src = srcRaw.substringBefore('#')
            val idx = hrefToSpineIndex[src]
                ?: hrefToSpineIndex[src.substringAfterLast('/')]
                ?: return@forEach
            out += TocEntry(label, idx, fragmentFromHref(srcRaw))
        }
        return out.distinctBy { it.spineIndex to it.title }
    }

    private fun rewriteHtmlRefs(html: String, map: (String) -> String?): String {
        var out = html
        out = out.replace(
            Regex("""(?i)(\b(?:src|href)\s*=\s*")([^"#]+)([^"]*")"""),
        ) { m ->
            val ref = m.groupValues[2]
            if (shouldSkipRef(ref)) return@replace m.value
            val mapped = map(ref) ?: return@replace m.value
            m.groupValues[1] + mapped + m.groupValues[3]
        }
        out = out.replace(
            Regex("""(?i)(\b(?:src|href)\s*=\s*')([^'#]+)([^']*')"""),
        ) { m ->
            val ref = m.groupValues[2]
            if (shouldSkipRef(ref)) return@replace m.value
            val mapped = map(ref) ?: return@replace m.value
            m.groupValues[1] + mapped + m.groupValues[3]
        }
        out = out.replace(
            Regex("""(?i)(url\()\s*(['"]?)([^'")]+)\2(\))"""),
        ) { m ->
            val ref = m.groupValues[3].trim()
            if (shouldSkipRef(ref)) return@replace m.value
            val mapped = map(ref) ?: return@replace m.value
            "url($mapped)"
        }
        return out
    }

    private fun rewriteCssUrls(css: String, map: (String) -> String?): String =
        css.replace(
            Regex("""(?i)url\(\s*(['"]?)([^'")]+)\1\s*\)"""),
        ) { m ->
            val ref = m.groupValues[2].trim()
            if (shouldSkipRef(ref)) return@replace m.value
            val mapped = map(ref) ?: return@replace m.value
            "url($mapped)"
        }

    private fun shouldSkipRef(ref: String): Boolean {
        val r = ref.trim()
        return r.isEmpty() ||
            r.startsWith("#") ||
            r.startsWith("data:", true) ||
            r.startsWith("http://", true) ||
            r.startsWith("https://", true) ||
            r.startsWith("mailto:", true) ||
            r.startsWith("javascript:", true)
    }

    private fun resolveRelative(baseHref: String, ref: String): String {
        val baseDir = baseHref.substringBeforeLast('/', missingDelimiterValue = "")
        val parts = mutableListOf<String>()
        if (baseDir.isNotEmpty()) parts += baseDir.split('/').filter { it.isNotEmpty() }
        ref.replace('\\', '/').split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += part
            }
        }
        return parts.joinToString("/")
    }

    private fun attr(attrs: String, name: String): String? =
        Regex("""\b$name\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(attrs)?.groupValues?.get(1)

    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    private fun looksLikeEpub(bytes: ByteArray): Boolean {
        if (!isZip(bytes)) return false
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                if (e.name == "mimetype" || e.name == "META-INF/container.xml") return true
                e = zis.nextEntry
            }
        }
        return false
    }

    private fun isJunkZipEntry(name: String): Boolean {
        val n = name.replace('\\', '/')
        val base = n.substringAfterLast('/')
        return n.startsWith("__MACOSX/") || base.startsWith("._")
    }

    private fun looksLikeFb2Zip(bytes: ByteArray): Boolean {
        if (!isZip(bytes)) return false
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var e = zis.nextEntry
            var count = 0
            var fb2 = 0
            while (e != null) {
                if (!e.isDirectory && !isJunkZipEntry(e.name)) {
                    count++
                    if (e.name.lowercase().endsWith(".fb2")) fb2++
                }
                e = zis.nextEntry
            }
            return fb2 == 1 && count >= 1
        }
    }

    private fun looksLikeXmlFb2(bytes: ByteArray): Boolean {
        val head = bytes.take(200).toByteArray().toString(Charsets.UTF_8)
        return head.contains("FictionBook", ignoreCase = true) || head.contains("<fb2", ignoreCase = true)
    }

    private fun looksLikeHtml(bytes: ByteArray): Boolean {
        val head = bytes.take(200).toByteArray().toString(Charsets.UTF_8).lowercase()
        return head.contains("<html") || head.contains("<!doctype html")
    }

    private fun extractSingleFb2FromZip(bytes: ByteArray): ByteArray {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var e = zis.nextEntry
            var found: ByteArray? = null
            while (e != null) {
                if (!e.isDirectory && !isJunkZipEntry(e.name) && e.name.lowercase().endsWith(".fb2")) {
                    found = zis.readBytes()
                }
                e = zis.nextEntry
            }
            return found ?: error("В ZIP нет FB2")
        }
    }

    companion object {
        /** OPF manifest items, with or without a namespace prefix such as `opf:`. */
        private val OPF_ITEM = Regex("""(?is)<(?:[\w.-]+:)?item\b([^>]+)/?>""")
        private val OPF_ITEMREF = Regex("""(?is)<(?:[\w.-]+:)?itemref\b([^>]+)/?>""")
        private val UNSUPPORTED_EXTENSIONS = listOf(
            ".mobi", ".azw", ".azw3", ".doc", ".docx", ".djvu", ".ppt", ".pptx", ".odt", ".rtf",
        )
    }
}
