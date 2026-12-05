package com.github.avbox.osc.util

private const val DOUBAN_SMALL_POSTER = "/s_ratio_poster/"
private const val DOUBAN_LARGE_POSTER = "/l_ratio_poster/"

fun doubanLargePosterUrl(raw: String?): String? {
    if (raw.isNullOrEmpty() || raw.startsWith("data:")) return raw
    val url = raw.split("@")[0]
    if (!url.contains(DOUBAN_SMALL_POSTER)) return raw
    return url.replace(DOUBAN_SMALL_POSTER, DOUBAN_LARGE_POSTER) + raw.substring(url.length)
}
