package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.SweepGradient

/** The round parts that the dials of the 3D theme share. */
object ThreeDraw {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    /** A see-through glass face in a frame from blue to the accent colour, with a thin inner ring. */
    fun face(context: Context, canvas: Canvas, centre: Float, radius: Float, innerRing: Boolean) {
        val light = Look.isLight(context)
        val accent = Accent.color(context)
        val blue = if (light) 0xFF5A96F0.toInt() else 0xFF78BEFF.toInt()
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = if (light) 0x99F4F5F7.toInt() else 0x8C14151A.toInt()
        canvas.drawCircle(centre, centre, radius, paint)
        // Shade towards the bottom only; nothing shines at the top.
        paint.color = -1
        paint.shader = LinearGradient(
            0f, centre, 0f, centre + radius, 0, if (light) 0x22000000 else 0x40000000, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(centre, centre, radius * 0.97f, paint)

        paint.style = Paint.Style.STROKE
        paint.shader = LinearGradient(centre - radius, 0f, centre + radius, 0f, blue, accent, Shader.TileMode.CLAMP)
        paint.alpha = 60
        paint.strokeWidth = radius * 0.06f
        canvas.drawCircle(centre, centre, radius * 0.97f, paint)
        paint.alpha = 255
        paint.strokeWidth = radius * 0.016f
        canvas.drawCircle(centre, centre, radius * 0.985f, paint)
        paint.shader = null

        if (innerRing) {
            paint.color = (context.getColor(R.color.text) and 0x00FFFFFF) or 0x26000000
            paint.strokeWidth = radius * 0.006f
            canvas.drawCircle(centre, centre, radius * 0.52f, paint)
        }
    }

    /** The chrome ring of the speed gauge and the clock. */
    fun chrome(canvas: Canvas, centre: Float, radius: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * 0.075f
        paint.color = -1
        paint.shader = SweepGradient(
            centre, centre,
            intArrayOf(
                0xFFEDEFF3.toInt(), 0xFF7B818D.toInt(), 0xFFE4E7EC.toInt(), 0xFF656B77.toInt(), 0xFFEDEFF3.toInt()
            ),
            floatArrayOf(0f, 0.25f, 0.5f, 0.78f, 1f)
        )
        canvas.drawCircle(centre, centre, radius * 0.962f, paint)
        paint.shader = null
    }
}
