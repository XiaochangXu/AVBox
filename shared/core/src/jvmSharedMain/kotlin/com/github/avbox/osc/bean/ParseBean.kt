package com.github.avbox.osc.bean

import com.github.avbox.osc.util.ConfigDefaults

import java.util.Base64

class ParseBean {

    var name: String? = null

    private var urlValue: String? = null

    var url: String?
        get() = urlValue?.let { ConfigDefaults.checkReplaceProxy(it) }
        set(value) {
            urlValue = value
        }

    var ext: String? = null

    var type: Int = 0

    var isDefault: Boolean = false

    fun mixUrl(): String? {
        val url = urlValue
        val extValue = ext
        if (!extValue.isNullOrEmpty() && url != null) {
            val idx = url.indexOf("?")
            if (idx > 0) {
                return url.substring(0, idx + 1) + "cat_ext=" +
                    Base64.getUrlEncoder().encodeToString(extValue.toByteArray()) +
                    "&" + url.substring(idx + 1)
            }
        }
        return url
    }
}
