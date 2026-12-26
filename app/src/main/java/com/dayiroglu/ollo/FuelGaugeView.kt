package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.ceil

const val LOW_RED = 0xFFF04438.toInt()

/** A fuel pump filled up to [level], which is null while unknown. */
class FuelGaugeView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var level: Float? = null
        set(value) {
            field = value
            invalidate()
        }
    private val low get() = level.let { it != null && it <= 0.1f }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icon = context.getDrawable(R.drawable.ic_fuel)!!.mutate()
    private val nozzle = Path().apply {
        moveTo(103f, 82f)
        lineTo(112f, 82f)
        quadTo(118f, 82f, 118f, 90f)
        lineTo(118f, 122f)
        quadTo(118f, 135f, 128f, 135f)
        quadTo(138f, 135f, 138f, 122f)
        lineTo(138f, 48f)
        lineTo(118f, 24f)
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 143 x 161 grid.
        canvas.scale(width / 143f, height / 161f)
        val body = context.getColor(R.color.text)
        val dark = context.getColor(R.color.well)
        paint.style = Paint.Style.FILL
        if (low) {
            paint.shader = RadialGradient(56f, 80f, 95f, 0x55F04438, 0x00F04438, Shader.TileMode.CLAMP)
            canvas.drawCircle(56f, 80f, 95f, paint)
            paint.shader = null
        }
        paint.color = body
        canvas.drawRoundRect(10f, 0f, 103f, 154f, 11f, 11f, paint)
        paint.color = dark
        canvas.drawRoundRect(23f, 13f, 90f, 29f, 3f, 3f, paint)
        val inset = if (low || level == null) 11f else 0f
        canvas.drawRect(10f + inset, 34f, 103f - inset, 148f, paint)
        level?.let {
            paint.color = if (low) LOW_RED else Accent.color(context)
            canvas.drawRect(10f + inset, 148f - 114f * it, 103f - inset, 148f, paint)
        }
        paint.color = body
        canvas.drawRoundRect(0f, 148f, 113f, 161f, 4f, 4f, paint)
        canvas.drawRoundRect(122f, 40f, 138f, 68f, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawPath(nozzle, paint)
        paint.strokeCap = Paint.Cap.BUTT
        if (low) {
            icon.setTint(LOW_RED)
            icon.setBounds(38, 62, 76, 100)
            icon.draw(canvas)
        }
    }
}

/** Ten blocks between E and F. */
class TankBarView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var level: Float? = null
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 294 x 20 grid.
        canvas.scale(width / 294f, height / 20f)
        paint.textSize = 14f
        paint.color = context.getColor(R.color.muted)
        canvas.drawText("E", 0f, 15f, paint)
        canvas.drawText("F", 285f, 15f, paint)
        val share = level
        val blocks = if (share == null) 0 else ceil(share * 10 - 0.5f).toInt().coerceAtLeast(if (share > 0) 1 else 0)
        val full = if (share != null && share <= 0.1f) LOW_RED else Accent.color(context)
        for (i in 0 until 10) {
            paint.color = if (i < blocks) full else context.getColor(R.color.raised)
            val left = 17f + i * 26.5f
            canvas.drawRoundRect(left, 0f, left + 21f, 20f, 5f, 5f, paint)
        }
    }
}
