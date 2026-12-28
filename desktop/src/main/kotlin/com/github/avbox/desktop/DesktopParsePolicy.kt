package com.github.avbox.desktop

import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.util.ConfigDefaults

internal object DesktopParsePolicy {

    enum class Mode { Bean, Direct, Unsupported }

    class Decision(val mode: Mode, val bean: ParseBean? = null)

    fun decide(
        parses: List<ParseBean>,
        flags: List<String>,
        flag: String?,
        jx: Boolean,
        playUrl: String,
        url: String,
    ): Decision {
        val useDefault = jx || (playUrl.isEmpty() && !flag.isNullOrEmpty() && flags.contains(flag))
        val bean = when {
            useDefault -> parses.firstOrNull { it.isDefault } ?: parses.firstOrNull()
            playUrl.startsWith("json:") -> ParseBean().apply {
                type = 1
                this.url = playUrl.substring(5)
            }

            playUrl.startsWith("parse:") -> parses.firstOrNull { it.name == playUrl.substring(6) }
            else -> null
        }
        if (bean == null || bean.type == SNIFF_TYPE) {
            return if (ConfigDefaults.isVideoFormat(url)) Decision(Mode.Direct) else Decision(Mode.Unsupported)
        }
        return Decision(Mode.Bean, bean)
    }

    private const val SNIFF_TYPE = 0
}
