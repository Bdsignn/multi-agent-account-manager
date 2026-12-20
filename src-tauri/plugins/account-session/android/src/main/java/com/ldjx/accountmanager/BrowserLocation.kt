package com.ldjx.accountmanager

import android.content.Context
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.ldjx.accountmanager.session.R
import java.util.WeakHashMap

/** Optional test location for top-level HTTPS account pages. All calls run on the UI thread. */
internal object BrowserLocation {
    private val views = WeakHashMap<WebView, Boolean>()
    private var script: String? = null
    private const val reset = "window.__multiMusePoint?.(null);"
    private val documentStart by lazy {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    }

    fun attach(view: WebView) {
        if (views.put(view, true) == null && script != null) applyPoint(view, script)
    }

    fun onPage(view: WebView) {
        // Fallback for older Android System WebView versions.
        if (!documentStart) script?.let { view.evaluateJavascript(it, null) }
    }

    fun update(context: Context, args: BrowserPointArgs): Int {
        require(args.latitude in -90.0..90.0 && args.longitude in -180.0..180.0)
        val next = if (args.enabled) {
            val code = context.assets.open("mm-browser-point.js").bufferedReader().use { it.readText() }
            code.replace("/*POINT*/null", "[${args.latitude},${args.longitude}]")
        } else null
        val live = views.keys.toList()
        try {
            live.forEach { applyPoint(it, next) }
        } catch (error: Exception) {
            live.forEach { runCatching { applyPoint(it, script) } }
            throw error
        }
        script = next
        return live.size
    }

    private fun applyPoint(view: WebView, code: String?) {
        val tag = R.id.mm_location_handler
        (view.getTag(tag) as? ScriptHandler)?.remove()
        view.setTag(tag, null)
        if (code != null && documentStart) {
            view.setTag(tag, WebViewCompat.addDocumentStartJavaScript(view, code, setOf("*")))
        }
        view.evaluateJavascript(code ?: reset, null)
    }
}
