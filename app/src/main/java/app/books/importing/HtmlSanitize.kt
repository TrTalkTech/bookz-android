package app.books.importing

object HtmlSanitize {
    /**
     * FB2→EPUB converters often emit `<title/>`. XML treats that as empty,
     * but WebView parses spine files as HTML, where `<title>` is not a void
     * tag. The parser then swallows the rest of the chapter into `<title>`
     * and the reader paints a blank page.
     */
    fun repairHtmlForWebView(html: String): String =
        html.replace(Regex("(?is)<title(\\s[^>]*)?\\s*/>"), "<title$1></title>")

    fun stripScriptsAndRemote(html: String): String {
        var out = html
        out = out.replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
        out = out.replace(Regex("(?is)<iframe[^>]*>.*?</iframe>"), "")
        out = out.replace(Regex("(?is)<object[^>]*>.*?</object>"), "")
        out = out.replace(Regex("(?is)<embed[^>]*>"), "")
        out = out.replace(Regex("""(?i)\son\w+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)"""), "")
        out = out.replace(Regex("""(?i)(src|href)\s*=\s*("|')\s*https?://[^"']*\2"""), "$1=$2#$2")
        return out
    }

    fun wrapDocument(bodyHtml: String, title: String = "Book"): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"/>")
        append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"/>")
        append("<title>").append(escape(title)).append("</title>")
        append("<style>")
        append("body{font-family:serif;line-height:1.6;padding:1.2em;margin:0;")
        append("color:var(--fg,#1a1a1a);background:var(--bg,#faf7f2);}")
        append("img{max-width:100%;height:auto;} a{color:inherit;}")
        append("mark[data-hl],mark[class*=\"hl-\"]{color:inherit!important;-webkit-text-fill-color:inherit!important;")
        append("forced-color-adjust:none;padding:.05em .08em;-webkit-box-decoration-break:clone;box-decoration-break:clone;}")
        append("mark.hl-yellow{background-color:rgba(255,214,10,.78)!important;")
        append("background-image:linear-gradient(rgba(255,214,10,.78),rgba(255,214,10,.78))!important;}")
        append("mark.hl-green{background-color:rgba(72,220,120,.72)!important;")
        append("background-image:linear-gradient(rgba(72,220,120,.72),rgba(72,220,120,.72))!important;}")
        append("mark.hl-blue{background-color:rgba(100,180,255,.75)!important;")
        append("background-image:linear-gradient(rgba(100,180,255,.75),rgba(100,180,255,.75))!important;}")
        append("mark.hl-pink{background-color:rgba(255,130,190,.72)!important;")
        append("background-image:linear-gradient(rgba(255,130,190,.72),rgba(255,130,190,.72))!important;}")
        append("mark.hl-purple{background-color:rgba(190,140,255,.75)!important;")
        append("background-image:linear-gradient(rgba(190,140,255,.75),rgba(190,140,255,.75))!important;}")
        append("mark.hl-underline{background-color:transparent!important;background-image:none!important;")
        append("text-decoration-line:underline;text-decoration-color:currentColor;")
        append("text-underline-offset:.18em;text-decoration-thickness:.14em;}")
        append("</style></head><body>")
        append(bodyHtml)
        append("</body></html>")
    }

    fun escape(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(ch)
            }
        }
    }

    fun plainToParagraphs(text: String): String =
        text.split(Regex("\\r?\\n\\s*\\r?\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n") { "<p>${escape(it).replace("\n", "<br/>")}</p>" }
}
