package com.github.avbox.desktop.node

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopNodeRouteTest {

    @Test
    fun parsesSourceAndRoute() {
        val route = requireNotNull(DesktopNodeRoute.parse("node:https://host/lmentor/index.js.md5#/spider/douban/3"))
        assertEquals("https://host/lmentor/index.js.md5", route.source)
        assertEquals("/spider/douban/3", route.path)
        assertEquals("douban", route.key)
        assertEquals("/spider/douban/3/home", route.pathOf("home"))
        assertEquals("/spider/douban/3/proxy/quark/s1", route.pathOf("/proxy/quark/s1"))
    }

    @Test
    fun buildsApiRoundTrip() {
        val api = DesktopNodeRoute.of("https://host/cat/index.js.md5", "/spider/wogg/3")
        assertEquals("node:https://host/cat/index.js.md5#/spider/wogg/3", api)
        assertEquals("wogg", DesktopNodeRoute.parse(api)?.key)
    }

    @Test
    fun keepsRouteQuery() {
        val route = requireNotNull(DesktopNodeRoute.parse("node:https://host/a.js#/spider/a/3?token=1"))
        assertEquals("/spider/a/3", route.path)
        assertEquals("?token=1", route.query)
        assertEquals("a", route.key)
        assertEquals("/spider/a/3/home?token=1", route.pathOf("home"))
    }

    @Test
    fun buildsAndParsesQueryRoundTrip() {
        val api = DesktopNodeRoute.of("https://host/a.js", "/spider/a/3?token=1")
        assertEquals("node:https://host/a.js#/spider/a/3?token=1", api)
        val route = requireNotNull(DesktopNodeRoute.parse(api))
        assertEquals("?token=1", route.query)
        assertEquals("/spider/a/3/home?token=1", route.pathOf("home"))
    }

    @Test
    fun acceptsAnySpiderTypeSegment() {
        assertEquals("a", DesktopNodeRoute.parse("node:https://host/a.js#/spider/a/4")?.key)
        assertEquals("a", DesktopNodeRoute.parse("node:https://host/a.js#/spider/a/1")?.key)
    }

    @Test
    fun acceptsSubRouteAfterType() {
        val route = requireNotNull(DesktopNodeRoute.parse("node:https://host/a.js#/spider/alist-video/3/server/acc1"))
        assertEquals("alist-video", route.key)
        assertEquals("/spider/alist-video/3/server/acc1", route.path)
        assertEquals("/spider/alist-video/3/server/acc1/home", route.pathOf("home"))
    }

    @Test
    fun rejectsPlainJsAndBrokenRoutes() {
        assertNull("普通 js 地址不是声明式 node 路由", DesktopNodeRoute.parse("https://host/cat/index.js"))
        assertNull("缺少 bundle 地址", DesktopNodeRoute.parse("node:/spider/a/3"))
        assertNull("缺少路由", DesktopNodeRoute.parse("node:https://host/a.js#"))
        assertNull("非 /spider 路由", DesktopNodeRoute.parse("node:https://host/a.js#/foo/a/3"))
        assertNull("非数字 type 段", DesktopNodeRoute.parse("node:https://host/a.js#/spider/a/x"))
    }

    @Test
    fun acceptsRouteWithoutLeadingSlash() {
        assertEquals("a", DesktopNodeRoute.parse("node:https://host/a.js#spider/a/3")?.key)
    }
}
