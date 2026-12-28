package com.github.avbox.osc.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object BrandAvatarFiles {
    private const val AvatarFileName = "brand_avatar.png"

    private const val AvatarTempName = "brand_avatar.png.tmp"

    private const val AvatarOutputSize = 512

    fun load(context: Context): Bitmap? = runCatching {
        val file = File(context.filesDir, AvatarFileName)
        if (file.isFile) BitmapFactory.decodeFile(file.absolutePath) else null
    }.getOrNull()

    fun store(context: Context, source: Bitmap, left: Int, top: Int, size: Int): Boolean {
        val width = size.coerceAtMost(source.width - left)
        val height = size.coerceAtMost(source.height - top)
        if (left < 0 || top < 0 || width <= 0 || height <= 0) return false
        val dir = context.filesDir
        val temp = File(dir, AvatarTempName)
        return runCatching {
            val target = Bitmap.createBitmap(AvatarOutputSize, AvatarOutputSize, Bitmap.Config.ARGB_8888)
            try {
                Canvas(target).drawBitmap(
                    source,
                    Rect(left, top, left + width, top + height),
                    Rect(0, 0, AvatarOutputSize, AvatarOutputSize),
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
                )
                FileOutputStream(temp).use { out ->
                    check(target.compress(Bitmap.CompressFormat.PNG, 100, out)) { "avatar encode failed" }
                }
            } finally {
                target.recycle()
            }
            Files.move(
                temp.toPath(),
                File(dir, AvatarFileName).toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
            true
        }.getOrElse {
            temp.delete()
            false
        }
    }

    fun delete(context: Context) {
        File(context.filesDir, AvatarFileName).delete()
        File(context.filesDir, AvatarTempName).delete()
    }
}