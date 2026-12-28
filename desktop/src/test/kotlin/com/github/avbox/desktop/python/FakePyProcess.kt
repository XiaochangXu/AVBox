package com.github.avbox.desktop.python

import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue

class FakePyProcess(
    private val responder: ((JSONObject) -> List<String>)? = null,
) : PyProcess {

    private object Eof

    private val pending = LinkedBlockingQueue<Any>()

    val written = CopyOnWriteArrayList<String>()

    var alive = true

    override fun isAlive(): Boolean = alive

    override fun writeLine(line: String) {
        written.add(line)
        val request = try {
            JSONObject(line)
        } catch (th: Throwable) {
            return
        }
        responder?.invoke(request)?.forEach { pending.put(it) }
    }

    override fun readLine(): String? {
        val item = pending.take()
        return if (item === Eof) null else item as String
    }

    override fun close() {
        alive = false
    }

    fun push(line: String) {
        pending.put(line)
    }

    fun endStream() {
        pending.put(Eof)
    }
}

internal fun replyTo(request: JSONObject, result: Any?, ok: Boolean = true, error: String? = null): String {
    val response = JSONObject()
    response.put("rid", request.getInt("rid"))
    response.put("ok", ok)
    if (result != null) response.put("result", result)
    if (error != null) response.put("error", error)
    return response.toString()
}
