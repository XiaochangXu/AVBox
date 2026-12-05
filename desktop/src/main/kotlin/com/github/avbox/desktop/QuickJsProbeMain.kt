package com.github.avbox.desktop

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.LocaleSupport
import com.github.avbox.shared.core.PlatformEnv
import com.github.catvod.crawler.js.JsHosts
import com.github.catvod.crawler.js.JsSpiderCore
import com.whl.quickjs.wrapper.QuickJsNative

import java.util.Locale

import kotlin.system.exitProcess

object QuickJsProbeMain {

    @JvmStatic
    fun main(args: Array<String>) {
        val siteKey = args.getOrNull(0) ?: exitProcess(2)
        val api = args.getOrNull(1) ?: exitProcess(2)
        val extend = args.getOrNull(2)
        Locale.setDefault(LocaleSupport.normalizeForResources(Locale.getDefault()))
        DesktopPlatformEnv.install()
        KV.install(PlatformEnv.current().store)
        HttpClients.init()
        JsHosts.install(DesktopJsHost(DesktopModuleSource(), DesktopCookieStore()))
        if (!QuickJsNative.load()) exitProcess(3)
        val core = JsSpiderCore(siteKey, api, null)
        core.siteKey = siteKey
        core.init(extend)
        core.destroy()
        exitProcess(0)
    }
}
