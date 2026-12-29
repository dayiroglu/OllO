package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

/** The 3D look over a moving road, with the car on the left and the app bar at the bottom. */
object Scene {
    private const val KEY = "theme_scene"
    const val PLACE = "scene_place"
    const val CAR = "scene_car"
    const val TIME = "scene_time"
    const val PLATE = "scene_plate"
    const val COLOR = "scene_color"

    const val DAY = 0
    const val DUSK = 1
    const val NIGHT = 2

    /** One picture for each time of day. */
    class Place(val name: Int, val pictures: IntArray)

    class Point(val x: Float, val y: Float)

    /**
     * A car seen from behind, painted red; [mask] marks its paint. The places of the plate and
     * the tail lights are shares of the picture.
     */
    class Car(
        val name: Int, val picture: Int, val mask: Int, val plate: FloatArray, val lights: List<List<Point>>
    )

    /**
     * A paint. [depth] is how strongly the shading of the picture carries over; the first one
     * leaves the picture as it is.
     */
    class Paint(val name: Int, val color: Int, val depth: Float)

    val PAINTS = listOf(
        Paint(R.string.color_red, 0, 1f),
        Paint(R.string.color_blue, 0x1E5CBE, 1f),
        Paint(R.string.color_green, 0x1C824E, 1f),
        Paint(R.string.color_yellow, 0xF0BE14, 0.85f),
        Paint(R.string.color_black, 0x222428, 1.1f),
        Paint(R.string.color_white, 0xE8EBF0, 0.45f),
        Paint(R.string.color_silver, 0xA4ACB8, 0.9f),
        Paint(R.string.color_grey, 0x585D66, 1f)
    )

    private fun place(name: Int, day: Int, dusk: Int, night: Int) = Place(name, intArrayOf(day, dusk, night))

    /** In all of them the road meets the horizon at the same point; SceneView draws by it. */
    val PLACES = listOf(
        place(
            R.string.scene_steppe,
            R.drawable.scene_steppe_day, R.drawable.scene_steppe_dusk, R.drawable.scene_steppe_night
        ),
        place(
            R.string.scene_city,
            R.drawable.scene_city_day, R.drawable.scene_city_dusk, R.drawable.scene_city_night
        ),
        place(
            R.string.scene_nature,
            R.drawable.scene_nature_day, R.drawable.scene_nature_dusk, R.drawable.scene_nature_night
        )
    )

    private val HATCH_LIGHT = listOf(
        Point(0.0614f, 0.4f), Point(0.0825f, 0.352f), Point(0.14f, 0.321f), Point(0.219f, 0.338f), Point(0.298f, 0.352f)
    )

    val CARS = listOf(
        Car(
            R.string.car_hatch, R.drawable.car_hatch, R.drawable.car_hatch_paint, floatArrayOf(0.342f, 0.653f, 0.661f, 0.741f),
            listOf(HATCH_LIGHT, HATCH_LIGHT.map { Point(1 - it.x, it.y) })
        )
    )

    /** Read while the home screen is built. */
    var on = false
        private set

    fun chosen(context: Context) = Look.prefs(context).getBoolean(KEY, false) && License.unlocked(context, License.SCENE)

    fun choose(context: Context, value: Boolean) = Look.prefs(context).edit().putBoolean(KEY, value).apply()

    fun start(context: Context) {
        on = chosen(context) && context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    fun place(context: Context) = PLACES[Look.prefs(context).getInt(PLACE, 0).coerceIn(0, PLACES.size - 1)]

    fun car(context: Context) = CARS[Look.prefs(context).getInt(CAR, 0).coerceIn(0, CARS.size - 1)]

    fun paint(context: Context) = PAINTS[Look.prefs(context).getInt(COLOR, 0).coerceIn(0, PAINTS.size - 1)]

    fun plate(context: Context) = Look.prefs(context).getString(PLATE, "").orEmpty()

    /** 0 follows the sun; the others keep one picture. */
    fun timeChoice(context: Context) = Look.prefs(context).getInt(TIME, 0).coerceIn(0, 3)

    fun time(context: Context): Int {
        val choice = timeChoice(context)
        if (choice > 0) return choice - 1
        var rise = "07:00"
        var set = "19:00"
        try {
            val data = context.getSharedPreferences("weather", Context.MODE_PRIVATE).getString("data", null)
            val daily = JSONObject(data!!).getJSONObject("daily")
            rise = daily.getJSONArray("sunrise").getString(0).takeLast(5)
            set = daily.getJSONArray("sunset").getString(0).takeLast(5)
        } catch (e: Exception) {
            // No forecast yet.
        }
        fun minutes(text: String) = text.take(2).toInt() * 60 + text.takeLast(2).toInt()
        val now = minutes(SimpleDateFormat("HH:mm", Locale.US).format(Date()))
        val up = minutes(rise)
        val down = minutes(set)
        return when {
            now in up - 30..up + 45 || now in down - 60..down + 30 -> DUSK
            now in up..down -> DAY
            else -> NIGHT
        }
    }

    fun signature(context: Context) =
        "${chosen(context)} ${place(context).name} ${car(context).name} ${paint(context).name} ${timeChoice(context)} ${plate(context)}"

    /**
     * Lays the bottom layout over the road: the column moves right, the speed gauge goes to the
     * sky above the car and the compass takes its place in the cockpit.
     */
    fun install(activity: Activity) {
        fun dp(value: Float) = (value * activity.resources.displayMetrics.density).toInt()
        val column = activity.findViewById<View>(R.id.cluster).parent as LinearLayout
        val screen = column.parent as ViewGroup
        val gauge = activity.findViewById<SpeedGaugeView>(R.id.gauge)
        val home = gauge.parent as ViewGroup
        val slot = home.indexOfChild(gauge)
        val size = gauge.layoutParams
        home.removeView(gauge)
        home.addView(AnalogClockView(activity, null).apply {
            id = R.id.compass_left
            tag = "left"
            alwaysCompass = true
        }, slot, size)

        val road = SceneView(activity)
        val whole = FrameLayout(activity)
        screen.removeView(column)
        whole.addView(road, FrameLayout.LayoutParams(-1, -1))
        whole.addView(column, FrameLayout.LayoutParams(-1, -1))
        whole.addView(gauge, FrameLayout.LayoutParams(dp(238f), dp(238f), Gravity.TOP or Gravity.START))
        // The half circle follows the picture: centred over the car on every screen shape.
        whole.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val scale = maxOf((right - left) / 2400f, (bottom - top) / 1080f)
            val side = (477 * scale).toInt()
            val x = (392 * scale).toInt() - side / 2
            val y = ((bottom - top - 1080 * scale) * 0.6f + 292 * scale).toInt() - side / 2
            val place = gauge.layoutParams as FrameLayout.LayoutParams
            if (place.width != side || place.leftMargin != x || place.topMargin != y) whole.post {
                gauge.layoutParams = place.apply {
                    width = side
                    height = side
                    leftMargin = x
                    topMargin = y
                }
            }
        }
        screen.addView(whole)
        column.background = null
        for (i in 0 until column.childCount) {
            val child = column.getChildAt(i)
            (child.layoutParams as LinearLayout.LayoutParams).marginStart = dp(318f)
        }
        gauge.onSpeed = { road.speed = it }
    }
}
