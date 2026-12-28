package com.github.avbox.osc.server

import java.net.URLEncoder

object ProxySiteKey {

    fun attach(url: String, sourceKey: String?): String {
        if (url.isEmpty() || sourceKey.isNullOrEmpty()) return url
        if (!url.startsWith(ControlManager.get().getAddress(true) + "proxy?")) return url
        if (url.contains("siteKey=")) return url
        return try {
            url + (if (url.contains("?")) "&" else "?") + "siteKey=" + URLEncoder.encode(sourceKey, "UTF-8")
        } catch (th: Throwable) {
            url + (if (url.contains("?")) "&" else "?") + "siteKey=" + sourceKey
        }
    }
}
