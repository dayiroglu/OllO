package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/** A small browser inside the cockpit; the web view is made when first needed. */
class BrowserPage(private val activity: Activity) {
    private val store = activity.getSharedPreferences("browser", Context.MODE_PRIVATE)
    private val frame = activity.findViewById<FrameLayout>(R.id.web_frame)
    private val address = activity.findViewById<EditText>(R.id.address)
    private val zoomLabel = activity.findViewById<TextView>(R.id.zoom)
    private val bookmarks = activity.findViewById<LinearLayout>(R.id.bookmarks)
    private var web: WebView? = null
    private var held = false
    private var zoom = store.getInt("zoom", 80)
    private val home = "https://www.google.com/"

    init {
        Web.round(frame, 18f)
        activity.findViewById<View>(R.id.web_back).setOnClickListener { web?.goBack() }
        activity.findViewById<View>(R.id.web_forward).setOnClickListener { web?.goForward() }
        activity.findViewById<View>(R.id.web_reload).setOnClickListener { web?.reload() }
        activity.findViewById<View>(R.id.web_home).setOnClickListener { load(home) }
        activity.findViewById<View>(R.id.zoom_out).setOnClickListener { zoomTo(zoom - 10) }
        activity.findViewById<View>(R.id.zoom_in).setOnClickListener { zoomTo(zoom + 10) }
        address.setOnEditorActionListener { _, _, _ ->
            val typed = address.text.toString().trim()
            if (typed.isNotEmpty()) load(
                when {
                    typed.startsWith("http://") || typed.startsWith("https://") -> typed
                    '.' in typed && ' ' !in typed -> "https://$typed"
                    else -> "https://www.google.com/search?q=" + Uri.encode(typed)
                }
            )
            address.clearFocus()
            (activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(address.windowToken, 0)
            true
        }
        address.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> frame.post { fit() } }
        val bar = activity.findViewById<View>(R.id.web_bar)
        (frame.parent as View).addOnLayoutChangeListener { root, _, _, _, _, _, _, _, _ ->
            root.post { inside(root, bar) }
        }
        showBookmarks()
    }

    /** Keeps the corners of the toolbar and the page inside the rounded cockpit. */
    private fun inside(root: View, bar: View) {
        val dp = activity.resources.displayMetrics.density
        if (root.width <= root.height) {
            // Portrait: a tall pill with 180dp corners.
            val radius = minOf(180 * dp, root.width / 2f)
            val inner = radius - 22 * dp
            fun side(fromEdge: Float): Int {
                val dy = (radius - fromEdge).coerceIn(0f, inner)
                return (radius - kotlin.math.sqrt(inner * inner - dy * dy) + 4 * dp).toInt()
            }
            margins(bar, side(96 * dp), (96 * dp).toInt(), 0)
            margins(frame, side(80 * dp), (162 * dp).toInt(), (80 * dp).toInt())
            return
        }
        val radius = root.height / 2f
        val inner = radius - 22 * dp
        fun side(y: Float): Int {
            val dy = minOf(kotlin.math.abs(y - radius), inner)
            return (radius - kotlin.math.sqrt(inner * inner - dy * dy) + 4 * dp).toInt()
        }
        margins(bar, side(30 * dp), (30 * dp).toInt(), 0)
        margins(frame, side(root.height - 46 * dp), (96 * dp).toInt(), (42 * dp).toInt())
    }

    private fun margins(view: View, side: Int, top: Int, bottom: Int) {
        val params = view.layoutParams as FrameLayout.LayoutParams
        if (params.marginStart == side && params.topMargin == top && params.bottomMargin == bottom) return
        params.marginStart = side
        params.marginEnd = side
        params.topMargin = top
        params.bottomMargin = bottom
        view.layoutParams = params
    }

    /** While the cockpit grows or shrinks the page keeps its largest size and is only clipped. */
    fun hold(extra: Int) {
        val view = web ?: return
        if (!held) {
            held = true
            val height = ((frame.height + extra) / (zoom / 100f)).toInt()
            view.layoutParams = FrameLayout.LayoutParams(view.width, height)
        }
    }

    fun release() {
        if (!held) return
        held = false
        fit()
    }

    fun open() {
        if (web != null) return
        web = Web.create(activity) { if (!address.hasFocus()) address.setText(it) }?.also {
            frame.addView(it)
            fit()
            it.loadUrl(home)
        }
    }

    fun show(url: String) {
        open()
        load(url)
    }

    fun resume() = web?.onResume()
    fun pause() = web?.onPause()
    fun destroy() {
        frame.removeAllViews()
        web?.destroy()
    }

    private fun load(url: String) {
        web?.loadUrl(url)
    }

    private fun zoomTo(value: Int) {
        zoom = value.coerceIn(40, 200)
        store.edit().putInt("zoom", zoom).apply()
        fit()
    }

    // Page zoom: lay the web view out larger or smaller, then scale it back to the frame.
    private fun fit() {
        zoomLabel.text = "$zoom%"
        val view = web ?: return
        if (held || frame.width == 0) return
        val scale = zoom / 100f
        val width = (frame.width / scale).toInt()
        val height = (frame.height / scale).toInt()
        view.pivotX = 0f
        view.pivotY = 0f
        view.scaleX = scale
        view.scaleY = scale
        if (view.layoutParams.width != width || view.layoutParams.height != height) {
            view.layoutParams = FrameLayout.LayoutParams(width, height)
        }
    }

    private fun saved(): List<Pair<String, String>> {
        val text = store.getString("bookmarks", null) ?: return listOf(
            "Google" to home,
            "YouTube" to "https://m.youtube.com/",
            activity.getString(R.string.news) to "https://news.google.com/"
        )
        val array = JSONArray(text)
        return (0 until array.length()).map {
            array.getJSONObject(it).let { item -> item.getString("name") to item.getString("url") }
        }
    }

    private fun save(items: List<Pair<String, String>>) {
        val array = JSONArray()
        items.forEach { array.put(JSONObject().put("name", it.first).put("url", it.second)) }
        store.edit().putString("bookmarks", array.toString()).apply()
        showBookmarks()
    }

    private fun showBookmarks() {
        bookmarks.removeAllViews()
        val inflater = activity.layoutInflater
        for (item in saved()) {
            val chip = inflater.inflate(R.layout.chip_bookmark, bookmarks, false) as TextView
            chip.text = item.first
            chip.setOnClickListener { load(item.second) }
            chip.setOnLongClickListener {
                AlertDialog.Builder(activity)
                    .setTitle(item.first)
                    .setPositiveButton(R.string.delete) { _, _ -> save(saved() - item) }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
                true
            }
            bookmarks.addView(chip)
        }
        val add = inflater.inflate(R.layout.chip_bookmark, bookmarks, false) as TextView
        add.text = "+"
        add.setOnClickListener {
            val url = web?.url ?: return@setOnClickListener
            val name = Uri.parse(url).host?.removePrefix("www.")?.removePrefix("m.")?.substringBefore('.') ?: url
            if (saved().none { it.second == url }) save(saved() + (name.replaceFirstChar { it.uppercase() } to url))
        }
        bookmarks.addView(add)
    }
}
