package com.github.avbox.osc.player.danmu

import com.github.avbox.osc.bean.Danmu

enum class DanmuMode {
    SCROLL_RL,
    SCROLL_LR,
    TOP,
    BOTTOM,
    SPECIAL,
}

data class SpecialMotion(
    val beginX: Float,
    val beginY: Float,
    val endX: Float,
    val endY: Float,
    val beginAlpha: Float,
    val endAlpha: Float,
    val durationMs: Long,
    val translationDurationMs: Long,
    val translationDelayMs: Long,
    val rotateZ: Float,
    val rotateY: Float,
    val quadraticEaseOut: Boolean,
    val path: List<Pair<Float, Float>>?,
)

data class DanmuItem(
    val timeMs: Long,
    val mode: DanmuMode,
    val sizeFactor: Float,
    val color: Int,
    val text: String,
    val special: SpecialMotion? = null,
)

object DanmuParser {

    const val BILI_WIDTH = 682f

    const val BILI_HEIGHT = 438f

    private const val MIN_SIZE_FACTOR = 0.6f

    private const val MAX_SIZE_FACTOR = 1.6f

    private const val SIZE_BASE = 25f

    private const val MAX_FONT_SIZE = 64L

    private const val COLOR_MASK = 0xFFFFFFL

    private const val COLOR_OPAQUE = 0xFF000000L

    fun parseXml(xml: String?): List<DanmuItem> {
        if (xml.isNullOrEmpty()) return emptyList()
        return parseData(Danmu.fromXml(xml).getData())
    }

    fun parseData(data: List<Danmu.Data>): List<DanmuItem> {
        if (data.isEmpty()) return emptyList()
        val items = ArrayList<DanmuItem>(data.size)
        for (entry in data) {
            val parsed = parseOne(entry.getParam(), entry.getText()) ?: continue
            items.add(parsed)
        }
        return dedupeAndSort(items)
    }

    fun parseOne(param: String, text: String): DanmuItem? {
        val values = param.split(",")
        if (values.size < 4) return null
        val seconds = values[0].toFloatOrNull() ?: return null
        if (seconds < 0f) return null
        val mode = modeOf(values[1].toIntOrNull() ?: return null) ?: return null
        val third = values[2].toLongOrNull()
        val fourth = values[3].toLongOrNull()
        val rgb: Long
        val rawSize: Float
        if (fourth != null) {
            rgb = fourth
            rawSize = values[2].toFloatOrNull() ?: return null
        } else if (third != null && third > MAX_FONT_SIZE) {
            rgb = third
            rawSize = SIZE_BASE
        } else {
            return null
        }
        val sizeFactor = (rawSize / SIZE_BASE).coerceIn(MIN_SIZE_FACTOR, MAX_SIZE_FACTOR)
        val decoded = decodeXmlString(text)
        if (decoded.isEmpty()) return null
        val timeMs = (seconds * 1000f).toLong()
        val color = (COLOR_OPAQUE or (rgb and COLOR_MASK)).toInt()
        if (mode != DanmuMode.SPECIAL) {
            return DanmuItem(
                timeMs = timeMs,
                mode = mode,
                sizeFactor = sizeFactor,
                color = color,
                text = decoded,
            )
        }
        if (!decoded.startsWith("[") || !decoded.endsWith("]")) return null
        val special = parseSpecial(decoded) ?: return null
        return DanmuItem(
            timeMs = timeMs,
            mode = mode,
            sizeFactor = sizeFactor,
            color = color,
            text = special.first,
            special = special.second,
        )
    }

    private fun modeOf(type: Int): DanmuMode? = when (type) {
        1 -> DanmuMode.SCROLL_RL
        4 -> DanmuMode.BOTTOM
        5 -> DanmuMode.TOP
        6 -> DanmuMode.SCROLL_LR
        7 -> DanmuMode.SPECIAL
        else -> null
    }

    private fun parseSpecial(raw: String): Pair<String, SpecialMotion>? {
        val fields = parseStringArray(raw) ?: return null
        if (fields.size < 5) return null
        val content = fields[4]
        if (content.isEmpty()) return null
        val beginX = fields[0].toFloatOrNull() ?: return null
        val beginY = fields[1].toFloatOrNull() ?: return null
        val alphaParts = fields[2].split("-")
        val beginAlpha = alphaParts.getOrNull(0)?.toFloatOrNull() ?: return null
        val endAlpha = if (alphaParts.size > 1) {
            alphaParts[1].toFloatOrNull() ?: return null
        } else {
            beginAlpha
        }
        val alphaSeconds = fields[3].toFloatOrNull() ?: return null
        val durationMs = (alphaSeconds * 1000f).toLong().coerceAtLeast(1L)
        var endX = beginX
        var endY = beginY
        var rawEndX = fields[0]
        var rawEndY = fields[1]
        var rotateZ = 0f
        var rotateY = 0f
        var translationDuration = durationMs
        var translationDelay = 0L
        if (fields.size >= 7) {
            rotateZ = fields[5].toFloatOrNull() ?: return null
            rotateY = fields[6].toFloatOrNull() ?: return null
        }
        if (fields.size >= 11) {
            rawEndX = fields[7]
            rawEndY = fields[8]
            endX = rawEndX.toFloatOrNull() ?: return null
            endY = rawEndY.toFloatOrNull() ?: return null
            if (fields[9].isNotEmpty()) translationDuration = fields[9].toLongOrNull() ?: return null
            if (fields[10].isNotEmpty()) translationDelay = fields[10].toFloatOrNull()?.toLong() ?: return null
        }
        var path: List<Pair<Float, Float>>? = null
        if (fields.size >= 15 && fields[14].isNotEmpty()) {
            path = parsePath(fields[14]) ?: return null
            if (path.isEmpty()) path = null
        }
        val motion = SpecialMotion(
            beginX = axis(beginX, fields[0], BILI_WIDTH),
            beginY = axis(beginY, fields[1], BILI_HEIGHT),
            endX = axis(endX, rawEndX, BILI_WIDTH),
            endY = axis(endY, rawEndY, BILI_HEIGHT),
            beginAlpha = beginAlpha.coerceIn(0f, 1f),
            endAlpha = endAlpha.coerceIn(0f, 1f),
            durationMs = durationMs,
            translationDurationMs = translationDuration.coerceAtLeast(0L),
            translationDelayMs = translationDelay.coerceAtLeast(0L),
            rotateZ = rotateZ,
            rotateY = rotateY,
            quadraticEaseOut = fields.size >= 14 && fields[13] == "0",
            path = path,
        )
        return content to motion
    }

    private fun axis(value: Float, raw: String, base: Float): Float =
        if (raw.contains(".")) value * base else value

    private fun parsePath(raw: String): List<Pair<Float, Float>>? {
        val motion = raw.substring(1)
        if (motion.isEmpty()) return emptyList()
        val points = ArrayList<Pair<Float, Float>>()
        for (segment in motion.split("L")) {
            val xy = segment.split(",")
            if (xy.size < 2) return emptyList()
            val x = xy[0].toFloatOrNull() ?: return null
            val y = xy[1].toFloatOrNull() ?: return null
            points.add(x to y)
        }
        return points
    }

    private fun parseStringArray(raw: String): List<String>? {
        var index = 0
        val length = raw.length
        fun skipWhitespace() {
            while (index < length && raw[index].isWhitespace()) index++
        }
        fun parseQuoted(): String? {
            index++
            val builder = StringBuilder()
            while (index < length) {
                val ch = raw[index]
                index++
                when (ch) {
                    '"' -> return builder.toString()
                    '\\' -> {
                        if (index >= length) return null
                        val escape = raw[index]
                        index++
                        when (escape) {
                            '"', '\\', '/' -> builder.append(escape)
                            'b' -> builder.append('\b')
                            'f' -> builder.append('\u000C')
                            'n' -> builder.append('\n')
                            'r' -> builder.append('\r')
                            't' -> builder.append('\t')
                            'u' -> {
                                if (index + 4 > length) return null
                                val code = raw.substring(index, index + 4).toIntOrNull(16) ?: return null
                                builder.append(code.toChar())
                                index += 4
                            }
                            else -> return null
                        }
                    }
                    else -> builder.append(ch)
                }
            }
            return null
        }
        fun parseElement(): String? {
            if (index < length && raw[index] == '"') return parseQuoted()
            val start = index
            while (index < length && raw[index] != ',' && raw[index] != ']') index++
            val token = raw.substring(start, index).trim()
            if (token == "true" || token == "false") return token
            if (token.toDoubleOrNull() == null) return null
            return token
        }
        skipWhitespace()
        if (index >= length || raw[index] != '[') return null
        index++
        skipWhitespace()
        val result = ArrayList<String>()
        if (index < length && raw[index] == ']') {
            index++
            skipWhitespace()
            return if (index == length) result else null
        }
        while (true) {
            skipWhitespace()
            val value = parseElement() ?: return null
            result.add(value)
            skipWhitespace()
            if (index >= length) return null
            when (raw[index]) {
                ',' -> index++
                ']' -> {
                    index++
                    skipWhitespace()
                    return if (index == length) result else null
                }
                else -> return null
            }
        }
    }

    private fun dedupeAndSort(items: List<DanmuItem>): List<DanmuItem> {
        val seen = HashSet<DanmuKey>(items.size)
        val result = ArrayList<DanmuItem>(items.size)
        for (item in items) {
            if (seen.add(DanmuKey(item.timeMs, item.mode, item.text))) result.add(item)
        }
        result.sortBy { it.timeMs }
        return result
    }

    private fun decodeXmlString(text: String): String = text
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&gt;", ">")
        .replace("&lt;", "<")

    private data class DanmuKey(
        val timeMs: Long,
        val mode: DanmuMode,
        val text: String,
    )
}
