package com.github.avbox.osc.util

import com.google.gson.JsonObject

import java.util.ArrayList
import java.util.regex.Pattern

object ConfigDefaults {

    private val snifferMatch = Pattern.compile(
        "http((?!http).){12,}?\\.(m3u8|mp4|flv|avi|mkv|rm|wmv|mpg|m4a|mp3|aac|mpd)\\?.*|" +
                "http((?!http).){12,}\\.(m3u8|mp4|flv|avi|mkv|rm|wmv|mpg|m4a|mp3|aac|mpd)|" +
                "http((?!http).)*?video/tos*|" +
                "http((?!http).){20,}?/m3u8\\?pt=m3u8.*|" +
                "http((?!http).)*?default\\.ixigua\\.com/.*|" +
                "http((?!http).)*?dycdn-tos\\.pstatp[^\\?]*|" +
                "http.*?/player/m3u8play\\.php\\?url=.*|" +
                "http.*?/player/.*?[pP]lay\\.php\\?url=.*|" +
                "http.*?/playlist/m3u8/\\?vid=.*|" +
                "http.*?\\.php\\?type=m3u8&.*|" +
                "http.*?/download.aspx\\?.*|" +
                "http.*?/api/up_api.php\\?.*|" +
                "https.*?\\.66yk\\.cn.*|" +
                "http((?!http).)*?netease\\.com/file/.*"
    )

    @JvmStatic
    fun isVideoFormat(url: String): Boolean {
        if (!hasPath(url)) return false
        return snifferMatch.matcher(url).find()
    }

    @JvmStatic
    fun safeJsonString(obj: JsonObject, key: String, defaultVal: String): String {
        try {
            if (obj.has(key)) {
                return if (obj.get(key).isJsonObject || obj.get(key).isJsonArray)
                    obj.get(key).toString().trim { it <= ' ' }
                else
                    obj.getAsJsonPrimitive(key).asString.trim { it <= ' ' }
            } else
                return defaultVal
        } catch (th: Throwable) {
            AppLog.d("ConfigDefaults", "json key '" + key + "' not a plain string, use default")
        }
        return defaultVal
    }

    @JvmStatic
    fun safeJsonInt(obj: JsonObject, key: String, defaultVal: Int): Int {
        try {
            if (obj.has(key))
                return obj.getAsJsonPrimitive(key).asInt
            else
                return defaultVal
        } catch (th: Throwable) {
            AppLog.d("ConfigDefaults", "json key '" + key + "' not a number, use default")
        }
        return defaultVal
    }

    @JvmStatic
    fun safeJsonStringList(obj: JsonObject, key: String): ArrayList<String> {
        val result = ArrayList<String>()
        try {
            if (obj.has(key)) {
                if (obj.get(key).isJsonObject) {
                    result.add(obj.get(key).asString)
                } else {
                    for (opt in obj.getAsJsonArray(key)) {
                        result.add(opt.asString)
                    }
                }
            }
        } catch (th: Throwable) {
            AppLog.d("ConfigDefaults", "json key '" + key + "' not a string list, use empty")
        }
        return result
    }

    @JvmStatic
    fun checkReplaceProxy(urlOri: String): String {
        if (urlOri.startsWith("proxy://"))
            return urlOri.replace("proxy://", LocalAddress.get() + "proxy?")
        return urlOri
    }

    private fun hasPath(url: String): Boolean {
        val schemeEnd = url.indexOf(':')
        if (schemeEnd <= 0) return url.isNotEmpty()
        val afterScheme = url.substring(schemeEnd + 1)
        if (!afterScheme.startsWith("//")) return false
        val authority = afterScheme.substring(2)
        val cut = authority.indexOfFirst { it == '/' || it == '?' || it == '#' }
        return cut >= 0 && authority[cut] == '/'
    }
}
