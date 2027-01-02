package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The middle of the home page in the Colorful and Scene themes: a greeting, the song with its
 * cover and time, and the track buttons in their own capsule.
 */
object HomeMiddle {
    private fun dp(context: Context, value: Float) = (value * context.resources.displayMetrics.density).toInt()

    /** Puts the new column where the date and the small buttons were. */
    fun install(activity: Activity) {
        val song = activity.findViewById<View>(R.id.home_song) ?: return
        val column = song.parent as LinearLayout
        val row = activity.findViewById<View>(R.id.home_play).parent as View
        // The date and the sun times stay for those who write to them, out of sight.
        column.removeView(song)
        column.removeView(row)
        for (i in 0 until column.childCount) column.getChildAt(i).visibility = View.GONE
        column.layoutParams = column.layoutParams.also { it.width = dp(activity, 330f) }

        // A squarer screen, as a head unit has, leaves height to spare between the dials: the
        // greeting moves up and the keys down, and both may reach a little over the column,
        // where the round dials have already drawn back. Not in the Scene theme.
        val screen = activity.resources.displayMetrics
        val roomy = !Scene.on && screen.widthPixels < screen.heightPixels * 1.95f
        val reach = if (roomy) -dp(activity, 24f) else 0
        // The wider greeting and keys stand out of the column, so neither it nor what holds it
        // up to the cockpit page may cut them off.
        if (roomy) {
            var holder: View? = column
            while (holder is ViewGroup) {
                holder.clipChildren = false
                if (holder is CircleFrame) break
                holder = holder.parent as? View
            }
        }
        fun wide(height: Float, top: Float) = LinearLayout.LayoutParams(-1, dp(activity, height)).apply {
            topMargin = dp(activity, top)
            marginStart = reach
            marginEnd = reach
        }

        fun text(size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
            textSize = size
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            setTextColor(activity.getColor(color))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val greeting = text(14f, R.color.text, true).apply {
            id = R.id.home_greeting
            gravity = Gravity.CENTER
            compoundDrawablePadding = dp(activity, 8f)
            setPadding(dp(activity, 14f), 0, dp(activity, 14f), 0)
            visibility = View.GONE
        }
        column.addView(greeting, wide(34f, 14f))

        val card = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 18f), 0, dp(activity, 18f), 0)
            tag = "home_card"
        }
        card.addView(CoverView(activity).apply { id = R.id.home_art },
            LinearLayout.LayoutParams(dp(activity, 98f), dp(activity, 98f)))
        val words = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        words.addView(text(18f, R.color.text, true).apply {
            id = R.id.home_song
            gravity = Gravity.CENTER_HORIZONTAL
        })
        words.addView(text(13f, R.color.muted).apply {
            id = R.id.home_artist
            gravity = Gravity.CENTER_HORIZONTAL
        },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(activity, 6f) })
        words.addView(SongBar(activity).apply {
            id = R.id.home_bar
            visibility = View.GONE
        },
            LinearLayout.LayoutParams(-1, dp(activity, 34f)).apply { topMargin = dp(activity, 10f) })
        card.addView(words, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(activity, 16f) })
        column.addView(card, LinearLayout.LayoutParams(-1, dp(activity, 136f)).apply {
            topMargin = dp(activity, if (roomy) 51f else 8f)
        })

        val keys = LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            tag = "home_keys"
        }
        fun key(id: Int, icon: Int, width: Float, height: Float, pad: Float, gap: Float, name: Int) {
            val button = ImageButton(activity).apply {
                this.id = id
                setImageResource(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                imageTintList = ColorStateList.valueOf(activity.getColor(R.color.text))
                setPadding(dp(activity, pad), dp(activity, pad), dp(activity, pad), dp(activity, pad))
                contentDescription = activity.getString(name)
            }
            keys.addView(button, LinearLayout.LayoutParams(dp(activity, width), dp(activity, height)).apply {
                marginStart = dp(activity, gap)
            })
        }
        key(R.id.home_prev, R.drawable.ic_prev, 76f, 40f, 11f, 0f, R.string.previous)
        key(R.id.home_play, R.drawable.ic_play, 108f, 46f, 11f, 16f, R.string.play)
        key(R.id.home_next, R.drawable.ic_next, 76f, 40f, 11f, 16f, R.string.next)
        column.addView(keys, wide(68f, if (roomy) 56f else 12f))
    }

    /** The frames from blue to the accent colour, again after every change of colour. */
    fun paint(activity: Activity) {
        val greeting = activity.findViewById<View>(R.id.home_greeting) ?: return
        val light = Look.isLight(activity)
        val accent = Accent.color(activity)
        val blue = if (light) 0xFF5A96F0.toInt() else 0xFF78BEFF.toInt()
        val fill = if (light) 0xB3FFFFFF.toInt() else 0x8C1A2233.toInt()
        val line = dp(activity, 1.5f).toFloat()
        fun frame(radius: Float) = FrameDrawable(dp(activity, radius).toFloat(), blue, accent, line, fill)
        val column = greeting.parent as ViewGroup
        greeting.background = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(activity, 17f).toFloat()
            setStroke(dp(activity, 1f), if (light) 0x26000000 else 0x38FFFFFF)
        }
        column.findViewWithTag<View>("home_card")?.background = frame(70f)
        column.findViewWithTag<View>("home_keys")?.background = frame(34f)
    }

    /** Fills the greeting pill; false when this home page has none. */
    fun greet(activity: Activity): Boolean {
        val pill = activity.findViewById<TextView>(R.id.home_greeting) ?: return false
        val driver = Units.text(activity, Units.DRIVER)
        val hello = if (driver.isEmpty()) "" else activity.getString(R.string.greeting, driver)
        val car = listOf(Units.text(activity, Units.CAR), Units.text(activity, Units.TAG))
            .filter { it.isNotEmpty() }.joinToString("  ")
        val whole = listOf(hello, car).filter { it.isNotEmpty() }.joinToString("  •  ")
        pill.visibility = if (whole.isEmpty()) View.GONE else View.VISIBLE
        pill.text = SpannableString(whole).apply {
            if (car.isNotEmpty()) setSpan(
                ForegroundColorSpan(Accent.color(activity)),
                whole.length - car.length, whole.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return true
    }

    fun song(activity: Activity, artist: CharSequence, art: Bitmap?, share: Float?, position: String, length: String) {
        // Without a time line the two lines of words stand in the middle beside the cover.
        val side = if (share == null) Gravity.CENTER_HORIZONTAL else Gravity.START
        activity.findViewById<TextView>(R.id.home_song)?.gravity = side
        activity.findViewById<TextView>(R.id.home_artist)?.apply {
            text = artist
            gravity = side
        }
        activity.findViewById<View>(R.id.home_bar)?.visibility = if (share == null) View.GONE else View.VISIBLE
        activity.findViewById<CoverView>(R.id.home_art)?.art = art
        activity.findViewById<SongBar>(R.id.home_bar)?.show(share, position, length)
    }
}

/** The round cover in its ring; a note while there is none. */
class CoverView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val note = context.getDrawable(R.drawable.ic_music)!!.mutate()

    var art: Bitmap? = null
        set(value) {
            if (field === value) return
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val c = width / 2f
        val accent = Accent.color(context)
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0xFF151A26.toInt()
        canvas.drawCircle(c, c, c * 0.9f, paint)
        val cover = art
        if (cover != null) {
            val scale = c * 1.8f / minOf(cover.width, cover.height)
            paint.shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(c - cover.width * scale / 2, c - cover.height * scale / 2)
                })
            }
            paint.color = -1
            canvas.drawCircle(c, c, c * 0.86f, paint)
        } else {
            val half = (c * 0.38f).toInt()
            note.setTint(accent)
            note.setBounds(c.toInt() - half, c.toInt() - half, c.toInt() + half, c.toInt() + half)
            note.draw(canvas)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = c * 0.05f
        paint.color = -1
        paint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFFFFD36B.toInt(), accent, Shader.TileMode.CLAMP)
        canvas.drawCircle(c, c, c * 0.93f, paint)
        paint.shader = null
    }
}

/** How far the song is, with the two times below; it only shows. */
class SongBar(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var share: Float? = null
    private var position = ""
    private var length = ""

    fun show(share: Float?, position: String, length: String) {
        this.share = share
        this.position = position
        this.length = length
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val done = share ?: return
        val dp = resources.displayMetrics.density
        val accent = Accent.color(context)
        val y = 7 * dp
        val from = 6 * dp
        val to = width - 6 * dp
        val at = from + (to - from) * done.coerceIn(0f, 1f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 4 * dp
        paint.color = context.getColor(R.color.track)
        canvas.drawLine(from, y, to, y, paint)
        paint.color = accent
        canvas.drawLine(from, y, at, y, paint)
        canvas.drawCircle(at, y, 6 * dp, paint)
        paint.color = context.getColor(R.color.muted)
        paint.textSize = 11 * dp
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(position, from, y + 22 * dp, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(length, to, y + 22 * dp, paint)
    }
}
