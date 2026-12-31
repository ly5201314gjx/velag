package com.example.liquidsurf.web

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.json.JSONObject
import java.net.URL

/** What a site's web app manifest says, for "Add to Home Screen". */
data class PwaInfo(
    val name: String = "",
    val shortName: String = "",
    val startUrl: String = "",
    val scope: String = "",
    val display: String = "",
    val themeColor: String = "",
    val iconUrl: String = "",
    val hasManifest: Boolean = false,
) {
    /** A real PWA: it has a manifest with a name and a start URL, and asks to be shown as an app. */
    val installable: Boolean get() = hasManifest && startName.isNotBlank() && display in setOf("standalone", "fullscreen", "minimal-ui")
    val startName: String get() = shortName.ifBlank { name }
}

/**
 * Finds and reads a site's web app manifest: a `<link rel="manifest" href="…">` in the page, its JSON
 * (name, short_name, start_url, scope, display, theme_color, icons) resolved against the page and manifest
 * addresses. Never throws: anything unreadable simply means "not a PWA" and the site is added as a shortcut.
 */
object Pwa {
    /** The manifest's address from the page's HTML, resolved to an absolute URL (or null). */
    fun manifestUrl(html: String, pageUrl: String): String? {
        if (html.isBlank()) return null
        val link = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.firstOrNull { tag ->
            val rel = Regex("""\brel\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE).find(tag)
            val value = rel?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }.orEmpty()
            value.split(' ').any { it.equals("manifest", true) }
        } ?: return null
        val href = Regex("""\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE).find(link)
            ?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: return null
        return resolve(pageUrl, href.trim())
    }

    /** Resolves [ref] against [base]: absolute, protocol-relative, root-relative or relative. */
    fun resolve(base: String, ref: String): String? {
        if (ref.isBlank()) return null
        return runCatching { java.net.URI(base).resolve(ref.trim()).toString() }.getOrNull()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    /** Parses manifest JSON; [manifestUrl] resolves relative start_url / icon paths. Null when unreadable. */
    fun parse(json: String, manifestUrl: String, pageUrl: String = manifestUrl): PwaInfo? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val name = o.optString("name").trim().take(80)
        val short = o.optString("short_name").trim().take(40)
        val start = o.optString("start_url").trim().let { resolve(pageUrl, it) ?: resolve(manifestUrl, it) ?: pageUrl }
        val scope = o.optString("scope").trim().let { if (it.isEmpty()) "" else resolve(manifestUrl, it) ?: "" }
        val display = o.optString("display").trim().lowercase()
        val theme = o.optString("theme_color").trim()
        // The best icon: the largest square one declared (any purpose), resolved to an absolute URL.
        var best = ""; var bestSize = -1
        o.optJSONArray("icons")?.let { arr ->
            for (i in 0 until arr.length()) {
                val ic = arr.optJSONObject(i) ?: continue
                val src = ic.optString("src").trim(); if (src.isEmpty()) continue
                val sizes = ic.optString("sizes").trim()
                val size = sizes.split(' ').mapNotNull { it.substringBefore('x').toIntOrNull() }.maxOrNull() ?: 0
                if (size > bestSize) { bestSize = size; best = resolve(manifestUrl, src).orEmpty() }
            }
        }
        if (name.isBlank() && short.isBlank()) return null
        return PwaInfo(name, short, start, scope, display, theme, best, hasManifest = true)
    }

    /** Fetches the page, then its manifest (small, time-limited requests). Returns null when there is no PWA. */
    fun detect(pageUrl: String, fetch: (String) -> String? = ::get): PwaInfo? {
        val html = fetch(pageUrl) ?: return null
        val url = manifestUrl(html, pageUrl) ?: return null
        val json = fetch(url) ?: return null
        return parse(json, url, pageUrl)
    }

    private fun get(url: String): String? = runCatching {
        val c = URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 6000; c.readTimeout = 8000
            c.instanceFollowRedirects = true
            c.setRequestProperty("Accept", "text/html,application/manifest+json,application/json,*/*")
            if (c.responseCode !in 200..299) return null
            val len = c.contentLengthLong
            if (len > 512 * 1024) return null
            val bytes = c.inputStream.use { it.readNBytes(512 * 1024 + 1) }
            if (bytes.size > 512 * 1024) null else String(bytes, Charsets.UTF_8)
        } finally { c.disconnect() }
    }.getOrNull()

    /** Downloads a manifest icon into a small square bitmap for the pinned shortcut. */
    fun loadIcon(url: String, size: Int = 192): Bitmap? = runCatching {
        val c = URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 6000; c.readTimeout = 8000
            if (c.responseCode !in 200..299) return null
            val bytes = c.inputStream.use { it.readNBytes(1024 * 1024 + 1) }
            if (bytes.size > 1024 * 1024) return null
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            Bitmap.createScaledBitmap(bmp, size, size, true)
        } finally { c.disconnect() }
    }.getOrNull()
}

/**
 * "Add to Home Screen": a PWA site is pinned as an app (the manifest's name, icon and theme colour, opened on its
 * start URL in a clean standalone-looking tab); any other site is pinned as a shortcut that opens the light
 * companion browser. Android only lets the system install a real WebAPK from a browser it trusts, so the pinned
 * PWA runs in the app's own standalone window instead of a browser tab.
 */
object PwaShortcuts {
    const val EXTRA_PWA = "velag.pwa"
    const val EXTRA_PWA_NAME = "velag.pwa.name"

    fun pin(context: Context, pageUrl: String, pageTitle: String, favicon: Bitmap?, info: PwaInfo?): Boolean = runCatching {
        val pwa = info?.takeIf { it.installable }
        val url = if (pwa != null) pwa.startUrl else pageUrl
        val label = (pwa?.startName?.ifBlank { pageTitle } ?: pageTitle.ifBlank { displayHost(pageUrl) }).take(24)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .setClassName(context, "com.example.liquidsurf.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (pwa != null) {
            intent.putExtra(EXTRA_PWA, true)
            intent.putExtra(EXTRA_PWA_NAME, pwa.startName)
        }
        val icon = when {
            favicon != null -> IconCompat.createWithBitmap(favicon)
            else -> IconCompat.createWithResource(context, com.example.liquidsurf.R.mipmap.ic_launcher)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "site_" + url.hashCode())
            .setShortLabel(label)
            .setLongLabel(if (pwa != null) label + " · 网页应用" else label)
            .setIcon(icon)
            .setIntent(intent)
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        true
    }.getOrDefault(false)
}
