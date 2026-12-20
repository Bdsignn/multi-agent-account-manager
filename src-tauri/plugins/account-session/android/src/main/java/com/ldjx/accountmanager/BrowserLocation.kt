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
    private var started = false
    private const val PREFS = "multi_muse_location"
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun saved(context: Context): BrowserPointArgs {
        val p = prefs(context)
        return BrowserPointArgs().apply {
            country = p.getString("country", "") ?: ""
            address = p.getString("address", "") ?: ""
            latitude = p.getString("latitude", "0")?.toDoubleOrNull() ?: 0.0
            longitude = p.getString("longitude", "0")?.toDoubleOrNull() ?: 0.0
            enabled = country.matches(Regex("[A-Z]{2}")) && latitude in -90.0..90.0 && longitude in -180.0..180.0
        }
    }
    private fun code(context: Context, args: BrowserPointArgs): String? =
        if (args.enabled) context.assets.open("mm-browser-point.js").bufferedReader().use { it.readText() }
            .replace("/*POINT*/null", "[${args.latitude},${args.longitude}]") else null
    private const val reset = "window.__multiMusePoint?.(null);"
    private val documentStart by lazy {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    }

    fun attach(view: WebView) {
        if (!started) {
            script = code(view.context, saved(view.context))
            started = true
        }
        if (views.put(view, true) == null && script != null) applyPoint(view, script)
    }

    fun detach(view: WebView) {
        views.remove(view)
        runCatching { (view.getTag(R.id.mm_location_handler) as? ScriptHandler)?.remove() }
        view.setTag(R.id.mm_location_handler, null)
    }

    fun onPage(view: WebView) {
        // Fallback for older Android System WebView versions.
        if (!documentStart) script?.let { view.evaluateJavascript(it, null) }
    }

    fun update(context: Context, args: BrowserPointArgs): Int {
        require(args.latitude in -90.0..90.0 && args.longitude in -180.0..180.0)
        require(!args.enabled || args.country.matches(Regex("[A-Z]{2}")))
        require(args.address.length <= 300)
        val next = code(context, args)
        val live = views.keys.toList()
        try {
            live.forEach { applyPoint(it, next) }
            val edit = prefs(context).edit().clear()
            if (args.enabled) edit.putString("country", args.country).putString("address", args.address)
                .putString("latitude", args.latitude.toString()).putString("longitude", args.longitude.toString())
            check(edit.commit()) { "Location preference could not be saved" }
        } catch (error: Exception) {
            live.forEach { runCatching { applyPoint(it, script) } }
            throw error
        }
        script = next
        started = true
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
