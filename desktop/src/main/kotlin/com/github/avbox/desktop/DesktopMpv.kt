package com.github.avbox.desktop

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import com.sun.jna.ptr.PointerByReference
import java.io.File

internal object DesktopMpv {

    const val FORMAT_FLAG = 3

    const val FORMAT_INT64 = 4

    const val FORMAT_DOUBLE = 5

    const val EVENT_SHUTDOWN = 1

    const val EVENT_LOG_MESSAGE = 2

    const val EVENT_START_FILE = 6

    const val EVENT_END_FILE = 7

    const val EVENT_FILE_LOADED = 8

    const val EVENT_SEEK = 20

    const val EVENT_PLAYBACK_RESTART = 21

    const val END_FILE_REASON_EOF = 0

    const val END_FILE_REASON_ERROR = 4

    const val RENDER_PARAM_API_TYPE = 1

    const val RENDER_PARAM_SW_SIZE = 17

    const val RENDER_PARAM_SW_FORMAT = 18

    const val RENDER_PARAM_SW_STRIDE = 19

    const val RENDER_PARAM_SW_POINTER = 20

    const val RENDER_UPDATE_FRAME = 1L

    const val SW_FORMAT = "rgb0"

    const val BYTES_PER_PIXEL = 4

    const val MAX_RENDER_WIDTH = 1920

    const val MAX_RENDER_HEIGHT = 1080

    private const val LIBRARY_FILE_NAME = "libmpv-2.dll"

    private const val PARAM_BYTES = 16L

    private const val EVENT_ID_OFFSET = 0L

    private const val EVENT_ERROR_OFFSET = 4L

    private const val EVENT_DATA_OFFSET = 16L

    private const val END_FILE_REASON_OFFSET = 0L

    private const val LOG_PREFIX_OFFSET = 0L

    private const val LOG_LEVEL_OFFSET = 8L

    private const val LOG_TEXT_OFFSET = 16L

    interface Mpv : Library {
        fun mpv_create(): Pointer?
        fun mpv_initialize(ctx: Pointer): Int
        fun mpv_terminate_destroy(ctx: Pointer)
        fun mpv_set_option_string(ctx: Pointer, name: String, value: String): Int
        fun mpv_set_property_string(ctx: Pointer, name: String, value: String): Int
        fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
        fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int
        fun mpv_command(ctx: Pointer, args: StringArray): Int
        fun mpv_wait_event(ctx: Pointer, timeoutSeconds: Double): Pointer?
        fun mpv_request_log_messages(ctx: Pointer, level: String): Int
        fun mpv_free(data: Pointer)
        fun mpv_render_context_create(res: PointerByReference, mpv: Pointer, params: Pointer): Int
        fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int
        fun mpv_render_context_update(ctx: Pointer): Long
        fun mpv_render_context_free(ctx: Pointer)
    }

    @Volatile
    private var loaded: Mpv? = null

    @Volatile
    private var loadFailed = false

    fun libraryFile(): File? {
        val explicit = System.getenv("AVBOX_MPV")
        val candidates = buildList {
            if (!explicit.isNullOrBlank()) {
                val raw = File(explicit)
                add(if (raw.isDirectory) File(raw, LIBRARY_FILE_NAME) else raw)
            }
            add(File("runtime/mpv/$LIBRARY_FILE_NAME"))
            add(File("desktop/runtime/mpv/$LIBRARY_FILE_NAME"))
            val home = appHome()
            if (home != null) {
                add(File(home, "runtime/mpv/$LIBRARY_FILE_NAME"))
                add(File(home, "app/runtime/mpv/$LIBRARY_FILE_NAME"))
            }
        }
        return candidates.firstOrNull { it.isFile }
    }

    fun load(): Mpv? {
        loaded?.let { return it }
        if (loadFailed) return null
        val file = libraryFile()
        if (file == null) {
            loadFailed = true
            return null
        }
        return try {
            Native.load(
                file.absolutePath,
                Mpv::class.java,
                mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"),
            ).also { loaded = it }
        } catch (th: Throwable) {
            loadFailed = true
            null
        }
    }

    fun eventId(event: Pointer): Int = event.getInt(EVENT_ID_OFFSET)

    fun eventError(event: Pointer): Int = event.getInt(EVENT_ERROR_OFFSET)

    fun eventEndFileReason(event: Pointer): Int {
        val data = event.getPointer(EVENT_DATA_OFFSET) ?: return -1
        return data.getInt(END_FILE_REASON_OFFSET)
    }

    class LogMessage(val prefix: String, val level: String, val text: String)

    fun eventLogMessage(event: Pointer): LogMessage? {
        val data = event.getPointer(EVENT_DATA_OFFSET) ?: return null
        val prefix = data.readUtf8(LOG_PREFIX_OFFSET) ?: return null
        val level = data.readUtf8(LOG_LEVEL_OFFSET).orEmpty()
        val text = data.readUtf8(LOG_TEXT_OFFSET).orEmpty()
        return LogMessage(prefix, level, text)
    }

    private fun Pointer.readUtf8(offset: Long): String? = getPointer(offset)?.getString(0, Charsets.UTF_8.name())

    fun args(vararg values: String): StringArray = StringArray(arrayOf(*values), "UTF-8")

    fun paramBlock(vararg entries: Pair<Int, Pointer?>): Memory {
        val memory = Memory(PARAM_BYTES * (entries.size + 1))
        entries.forEachIndexed { index, entry ->
            val base = PARAM_BYTES * index
            memory.setInt(base, entry.first)
            memory.setPointer(base + 8, entry.second)
        }
        val tail = PARAM_BYTES * entries.size
        memory.setInt(tail, 0)
        memory.setPointer(tail + 8, null)
        return memory
    }

    fun utf8(text: String): Memory {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val memory = Memory((bytes.size + 1).toLong())
        memory.write(0L, bytes, 0, bytes.size)
        memory.setByte(bytes.size.toLong(), 0)
        return memory
    }

    fun renderParams(): Memory = paramBlock(RENDER_PARAM_API_TYPE to ApiTypeSw)

    private val ApiTypeSw: Memory by lazy { utf8("sw") }

    private fun appHome(): File? {
        val home = System.getProperty("java.home").orEmpty()
        if (home.isEmpty()) return null
        return File(home).parentFile
    }
}

internal data class SwFrameSize(val width: Int, val height: Int)

internal class MpvSwTarget(val width: Int, val height: Int) {

    val size: Memory = Memory(8).apply {
        setInt(0L, width)
        setInt(4L, height)
    }

    private val format: Memory = DesktopMpv.utf8(DesktopMpv.SW_FORMAT)

    private val stride: Memory = Memory(8).apply { setLong(0L, strideBytes().toLong()) }

    val buffer: Memory = Memory(width.toLong() * DesktopMpv.BYTES_PER_PIXEL * height)

    val params: Memory = DesktopMpv.paramBlock(
        DesktopMpv.RENDER_PARAM_SW_SIZE to size,
        DesktopMpv.RENDER_PARAM_SW_FORMAT to format,
        DesktopMpv.RENDER_PARAM_SW_STRIDE to stride,
        DesktopMpv.RENDER_PARAM_SW_POINTER to buffer,
    )

    fun strideBytes(): Int = width * DesktopMpv.BYTES_PER_PIXEL

    fun byteCount(): Int = strideBytes() * height

    fun readPixels(target: ByteArray) {
        val length = minOf(target.size, byteCount())
        buffer.read(0L, target, 0, length)
    }

    companion object {

        fun fit(displayWidth: Int, displayHeight: Int, videoWidth: Int, videoHeight: Int): MpvSwTarget {
            val size = fitSize(displayWidth, displayHeight, videoWidth, videoHeight)
            return MpvSwTarget(size.width, size.height)
        }

        fun fitSize(displayWidth: Int, displayHeight: Int, videoWidth: Int, videoHeight: Int): SwFrameSize {
            val boxWidth = displayWidth.takeIf { it > 0 } ?: DEFAULT_BOX_WIDTH
            val boxHeight = displayHeight.takeIf { it > 0 } ?: DEFAULT_BOX_HEIGHT
            if (videoWidth <= 0 || videoHeight <= 0) {
                return cappedSize(boxWidth, boxHeight)
            }
            val scale = minOf(boxWidth.toDouble() / videoWidth, boxHeight.toDouble() / videoHeight)
                .takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            return cappedSize(
                Math.round(videoWidth * scale).toInt(),
                Math.round(videoHeight * scale).toInt(),
            )
        }

        private fun cappedSize(rawWidth: Int, rawHeight: Int): SwFrameSize {
            var width = rawWidth.coerceAtLeast(MIN_SIDE)
            var height = rawHeight.coerceAtLeast(MIN_SIDE)
            if (width > DesktopMpv.MAX_RENDER_WIDTH) {
                height = (height.toLong() * DesktopMpv.MAX_RENDER_WIDTH / width).toInt()
                width = DesktopMpv.MAX_RENDER_WIDTH
            }
            if (height > DesktopMpv.MAX_RENDER_HEIGHT) {
                width = (width.toLong() * DesktopMpv.MAX_RENDER_HEIGHT / height).toInt()
                height = DesktopMpv.MAX_RENDER_HEIGHT
            }
            return SwFrameSize(width.coerceAtLeast(MIN_SIDE), height.coerceAtLeast(MIN_SIDE))
        }

        private const val MIN_SIDE = 16

        private const val DEFAULT_BOX_WIDTH = 640

        private const val DEFAULT_BOX_HEIGHT = 360
    }
}
