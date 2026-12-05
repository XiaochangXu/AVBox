package com.github.avbox.desktop

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import com.sun.jna.ptr.PointerByReference
import java.io.File

internal object MpvProbe {

    const val FORMAT_FLAG = 3
    const val FORMAT_INT64 = 4
    const val FORMAT_DOUBLE = 5
    const val EVENT_SHUTDOWN = 1
    const val EVENT_END_FILE = 7
    const val EVENT_FILE_LOADED = 8
    const val EVENT_PLAYBACK_RESTART = 21

    private const val LIBRARY_FILE_NAME = "libmpv-2.dll"
    private const val EVENT_ID_OFFSET = 0L
    private const val EVENT_ERROR_OFFSET = 4L

    interface Mpv : Library {
        fun mpv_create(): Pointer?
        fun mpv_set_option_string(ctx: Pointer, name: String, value: String): Int
        fun mpv_initialize(ctx: Pointer): Int
        fun mpv_command(ctx: Pointer, args: StringArray): Int
        fun mpv_wait_event(ctx: Pointer, timeoutSeconds: Double): Pointer?
        fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int
        fun mpv_terminate_destroy(ctx: Pointer)
        fun mpv_render_context_create(res: PointerByReference, mpv: Pointer, params: Pointer): Int
        fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int
        fun mpv_render_context_update(ctx: Pointer): Long
        fun mpv_render_context_free(ctx: Pointer)
    }

    fun libraryFile(): File? {
        val explicit = System.getenv("AVBOX_MPV")
        val candidates = buildList {
            if (!explicit.isNullOrBlank()) {
                val raw = File(explicit)
                add(if (raw.isDirectory) File(raw, LIBRARY_FILE_NAME) else raw)
            }
            add(File("runtime/mpv/$LIBRARY_FILE_NAME"))
            add(File("desktop/runtime/mpv/$LIBRARY_FILE_NAME"))
            val appHome = appHome()
            if (appHome != null) {
                add(File(appHome, "runtime/mpv/$LIBRARY_FILE_NAME"))
                add(File(appHome, "app/runtime/mpv/$LIBRARY_FILE_NAME"))
            }
        }
        return candidates.firstOrNull { it.isFile }
    }

    fun load(): Mpv {
        val file = requireNotNull(libraryFile())
        return Native.load(
            file.absolutePath,
            Mpv::class.java,
            mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
        )
    }

    fun eventId(event: Pointer): Int = event.getInt(EVENT_ID_OFFSET)

    fun eventError(event: Pointer): Int = event.getInt(EVENT_ERROR_OFFSET)

    fun args(vararg values: String): StringArray = StringArray(arrayOf(*values), "UTF-8")

    private fun appHome(): File? {
        val home = System.getProperty("java.home").orEmpty()
        if (home.isEmpty()) return null
        return File(home).parentFile
    }
}
