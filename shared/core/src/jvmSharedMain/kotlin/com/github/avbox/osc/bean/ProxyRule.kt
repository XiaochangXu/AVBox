package com.github.avbox.osc.bean

import com.github.avbox.osc.util.AppLog
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken

import java.lang.reflect.Type
import java.net.InetSocketAddress
import java.net.URI
import java.util.ArrayList
import java.util.Collections
import kotlin.jvm.Transient

class ProxyRule : Comparable<ProxyRule> {

    @field:SerializedName("name")
    private var name: String? = null

    @field:SerializedName("hosts")
    private var hosts: MutableList<String>? = null

    @field:SerializedName("urls")
    private var urls: MutableList<String>? = null

    @field:Transient
    private var proxies: MutableList<java.net.Proxy>? = null

    @field:Transient
    private var targets: MutableList<Target>? = null

    @field:Transient
    private var wildcard: Boolean = false

    private class Target(val scheme: String, val host: String, val port: Int, val userInfo: String?)

    fun init() {
        wildcard = false
        for (host in getHosts()) {
            val hostItem: String? = host
            if (hostItem != null && hostItem.indexOf('*') >= 0) {
                wildcard = true
                break
            }
        }
        targets = ArrayList()
        for (url in getUrls()) {
            if (url.isNullOrEmpty()) continue
            val target = parseTarget(url) ?: continue
            targets?.add(target)
        }
        proxies = ArrayList()
        for (target in targets.orEmpty()) {
            val proxy = create(target)
            if (proxy != null) proxies?.add(proxy)
        }
    }

    fun getName(): String {
        return name ?: ""
    }

    fun getHosts(): MutableList<String> {
        return hosts ?: Collections.emptyList()
    }

    fun getUrls(): MutableList<String> {
        return urls ?: Collections.emptyList()
    }

    fun getProxies(): MutableList<java.net.Proxy> {
        return proxies ?: Collections.emptyList()
    }

    fun getUserInfo(host: String?): String? {
        if (targets == null || host == null) return null
        for (target in targets.orEmpty()) {
            if (host.equals(target.host, true)) {
                val userInfo = target.userInfo
                if (!userInfo.isNullOrEmpty()) return userInfo
            }
        }
        return null
    }

    private fun create(target: Target): java.net.Proxy? {
        val address = InetSocketAddress.createUnresolved(target.host, target.port)
        if (isScheme(target, "http")) return java.net.Proxy(java.net.Proxy.Type.HTTP, address)
        if (isScheme(target, "socks")) return java.net.Proxy(java.net.Proxy.Type.SOCKS, address)
        return null
    }

    private fun isScheme(target: Target, scheme: String): Boolean {
        return target.scheme.startsWith(scheme)
    }

    private fun parseTarget(url: String): Target? {
        val strict = strictTarget(url)
        if (strict != null) return strict
        return looseTarget(url) ?: run {
            AppLog.d("ProxyRule", "drop invalid proxy url")
            null
        }
    }

    private fun strictTarget(url: String): Target? {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val port = uri.port
            if (port <= 0) return null
            Target(scheme, host, port, uri.userInfo)
        } catch (e: Exception) {
            null
        }
    }

    private fun looseTarget(url: String): Target? {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = url.substring(0, schemeEnd)
        var rest = url.substring(schemeEnd + 3)
        val cut = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (cut >= 0) rest = rest.substring(0, cut)
        var userInfo: String? = null
        val at = rest.lastIndexOf('@')
        if (at >= 0) {
            userInfo = rest.substring(0, at)
            rest = rest.substring(at + 1)
        }
        val colon = rest.lastIndexOf(':')
        if (colon <= 0) return null
        val host = rest.substring(0, colon)
        val port = rest.substring(colon + 1).trim().toIntOrNull() ?: return null
        if (host.isEmpty() || port <= 0) return null
        if (host.any { it.isWhitespace() }) return null
        return Target(scheme, host, port, userInfo)
    }

    override fun compareTo(other: ProxyRule): Int {
        return java.lang.Boolean.compare(this.wildcard, other.wildcard)
    }

    companion object {

        @JvmStatic
        fun arrayFrom(element: JsonElement?): List<ProxyRule> {
            return try {
                val listType: Type = object : TypeToken<List<ProxyRule>>() {}.type
                val items: List<ProxyRule>? = Gson().fromJson(element, listType)
                items ?: Collections.emptyList()
            } catch (e: Exception) {
                Collections.emptyList()
            }
        }
    }
}
