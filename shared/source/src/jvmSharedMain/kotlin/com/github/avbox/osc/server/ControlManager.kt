package com.github.avbox.osc.server

import com.github.avbox.osc.util.LocalAddress

import java.io.IOException

class ControlManager private constructor() {

    @Volatile
    private var httpServer: RemoteServer? = null

    @Volatile
    var bindHost: String? = null

    fun getAddress(local: Boolean): String {
        if (httpServer?.isStarting() != true) {
            startServer()
        }
        val server = httpServer ?: return ""
        if (!server.isStarting()) return ""
        return if (local) server.loadAddress() else server.serverAddress()
    }

    fun startServer() {
        if (httpServer?.isStarting() == true) {
            return
        }
        do {
            val server = RemoteServer(RemoteServer.serverPort, bindHost)
            httpServer = server
            try {
                server.start()
                onProxyPortReady?.invoke(RemoteServer.serverPort)
                break
            } catch (ex: IOException) {
                RemoteServer.serverPort++
                server.stop()
            }
        } while (RemoteServer.serverPort < 9999)
    }

    fun startedPort(): Int {
        return if (httpServer?.isStarting() == true) RemoteServer.serverPort else 0
    }

    fun stopServer() {
        httpServer?.let {
            if (it.isStarting()) it.stop()
        }
        httpServer = null
    }

    companion object {
        @Volatile
        private var instance: ControlManager? = null

        @Volatile
        var onProxyPortReady: ((Int) -> Unit)? = null

        @JvmStatic
        fun get(): ControlManager {
            if (instance == null) {
                synchronized(ControlManager::class.java) {
                    if (instance == null) {
                        instance = ControlManager()
                    }
                }
            }
            return requireNotNull(instance) { "control manager instance missing" }
        }

        @JvmStatic
        fun init() {
            LocalAddress.provider = { get().getAddress(true) }
        }
    }
}
