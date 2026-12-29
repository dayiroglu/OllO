package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** The road picture with its moving lane lines and the car. All sizes are on a 2400 x 1080 picture. */
class SceneView(context: Context) : View(context) {
    /** Sets the pace of the road; it stands still at zero. */
    var speed: Int? = null
        set(value) {
            val before = field
            if (before != null && value != null && value <= before - 3) brakeUntil = SystemClock.uptimeMillis() + 1500
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val box = RectF()
    private var brakeUntil = 0L
    private var drawn = 0L
    private var travel = 0f
    private var time = -1
    private var looked = 0L
    private var road: Bitmap? = null
    private val car = Scene.car(context)
    private val body: Bitmap = painted()

    /** The car in the chosen colour: only the marked paint changes, its light and shade stay. */
    private fun painted(): Bitmap {
        val picture = BitmapFactory.decodeResource(resources, car.picture)
        val choice = Scene.paint(context)
        if (choice.color == 0) return picture
        val wide = picture.width
        val high = picture.height
        val pixels = IntArray(wide * high)
        val mask = IntArray(wide * high)
        picture.getPixels(pixels, 0, wide, 0, 0, wide, high)
        Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, car.mask), wide, high, true)
            .getPixels(mask, 0, wide, 0, 0, wide, high)
        // Shading by brightness of the red, looked up once for all 256 steps.
        val shades = FloatArray(256) { (it / 255f / 0.70f).pow(choice.depth) }
        val target = intArrayOf(choice.color shr 16 and 255, choice.color shr 8 and 255, choice.color and 255)
        val old = IntArray(3)
        for (i in pixels.indices) {
            val share = (mask[i] shr 16 and 255) / 255f
            if (share == 0f) continue
            val pixel = pixels[i]
            old[0] = pixel shr 16 and 255
            old[1] = pixel shr 8 and 255
            old[2] = pixel and 255
            val shade = shades[maxOf(old[0], old[1], old[2])]
            // Reflections on the red show as some white in it; they stay on the new paint.
            val shine = (minOf(old[0], old[1], old[2]) / 255f * 0.9f + max(shade - 1.05f, 0f) * 0.35f)
                .coerceIn(0f, 1f)
            var result = pixel and 0xFF000000.toInt()
            for (c in 0 until 3) {
                var value = min(target[c] * shade, 255f)
                value += (255 - value) * shine
                result = result or ((old[c] + (value - old[c]) * share).toInt().coerceIn(0, 255) shl (16 - 8 * c))
            }
            pixels[i] = result
        }
        return Bitmap.createBitmap(pixels, wide, high, Bitmap.Config.ARGB_8888)
    }

    private fun load(now: Long) {
        if (time >= 0 && now - looked < 60_000) return
        looked = now
        val next = Scene.time(context)
        if (next == time) return
        time = next
        road = BitmapFactory.decodeResource(resources, Scene.place(context).pictures[next])
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        load(now)
        val pace = speed ?: 0
        if (drawn != 0L && pace > 0) travel = (travel + min(now - drawn, 100L) / 1000f * min(pace / 8f, 14f)) % LAP
        drawn = now

        val scale = max(width / 2400f, height / 1080f)
        canvas.save()
        canvas.translate(0f, (height - 1080 * scale) * 0.6f)
        canvas.scale(scale, scale)
        box.set(0f, 0f, 2400f, 1080f)
        road?.let { canvas.drawBitmap(it, null, box, paint) }
        lanes(canvas)
        signs(canvas)
        shadow(canvas)
        car(canvas, now)
        canvas.restore()
        sky(canvas)

        if (pace > 0) postInvalidateDelayed(25)
        else if (now < brakeUntil) postInvalidateDelayed(brakeUntil - now)
        else postInvalidateDelayed(60_000)
    }

    private fun lanes(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = when (time) {
            Scene.NIGHT -> 0xD7BEC8DE.toInt()
            Scene.DUSK -> 0xE1ECCEC8.toInt()
            else -> 0xF0FAFAFA.toInt()
        }
        for (side in floatArrayOf(-405f, 430f)) {
            for (i in -1..24) {
                val start = i * PERIOD + (PERIOD - travel % PERIOD) + 0.4f
                val end = start + 1.5f
                if (end <= 0.8f) continue
                val far = 2.2f / max(end, 0.8f)
                val near = 2.2f / max(start, 0.8f)
                if (near < 0.02f) continue
                fun x(t: Float, half: Float) = HORIZON_X + side * t + half * 9f * t
                fun y(t: Float) = HORIZON_Y + (1080f - HORIZON_Y) * t
                path.reset()
                path.moveTo(x(far, -1f), y(far))
                path.lineTo(x(far, 1f), y(far))
                path.lineTo(x(near, 1f), y(near))
                path.lineTo(x(near, -1f), y(near))
                path.close()
                canvas.drawPath(path, paint)
            }
        }
    }

    /**
     * A warning sign left of the road and a direction sign right of it, half a lap apart. They
     * grow as they come closer and leave the picture, which tells that the car is moving.
     */
    private fun signs(canvas: Canvas) {
        sign(canvas, 1450f, 12f, warning = false)
        sign(canvas, -1750f, 12f + LAP / 2, warning = true)
    }

    private fun sign(canvas: Canvas, side: Float, from: Float, warning: Boolean) {
        val ahead = (from - travel + LAP) % LAP
        if (ahead < 1.5f) return
        val t = 2.2f / ahead
        // Fades in at the far end instead of popping up.
        val alpha = ((LAP - ahead) / 10f).coerceIn(0f, 1f)
        if (alpha == 0f) return
        fun tone(color: Int): Int {
            val k = if (time == Scene.NIGHT) 0.55f else if (time == Scene.DUSK) 0.82f else 1f
            fun part(shift: Int) = ((color shr shift and 255) * k).toInt() shl shift
            return ((alpha * 255).toInt() shl 24) or part(16) or part(8) or part(0)
        }
        canvas.save()
        canvas.translate(HORIZON_X + side * t, HORIZON_Y + (1080f - HORIZON_Y) * t)
        canvas.scale(t, t)
        paint.style = Paint.Style.FILL
        paint.color = tone(0x6E747F)
        canvas.drawRect(-14f, -420f, 14f, 0f, paint)
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        if (warning) {
            path.reset()
            path.moveTo(0f, -720f)
            path.lineTo(170f, -420f)
            path.lineTo(-170f, -420f)
            path.close()
            paint.color = tone(0xF6F7F9)
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 44f
            paint.color = tone(0xD81F26)
            canvas.drawPath(path, paint)
            paint.color = tone(0x15171C)
            paint.strokeWidth = 34f
            canvas.drawLine(0f, -620f, 0f, -530f, paint)
            canvas.drawPoint(0f, -475f, paint)
        } else {
            paint.color = tone(0x1F5FBF)
            canvas.drawRoundRect(-230f, -660f, 230f, -400f, 26f, 26f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 14f
            paint.color = tone(0xF6F7F9)
            canvas.drawRoundRect(-212f, -642f, 212f, -418f, 16f, 16f, paint)
            // An arrow straight ahead and two lines standing for place names.
            paint.strokeWidth = 30f
            canvas.drawLine(-120f, -460f, -120f, -600f, paint)
            canvas.drawLine(-165f, -555f, -120f, -602f, paint)
            canvas.drawLine(-75f, -555f, -120f, -602f, paint)
            paint.strokeWidth = 26f
            canvas.drawLine(-10f, -565f, 165f, -565f, paint)
            canvas.drawLine(-10f, -495f, 120f, -495f, paint)
        }
        paint.style = Paint.Style.FILL
        canvas.restore()
    }

    /**
     * What keeps the car on the road: a wide soft shade, a deep one under the body, which shows
     * through between the tyres, and a dark patch where each tyre touches.
     */
    private fun shadow(canvas: Canvas) {
        patch(canvas, CENTRE, BOTTOM - 10, WIDE * 0.68f, 40f, 0x99)
        patch(canvas, CENTRE, BOTTOM - 26, WIDE * 0.52f, 36f, 0xE0)
        val (first, second, tyre) = car.tyres.toList()
        for (middle in floatArrayOf(first, second)) {
            patch(canvas, CENTRE - WIDE / 2 + middle * WIDE, BOTTOM - 3, tyre * WIDE * 0.85f, 13f, 0xF2)
        }
    }

    private fun patch(canvas: Canvas, x: Float, y: Float, across: Float, down: Float, alpha: Int) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(across / 100f, down / 100f)
        val dark = alpha shl 24
        paint.color = -1
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            0f, 0f, 100f, intArrayOf(dark, dark, 0), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, 100f, paint)
        paint.shader = null
        canvas.restore()
    }

    private fun car(canvas: Canvas, now: Long) {
        val wide = WIDE
        val high = wide * body.height / body.width
        val left = CENTRE - wide / 2
        val top = BOTTOM - high
        box.set(left, top, left + wide, BOTTOM)
        paint.color = -1
        if (time != Scene.DAY) paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            if (time == Scene.NIGHT) setScale(0.55f, 0.62f, 0.82f, 1f) else setScale(0.86f, 0.72f, 0.72f, 1f)
        })
        canvas.drawBitmap(body, null, box, paint)
        paint.colorFilter = null

        // The tail lights: lit in the dark, brighter while slowing down.
        val braking = now < brakeUntil
        if (time != Scene.DAY || braking) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            val strength = if (braking) 2 else 1
            for (light in car.lights) {
                path.reset()
                light.forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(left + p.x * wide, top + p.y * high)
                    else path.lineTo(left + p.x * wide, top + p.y * high)
                }
                for ((width, alpha) in listOf(34f to 0x12, 22f to 0x1C, 12f to 0x34, 6f to 0x6E)) {
                    paint.strokeWidth = width
                    paint.color = ((alpha * strength) shl 24) or 0xFF2828
                    canvas.drawPath(path, paint)
                }
            }
            paint.style = Paint.Style.FILL
        }
        plate(canvas, left, top, wide, high)
    }

    private fun plate(canvas: Canvas, left: Float, top: Float, wide: Float, high: Float) {
        val (x1, y1, x2, y2) = car.plate.toList()
        box.set(left + x1 * wide, top + y1 * high, left + x2 * wide, top + y2 * high)
        val dim = if (time == Scene.NIGHT) 0xFFB4BCCC.toInt() else 0xFFF4F6FA.toInt()
        paint.color = dim
        canvas.drawRoundRect(box, 5f, 5f, paint)
        paint.color = 0xFF1C4FB8.toInt()
        canvas.drawRect(box.left, box.top, box.left + box.width() * 0.1f, box.bottom, paint)
        val text = Scene.plate(context)
        if (text.isEmpty()) return
        paint.color = 0xFF101318.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = box.height() * 0.72f
        val room = box.width() * 0.84f
        val needed = paint.measureText(text)
        if (needed > room) paint.textSize *= room / needed
        canvas.drawText(text, box.left + box.width() * 0.55f, box.centerY() + paint.textSize * 0.36f, paint)
        paint.typeface = Typeface.DEFAULT
    }

    /** A soft veil behind the top bar, so its words stay readable over any sky. */
    private fun sky(canvas: Canvas) {
        val high = 72 * resources.displayMetrics.density
        val veil = if (Look.isLight(context)) 0x8CFFFFFF.toInt() else 0x8C000000.toInt()
        paint.shader = LinearGradient(0f, 0f, 0f, high, veil, veil and 0x00FFFFFF, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, width.toFloat(), high, paint)
        paint.shader = null
    }

    private companion object {
        const val PERIOD = 3.2f

        /** The road travelled before everything repeats: the signs come once per lap. */
        const val LAP = PERIOD * 16

        /** Where the road meets the horizon in the scene pictures. */
        const val HORIZON_X = 373f
        const val HORIZON_Y = 501f
        const val CENTRE = 392f

        /** How wide every car is drawn, mirrors included. */
        const val WIDE = 350f
        const val BOTTOM = 915f
    }
}
