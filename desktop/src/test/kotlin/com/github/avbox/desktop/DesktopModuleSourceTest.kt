package com.github.avbox.desktop

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import java.io.File

class DesktopModuleSourceTest {

    @Test
    fun loadsBundledModuleFromResources() {
        val root = File(System.getProperty("java.io.tmpdir"), "avbox-mod-" + System.nanoTime())
        DesktopPlatformEnv.install(root)
        try {
            val modules = DesktopModuleSource()
            val cat = modules.load("cat.js")
            assertNotNull("cat.js 未从 resources 加载", cat)
            assertTrue("cat.js 内容异常", cat.orEmpty().length > 1000)
            val net = modules.load("net.js")
            assertNotNull("net.js 未从 resources 加载", net)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsBytecodeOnlyBundledModule() {
        val root = File(System.getProperty("java.io.tmpdir"), "avbox-mod-" + System.nanoTime())
        DesktopPlatformEnv.install(root)
        try {
            assertNull("utils.js 是 //bb 字节码，桌面不应提供", DesktopModuleSource().load("utils.js"))
        } finally {
            root.deleteRecursively()
        }
    }
}
