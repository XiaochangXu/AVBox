package com.github.avbox.osc.bean

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyRuleTest {

    private fun rule(urls: String, hosts: String = "[\"a.example.com\"]"): ProxyRule {
        val json = JsonParser.parseString("[{\"name\":\"p\",\"hosts\":$hosts,\"urls\":$urls}]")
        val rules = ProxyRule.arrayFrom(json)
        assertEquals(1, rules.size)
        return rules[0].also { it.init() }
    }

    @Test
    fun buildsHttpAndSocksProxies() {
        val proxies = rule("[\"http://1.2.3.4:8080\",\"socks5://5.6.7.8:1080\"]").getProxies()
        assertEquals(2, proxies.size)
        assertEquals(java.net.Proxy.Type.HTTP, proxies[0].type())
        assertEquals(java.net.Proxy.Type.SOCKS, proxies[1].type())
        assertEquals(8080, (proxies[0].address() as java.net.InetSocketAddress).port)
    }

    @Test
    fun dropsUnparsableOrPortlessUrls() {
        assertTrue(rule("[\"not a url\",\"http://no-port.example.com\",\"http://1.2.3.4:8080\"]").getProxies().size == 1)
        assertTrue(rule("[\"\"]").getProxies().isEmpty())
    }

    @Test
    fun readsUserInfoForMatchingHost() {
        val rule = rule("[\"http://user:pwd@1.2.3.4:8080\"]", "[\"1.2.3.4\"]")
        assertEquals("user:pwd", rule.getUserInfo("1.2.3.4"))
        assertEquals("user:pwd", rule.getUserInfo("1.2.3.4"))
        assertEquals(null, rule.getUserInfo("other.example.com"))
    }

    @Test
    fun keepsLenientParsingForUnderscoreAndNonAsciiHosts() {
        val proxies = rule("[\"http://my_host:8080\",\"http://例子.com:1080\"]").getProxies()
        assertEquals(2, proxies.size)
        assertEquals("my_host", (proxies[0].address() as java.net.InetSocketAddress).hostString)
        assertEquals("例子.com", (proxies[1].address() as java.net.InetSocketAddress).hostString)
        assertEquals(java.net.Proxy.Type.SOCKS, rule("[\"socks5://my_host:1080\"]").getProxies()[0].type())
    }

    @Test
    fun readsUserInfoInLenientPath() {
        val rule = rule("[\"http://user:pwd@my_host:8080\"]", "[\"my_host\"]")
        assertEquals("user:pwd", rule.getUserInfo("my_host"))
    }

    @Test
    fun dropsGarbledUrlsEvenInLenientPath() {
        assertTrue(rule("[\"http://h ost:8080\",\"http://host:8080|\"]").getProxies().isEmpty())
    }

    @Test
    fun marksWildcardHosts() {
        val wildcard = rule("[\"http://1.2.3.4:8080\"]", "[\"*.example.com\"]")
        val plain = rule("[\"http://1.2.3.4:8080\"]", "[\"a.example.com\"]")
        assertTrue(wildcard > plain)
    }
}
