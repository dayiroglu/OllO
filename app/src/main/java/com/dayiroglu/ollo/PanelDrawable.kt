package com.dayiroglu.ollo

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * A raised panel of the 3D theme: a shaded fill, a gloss along the top and a border that
 * runs from [from] on the left to [to] on the right. Sizes are in pixels.
 */
class PanelDrawable(
    private val radius: Float,
    private val from: Int,
    private val to: Int,
    private val top: Int,
    private val bottom: Int,
    private val border: Float,
    private val glow: Boolean = false,
    private val ring: Float = 0f,
    /** A second, filled panel inside, [core] in from the border. */
    private val core: Float = 0f,
    private val coreTop: Int = 0,
    private val coreBottom: Int = 0,
    /** False leaves only the border, with the background showing through. */
    private val solid: Boolean = true,
    private val gloss: Boolean = true
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    override fun draw(canvas: Canvas) {
        box.set(bounds)
        if (box.isEmpty) return
        val edge = if (glow) border * 2.5f else border / 2
        box.inset(edge, edge)
        val round = minOf(radius, box.height() / 2, box.width() / 2)
        fun across(alpha: Int) = LinearGradient(
            box.left, 0f, box.right, 0f,
            (from and 0x00FFFFFF) or (alpha shl 24), (to and 0x00FFFFFF) or (alpha shl 24), Shader.TileMode.CLAMP
        )

        paint.style = Paint.Style.STROKE
        if (glow) {
            paint.shader = across(34)
            for (wide in floatArrayOf(5f, 3f)) {
                paint.strokeWidth = border * wide
                canvas.drawRoundRect(box, round, round, paint)
            }
        }
        if (solid) {
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, box.top, 0f, box.bottom, top, bottom, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(box, round, round, paint)
            if (gloss) {
                paint.shader = LinearGradient(0f, box.top, 0f, box.centerY(), 0x14FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(box, round, round, paint)
            }
        }

        paint.style = Paint.Style.STROKE
        paint.shader = across(255)
        paint.strokeWidth = border
        canvas.drawRoundRect(box, round, round, paint)
        if (ring > 0) {
            paint.shader = across(110)
            paint.strokeWidth = border / 3
            box.inset(ring, ring)
            val inner = minOf(maxOf(0f, round - ring), box.height() / 2)
            canvas.drawRoundRect(box, inner, inner, paint)
        }
        if (core > 0) {
            box.inset(core - ring, core - ring)
            val inside = minOf(maxOf(0f, round - core), box.height() / 2)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, box.top, 0f, box.bottom, coreTop, coreBottom, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(box, inside, inside, paint)
        }
        paint.shader = null
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
