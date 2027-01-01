package com.dayiroglu.ollo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * The weather over the scene, all drawn by code: a greyer road picture, slowly drifting clouds,
 * fog, rain and snow. Sizes are on the 2400 x 1080 picture of [SceneView].
 */
class SceneSky(private val kind: Int, private val time: Int, private val place: Scene.Place? = null) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val light = when (time) {
        Scene.NIGHT -> 0.28f
        Scene.DUSK -> 0.72f
        else -> 1f
    }

    /** How long a frame may stay on screen, in milliseconds. */
    val frame: Long = when (kind) {
        RAIN, SNOW -> 33L
        FOG -> 100L
        CLOUD -> 200L
        else -> 60_000L
    }

    private val clouds: Bitmap? by lazy {
        when (kind) {
            CLOUD -> cloudPicture(0x6C7686, 0xBAC0CA, 225)
            RAIN -> cloudPicture(0x343E50, 0x707C8E, 235)
            SNOW -> cloudPicture(0xA0AABC, 0xD6DCE4, 220)
            else -> null
        }
    }

    private fun tone(color: Int, alpha: Int = 255): Int {
        fun part(shift: Int) = ((color shr shift and 255) * light).toInt() shl shift
        return (alpha shl 24) or part(16) or part(8) or part(0)
    }

    /** The road picture as it looks under this sky. */
    fun bake(road: Bitmap): Bitmap {
        if (kind == CLEAR) return road
        val wide = road.width
        val high = road.height
        val pixels = IntArray(wide * high)
        road.getPixels(pixels, 0, wide, 0, 0, wide, high)
        val grey = if (kind == FOG) 0.45f else 0.6f
        val tint = when (kind) {
            RAIN -> floatArrayOf(0.58f, 0.65f, 0.76f)
            SNOW -> floatArrayOf(0.9f, 0.94f, 1.02f)
            CLOUD -> floatArrayOf(0.84f, 0.87f, 0.92f)
            else -> floatArrayOf(0.95f, 0.96f, 0.99f)
        }
        // What the sky turns into, at the top and just above the hills.
        val (top, low) = when (kind) {
            RAIN -> 0x4A566A to 0x7A879A
            SNOW -> 0xAAB4C4 to 0xD2D9E3
            CLOUD -> 0x8E98A8 to 0xBCC3CE
            else -> 0xB4BCC8 to 0xC4C9D1
        }
        val horizon = HORIZON_Y * high / 1080f
        val rgb = FloatArray(3)
        for (y in 0 until high) {
            val down = (y / horizon).coerceIn(0f, 1f)
            val cover = if (y < horizon) 0.85f - 0.55f * down * down else 0f
            val ground = ((y - horizon) / (high * 0.02f) + 0.3f).coerceIn(0f, 1f)
            // The road widens from the horizon towards the viewer.
            val designY = y * 1080f / high
            val from = HORIZON_X - (designY - HORIZON_Y) * (place?.left ?: 1f)
            val to = HORIZON_X + (designY - HORIZON_Y) * (place?.right ?: 1f)
            for (x in 0 until wide) {
                val i = y * wide + x
                val pixel = pixels[i]
                val r = (pixel shr 16 and 255).toFloat()
                val g = (pixel shr 8 and 255).toFloat()
                val b = (pixel and 255).toFloat()
                val bright = 0.3f * r + 0.59f * g + 0.11f * b
                rgb[0] = (r + (bright - r) * grey) * tint[0]
                rgb[1] = (g + (bright - g) * grey) * tint[1]
                rgb[2] = (b + (bright - b) * grey) * tint[2]
                // Only what is bright, or blue at night, is sky; trees and roofs keep their shape.
                val open = if (time == Scene.NIGHT) ((b - g) / 20f).coerceIn(0f, 1f)
                else ((bright - 55f) / 60f).coerceIn(0f, 1f)
                if (cover > 0f) for (c in 0..2) {
                    val shift = 16 - 8 * c
                    val sky = ((top shr shift and 255) * (1 - down) + (low shr shift and 255) * down) * light
                    rgb[c] += (sky - rgb[c]) * cover * open
                }
                if (kind == SNOW && ground > 0f) {
                    val across = x * 2400f / wide
                    val off = (max(from - across, across - to) / 40f).coerceIn(0f, 1f)
                    val white = ground * off * (0.35f + 0.45f * (bright / 190f).coerceIn(0f, 1f))
                    rgb[0] += (232 * light - rgb[0]) * white
                    rgb[1] += (238 * light - rgb[1]) * white
                    rgb[2] += (247 * light - rgb[2]) * white
                }
                pixels[i] = (0xFF shl 24) or (rgb[0].toInt().coerceIn(0, 255) shl 16) or
                    (rgb[1].toInt().coerceIn(0, 255) shl 8) or rgb[2].toInt().coerceIn(0, 255)
            }
        }
        return Bitmap.createBitmap(pixels, wide, high, Bitmap.Config.ARGB_8888)
    }

    /** Soft clouds that repeat sideways without a seam, fading out towards the horizon. */
    private fun cloudPicture(dark: Int, bright: Int, strength: Int): Bitmap {
        val random = Random(11)
        val columns = intArrayOf(5, 10, 20, 40)
        val lines = intArrayOf(4, 8, 16, 32)
        val grids = Array(4) { o -> FloatArray(columns[o] * (lines[o] + 1)) { random.nextFloat() } }
        val pixels = IntArray(CLOUD_WIDE * CLOUD_HIGH)
        fun smooth(t: Float) = t * t * (3 - 2 * t)
        for (y in 0 until CLOUD_HIGH) for (x in 0 until CLOUD_WIDE) {
            var sum = 0f
            var weight = 0f
            var amount = 1f
            for (o in 0 until 4) {
                val gx = x * columns[o] / CLOUD_WIDE.toFloat()
                val gy = y * lines[o] / CLOUD_HIGH.toFloat()
                val x0 = gx.toInt()
                val y0 = gy.toInt()
                val x1 = (x0 + 1) % columns[o]
                val fx = smooth(gx - x0)
                val fy = smooth(gy - y0)
                fun at(cx: Int, cy: Int) = grids[o][cy * columns[o] + cx]
                val upper = at(x0, y0) + (at(x1, y0) - at(x0, y0)) * fx
                val lower = at(x0, y0 + 1) + (at(x1, y0 + 1) - at(x0, y0 + 1)) * fx
                sum += (upper + (lower - upper) * fy) * amount
                weight += amount
                amount *= 0.55f
            }
            val density = smooth(((sum / weight - 0.3f) / 0.4f).coerceIn(0f, 1f))
            val fade = ((1f - y / CLOUD_HIGH.toFloat()) / 0.45f).coerceIn(0f, 1f)
            var color = 0
            for (shift in intArrayOf(16, 8, 0)) {
                val from = bright shr shift and 255
                val to = dark shr shift and 255
                color = color or (((from + (to - from) * density) * light).toInt() shl shift)
            }
            val alpha = (strength * fade * (0.55f + 0.45f * density)).toInt()
            pixels[y * CLOUD_WIDE + x] = (alpha shl 24) or color
        }
        return Bitmap.createBitmap(pixels, CLOUD_WIDE, CLOUD_HIGH, Bitmap.Config.ARGB_8888)
    }

    /** The clouds, very slowly on their way: one screen takes about five minutes. */
    fun clouds(canvas: Canvas, now: Long) {
        val picture = clouds ?: return
        val shift = (now % (2400_000L / CLOUD_PACE)) * CLOUD_PACE / 1000f
        paint.color = -1
        val open = place?.open ?: 2400f
        if (open >= 2400f) return sheet(canvas, picture, shift)
        // Thinner step by step until nothing is left in front of the trees.
        for (step in 0..6) {
            canvas.save()
            val left = if (step == 0) 0f else open - 420f + step * 60f
            val right = open - 360f + step * 60f
            canvas.clipRect(left, 0f, right, HORIZON_Y)
            paint.alpha = 255 - step * 36
            sheet(canvas, picture, shift)
            canvas.restore()
        }
        paint.alpha = 255
    }

    private fun sheet(canvas: Canvas, picture: Bitmap, shift: Float) {
        for (left in floatArrayOf(shift - 2400f, shift)) {
            box.set(left, 0f, left + 2400f, HORIZON_Y - 30f)
            canvas.drawBitmap(picture, null, box, paint)
        }
    }

    /** Fog lies thickest on the horizon; it goes over the lanes and signs, not over the car. */
    fun veil(canvas: Canvas, now: Long) {
        if (kind != FOG) return
        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.shader = LinearGradient(
            0f, 0f, 0f, 1000f,
            intArrayOf(tone(0xC4C9D1, 90), tone(0xC4C9D1, 180), tone(0xC4C9D1, 240), tone(0xC4C9D1, 120), tone(0xC4C9D1, 0)),
            floatArrayOf(0f, 0.34f, 0.5f, 0.66f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, 2400f, 1000f, paint)
        // A few banks of thicker fog drift along the horizon.
        for (i in 0 until 5) {
            val x = ((i * 640f + now % 320_000L / 100f) % 3200f) - 400f
            val y = HORIZON_Y + (i % 3 - 1) * 45f
            paint.shader = RadialGradient(0f, 0f, 100f, tone(0xCDD2D9, 150), tone(0xCDD2D9, 0), Shader.TileMode.CLAMP)
            canvas.save()
            canvas.translate(x, y)
            canvas.scale(4.6f, 0.9f)
            canvas.drawCircle(0f, 0f, 100f, paint)
            canvas.restore()
        }
        paint.shader = null
    }

    private class Layer(val count: Int, val size: Float, val long: Float, val pace: Float, val alpha: Int, seed: Int) {
        val starts = Random(seed).let { r -> FloatArray(count * 3) { r.nextFloat() } }
        val points = FloatArray(count * 4)
    }

    private val layers = when (kind) {
        RAIN -> listOf(
            Layer(150, 2f, 34f, 1100f, 80, 1),
            Layer(80, 2.6f, 60f, 1600f, 125, 2),
            Layer(28, 3.4f, 96f, 2200f, 150, 3)
        )
        SNOW -> listOf(
            Layer(150, 5f, 0f, 70f, 170, 1),
            Layer(70, 9f, 0f, 120f, 215, 2),
            Layer(24, 16f, 0f, 190f, 230, 3)
        )
        else -> emptyList()
    }

    /** Rain or snow in front of everything on the road. */
    fun falling(canvas: Canvas, now: Long) {
        if (layers.isEmpty()) return
        val seconds = now / 1000.0
        paint.shader = null
        paint.strokeCap = Paint.Cap.ROUND
        paint.style = Paint.Style.STROKE
        for (layer in layers) {
            val span = 1080.0 + layer.long + 20
            for (i in 0 until layer.count) {
                val across = layer.starts[i * 3]
                val start = layer.starts[i * 3 + 1]
                val own = layer.starts[i * 3 + 2]
                val travelled = start + seconds * layer.pace * (0.85 + own * 0.3) / span
                val y = ((travelled - floor(travelled)) * span).toFloat() - layer.long - 10
                if (kind == RAIN) {
                    var x = (across * 2600f - y * 0.16f) % 2600f
                    if (x < 0) x += 2600f
                    layer.points[i * 4] = x - 100
                    layer.points[i * 4 + 1] = y
                    layer.points[i * 4 + 2] = x - 100 - layer.long * 0.16f
                    layer.points[i * 4 + 3] = y + layer.long
                } else {
                    val sway = sin((seconds / 5 + own) * 2 * PI).toFloat() * 4 * layer.size
                    layer.points[i * 2] = across * 2400f + sway
                    layer.points[i * 2 + 1] = y
                }
            }
            paint.strokeWidth = layer.size
            if (kind == RAIN) {
                paint.color = tone(0xCDDCF0, layer.alpha)
                canvas.drawLines(layer.points, 0, layer.count * 4, paint)
            } else {
                // Snow stays bright even at night, where headlights catch it.
                val flake = if (time == Scene.NIGHT) 0xC8D0DE else 0xFFFFFF
                paint.color = (layer.alpha shl 24) or flake
                canvas.drawPoints(layer.points, 0, layer.count * 2, paint)
            }
        }
        if (kind == RAIN) splashes(canvas, seconds)
        paint.style = Paint.Style.FILL
    }

    private val drops = Random(4).let { r -> FloatArray(60 * 3) { r.nextFloat() } }

    private fun splashes(canvas: Canvas, seconds: Double) {
        paint.strokeWidth = 2f
        for (i in 0 until 60) {
            val age = ((seconds * 1.8 + drops[i * 3 + 2]) % 1.0).toFloat()
            val x = drops[i * 3] * 2400f
            val y = HORIZON_Y + 60 + drops[i * 3 + 1] * (1080f - HORIZON_Y - 60)
            val r = 3 + age * 16 * (y - HORIZON_Y) / (1080f - HORIZON_Y)
            paint.color = tone(0xD7E4F5, (110 * (1 - age)).toInt())
            box.set(x - r, y - r * 0.35f, x + r, y + r * 0.35f)
            canvas.drawOval(box, paint)
        }
    }

    /** The car takes on the light of the day and of the weather. */
    fun carFilter(): ColorMatrixColorFilter? {
        val scale = when (time) {
            Scene.NIGHT -> floatArrayOf(0.55f, 0.62f, 0.82f)
            Scene.DUSK -> floatArrayOf(0.86f, 0.72f, 0.72f)
            else -> floatArrayOf(1f, 1f, 1f)
        }
        if (kind == CLEAR && time == Scene.DAY) return null
        val weather = when (kind) {
            CLOUD -> floatArrayOf(0.88f, 0.9f, 0.94f)
            RAIN -> floatArrayOf(0.74f, 0.79f, 0.88f)
            SNOW -> floatArrayOf(0.92f, 0.95f, 1f)
            else -> floatArrayOf(1f, 1f, 1f)
        }
        // Fog washes the colours out a little.
        val mist = if (kind == FOG) 0.14f else 0f
        val values = ColorMatrix().array
        for (c in 0..2) {
            values[c * 6] = scale[c] * weather[c] * (1 - mist)
            values[c * 5 + 4] = 200f * light * mist
        }
        return ColorMatrixColorFilter(values)
    }

    /** A wet road mirrors the car. */
    val wet = kind == RAIN

    companion object {
        const val CLEAR = 0
        const val CLOUD = 1
        const val RAIN = 2
        const val SNOW = 3
        const val FOG = 4

        private const val HORIZON_X = 373f
        private const val HORIZON_Y = 501f
        private const val CLOUD_WIDE = 480
        private const val CLOUD_HIGH = 160

        /** Design points a second. */
        private const val CLOUD_PACE = 8L
    }
}
