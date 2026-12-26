package com.dayiroglu.ollo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import kotlin.math.min

object Web {
    /** Null when the device ships without a working WebView. */
    @SuppressLint("SetJavaScriptEnabled")
    fun create(context: Context, onPage: (String) -> Unit = {}): WebView? = try {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                // Only web addresses; app links would leave the cockpit.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    request.url.scheme != "http" && request.url.scheme != "https"

                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = onPage(url)
            }
        }
    } catch (e: Exception) {
        Toast.makeText(context, R.string.not_found, Toast.LENGTH_SHORT).show()
        null
    }

    /** Rounds a view's corners; with no radius given it takes the cockpit's pill shape. */
    fun round(view: View, radiusDp: Float? = null) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(target: View, outline: Outline) {
                val dp = target.resources.displayMetrics.density
                val radius = when {
                    radiusDp != null -> radiusDp * dp
                    target.height > target.width -> min(180 * dp, target.width / 2f)
                    else -> target.height / 2f
                }
                outline.setRoundRect(0, 0, target.width, target.height, radius)
            }
        }
        view.clipToOutline = true
    }
}
