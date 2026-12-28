package com.github.avbox.desktop.python

import org.json.JSONObject
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class PyReply(
    val id: Int,
    val ok: Boolean,
    val result: Any?,
    val error: String?,
)

class PyClient(
    private val process: PyProcess,
    private val defaultTimeoutMs: Long = DEFAULT_TIMEOUT_MS,
) : Closeable {

    private val requestIds = AtomicInteger()

    private val pending = ConcurrentHashMap<Int, LinkedBlockingQueue<JSONObject>>()

    private val closed = AtomicBoolean(false)

    private val reader = Thread({ readLoop() }, "py-client-reader").apply {
        isDaemon = true
        start()
    }

    fun call(op: String, params: Map<String, Any?> = emptyMap(), timeoutMs: Long = defaultTimeoutMs): PyReply {
        val id = requestIds.incrementAndGet()
        val slot = LinkedBlockingQueue<JSONObject>(1)
        pending[id] = slot
        val payload = LinkedHashMap<String, Any?>(params)
        payload[ENVELOPE_ID] = id
        payload["op"] = op
        try {
            process.writeLine(PyWire.encodeLine(payload))
        } catch (th: Throwable) {
            pending.remove(id)
            throw PyProcessDeadException("py write failed: " + th.message)
        }
        if (closed.get()) {
            pending.remove(id)
            throw PyProcessDeadException("py process closed before request: $op")
        }
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        val remainingMs = (deadline - System.nanoTime()) / 1_000_000L
        val message = try {
            slot.poll(remainingMs.coerceAtLeast(1), TimeUnit.MILLISECONDS)
        } finally {
            pending.remove(id)
        }
        if (message == null) {
            throw PyTimeoutException("py request timed out: $op (${timeoutMs}ms)")
        }
        if (message.has(EOF_MARKER)) {
            throw PyProcessDeadException("py process closed while waiting: $op")
        }
        val error = if (message.has("error")) message.optString("error") else null
        return PyReply(id, message.optBoolean("ok", false), PyWire.fromWire(message.opt("result")), error)
    }

    fun send(op: String, params: Map<String, Any?> = emptyMap()): Int {
        val id = requestIds.incrementAndGet()
        val payload = LinkedHashMap<String, Any?>(params)
        payload[ENVELOPE_ID] = id
        payload["op"] = op
        process.writeLine(PyWire.encodeLine(payload))
        return id
    }

    override fun close() {
        reader.interrupt()
        process.close()
        broadcastEof()
    }

    private fun readLoop() {
        while (true) {
            val line = try {
                process.readLine()
            } catch (th: Throwable) {
                null
            }
            if (line == null) break
            val text = line.trim()
            if (text.isEmpty()) continue
            val message = try {
                JSONObject(text)
            } catch (th: Throwable) {
                continue
            }
            pending[message.optInt(ENVELOPE_ID, -1)]?.offer(message)
        }
        broadcastEof()
    }

    private fun broadcastEof() {
        closed.set(true)
        val marker = JSONObject().put(EOF_MARKER, true)
        for (slot in pending.values) {
            slot.offer(marker)
        }
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 20_000L
        const val EOF_MARKER = "\$eof"
        const val ENVELOPE_ID = "rid"
    }
}
