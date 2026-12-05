package com.github.avbox.desktop

internal fun trackLanguageLabel(raw: String): String {
    val value = raw.trim().lowercase(java.util.Locale.ROOT)
    if (value.isEmpty() || value == "und" || value == "unknown") return ""
    TRACK_LANGUAGES[value]?.let { return it }
    if (value.contains("yue") || value.contains("cantonese") || value.contains("粤") || value.contains("广东")) {
        return "粤语"
    }
    if (value.contains("cht") || value.contains("zh-tw") || value.contains("zh-hk") || value.contains("繁体")) {
        return "繁体"
    }
    if (value.contains("chi") || value.contains("zho") || value.contains("chs") || value.contains("cmn") ||
        value.contains("zh") || value.contains("中") || value.contains("国语") || value.contains("普通话")
    ) {
        return "国语"
    }
    if (value.contains("eng") || value.contains("english") || value.contains("英语") || value.contains("英文")) {
        return "英语"
    }
    if (value.contains("jpn") || value.contains("japanese") || value.contains("日语") || value.contains("日文")) {
        return "日语"
    }
    if (value.contains("kor") || value.contains("korean") || value.contains("韩语") || value.contains("韩文")) {
        return "韩语"
    }
    if (value.contains("tha") || value.contains("thai") || value.contains("泰语") || value.contains("泰文")) {
        return "泰语"
    }
    return raw.trim()
}

internal fun trackChannelLabel(channels: Int): String = when {
    channels <= 0 -> ""
    channels == 1 -> "单声道"
    channels == 2 -> "立体声"
    else -> channels.toString() + "声道"
}

internal fun trackResolutionLabel(width: Int, height: Int): String =
    if (width > 0 && height > 0) width.toString() + "x" + height else ""

internal fun trackDisplayName(type: String, number: Int, language: String, detail: String): String {
    val prefix = when (type) {
        "audio" -> "音轨"
        "video" -> "视轨"
        else -> "字幕"
    }
    val builder = StringBuilder(prefix).append(number)
    if (language.isNotEmpty()) builder.append(" - ").append(language)
    if (detail.isNotEmpty()) builder.append(" ").append(detail)
    return builder.toString()
}

private val TRACK_LANGUAGES = mapOf(
    "zh" to "国语",
    "zh-cn" to "国语",
    "zh-hans" to "国语",
    "zh-sg" to "国语",
    "cmn" to "国语",
    "chi" to "国语",
    "zho" to "国语",
    "chs" to "国语",
    "yue" to "粤语",
    "zh-hk" to "粤语",
    "zh-yue" to "粤语",
    "zh-tw" to "繁体",
    "cht" to "繁体",
    "en" to "英语",
    "en-us" to "英语",
    "en-gb" to "英语",
    "eng" to "英语",
    "ja" to "日语",
    "jpn" to "日语",
    "ko" to "韩语",
    "kor" to "韩语",
    "th" to "泰语",
    "tha" to "泰语",
)
