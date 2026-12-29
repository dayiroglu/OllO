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
        // Satin rather than mirror chrome, so it does not glare at night.
        val light = 0xFFB4BAC4.toInt()
        val middle = 0xFF7D838F.toInt()
        val dark = 0xFF4C515C.toInt()
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0x50000000
        canvas.drawCircle(centre, centre + 3f, radius, paint)
        paint.color = -1
        paint.shader = SweepGradient(
            centre, centre, intArrayOf(dark, light, middle, light, dark, light, middle, light, dark),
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
        paint.shader = null
    }
}
