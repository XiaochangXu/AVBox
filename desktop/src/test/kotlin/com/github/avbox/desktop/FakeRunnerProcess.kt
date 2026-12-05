package com.github.avbox.desktop

import com.github.avbox.desktop.python.PyProcess
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue

class FakeRunnerProcess : PyProcess {

    private object Eof

    private val pending = LinkedBlockingQueue<Any>()

    val requests = CopyOnWriteArrayList<JSONObject>()

    val handles = LinkedHashSet<String>()

    val hangOps = HashSet<String>()

    var alive = true

    var startCount = 0

    var homeReply: String = """{"class":[{"type_id":"1","type_name":"电影"}],"cacheHit":{"hit":1}}"""

    var failStart = false

    private var handleSeq = 0

    override fun isAlive(): Boolean = alive

    override fun writeLine(line: String) {
        if (!alive) throw IllegalStateException("fake runner is dead")
        val request = JSONObject(line)
        requests.add(request)
        if (hangOps.contains(request.optString("op"))) return
        pending.put(respond(request).toString())
    }

    override fun readLine(): String? {
        val item = pending.take()
        return if (item === Eof) null else item as String
    }

    override fun close() {
        alive = false
    }

    fun die() {
        alive = false
        pending.put(Eof)
    }

    fun ops(): List<String> = requests.map { it.optString("op") }

    private fun respond(request: JSONObject): JSONObject {
        val response = JSONObject()
        response.put("rid", request.optInt("rid", -1))
        when (request.optString("op")) {
            "config" -> response.put("ok", true)
            "ping" -> {
                response.put("ok", true)
                response.put("result", JSONObject().put("pong", true).put("handles", handles.size))
            }
            "start" -> {
                if (failStart) {
                    response.put("ok", false)
                    response.put("error", "plugin download failed")
                } else {
                    startCount++
                    handleSeq++
                    val handle = "h$handleSeq"
                    handles.add(handle)
                    response.put("ok", true)
                    response.put(
                        "result",
                        JSONObject()
                            .put("handle", handle)
                            .put("name", "假源")
                            .put("dependences", JSONArray()),
                    )
                }
            }
            "destroy" -> {
                handles.remove(request.optString("handle"))
                response.put("ok", true)
            }
            else -> {
                val handle = request.optString("handle")
                if (!handles.contains(handle)) {
                    response.put("ok", false)
                    response.put("error", "unknown handle: $handle")
                } else {
                    response.put("ok", true)
                    response.put("result", replyOf(request.optString("op")))
                }
            }
        }
        return response
    }

    private fun replyOf(op: String): Any {
        if (op == "home") return homeReply
        if (op == "proxy") {
            return JSONArray()
                .put(200)
                .put("application/octet-stream")
                .put(JSONObject().put("\$b64", "AAEC"))
                .put(JSONObject().put("x-probe", "1"))
        }
        return "{}"
    }
}

class FakeLauncher : PyProcessLauncher {

    val instances = CopyOnWriteArrayList<FakeRunnerProcess>()

    override fun launch() = FakeRunnerProcess().also { instances.add(it) }

    fun latest(): FakeRunnerProcess = instances.last()
}
