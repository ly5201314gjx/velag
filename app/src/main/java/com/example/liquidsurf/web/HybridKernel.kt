package com.example.liquidsurf.web

import android.content.Context
import androidx.webkit.UserAgentMetadata
import java.util.concurrent.ConcurrentHashMap

/**
 * The SR browser's hybrid kernel layer ("Lg 自研内核").
 *
 * The rendering core is the device's Chromium WebView (Google's engine). On top of it sits a WebKit-compatible
 * engine profile (Apple Safari's engine identity and behaviours): Safari user agent, iOS/macOS client hints,
 * WebKit-style CSS/scroll/viewport compatibility and document-start shims. Three modes:
 *
 *  - AUTO ("智能混合"): Chromium renders, WebKit compatibility layer is active, and a page that refuses Chromium
 *    (HTTP 403/429/451 or a dead renderer) is retried once with the WebKit profile automatically.
 *  - CHROMIUM: the plain WebView engine, no compatibility layer.
 *  - WEBKIT: the WebKit-compatible profile is used for the site.
 *
 * A site's own choice overrides the global default; both are kept in SharedPreferences ("sr_kernel").
 * Kept free of Android when [resolve]/[userAgent] are called so tests can run them.
 */
object HybridKernel {
    enum class Mode(val id: String, val label: String) {
        AUTO("auto", "智能混合"),
        CHROMIUM("chromium", "Chromium 内核"),
        WEBKIT("webkit", "WebKit 引擎"),
    }

    fun labelOf(mode: Mode): String = mode.label

    const val BRAND = "Lg 自研内核-sr 浏览器"
    const val VERSION_LABEL = "Lg 自研内核 · 混合内核 v3"
    const val ENGINE_SUMMARY = "Chromium + WebKit 混合内核"

    private const val PREFS = "sr_kernel"
    private const val KEY_GLOBAL = "global"
    private const val KEY_SITES = "sites"

    /** Safari 18 (iOS 18 / macOS 15): used for the WebKit profile. */
    const val WEBKIT_MOBILE_UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1"
    const val WEBKIT_DESKTOP_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Safari/605.1.15"

    private val sites = ConcurrentHashMap<String, Mode>()

    @Volatile private var loaded = false
    @Volatile private var global: Mode = Mode.AUTO

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        global = parse(p.getString(KEY_GLOBAL, null)) ?: Mode.AUTO
        sites.clear()
        runCatching {
            val raw = p.getString(KEY_SITES, null) ?: return@runCatching
            val o = org.json.JSONObject(raw)
            o.keys().forEach { host ->
                parse(o.optString(host, null))?.let { sites[siteKey(host)] = it }
            }
        }
        loaded = true
    }

    /** Tests only: drop the in-memory copy so the next [init] reads the prefs again. */
    fun forgetForTests() {
        loaded = false
        global = Mode.AUTO
        sites.clear()
    }

    private fun parse(id: String?): Mode? = Mode.entries.firstOrNull { it.id == id }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun save(context: Context) {
        val o = org.json.JSONObject()
        sites.forEach { (h, m) -> o.put(h, m.id) }
        prefs(context).edit().putString(KEY_GLOBAL, global.id).putString(KEY_SITES, o.toString()).apply()
    }

    /** The default for sites without a choice of their own. */
    fun global(context: Context?): Mode {
        if (context != null) init(context)
        return global
    }

    fun setGlobal(context: Context, mode: Mode) {
        init(context)
        global = mode
        save(context)
    }

    /** A site's name without its mobile or www prefix: what choices are filed under. */
    fun siteKey(host: String): String = DesktopMode.hostFamily(host.trim().lowercase().trimEnd('.'))

    /** The mode for [host]: the site's own choice, else the global default. */
    fun resolve(context: Context?, host: String?): Mode {
        if (context != null) init(context)
        val h = host?.takeIf { it.isNotBlank() }?.let { siteKey(it) } ?: return global
        sites[h]?.let { return it }
        // An override may have been filed under a host variant (m., www.) before normalisation.
        return global
    }

    /** Files [mode] for [host]; [Mode.AUTO] removes the override so the site follows the global default. */
    fun setSite(context: Context, host: String, mode: Mode) {
        init(context)
        val key = siteKey(host)
        if (mode == Mode.AUTO) sites.remove(key) else sites[key] = mode
        save(context)
    }

    /** The next mode in the menu/toggle cycle: 智能混合 -> Chromium -> WebKit -> 智能混合. */
    fun next(mode: Mode): Mode = when (mode) {
        Mode.AUTO -> Mode.CHROMIUM
        Mode.CHROMIUM -> Mode.WEBKIT
        Mode.WEBKIT -> Mode.AUTO
    }

    /** The user agent for [mode] (AUTO renders with Chromium). */
    fun userAgent(mode: Mode, desktop: Boolean, chromiumMobile: String): String = when {
        mode == Mode.WEBKIT -> if (desktop) WEBKIT_DESKTOP_UA else WEBKIT_MOBILE_UA
        desktop -> DesktopMode.DESKTOP_UA
        else -> DesktopMode.cleanUa(chromiumMobile)
    }

    /** Client hints for the WebKit profile; null when they can't be built (the UA string is still used). */
    fun webkitMetadata(desktop: Boolean): UserAgentMetadata? = runCatching {
        fun brand(name: String, major: String, full: String) =
            UserAgentMetadata.BrandVersion.Builder().setBrand(name).setMajorVersion(major).setFullVersion(full).build()
        UserAgentMetadata.Builder()
            .setBrandVersionList(listOf(brand("Safari", "18", "18.5"), brand("Not_A Brand", "24", "24.0.0.0")))
            .setFullVersion("18.5")
            .setPlatform(if (desktop) "macOS" else "iOS")
            .setPlatformVersion(if (desktop) "15.5.0" else "18.5.0")
            .setArchitecture("")
            .setModel(if (desktop) "" else "iPhone")
            .setMobile(!desktop)
            .setBitness(0)
            .setWow64(false)
            .build()
    }.getOrNull()

    /**
     * Injected at document start into every page for AUTO (hybrid) and WEBKIT: WebKit-style compatibility for
     * text sizing, tap highlight, safe-area/viewport, momentum scrolling and CSS custom-property fallbacks.
     */
    val COMPAT_JS: String = """
(function(){try{
 if(window.__srWebCore)return;window.__srWebCore=1;
 var ROOT=document.documentElement;
 var CSS=':root{text-size-adjust:100%;-webkit-text-size-adjust:100%;-webkit-font-smoothing:antialiased}'
  +'html,body{overscroll-behavior-y:auto;-webkit-overflow-scrolling:touch}'
  +'input,textarea,select,button{font-family:inherit}'
  +'a,button,input,textarea,select{-webkit-tap-highlight-color:rgba(0,0,0,0)}'
  +'img,video{max-width:100%}'
  +'.sr-webkit-fallback{display:block}';
 function css(){if(document.getElementById('sr-webcore'))return;var s=document.createElement('style');s.id='sr-webcore';s.textContent=CSS;(document.head||ROOT).appendChild(s)}
 function vh(){try{ROOT.style.setProperty('--sr-vh',(window.innerHeight||ROOT.clientHeight)+'px')}catch(e){}}
 function ready(){css();vh();try{if(!document.querySelector('meta[name=viewport]')){var m=document.createElement('meta');m.name='viewport';m.content='width=device-width, initial-scale=1, viewport-fit=cover';(document.head||ROOT).appendChild(m)}}catch(e){}}
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',ready,{once:true});else ready();
 window.addEventListener('resize',vh,{passive:true});
 window.addEventListener('orientationchange',vh,{passive:true});
}catch(e){}})();
""".trimIndent()

    /** The compatibility script for [mode], or null for the plain Chromium engine. */
    fun compatScript(mode: Mode): String? = if (mode == Mode.CHROMIUM) null else COMPAT_JS

    /** True when the compatibility layer is on (AUTO hybrid or WebKit). */
    fun hybrid(mode: Mode): Boolean = mode != Mode.CHROMIUM
}
