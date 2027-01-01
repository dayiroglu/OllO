package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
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
    const val WEATHER = "scene_weather"

    const val DAY = 0
    const val DUSK = 1
    const val NIGHT = 2

    /** One picture for each time of day. */
    /**
     * [left] and [right] are how far the asphalt spreads sideways for every step down from the
     * horizon. Clouds fade out past [open], where something tall stands against the sky.
     */
    class Place(
        val name: Int,
        val pictures: IntArray,
        val left: Float = 1f,
        val right: Float = 1.04f,
        val open: Float = 2400f
    )

    class Point(val x: Float, val y: Float)

    /**
     * A car seen from behind, painted red; [mask] marks its paint. The places of the plate, the
     * tail lights and the two tyres are shares of the picture. [tyres] holds the middle of the
     * left one, the middle of the right one and their width. The name is a [kind] and a [number].
     */
    class Car(
        val kind: Int, val number: Int, val picture: Int, val mask: Int,
        val plate: FloatArray, val tyres: FloatArray, val lights: List<List<Point>>
    ) {
        fun name(context: Context): String = context.getString(kind, number)
    }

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

    /** The width left to the road and the car, in dp; the cockpit begins after it. */
    const val ROOM = 250f

    /** The road picture stands this far to the left, in its own 2400 wide measure, so the car fits there. */
    const val SHIFT = 68f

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
        ),
        Place(
            R.string.scene_village,
            intArrayOf(R.drawable.scene_village_day, R.drawable.scene_village_dusk, R.drawable.scene_village_night),
            1.91f, 1.97f
        ),
        Place(
            R.string.scene_forest,
            intArrayOf(R.drawable.scene_forest_day, R.drawable.scene_forest_dusk, R.drawable.scene_forest_night),
            1.91f, 1.97f, 1650f
        ),
        // Added later, so they stand last: the chosen place is saved by its position.
        Place(
            R.string.scene_steppe2,
            intArrayOf(R.drawable.scene_steppe2_day, R.drawable.scene_steppe2_dusk, R.drawable.scene_steppe2_night),
            1.91f, 1.97f
        ),
        Place(
            R.string.scene_city2,
            intArrayOf(R.drawable.scene_city2_day, R.drawable.scene_city2_dusk, R.drawable.scene_city2_night),
            1.91f, 1.97f
        )
    )

    private val HATCH_LIGHT = listOf(
        Point(0.0614f, 0.4f), Point(0.0825f, 0.352f), Point(0.14f, 0.321f), Point(0.219f, 0.338f), Point(0.298f, 0.352f)
    )

    val CARS = listOf(
        Car(
            R.string.car_hatch, 1, R.drawable.car_hatch, R.drawable.car_hatch_paint,
            floatArrayOf(0.342f, 0.653f, 0.661f, 0.741f), floatArrayOf(0.083f, 0.915f, 0.132f),
            listOf(
                HATCH_LIGHT,
                HATCH_LIGHT.map { Point(1 - it.x, it.y) }
            )
        ),
        Car(
            R.string.car_hatch, 2, R.drawable.car_hatch2, R.drawable.car_hatch2_paint,
            floatArrayOf(0.381f, 0.705f, 0.618f, 0.774f), floatArrayOf(0.077f, 0.92f, 0.132f),
            listOf(
                listOf(Point(0.057f, 0.392f), Point(0.065f, 0.356f), Point(0.094f, 0.34f), Point(0.165f, 0.345f)),
                listOf(Point(0.941f, 0.392f), Point(0.934f, 0.356f), Point(0.905f, 0.34f), Point(0.834f, 0.345f))
            )
        ),
        Car(
            R.string.car_hatch, 3, R.drawable.car_hatch3, R.drawable.car_hatch3_paint,
            floatArrayOf(0.382f, 0.675f, 0.617f, 0.745f), floatArrayOf(0.082f, 0.916f, 0.131f),
            listOf(
                listOf(Point(0.113f, 0.444f), Point(0.053f, 0.428f), Point(0.043f, 0.393f), Point(0.056f, 0.346f), Point(0.103f, 0.349f), Point(0.239f, 0.377f)),
                listOf(Point(0.886f, 0.444f), Point(0.945f, 0.428f), Point(0.955f, 0.393f), Point(0.943f, 0.346f), Point(0.896f, 0.349f), Point(0.76f, 0.377f))
            )
        ),
        Car(
            R.string.car_sedan, 1, R.drawable.car_sedan1, R.drawable.car_sedan1_paint,
            floatArrayOf(0.374f, 0.491f, 0.626f, 0.56f), floatArrayOf(0.078f, 0.919f, 0.132f),
            listOf(
                listOf(Point(0.171f, 0.553f), Point(0.101f, 0.531f), Point(0.052f, 0.48f), Point(0.054f, 0.444f), Point(0.088f, 0.431f), Point(0.149f, 0.431f)),
                listOf(Point(0.829f, 0.553f), Point(0.899f, 0.531f), Point(0.948f, 0.48f), Point(0.946f, 0.444f), Point(0.912f, 0.431f), Point(0.851f, 0.431f))
            )
        ),
        Car(
            R.string.car_sedan, 2, R.drawable.car_sedan2, R.drawable.car_sedan2_paint,
            floatArrayOf(0.371f, 0.676f, 0.628f, 0.754f), floatArrayOf(0.078f, 0.918f, 0.128f),
            listOf(
                listOf(Point(0.434f, 0.399f), Point(0.269f, 0.402f), Point(0.177f, 0.461f), Point(0.053f, 0.459f), Point(0.049f, 0.373f), Point(0.118f, 0.367f)),
                listOf(Point(0.564f, 0.399f), Point(0.729f, 0.402f), Point(0.821f, 0.461f), Point(0.946f, 0.459f), Point(0.95f, 0.373f), Point(0.881f, 0.367f))
            )
        ),
        Car(
            R.string.car_sedan, 3, R.drawable.car_sedan3, R.drawable.car_sedan3_paint,
            floatArrayOf(0.383f, 0.463f, 0.616f, 0.54f), floatArrayOf(0.079f, 0.918f, 0.137f),
            listOf(
                listOf(Point(0.321f, 0.389f), Point(0.143f, 0.369f), Point(0.069f, 0.36f), Point(0.054f, 0.399f), Point(0.054f, 0.461f)),
                listOf(Point(0.678f, 0.389f), Point(0.856f, 0.369f), Point(0.93f, 0.36f), Point(0.945f, 0.399f), Point(0.945f, 0.461f))
            )
        ),
        Car(
            R.string.car_suv, 1, R.drawable.car_suv1, R.drawable.car_suv1_paint,
            floatArrayOf(0.358f, 0.431f, 0.64f, 0.515f), floatArrayOf(0.086f, 0.911f, 0.133f),
            listOf(
                listOf(Point(0.053f, 0.388f), Point(0.048f, 0.351f), Point(0.074f, 0.323f), Point(0.269f, 0.326f)),
                listOf(Point(0.945f, 0.388f), Point(0.951f, 0.351f), Point(0.924f, 0.323f), Point(0.73f, 0.326f))
            )
        ),
        Car(
            R.string.car_suv, 2, R.drawable.car_suv2, R.drawable.car_suv2_paint,
            floatArrayOf(0.37f, 0.478f, 0.63f, 0.552f), floatArrayOf(0.082f, 0.917f, 0.135f),
            listOf(
                listOf(Point(0.082f, 0.293f), Point(0.094f, 0.354f)),
                listOf(Point(0.133f, 0.294f), Point(0.149f, 0.35f)),
                listOf(Point(0.175f, 0.294f), Point(0.194f, 0.352f)),
                listOf(Point(0.21f, 0.296f), Point(0.225f, 0.347f)),
                listOf(Point(0.918f, 0.293f), Point(0.906f, 0.354f)),
                listOf(Point(0.867f, 0.294f), Point(0.851f, 0.35f)),
                listOf(Point(0.825f, 0.294f), Point(0.806f, 0.352f)),
                listOf(Point(0.79f, 0.296f), Point(0.775f, 0.347f))
            )
        ),
        Car(
            R.string.car_suv, 3, R.drawable.car_suv3, R.drawable.car_suv3_paint,
            floatArrayOf(0.374f, 0.466f, 0.626f, 0.537f), floatArrayOf(0.086f, 0.912f, 0.137f),
            listOf(
                listOf(Point(0.077f, 0.327f), Point(0.14f, 0.327f), Point(0.14f, 0.473f), Point(0.07f, 0.479f)),
                listOf(Point(0.923f, 0.327f), Point(0.86f, 0.327f), Point(0.86f, 0.473f), Point(0.93f, 0.479f))
            )
        ),
        Car(
            R.string.car_hatch, 4, R.drawable.car_hatch4, R.drawable.car_hatch4_paint,
            floatArrayOf(0.325f, 0.677f, 0.674f, 0.79f), floatArrayOf(0.082f, 0.916f, 0.132f),
            listOf(
                listOf(Point(0.042f, 0.403f), Point(0.056f, 0.352f), Point(0.09f, 0.326f)),
                listOf(Point(0.134f, 0.339f), Point(0.206f, 0.377f), Point(0.256f, 0.413f)),
                listOf(Point(0.956f, 0.403f), Point(0.943f, 0.352f), Point(0.909f, 0.326f)),
                listOf(Point(0.865f, 0.339f), Point(0.793f, 0.377f), Point(0.742f, 0.413f))
            )
        ),
        Car(
            R.string.car_hatch, 5, R.drawable.car_hatch5, R.drawable.car_hatch5_paint,
            floatArrayOf(0.367f, 0.446f, 0.635f, 0.528f), floatArrayOf(0.083f, 0.916f, 0.136f),
            listOf(
                listOf(Point(0.052f, 0.453f), Point(0.07f, 0.402f), Point(0.099f, 0.364f), Point(0.112f, 0.353f)),
                listOf(Point(0.129f, 0.356f), Point(0.213f, 0.359f), Point(0.281f, 0.373f)),
                listOf(Point(0.949f, 0.453f), Point(0.932f, 0.402f), Point(0.902f, 0.364f), Point(0.889f, 0.353f)),
                listOf(Point(0.873f, 0.356f), Point(0.788f, 0.359f), Point(0.72f, 0.373f))
            )
        ),
        Car(
            R.string.car_sedan, 4, R.drawable.car_sedan4, R.drawable.car_sedan4_paint,
            floatArrayOf(0.377f, 0.456f, 0.623f, 0.533f), floatArrayOf(0.082f, 0.917f, 0.142f),
            listOf(
                listOf(Point(0.054f, 0.416f), Point(0.136f, 0.429f)),
                listOf(Point(0.054f, 0.458f), Point(0.143f, 0.477f)),
                listOf(Point(0.154f, 0.45f), Point(0.27f, 0.451f)),
                listOf(Point(0.154f, 0.488f), Point(0.267f, 0.486f)),
                listOf(Point(0.946f, 0.416f), Point(0.864f, 0.429f)),
                listOf(Point(0.946f, 0.458f), Point(0.857f, 0.477f)),
                listOf(Point(0.846f, 0.45f), Point(0.73f, 0.451f)),
                listOf(Point(0.846f, 0.488f), Point(0.733f, 0.486f))
            )
        ),
        Car(
            R.string.car_sedan, 5, R.drawable.car_sedan5, R.drawable.car_sedan5_paint,
            floatArrayOf(0.37f, 0.486f, 0.628f, 0.571f), floatArrayOf(0.082f, 0.916f, 0.134f),
            listOf(
                listOf(Point(0.165f, 0.509f), Point(0.066f, 0.463f), Point(0.049f, 0.409f), Point(0.061f, 0.36f), Point(0.115f, 0.335f)),
                listOf(Point(0.131f, 0.329f), Point(0.19f, 0.289f), Point(0.26f, 0.297f)),
                listOf(Point(0.834f, 0.509f), Point(0.933f, 0.463f), Point(0.95f, 0.409f), Point(0.938f, 0.36f), Point(0.884f, 0.335f)),
                listOf(Point(0.868f, 0.329f), Point(0.809f, 0.289f), Point(0.739f, 0.297f))
            )
        ),
        Car(
            R.string.car_suv, 4, R.drawable.car_suv4, R.drawable.car_suv4_paint,
            floatArrayOf(0.368f, 0.437f, 0.632f, 0.511f), floatArrayOf(0.087f, 0.911f, 0.135f),
            listOf(
                listOf(Point(0.069f, 0.328f), Point(0.055f, 0.388f), Point(0.058f, 0.481f)),
                listOf(Point(0.092f, 0.316f), Point(0.133f, 0.415f), Point(0.15f, 0.492f)),
                listOf(Point(0.931f, 0.328f), Point(0.945f, 0.388f), Point(0.942f, 0.481f)),
                listOf(Point(0.908f, 0.316f), Point(0.867f, 0.415f), Point(0.85f, 0.492f))
            )
        ),
        Car(
            R.string.car_suv, 5, R.drawable.car_suv5, R.drawable.car_suv5_paint,
            floatArrayOf(0.361f, 0.405f, 0.641f, 0.49f), floatArrayOf(0.081f, 0.918f, 0.132f),
            listOf(
                listOf(Point(0.139f, 0.395f), Point(0.299f, 0.391f)),
                listOf(Point(0.054f, 0.382f), Point(0.072f, 0.346f), Point(0.127f, 0.297f)),
                listOf(Point(0.863f, 0.395f), Point(0.702f, 0.391f)),
                listOf(Point(0.947f, 0.382f), Point(0.93f, 0.346f), Point(0.874f, 0.297f))
            )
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

    /** 0 follows the forecast, 1 is off, the others keep one kind of weather. */
    fun weatherChoice(context: Context) = Look.prefs(context).getInt(WEATHER, 0).coerceIn(0, 5)

    /** The weather to draw, one of the kinds of [SceneSky]. */
    fun sky(context: Context): Int {
        val choice = weatherChoice(context)
        if (choice > 0) return (choice - 1).let { if (it == 0) SceneSky.CLEAR else it }
        if (!Weather.enabled(context)) return SceneSky.CLEAR
        return try {
            val store = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
            // An old forecast says nothing about the sky now.
            if (System.currentTimeMillis() - store.getLong("time", 0L) > 3 * 3_600_000L) return SceneSky.CLEAR
            when (JSONObject(store.getString("data", null)!!).getJSONObject("current").getInt("weather_code")) {
                3 -> SceneSky.CLOUD
                45, 48 -> SceneSky.FOG
                in 71..77, 85, 86 -> SceneSky.SNOW
                in 51..67, in 80..82, in 95..99 -> SceneSky.RAIN
                else -> SceneSky.CLEAR
            }
        } catch (e: Exception) {
            SceneSky.CLEAR
        }
    }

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
        "${chosen(context)} ${place(context).name} ${car(context).picture} ${paint(context).name} ${timeChoice(context)} ${plate(context)} ${weatherChoice(context)}"

    /**
     * Lays the bottom layout over the road: the column moves right and the range card takes
     * the sky above the car.
     */
    fun install(activity: Activity) {
        fun dp(value: Float) = (value * activity.resources.displayMetrics.density).toInt()
        val column = activity.findViewById<View>(R.id.cluster).parent as LinearLayout
        val screen = column.parent as ViewGroup
        val gauge = activity.findViewById<SpeedGaugeView>(R.id.gauge)
        val road = SceneView(activity)
        val whole = SceneStage(activity)
        screen.removeView(column)
        whole.addView(road, FrameLayout.LayoutParams(-1, -1))
        whole.addView(column, FrameLayout.LayoutParams(-1, -1))
        // The column is off the screen for the moment, so it is searched itself.
        whole.cards = column.findViewById<View>(R.id.card_maintenance).parent.parent as View
        RangeCard.install(activity, whole)
        screen.addView(whole)
        column.background = null
        for (i in 0 until column.childCount) {
            val child = column.getChildAt(i)
            (child.layoutParams as LinearLayout.LayoutParams).marginStart = dp(ROOM)
        }
        gauge.onSpeed = { road.speed = it }
        road.onCar = { ThemePicker.quick(activity) }

        // Words that lie straight on the picture take their colour from it, not from light and dark mode.
        val clock = activity.findViewById<TextView>(R.id.top_clock)
        val date = activity.findViewById<TextView>(R.id.top_date)
        fun inks(day: Boolean) {
            val halo = if (day) 0xC0FFFFFF.toInt() else 0xC0000000.toInt()
            clock.setTextColor(if (day) 0xFF15181F.toInt() else -1)
            screen.rootView.findViewWithTag<android.widget.ImageButton>(ThemeSwitch.TAG)?.imageTintList =
                android.content.res.ColorStateList.valueOf(if (day) 0xFF15181F.toInt() else -1)
            date.setTextColor(if (day) 0xFF30343F.toInt() else 0xE6FFFFFF.toInt())
            clock.setShadowLayer(4f, 0f, 1f, halo)
            date.setShadowLayer(4f, 0f, 1f, halo)
        }
        inks(time(activity) == DAY)
        road.onPicture = { picture -> road.post { inks(picture == DAY) } }
    }
}
