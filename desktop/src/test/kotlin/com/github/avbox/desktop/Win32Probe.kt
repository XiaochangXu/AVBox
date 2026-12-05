package com.github.avbox.desktop

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.awt.Rectangle

internal object Win32Probe {

    const val GWL_EXSTYLE = -20
    const val WS_EX_APPWINDOW = 0x00040000
    const val WS_EX_LAYERED = 0x00080000
    const val SW_MINIMIZE = 6
    const val SW_RESTORE = 9

    const val GWL_HWNDPARENT = -8
    private const val GW_OWNER = 4

    interface Win32Callback : Callback {
        fun callback(hwnd: Pointer, lParam: Pointer?): Boolean
    }

    interface User32 : Library {
        fun GetWindow(hwnd: Pointer, command: Int): Pointer?
        fun IsWindowVisible(hwnd: Pointer): Boolean
        fun ShowWindow(hwnd: Pointer, command: Int): Boolean
        fun GetWindowLongPtrW(hwnd: Pointer, index: Int): Long
        fun SetWindowLongPtrW(hwnd: Pointer, index: Int, value: Long): Long
        fun GetWindowRect(hwnd: Pointer, rect: WinRect): Boolean
        fun EnumWindows(callback: Win32Callback, lParam: Pointer?): Boolean
    }

    class WinRect : Structure() {
        @JvmField var left: Int = 0
        @JvmField var top: Int = 0
        @JvmField var right: Int = 0
        @JvmField var bottom: Int = 0

        override fun getFieldOrder(): List<String> = listOf("left", "top", "right", "bottom")
    }

    private val user32: User32 by lazy { Native.load("user32", User32::class.java) }

    fun hwndOf(component: java.awt.Component): Pointer? = Native.getComponentPointer(component)

    fun isVisible(hwnd: Pointer): Boolean = user32.IsWindowVisible(hwnd)

    fun showWindow(hwnd: Pointer, command: Int) {
        user32.ShowWindow(hwnd, command)
    }

    fun exStyle(hwnd: Pointer): Long = user32.GetWindowLongPtrW(hwnd, GWL_EXSTYLE)

    fun isLayered(hwnd: Pointer): Boolean = (exStyle(hwnd) and WS_EX_LAYERED.toLong()) != 0L

    fun hasAppWindowStyle(hwnd: Pointer): Boolean = (exStyle(hwnd) and WS_EX_APPWINDOW.toLong()) != 0L

    fun ownerOf(hwnd: Pointer): Pointer? = user32.GetWindow(hwnd, GW_OWNER)

    fun forceOwner(hwnd: Pointer, owner: Pointer?) {
        user32.SetWindowLongPtrW(hwnd, GWL_HWNDPARENT, owner?.let { Pointer.nativeValue(it) } ?: 0L)
    }

    fun nativeValue(hwnd: Pointer): Long = Pointer.nativeValue(hwnd)

    fun bounds(hwnd: Pointer): Rectangle {
        val rect = WinRect()
        user32.GetWindowRect(hwnd, rect)
        rect.read()
        return Rectangle(rect.left, rect.top, rect.right - rect.left, rect.bottom - rect.top)
    }

    fun topLevelWindows(): List<Pointer> {
        val ordered = mutableListOf<Pointer>()
        val callback = object : Win32Callback {
            override fun callback(hwnd: Pointer, lParam: Pointer?): Boolean {
                if (user32.IsWindowVisible(hwnd)) ordered += hwnd
                return true
            }
        }
        user32.EnumWindows(callback, null)
        return ordered
    }

    fun topLevelsAt(x: Int, y: Int): List<Pointer> {
        val point = java.awt.Point(x, y)
        return topLevelWindows().filter { bounds(it).contains(point) }
    }

    fun topValueAt(x: Int, y: Int): Long =
        topLevelsAt(x, y).firstOrNull()?.let { nativeValue(it) } ?: 0L
}
