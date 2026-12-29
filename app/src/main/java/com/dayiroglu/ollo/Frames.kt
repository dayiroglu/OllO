package com.dayiroglu.ollo

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

private fun alpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)

abstract class FrameBase : Drawable() {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    protected val box = RectF()

    /** A round-ended outline [inset] in from the bounds. */
    protected fun round(canvas: Canvas, inset: Float, radius: Float) {
        box.set(bounds)
        box.inset(inset, inset)
        val corner = maxOf(0f, minOf(radius, box.height() / 2, box.width() / 2))
        canvas.drawRoundRect(box, corner, corner, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** One line running from [from] on the left to [to] on the right, with an optional [fill] inside. */
class FrameDrawable(
    private val radius: Float, private val from: Int, private val to: Int, private val line: Float,
    private val fill: Int = 0
) : FrameBase() {
    override fun draw(canvas: Canvas) {
        if (fill != 0) {
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = fill
            round(canvas, line / 2, radius)
            paint.color = -1
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = line
        paint.shader = LinearGradient(
            bounds.left.toFloat(), 0f, bounds.right.toFloat(), 0f,
            alpha(from, 0xA0), alpha(to, 0xA0), Shader.TileMode.CLAMP
        )
        round(canvas, line / 2, radius)
    }
}

/** The cockpit: a glass pill, a darker one inside and a double ring from blue to the accent colour. */
class CockpitDrawable(private val from: Int, private val to: Int, private val light: Boolean) : FrameBase() {
    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        // The measures are for a cockpit 402 units high.
        val unit = bounds.height() / 402f
        val whole = bounds.height() / 2f
        fun across(alpha: Int, mid: Int? = null) = LinearGradient(
            bounds.left.toFloat(), 0f, bounds.right.toFloat(), 0f,
            if (mid == null) intArrayOf(alpha(from, alpha), alpha(to, alpha))
            else intArrayOf(alpha(from, alpha), alpha(mid, alpha), alpha(to, alpha)),
            null, Shader.TileMode.CLAMP
        )

        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = if (light) 0xBBFFFFFF.toInt() else 0xB210141C.toInt()
        round(canvas, 0f, whole)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f * unit
        paint.color = -1
        paint.shader = across(if (light) 0xB0 else 0xA0)
        round(canvas, unit, whole)

        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            0f, bounds.top + 28 * unit, 0f, bounds.bottom - 28 * unit,
            if (light) 0x99FFFFFF.toInt() else 0x5C2A3C5C, if (light) 0x80E6EBF3.toInt() else 0x660A101C,
            Shader.TileMode.CLAMP
        )
        round(canvas, 28 * unit, whole - 28 * unit)

        paint.style = Paint.Style.STROKE
        val middle = if (light) 0xFF8A93A6.toInt() else 0xFF8C96AE.toInt()
        paint.strokeWidth = 2.8f * unit
        paint.shader = across(0xFF, middle)
        round(canvas, 9.5f * unit, whole - 9.5f * unit)
        paint.strokeWidth = 1.2f * unit
        paint.shader = across(0x70, middle)
        round(canvas, 19f * unit, whole - 19f * unit)
        // A fine shine along the top.
        paint.strokeWidth = 1.4f * unit
        paint.shader = LinearGradient(
            0f, bounds.top + 8 * unit, 0f, bounds.top + bounds.height() * 0.35f,
            if (light) 0x55FFFFFF else 0x44FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        round(canvas, 9.5f * unit, whole - 9.5f * unit)
        paint.shader = null
    }
}
