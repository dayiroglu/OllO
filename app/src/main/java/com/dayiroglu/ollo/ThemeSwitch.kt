package com.dayiroglu.ollo

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageButton
import android.widget.LinearLayout
import kotlin.math.hypot

/**
 * The button beside the clock that goes from the scene theme to the colourful one and back. The
 * old screen is kept as a picture, and the new one opens through it in a growing circle.
 */
object ThemeSwitch {
    const val TAG = "theme_switch"

    private class Leaving(val picture: Bitmap, val x: Float, val y: Float)

    private var leaving: Leaving? = null

    fun install(activity: Activity) {
        val landscape = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        // The scene theme needs its own unlock and a screen held sideways.
        if (!landscape || !License.unlocked(activity, License.SCENE)) return
        val dp = activity.resources.displayMetrics.density
        val clock = activity.findViewById<View>(R.id.top_clock)
        val bar = clock.parent as LinearLayout
        val button = ImageButton(activity).apply {
            // "<" opens the scene, ">" closes it.
            setImageResource(if (Scene.chosen(activity)) R.drawable.ic_scene_close else R.drawable.ic_scene_open)
            tag = TAG
            imageTintList = ColorStateList.valueOf(activity.getColor(R.color.text))
            background = null
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setPadding((7 * dp).toInt(), (7 * dp).toInt(), (7 * dp).toInt(), (7 * dp).toInt())
            contentDescription = activity.getString(R.string.scene_switch)
            setOnClickListener { change(activity, this) }
        }
        bar.addView(button, bar.indexOfChild(clock), LinearLayout.LayoutParams((34 * dp).toInt(), (34 * dp).toInt()).apply {
            marginStart = (4 * dp).toInt()
        })
        (clock.layoutParams as ViewGroup.MarginLayoutParams).marginStart = (8 * dp).toInt()
    }

    private fun change(activity: Activity, button: View) {
        val screen = activity.window.decorView
        val toScene = !Scene.chosen(activity)
        val at = IntArray(2)
        button.getLocationInWindow(at)
        leaving = try {
            val picture = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
            screen.draw(Canvas(picture))
            Leaving(picture, at[0] + button.width / 2f, at[1] + button.height / 2f)
        } catch (e: Throwable) {
            // Too little memory for the picture: change without the show.
            null
        }
        Scene.choose(activity, toScene)
        Theme3D.choose(activity, !toScene && License.unlocked(activity, License.THREE))
        activity.recreate()
    }

    /** Plays the change on the screen that has just been built. */
    fun reveal(activity: Activity) {
        val old = leaving ?: return
        leaving = null
        val root = activity.window.decorView as ViewGroup
        val cover = Cover(activity, old)
        root.addView(cover, ViewGroup.LayoutParams(-1, -1))
        cover.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                cover.viewTreeObserver.removeOnPreDrawListener(this)
                slideDock(activity)
                val far = hypot(cover.width.toFloat(), cover.height.toFloat())
                ValueAnimator.ofFloat(0f, far).apply {
                    duration = 750
                    startDelay = 80
                    interpolator = AccelerateDecelerateInterpolator()
                    addUpdateListener {
                        cover.radius = it.animatedValue as Float
                        cover.invalidate()
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) = root.removeView(cover)
                    })
                    start()
                }
                return true
            }
        })
    }

    /** The bar of apps comes in from the edge it lives on. */
    private fun slideDock(activity: Activity) {
        val bar = activity.findViewById<View>(R.id.dock)?.parent as? View ?: return
        val side = if (Scene.on) "bottom" else SettingsActivity.dockSide(activity)
        when (side) {
            "left" -> bar.translationX = -bar.width.toFloat()
            "right" -> bar.translationX = bar.width.toFloat()
            "top" -> bar.translationY = -bar.height.toFloat()
            else -> bar.translationY = bar.height.toFloat()
        }
        bar.animate().translationX(0f).translationY(0f).setStartDelay(300).setDuration(550).start()
    }

    private class Cover(context: Context, private val old: Leaving) : View(context) {
        var radius = 0f
        private val path = Path()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(old.picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }

        override fun onDraw(canvas: Canvas) {
            // Everything but the circle.
            path.reset()
            path.fillType = Path.FillType.EVEN_ODD
            path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            path.addCircle(old.x, old.y, radius, Path.Direction.CW)
            canvas.drawPath(path, paint)
        }

        // Touches wait until the change is over.
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: android.view.MotionEvent) = true
    }
}
