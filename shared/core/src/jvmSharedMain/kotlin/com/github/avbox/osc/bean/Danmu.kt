package com.github.avbox.osc.bean

import org.w3c.dom.Element
import org.xml.sax.InputSource

import java.io.StringReader
import java.util.Collections
import java.util.regex.Pattern
import javax.xml.parsers.DocumentBuilderFactory

class Danmu {
    private val data: MutableList<Data> = ArrayList()

    fun getData(): List<Data> = if (data.isEmpty()) Collections.emptyList<Data>() else data

    class Data(paramValue: String?, textValue: String?) {
        private val param: String? = paramValue
        private val text: String? = textValue

        fun getParam(): String = param ?: ""

        fun getText(): String = text ?: ""
    }

    companion object {
        private val D_TAG_PATTERN = Pattern.compile(
            "<d\\s+[^>]*\\bp\\s*=\\s*(['\"])(.*?)\\1[^>]*>(.*?)</d>",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )

        @JvmStatic
        fun fromXml(xml: String?): Danmu {
            val danmu = Danmu()
            if (xml.isNullOrEmpty()) return danmu
            val fixedXml = escapeIllegalEntities(xml)
            if (parseByDom(danmu, fixedXml)) return danmu
            danmu.data.clear()
            parseByTag(danmu, xml)
            return danmu
        }

        private fun parseByDom(danmu: Danmu, xml: String): Boolean {
            try {
                val factory = DocumentBuilderFactory.newInstance()
                factory.isNamespaceAware = false
                factory.isExpandEntityReferences = false
                setFeatureQuietly(factory, "http://xml.org/sax/features/external-general-entities", false)
                setFeatureQuietly(factory, "http://xml.org/sax/features/external-parameter-entities", false)
                val document = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
                val nodes = document.getElementsByTagName("d")
                for (i in 0 until nodes.length) {
                    val element = nodes.item(i) as? Element ?: continue
                    val param = element.getAttribute("p")
                    val text = element.textContent
                    if (!param.isNullOrEmpty() && !text.isNullOrEmpty()) {
                        danmu.data.add(Data(param, text))
                    }
                }
                return danmu.data.isNotEmpty()
            } catch (th: Throwable) {
                return false
            }
        }

        private fun setFeatureQuietly(factory: DocumentBuilderFactory, feature: String, value: Boolean) {
            try {
                factory.setFeature(feature, value)
            } catch (ignored: Throwable) {
            }
        }

        private fun parseByTag(danmu: Danmu, xml: String) {
            val matcher = D_TAG_PATTERN.matcher(xml)
            while (matcher.find()) {
                val param = decodeXmlString(matcher.group(2))
                val text = matcher.group(3)
                if (!param.isNullOrEmpty() && !text.isNullOrEmpty()) {
                    danmu.data.add(Data(param, text))
                }
            }
        }

        private fun escapeIllegalEntities(xml: String): String {
            val builder = StringBuilder(xml.length)
            val length = xml.length
            for (i in 0 until length) {
                val ch = xml[i]
                if (ch == '&' && !isLegalEntity(xml, i + 1)) {
                    builder.append("&amp;")
                } else {
                    builder.append(ch)
                }
            }
            return builder.toString()
        }

        private fun isLegalEntity(text: String, start: Int): Boolean {
            val end = text.indexOf(';', start)
            if (end < 0 || end - start > 10) return false
            val entity = text.substring(start, end)
            if ("amp" == entity || "lt" == entity || "gt" == entity ||
                "quot" == entity || "apos" == entity
            ) {
                return true
            }
            if (entity.startsWith("#x") || entity.startsWith("#X")) {
                return isHexNumber(entity, 2)
            }
            return entity.startsWith("#") && isDecimalNumber(entity, 1)
        }

        private fun isDecimalNumber(text: String, start: Int): Boolean {
            if (text.length <= start) return false
            for (i in start until text.length) {
                if (!Character.isDigit(text[i])) return false
            }
            return true
        }

        private fun isHexNumber(text: String, start: Int): Boolean {
            if (text.length <= start) return false
            for (i in start until text.length) {
                val ch = text[i]
                if (!Character.isDigit(ch) &&
                    (ch < 'a' || ch > 'f') &&
                    (ch < 'A' || ch > 'F')
                ) {
                    return false
                }
            }
            return true
        }

        private fun decodeXmlString(text: String?): String {
            if (text.isNullOrEmpty()) return ""
            return text.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&gt;", ">")
                .replace("&lt;", "<")
        }
    }
}
