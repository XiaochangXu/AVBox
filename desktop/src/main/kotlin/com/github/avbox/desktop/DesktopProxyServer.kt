package com.github.avbox.desktop

import com.github.avbox.osc.net.StreamProxy
import com.github.avbox.osc.net.SuperParse
import com.github.avbox.osc.server.ControlManager
import com.github.avbox.osc.server.ServerQueryPort
import com.github.avbox.osc.server.ServerQueryPorts
import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LocalAddress
import java.io.ByteArrayInputStream

object DesktopProxyServer {

    private const val TAG = "DesktopProxyServer"

    private const val LOOPBACK = "127.0.0.1"

    @Volatile
    private var dashSlot: String? = null

    fun install(): Int {
        val manager = ControlManager.get()
        manager.bindHost = LOOPBACK
        LocalAddress.provider = { manager.getAddress(true) }
        ServerQueryPorts.ports = object : ServerQueryPort {
            override fun dashData(): String? = dashSlot

            override fun proxyLocal(params: MutableMap<String, String>): Array<Any?>? =
                toRaw(DesktopRuntime.proxyLocal(params))
        }
        StreamProxy.superParseLoader = { flag, url -> SuperParse.loadHtml(flag, url) }
        DesktopPlaybackPorts.install()
        manager.startServer()
        val port = manager.startedPort()
        if (port > 0) {
            AppLog.i("$TAG ready: http://$LOOPBACK:$port/")
        } else {
            AppLog.e(TAG, "proxy server failed to bind 9978-9999", null)
        }
        return port
    }

    fun setDashData(value: String?) {
        dashSlot = value
    }

    fun close() {
        ControlManager.get().stopServer()
        ControlManager.get().bindHost = null
        LocalAddress.provider = null
        ServerQueryPorts.ports = null
        StreamProxy.superParseLoader = null
        DesktopPlaybackPorts.close()
        dashSlot = null
    }

    private fun toRaw(payload: ProxyPayload?): Array<Any?>? {
        if (payload == null) return null
        return arrayOf(
            payload.status,
            payload.mime,
            ByteArrayInputStream(payload.body),
            payload.headers,
        )
    }
}
