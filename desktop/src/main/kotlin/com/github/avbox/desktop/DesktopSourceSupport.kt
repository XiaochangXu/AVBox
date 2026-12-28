package com.github.avbox.desktop

import com.github.avbox.desktop.node.DesktopNodeArtifacts
import com.github.avbox.desktop.node.DesktopNodeRoute
import com.github.avbox.osc.bean.SourceBean

internal enum class DesktopSpiderKind { Py, Node, None }

internal object DesktopSourceSupport {

    const val JAR_LABEL = "桌面版不支持（jar 源）"

    const val JAR_DETAIL = "桌面版已移除 jar 能力，请使用 py 或 md5 格式的源"

    const val TYPE_LABEL = "桌面版不支持（源类型）"

    const val TYPE_DETAIL = "桌面版只支持 py、md5 与直连 API 源"

    const val EMPTY_LABEL = "桌面版不支持（缺少地址）"

    const val EMPTY_DETAIL = "该源没有可用地址"

    const val NO_USABLE_SOURCE = "该配置里没有桌面版可用的源：只支持 py、md5 与直连 API"

    private const val PY_SUFFIX = ".py"

    private const val SPIDER_TYPE = 3

    private const val JAR_API_PREFIX = "csp_"

    private const val NODE_PREFIX = "node:"

    fun hasPySuffix(api: String): Boolean {
        val path = api.trim().substringBefore('?').substringBefore('#')
        return path.lowercase().endsWith(PY_SUFFIX)
    }

    fun spiderKind(api: String?): DesktopSpiderKind {
        val text = api?.trim().orEmpty()
        if (text.isEmpty()) return DesktopSpiderKind.None
        if (text.startsWith(NODE_PREFIX)) {
            return if (DesktopNodeRoute.parse(text) != null) DesktopSpiderKind.Node else DesktopSpiderKind.None
        }
        if (hasPySuffix(text)) return DesktopSpiderKind.Py
        if (DesktopNodeArtifacts.resolve(text) != null) return DesktopSpiderKind.Node
        return DesktopSpiderKind.None
    }

    fun unsupportedLabel(bean: SourceBean?): String? {
        if (bean == null) return null
        val api = bean.api.orEmpty()
        if (bean.type == SPIDER_TYPE) {
            return when (spiderKind(api)) {
                DesktopSpiderKind.Py, DesktopSpiderKind.Node -> null
                DesktopSpiderKind.None -> when {
                    api.isEmpty() -> EMPTY_LABEL
                    isJar(bean) -> JAR_LABEL
                    else -> TYPE_LABEL
                }
            }
        }
        if (api.isEmpty()) return EMPTY_LABEL
        return when (bean.type) {
            0, 1, 4 -> null
            else -> TYPE_LABEL
        }
    }

    fun unsupportedDetail(bean: SourceBean?): String? = when (unsupportedLabel(bean)) {
        JAR_LABEL -> JAR_DETAIL
        EMPTY_LABEL -> EMPTY_DETAIL
        TYPE_LABEL -> TYPE_DETAIL
        else -> null
    }

    fun usableCount(sources: List<SourceBean>): Int = sources.count { unsupportedLabel(it) == null }

    private fun isJar(bean: SourceBean): Boolean {
        if (!bean.jar.orEmpty().isEmpty()) return true
        return bean.api.orEmpty().startsWith(JAR_API_PREFIX)
    }
}
