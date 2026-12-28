package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient

/** The round parts that both dials of the 3D theme share. */
object ThreeDraw {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A chrome ring around a shaded face. */
    fun dial(context: Context, canvas: Canvas, centre: Float, radius: Float, rim: Float) {
        val light = 0xFFF6F8FB.toInt()
        val dark = 0xFF7C828D.toInt()
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0x50000000
        canvas.drawCircle(centre, centre + 3f, radius, paint)
        paint.color = -1
        paint.shader = SweepGradient(
            centre, centre, intArrayOf(dark, light, 0xFFA7ADB8.toInt(), light, dark, light, 0xFFA7ADB8.toInt(), light, dark),
            null
        )
        canvas.drawCircle(centre, centre, radius, paint)
        face(context, canvas, centre, radius - rim)
    }

    fun face(context: Context, canvas: Canvas, centre: Float, radius: Float) {
        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.shader = RadialGradient(
            centre, centre - radius * 0.25f, radius * 1.3f,
            intArrayOf(context.getColor(R.color.three_face), context.getColor(R.color.three_face_edge)),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(centre, centre, radius, paint)
        // Light on the glass.
        paint.shader = LinearGradient(0f, centre - radius, 0f, centre, 0x1CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawOval(
            centre - radius * 0.72f, centre - radius * 0.96f, centre + radius * 0.72f, centre - radius * 0.18f, paint
        )
        paint.shader = null
    }
}
