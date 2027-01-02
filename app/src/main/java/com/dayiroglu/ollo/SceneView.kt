package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.PorterDuffXfermode
import android.graphics.PorterDuff
import android.graphics.ComposeShader
import android.graphics.BitmapShader
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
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

    /** Told when the car is touched. */
    var onCar: () -> Unit = {}
    private var onTheCar = false

    /** Whether a point of the view lies on the car, with some room for a finger. */
    private fun atCar(x: Float, y: Float): Boolean {
        val scale = max(width / (2400f - Scene.SHIFT), height / 1080f)
        val across = x / scale + Scene.SHIFT
        val down = (y - (height - 1080 * scale) * 0.6f) / scale
        val high = WIDE * body.height / body.width
        return across in CENTRE - WIDE / 2 - 20..CENTRE + WIDE / 2 + 20 && down in BOTTOM - high - 20..BOTTOM + 30
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> onTheCar = atCar(event.x, event.y)
            android.view.MotionEvent.ACTION_UP -> if (onTheCar && atCar(event.x, event.y)) performClick()
        }
        return onTheCar
    }

    override fun performClick(): Boolean {
        super.performClick()
        onCar()
        return true
    }

    /** Told when the picture changes with the time of day. */
    var onPicture: (Int) -> Unit = {}

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val box = RectF()
    private var brakeUntil = 0L
    private val lean = Matrix()
    private val plateFace: Bitmap by lazy { drawPlate() }
    private var drawn = 0L
    private var travel = 0f
    private var time = -1
    private var looked = 0L
    private var road: Bitmap? = null
    private var lit: Shader? = null
    private var tone: Shader? = null
    private var litLines: Shader? = null
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private var weather = -1
    private var sky = SceneSky(SceneSky.CLEAR, 0)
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
        val kind = Scene.sky(context)
        if (next == time && kind == weather) return
        time = next
        weather = kind
        val place = Scene.place(context)
        sky = SceneSky(kind, next, place)
        road = sky.bake(BitmapFactory.decodeResource(resources, place.pictures[next]))
        lamps(if (next == Scene.NIGHT) road else null)
        // A rain sky is dark even by day, so the words on it need light ink.
        onPicture(if (kind == SceneSky.RAIN && next == Scene.DAY) Scene.DUSK else next)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        load(now)
        val pace = speed ?: 0
        if (drawn != 0L && pace > 0) travel = (travel + min(now - drawn, 100L) / 1000f * min(pace / 8f, 14f)) % LAP
        drawn = now

        // Moved left, the picture must still reach the right edge.
        val scale = max(width / (2400f - Scene.SHIFT), height / 1080f)
        canvas.save()
        canvas.translate(-Scene.SHIFT * scale, (height - 1080 * scale) * 0.6f)
        canvas.scale(scale, scale)
        box.set(0f, 0f, 2400f, 1080f)
        road?.let { canvas.drawBitmap(it, null, box, paint) }
        sky.clouds(canvas, now)
        headlights(canvas)
        marks(canvas)
        lanes(canvas)
        signs(canvas)
        sky.veil(canvas, now)
        if (sky.wet) reflection(canvas)
        shadow(canvas)
        car(canvas, now)
        sky.falling(canvas, now)
        canvas.restore()

        var wait = sky.frame
        if (pace > 0) wait = min(wait, 25L)
        if (now < brakeUntil) wait = min(wait, brakeUntil - now)
        postInvalidateDelayed(wait)
    }

    /**
     * The headlights at night: the road picture added to itself just ahead of the car, which
     * keeps its grain, a faint warm tone over it, and bright lane lines within the light.
     */
    private fun lamps(picture: Bitmap?) {
        lit = null
        tone = null
        litLines = null
        if (picture == null) return
        fun pool(center: Int): Shader {
            val clear = center and 0xFFFFFF
            return RadialGradient(
                0f, 0f, 100f, intArrayOf(center, center, clear), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP
            ).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(BEAM_ACROSS / 100f, BEAM_DOWN / 100f)
                    postTranslate(BEAM_X, BEAM_Y)
                })
            }
        }
        val grain = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(2400f / picture.width, 1080f / picture.height) })
        }
        lit = ComposeShader(grain, pool(0xFFFFEBC8.toInt()), PorterDuff.Mode.MULTIPLY)
        tone = pool(0x0AFFEBC8)
        litLines = pool(0xF0F6F2E6.toInt())
    }

    private fun headlights(canvas: Canvas) {
        val grain = lit ?: return
        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.xfermode = add
        paint.alpha = 0x73
        paint.shader = grain
        canvas.drawRect(BEAM_X - BEAM_ACROSS, BEAM_Y - BEAM_DOWN, BEAM_X + BEAM_ACROSS, BEAM_Y + BEAM_DOWN, paint)
        paint.alpha = 255
        paint.shader = tone
        canvas.drawRect(BEAM_X - BEAM_ACROSS, BEAM_Y - BEAM_DOWN, BEAM_X + BEAM_ACROSS, BEAM_Y + BEAM_DOWN, paint)
        paint.shader = null
        paint.xfermode = null
    }

    /**
     * Wear on the asphalt: a few repaired patches and one sealed crack along the road. They come
     * closer with the lane lines, so the ground under the car is seen to move.
     */
    private fun marks(canvas: Canvas) {
        for (mark in MARKS) {
            for (lap in 0..1) {
                val from = (mark.at - travel + LAP) % LAP + lap * LAP - 6f
                // Gone below the picture, or not yet to be made out.
                if (from + mark.long < NEAREST_SEEN || from > FARTHEST) continue
                val fade = ((FARTHEST - from) / 10f).coerceIn(0f, 1f)
                fun t(i: Int) = 2.2f / max(from + mark.points[i + 1], NEAREST)
                fun x(i: Int) = HORIZON_X + mark.points[i] * t(i)
                fun y(i: Int) = HORIZON_Y + (1080f - HORIZON_Y) * t(i)
                if (mark.patch) {
                    path.reset()
                    path.moveTo(x(0), y(0))
                    for (i in 2 until mark.points.size step 2) path.lineTo(x(i), y(i))
                    path.close()
                    paint.style = Paint.Style.FILL
                    paint.color = (112 * fade).toInt() shl 24
                    canvas.drawPath(path, paint)
                    // The seam around a patch is darker than the patch.
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 3f
                    paint.color = (80 * fade).toInt() shl 24
                    canvas.drawPath(path, paint)
                } else {
                    paint.style = Paint.Style.STROKE
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.color = (170 * fade).toInt() shl 24
                    for (i in 0 until mark.points.size - 2 step 2) {
                        paint.strokeWidth = max(17f * t(i), 1f)
                        canvas.drawLine(x(i), y(i), x(i + 2), y(i + 2), paint)
                    }
                }
            }
        }
        paint.style = Paint.Style.FILL
    }

    /** [points] are pairs: how far beside the middle of the road and how far along the mark. */
    private class Mark(val patch: Boolean, val at: Float, val long: Float, val points: FloatArray)

    private fun lanes(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = when (time) {
            Scene.NIGHT -> 0x78A8B4CC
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
                litLines?.let {
                    val faint = paint.color
                    paint.color = -1
                    paint.shader = it
                    canvas.drawPath(path, paint)
                    paint.shader = null
                    paint.color = faint
                }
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
        paint.colorFilter = sky.carFilter()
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

    private fun reflection(canvas: Canvas) {
        val high = WIDE * body.height / body.width
        canvas.save()
        canvas.clipRect(0f, BOTTOM - 6, 2400f, BOTTOM + 120)
        canvas.scale(1f, -1f, CENTRE, BOTTOM - 6)
        box.set(CENTRE - WIDE / 2, BOTTOM - high, CENTRE + WIDE / 2, BOTTOM)
        paint.color = 0x40FFFFFF
        canvas.drawBitmap(body, null, box, paint)
        paint.color = -1
        canvas.restore()
    }

    /** The plate leans a little towards the road: its top edge is the nearer, wider one. */
    private fun plate(canvas: Canvas, left: Float, top: Float, wide: Float, high: Float) {
        val (x1, y1, x2, y2) = car.plate.toList()
        val across = (x2 - x1) * wide * 0.97f
        val down = across / 4.5f * 0.95f
        val middle = left + (x1 + x2) / 2 * wide
        val start = top + (y1 + y2) / 2 * high - down / 2
        val narrow = across * 0.975f
        val corners = floatArrayOf(
            middle - across / 2, start, middle + across / 2, start,
            middle + narrow / 2, start + down, middle - narrow / 2, start + down
        )

        // A soft shade below seats it in its place on the car.
        paint.style = Paint.Style.FILL
        for ((drop, alpha) in listOf(4f to 0x30, 2f to 0x50)) {
            path.reset()
            path.moveTo(corners[0], corners[1] + drop)
            for (i in 1 until 4) path.lineTo(corners[i * 2], corners[i * 2 + 1] + drop)
            path.close()
            paint.color = alpha shl 24
            canvas.drawPath(path, paint)
        }

        val picture = plateFace
        val own = floatArrayOf(
            0f, 0f, picture.width.toFloat(), 0f,
            picture.width.toFloat(), picture.height.toFloat(), 0f, picture.height.toFloat()
        )
        lean.setPolyToPoly(own, 0, corners, 0, 4)
        paint.color = -1
        // The same light as on the car, a little weaker: a plate reflects well.
        if (time != Scene.DAY) paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            if (time == Scene.NIGHT) setScale(0.72f, 0.75f, 0.84f, 1f) else setScale(0.90f, 0.82f, 0.82f, 1f)
        })
        canvas.drawBitmap(picture, lean, paint)
        paint.colorFilter = null
    }

    /** The plate seen straight on: white face, black rim, blue band and heavy narrow letters. */
    private fun drawPlate(): Bitmap {
        val picture = Bitmap.createBitmap(PLATE_WIDE, PLATE_HIGH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        val face = RectF(0f, 0f, PLATE_WIDE.toFloat(), PLATE_HIGH.toFloat())
        val outline = Path().apply { addRoundRect(face, 11f, 11f, Path.Direction.CW) }
        canvas.clipPath(outline)
        brush.shader = LinearGradient(0f, 0f, 0f, face.bottom, 0xFFFAFAF8.toInt(), 0xFFCED0D4.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(face, brush)
        brush.shader = null

        val band = PLATE_WIDE * 0.1f
        brush.color = 0xFF1846AA.toInt()
        canvas.drawRect(0f, 0f, band, face.bottom, brush)

        val typed = Scene.plate(context)
        // A Turkish number is set in its three groups and gets the country's letters.
        val turkish = TURKISH.matchEntire(typed.replace(" ", ""))
        val text = turkish?.destructured?.let { (city, letters, number) -> "$city $letters $number" } ?: typed
        brush.textAlign = Paint.Align.CENTER
        brush.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        if (turkish != null) {
            brush.color = -1
            brush.textSize = 24f
            canvas.drawText("TR", band / 2, face.bottom - 11f, brush)
        }
        brush.color = 0xFF0C0E12.toInt()
        brush.style = Paint.Style.FILL_AND_STROKE
        brush.strokeWidth = 2f
        brush.textSize = PLATE_HIGH * 0.84f
        val room = (PLATE_WIDE - band) * 0.93f
        val needed = brush.measureText(text)
        if (needed > room) brush.textSize *= room / needed
        canvas.drawText(text, (band + PLATE_WIDE) / 2, face.centerY() + brush.textSize * 0.36f, brush)

        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 7f
        brush.color = 0xFF14161C.toInt()
        face.inset(3.5f, 3.5f)
        canvas.drawRoundRect(face, 9f, 9f, brush)
        return picture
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
        const val WIDE = 322f
        const val BOTTOM = 915f

        /** The pool of light ahead of the car; the car stands on its near half. */
        const val BEAM_X = 381f
        const val BEAM_Y = 665f
        const val BEAM_ACROSS = 215f
        const val BEAM_DOWN = 140f

        /** Marks nearer than [NEAREST_SEEN] are below the picture; [NEAREST] keeps the sums small. */
        const val NEAREST_SEEN = 1.9f
        const val NEAREST = 1.2f
        const val FARTHEST = 26f

        private fun repair(at: Float, side: Float, wide: Float, long: Float): Mark {
            // A rough rectangle, its corners and edges a little out of true.
            val shape = floatArrayOf(
                0f, 0f, .32f, -.04f, .68f, .03f, 1f, 0f, 1.04f, .5f, .98f, 1f, .6f, 1.05f, .25f, .97f, 0f, 1f, -.04f, .5f
            )
            return Mark(true, at, long, FloatArray(shape.size) {
                if (it % 2 == 0) side + (shape[it] - .5f) * wide else shape[it] * long
            })
        }

        private fun crack(at: Float, side: Float, long: Float): Mark {
            val wander = floatArrayOf(0f, 14f, 22f, 8f, -6f, -18f, -9f, 5f, 19f, 27f, 15f, 2f, -11f, -4f, 10f, 4f)
            return Mark(false, at, long, FloatArray(wander.size * 2) {
                if (it % 2 == 0) side + wander[it / 2] else long * (it / 2) / (wander.size - 1)
            })
        }

        val MARKS = listOf(
            repair(2f, -150f, 330f, 2.6f),
            crack(13f, 240f, 6f),
            repair(26f, -640f, 300f, 3.2f),
            repair(38f, 180f, 380f, 2f)
        )

        const val PLATE_WIDE = 400
        const val PLATE_HIGH = 89
        val TURKISH = Regex("(\\d{2})(\\p{Lu}{1,3})(\\d{2,4})")
    }
}
