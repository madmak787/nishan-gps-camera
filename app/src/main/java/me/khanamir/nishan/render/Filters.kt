package me.khanamir.nishan.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import me.khanamir.nishan.core.Tune

class Look(val id: String, val label: String, val build: ColorMatrix.() -> Unit)

object Filters {
    private fun ColorMatrix.sat(v: Float) = postConcat(ColorMatrix().apply { setSaturation(v) })
    /** Contrast around mid grey, then a brightness shift, then per-channel gain. */
    private fun ColorMatrix.tone(c: Float = 1f, b: Float = 0f, r: Float = 1f, g: Float = 1f, bl: Float = 1f) {
        val t = 128f * (1 - c) + b
        postConcat(ColorMatrix(floatArrayOf(c * r, 0f, 0f, 0f, t, 0f, c * g, 0f, 0f, t, 0f, 0f, c * bl, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    }

    val all = listOf(
        Look("none", "Original") {},
        Look("clear", "Clear") { tone(1.14f, 6f); sat(1.12f) },
        Look("vivid", "Vivid") { sat(1.42f); tone(1.1f) },
        Look("daylight", "Daylight") { tone(1.04f, 14f, 1.03f, 1.01f, .97f) },
        Look("dhoop", "Dhoop") { sat(1.1f); tone(1.05f, 4f, 1.1f, 1.02f, .84f) },
        Look("monsoon", "Monsoon") { sat(.82f); tone(1.08f, -4f, .93f, 1.02f, 1.08f) },
        Look("cool", "Cool") { tone(1.03f, 2f, .94f, 1f, 1.1f) },
        Look("fade", "Fade") { sat(.72f); tone(.82f, 16f, 1.03f, 1f, .97f) },
        Look("film", "Film") { sat(.88f); tone(1.12f, -2f, 1.06f, 1f, .92f) },
        Look("mono", "Mono") { setSaturation(0f); tone(1.08f) },
        Look("noir", "Noir") { setSaturation(0f); tone(1.5f, -8f) },
        Look("document", "Document") { setSaturation(0f); tone(1.75f, 42f) },
    )

    fun matrix(t: Tune): ColorMatrix {
        val m = ColorMatrix()
        all.firstOrNull { it.id == t.filter }?.build?.invoke(m)
        if (t.sat != 0f) m.sat(1 + t.sat)
        if (t.contrast != 0f || t.bright != 0f || t.warm != 0f)
            m.tone(1 + t.contrast * .6f, t.bright * 80f, 1 + t.warm * .16f, 1f, 1 - t.warm * .16f)
        return m
    }

    fun paint(t: Tune): Paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        if (!t.plain) colorFilter = ColorMatrixColorFilter(matrix(t))
    }

    fun apply(src: Bitmap, t: Tune): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, paint(t))
        return out
    }
}
