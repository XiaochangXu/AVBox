package com.github.avbox.osc.ui.platform

private val HtmlBlockBreakTags = setOf(
    "br",
    "p",
    "div",
    "li",
    "tr",
    "h1",
    "h2",
    "h3",
    "h4",
    "h5",
    "h6",
)

private val HtmlNamedEntities = mapOf(
    "nbsp" to " ",
    "amp" to "&",
    "lt" to "<",
    "gt" to ">",
    "quot" to "\"",
    "apos" to "'",
    "ensp" to " ",
    "emsp" to " ",
    "thinsp" to " ",
    "hellip" to "…",
    "mdash" to "—",
    "ndash" to "–",
    "middot" to "·",
    "laquo" to "«",
    "raquo" to "»",
    "ldquo" to "“",
    "rdquo" to "”",
    "lsquo" to "‘",
    "rsquo" to "’",
)

actual fun htmlToPlainText(html: String): String {
    if (html.isEmpty()) return ""
    val out = StringBuilder(html.length)
    var index = 0
    while (index < html.length) {
        if (html[index] != '<') {
            out.append(html[index])
            index++
            continue
        }
        val end = html.indexOf('>', index)
        if (end < 0) {
            out.append(html, index, html.length)
            break
        }
        val raw = html.substring(index + 1, end)
        index = end + 1
        val name = tagNameOf(raw)
        if (name == "script" || name == "style") {
            val close = html.indexOf("</$name", index, ignoreCase = true)
            if (close < 0) break
            val closeEnd = html.indexOf('>', close)
            index = if (closeEnd < 0) html.length else closeEnd + 1
            continue
        }
        if (name in HtmlBlockBreakTags) out.append('\n')
    }
    return decodeHtmlEntities(out)
}

private fun tagNameOf(raw: String): String {
    var name = raw.trim()
    if (name.startsWith("/")) name = name.substring(1)
    name = name.trim()
    val space = name.indexOfFirst { it == ' ' || it == '\t' || it == '\n' || it == '\r' }
    if (space >= 0) name = name.substring(0, space)
    return name.trimEnd('/').lowercase()
}

private fun decodeHtmlEntities(text: CharSequence): String {
    if (text.indexOf('&') < 0) return text.toString()
    val out = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val ch = text[index]
        if (ch != '&') {
            out.append(ch)
            index++
            continue
        }
        val semi = indexOfSemicolon(text, index + 1)
        if (semi < 0) {
            out.append(ch)
            index++
            continue
        }
        val decoded = entityValue(text.substring(index + 1, semi))
        if (decoded == null) {
            out.append(ch)
            index++
        } else {
            out.append(decoded)
            index = semi + 1
        }
    }
    return out.toString()
}

private fun indexOfSemicolon(text: CharSequence, from: Int): Int {
    val limit = minOf(text.length, from + 12)
    var index = from
    while (index < limit) {
        if (text[index] == ';') return index
        index++
    }
    return -1
}

private fun entityValue(body: String): String? {
    if (body.isEmpty()) return null
    if (body[0] == '#') {
        val code = if (body.length > 1 && (body[1] == 'x' || body[1] == 'X')) {
            body.substring(2).toIntOrNull(16)
        } else {
            body.substring(1).toIntOrNull()
        }
        return code?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) }
    }
    return HtmlNamedEntities[body.lowercase()]
}
