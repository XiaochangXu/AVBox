package com.github.avbox.desktop

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer

internal object DesktopWin32 {

    const val GWL_HWNDPARENT = -8

    private const val SWP_NOSIZE = 0x0001

    private const val SWP_NOMOVE = 0x0002

    private const val SWP_NOACTIVATE = 0x0010

    interface User32 : Library {
        fun SetWindowLongPtrW(hwnd: Pointer, index: Int, value: Long): Long
        fun SetWindowRgn(hwnd: Pointer, region: Pointer?, redraw: Int): Int
        fun SetWindowPos(hwnd: Pointer, insertAfter: Pointer?, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Int
    }

    interface Gdi32 : Library {
        fun CreateRoundRectRgn(left: Int, top: Int, right: Int, bottom: Int, width: Int, height: Int): Pointer?
        fun DeleteObject(handle: Pointer): Int
    }

    private val user32: User32 by lazy { Native.load("user32", User32::class.java) }

    private val gdi32: Gdi32 by lazy { Native.load("gdi32", Gdi32::class.java) }

    fun hwndOf(component: java.awt.Component): Pointer? = Native.getComponentPointer(component)

    fun forceOwner(hwnd: Pointer?, owner: Pointer?) {
        if (hwnd == null) return
        user32.SetWindowLongPtrW(hwnd, GWL_HWNDPARENT, owner?.let { Pointer.nativeValue(it) } ?: 0L)
    }

    fun placeBelow(below: Pointer?, above: Pointer?) {
        if (below == null) return
        user32.SetWindowPos(below, above, 0, 0, 0, 0, SWP_NOSIZE or SWP_NOMOVE or SWP_NOACTIVATE)
    }

    fun applyRoundedRegion(hwnd: Pointer?, width: Int, height: Int, radius: Int) {
        if (hwnd == null || width <= 0 || height <= 0) return
        if (radius <= 0) {
            user32.SetWindowRgn(hwnd, null, 1)
            return
        }
        val region = gdi32.CreateRoundRectRgn(0, 0, width + 1, height + 1, radius * 2, radius * 2) ?: return
        if (user32.SetWindowRgn(hwnd, region, 1) == 0) gdi32.DeleteObject(region)
    }

    fun clearRegion(hwnd: Pointer?) {
        if (hwnd == null) return
        user32.SetWindowRgn(hwnd, null, 1)
    }
}
