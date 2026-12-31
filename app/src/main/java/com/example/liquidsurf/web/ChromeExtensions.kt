package com.example.liquidsurf.web

import org.json.JSONArray
import org.json.JSONObject

/** One content script of a Chrome extension: where it runs, what it adds, when. */
data class ContentScript(
    val matches: List<String>, val excludeMatches: List<String>, val js: List<String>, val css: List<String>,
    val runAt: RunAt, val allFrames: Boolean,
) {
    val rules: ExtPatterns.Rules get() = ExtPatterns.Rules(matches.ifEmpty { listOf("") }, emptyList(), emptyList(), excludeMatches)
}

/** What an extension's manifest says it needs, sorted into what LiquidSurf can run and what it can't. */
data class Assessment(val works: List<String>, val broken: List<String>, val refuse: Boolean, val reason: String = "")

/** One static declarativeNetRequest rule, reduced to what the WebView interceptor can apply. */
data class NetRule(
    val priority: Int = 1,
    /** block, allow or redirect. */
    val action: String,
    val redirectUrl: String = "",
    val urlFilter: String = "",
    val regexFilter: String = "",
    val caseSensitive: Boolean = false,
    val resourceTypes: Set<String> = emptySet(),
    val excludedResourceTypes: Set<String> = emptySet(),
    val requestDomains: List<String> = emptyList(),
    val excludedRequestDomains: List<String> = emptyList(),
    val initiatorDomains: List<String> = emptyList(),
    val excludedInitiatorDomains: List<String> = emptyList(),
    val domainType: String = "",
    val methods: Set<String> = emptySet(),
    val excludedMethods: Set<String> = emptySet(),
)

/** A simple Chrome extension: its manifest and files (unpacked from a .crx or .zip). */
data class ChromeExtension(
    val id: String, val name: String, val version: String, val description: String,
    val manifestVersion: Int, val scripts: List<ContentScript>, val webResources: List<String>,
    val files: Map<String, ByteArray>, val defaultLocale: String = "",
    val enabled: Boolean = true, val offSites: Set<String> = emptySet(), val allowPrivate: Boolean = false, val sourceUrl: String = "",
    /** Static declarativeNetRequest rules loaded from rule_resources files. */
    val networkRules: List<NetRule> = emptyList(),
)

object ChromeExtensions {
    const val MAX_PACKAGE = 20_000_000
    const val MAX_FILES = 2000

    /** The zip inside a .crx (versions 2 and 3), or the bytes themselves when they are a zip already; null if neither. */
    fun zipOf(bytes: ByteArray): ByteArray? {
        if (bytes.size < 4) return null
        fun le(at: Int) = (bytes[at].toInt() and 0xff) or ((bytes[at + 1].toInt() and 0xff) shl 8) or
            ((bytes[at + 2].toInt() and 0xff) shl 16) or ((bytes[at + 3].toInt() and 0xff) shl 24)
        if (bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) return bytes
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "Cr24" || bytes.size < 16) return null
        val start = when (le(4)) {
            2 -> 16L + le(8).toLong() + le(12).toLong()
            3 -> 12L + le(8).toLong()
            else -> return null
        }
        if (start < 0 || start >= bytes.size) return null
        return bytes.copyOfRange(start.toInt(), bytes.size)
    }

    /** The files of a zip, by path; null when it is too big, has too many files, or a path that climbs out. */
    fun unzip(zip: ByteArray): Map<String, ByteArray>? = runCatching {
        val out = LinkedHashMap<String, ByteArray>()
        var total = 0L
        java.util.zip.ZipInputStream(zip.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                val name = e.name.replace('\\', '/').trimStart('/')
                if (name.split('/').any { it == ".." } || name.isEmpty()) return null
                // Never more than what is still allowed: a small zip can unpack to gigabytes.
                val data = z.readNBytes((MAX_PACKAGE - total).toInt() + 1)
                total += data.size
                if (total > MAX_PACKAGE || out.size >= MAX_FILES) return null
                out[name] = data
            }
        }
        out
    }.getOrNull()

    private val UNSUPPORTED_PERMS = setOf(
        "tabs", "webRequest", "webRequestBlocking", "declarativeNetRequestFeedback", "contextMenus", "downloads",
        "history", "bookmarks", "cookies", "proxy", "nativeMessaging", "debugger", "management", "scripting",
        "webNavigation", "notifications", "sidePanel", "tabGroups", "identity", "offscreen", "alarms",
    )

    /** Rule resource files declared in a manifest's declarative_net_request.rule_resources. */
    private fun ruleFiles(manifest: JSONObject): List<String> {
        val dnr = manifest.optJSONObject("declarative_net_request") ?: return emptyList()
        val a = dnr.optJSONArray("rule_resources") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            if (!o.optBoolean("enabled", true)) return@mapNotNull null
            o.optString("path").trim().trimStart('/').takeIf { it.isNotEmpty() }
        }
    }

    /** True when the manifest declares at least one enabled static ruleset file. */
    fun hasStaticRules(manifest: JSONObject): Boolean = ruleFiles(manifest).isNotEmpty()

    /**
     * What of [manifest] can run here. Content scripts (js and css) and their pictures and texts work, with storage,
     * getURL, getManifest and i18n. A background page or service worker, network rules, tabs, popups and options that
     * need them don't. Refused when no content script would run at all.
     */
    fun assess(manifest: JSONObject): Assessment {
        val works = ArrayList<String>(); val broken = ArrayList<String>()
        val mv = manifest.optInt("manifest_version", 0)
        if (mv != 2 && mv != 3) return Assessment(emptyList(), listOf("Unknown manifest version"), true, "Not a Chrome extension LiquidSurf can read")
        val cs = manifest.optJSONArray("content_scripts")
        val scripts = (0 until (cs?.length() ?: 0)).mapNotNull { cs!!.optJSONObject(it) }
            .filter { (it.optJSONArray("js")?.length() ?: 0) + (it.optJSONArray("css")?.length() ?: 0) > 0 && (it.optJSONArray("matches")?.length() ?: 0) > 0 }
        if (scripts.isNotEmpty()) works += "Page scripts and styles on matching sites"
        val wars = manifest.opt("web_accessible_resources")
        if (wars != null) works += "Its pictures and other files"
        if (manifest.has("default_locale")) works += "Its texts in your language"
        val perms = (strings(manifest.optJSONArray("permissions")) + strings(manifest.optJSONArray("optional_permissions"))).toSet()
        if ("storage" in perms) works += "Its saved settings"
        val bg = manifest.optJSONObject("background")
        val hasBackground = bg != null && (bg.has("service_worker") || bg.has("scripts") || bg.has("page"))
        if (hasBackground) broken += "A background script"
        perms.filter { it in UNSUPPORTED_PERMS }.sorted().forEach { broken += it }
        if (manifest.has("action") || manifest.has("browser_action") || manifest.has("page_action")) broken += "Toolbar popup"
        if (manifest.has("devtools_page")) broken += "Developer tools"
        if (manifest.has("chrome_url_overrides")) broken += "New tab or other page overrides"
        val staticRules = hasStaticRules(manifest)
        if (staticRules) works += "Static network rules (block / allow / redirect)"
        if (manifest.has("declarative_net_request")) {
            val dnr = manifest.optJSONObject("declarative_net_request")
            // Dynamic / session rules and regexSubstitution aren't available; static rulesets are.
            if (!staticRules) broken += "Network rules (no static ruleset)"
            else if (dnr?.optJSONArray("rule_resources")?.let { a -> (0 until a.length()).any { a.optJSONObject(it)?.optBoolean("enabled", true) == false } } == true)
                broken += "Some disabled network rulesets"
        } else if ("declarativeNetRequest" in perms || "declarativeNetRequestWithHostAccess" in perms) {
            broken += "Network rules (no static ruleset)"
        }
        val opts = manifest.has("options_page") || manifest.has("options_ui")
        if (opts && hasBackground) broken += "Options page"
        else if (opts) works += "Options page"
        if (scripts.isEmpty() && !staticRules) return Assessment(works, broken, true, "This extension needs features LiquidSurf can't offer")
        return Assessment(works.distinct(), broken.distinct(), false)
    }

    private fun strings(a: JSONArray?): List<String> = (0 until (a?.length() ?: 0)).mapNotNull { a!!.opt(it) as? String }

    /** The content scripts the manifest lists (only files that exist in [files]). */
    fun contentScripts(manifest: JSONObject, files: Set<String>): List<ContentScript> {
        val cs = manifest.optJSONArray("content_scripts") ?: return emptyList()
        return (0 until cs.length()).mapNotNull { i ->
            val o = cs.optJSONObject(i) ?: return@mapNotNull null
            val js = strings(o.optJSONArray("js")).map { it.trimStart('/') }.filter { it in files }
            val css = strings(o.optJSONArray("css")).map { it.trimStart('/') }.filter { it in files }
            val matches = strings(o.optJSONArray("matches")).filter { ExtPatterns.matchRegex(it) != null }
            if ((js.isEmpty() && css.isEmpty()) || matches.isEmpty()) return@mapNotNull null
            ContentScript(
                matches, strings(o.optJSONArray("exclude_matches")), js, css,
                when (o.optString("run_at")) { "document_start" -> RunAt.START; "document_end" -> RunAt.END; else -> RunAt.IDLE },
                o.optBoolean("all_frames"),
            )
        }
    }

    /** web_accessible_resources of MV2 (a list) and MV3 (objects with resources). */
    fun webResources(manifest: JSONObject): List<String> {
        val w = manifest.opt("web_accessible_resources") ?: return emptyList()
        val a = w as? JSONArray ?: return emptyList()
        return (0 until a.length()).flatMap { i ->
            when (val e = a.opt(i)) {
                is String -> listOf(e)
                is JSONObject -> strings(e.optJSONArray("resources"))
                else -> emptyList()
            }
        }
    }

    /** "__MSG_name__" in a manifest field, from _locales/<lang or default>/messages.json. */
    fun localized(value: String, messages: Map<String, String>): String {
        val m = Regex("^__MSG_(\\w+)__$").matchEntire(value) ?: return value
        return messages[m.groupValues[1].lowercase()] ?: value
    }

    /** A locale's messages.json as name (lowercase) -> message. */
    fun messages(json: String?): Map<String, String> = runCatching {
        val o = JSONObject(json ?: return emptyMap())
        o.keys().asSequence().associate { it.lowercase() to (o.optJSONObject(it)?.optString("message").orEmpty()) }
    }.getOrDefault(emptyMap())

    /** Whether [path] may be served to pages as the extension's file (listed as web accessible, globs allowed). */
    fun webAccessible(path: String, resources: List<String>): Boolean {
        val p = path.trimStart('/')
        if (p.split('/').any { it == ".." }) return false
        return resources.any { r -> ExtPatterns.test("^" + r.trimStart('/').split('*').joinToString(".*") { Regex.escape(it) } + "$", p) }
    }

    // ---- static declarativeNetRequest rules ----

    private fun domainList(a: JSONArray?): List<String> = strings(a).map { it.trim().lowercase().trimEnd('.').removePrefix("*.") }.filter { it.isNotEmpty() }

    private fun parseRule(o: JSONObject): NetRule? {
        val action = o.optJSONObject("action") ?: return null
        val type = action.optString("type").lowercase()
        if (type !in setOf("block", "allow", "redirect")) return null
        if (type == "redirect") {
            // regexSubstitution and arbitrary transforms aren't supported; only chrome-extension paths and plain URLs.
            val red = action.optJSONObject("redirect") ?: return null
            if (red.has("regexSubstitution") || red.has("transform")) return null
        }
        val c = o.optJSONObject("condition") ?: return null
        var redirect = ""
        if (type == "redirect") {
            val red = action.optJSONObject("redirect")
            val path = red?.optString("extensionPath").orEmpty()
            redirect = when {
                path.isNotBlank() -> "ext:" + path.trimStart('/')
                red?.optString("url").orEmpty().isNotBlank() -> red!!.optString("url")
                else -> return null
            }
        }
        return NetRule(
            priority = o.optInt("priority", 1),
            action = type, redirectUrl = redirect,
            urlFilter = c.optString("urlFilter"),
            regexFilter = c.optString("regexFilter"),
            caseSensitive = c.optBoolean("isUrlFilterCaseSensitive", false),
            resourceTypes = strings(c.optJSONArray("resourceTypes")).map { it.lowercase() }.toSet(),
            excludedResourceTypes = strings(c.optJSONArray("excludedResourceTypes")).map { it.lowercase() }.toSet(),
            requestDomains = domainList(c.optJSONArray("requestDomains")),
            excludedRequestDomains = domainList(c.optJSONArray("excludedRequestDomains")),
            initiatorDomains = domainList(c.optJSONArray("initiatorDomains")),
            excludedInitiatorDomains = domainList(c.optJSONArray("excludedInitiatorDomains")),
            domainType = c.optString("domainType").lowercase(),
            methods = strings(c.optJSONArray("requestMethods")).map { it.uppercase() }.toSet(),
            excludedMethods = strings(c.optJSONArray("excludedRequestMethods")).map { it.uppercase() }.toSet(),
        )
    }

    /** Reads enabled static ruleset files from an extension package; invalid rules are skipped. */
    fun networkRules(manifest: JSONObject, files: Map<String, ByteArray>): List<NetRule> {
        val out = ArrayList<NetRule>()
        for (path in ruleFiles(manifest)) {
            val raw = files[path] ?: continue
            val arr = runCatching { JSONArray(String(raw, Charsets.UTF_8)) }.getOrNull() ?: continue
            for (i in 0 until arr.length()) {
                if (out.size >= 12_000) return out
                val o = arr.optJSONObject(i) ?: continue
                parseRule(o)?.let { out += it }
            }
        }
        return out
    }

    private val regexCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()

    private fun filterRegex(filter: String, caseSensitive: Boolean): Regex =
        regexCache.getOrPut((if (caseSensitive) "1:" else "0:") + filter) {
            runCatching {
                var s = filter
                val sb = StringBuilder()
                if (s.startsWith("||")) {
                    sb.append("^[a-zA-Z][a-zA-Z0-9+.-]*://([^/]+\\.)?")
                    s = s.substring(2)
                } else if (s.startsWith("|")) {
                    sb.append("^"); s = s.substring(1)
                }
                val end = s.endsWith("|")
                if (end) s = s.dropLast(1)
                for (ch in s) when (ch) {
                    '*' -> sb.append(".*")
                    '^' -> sb.append("(?:[^A-Za-z0-9_.%\\-]|$)")
                    else -> sb.append(Regex.escape(ch.toString()))
                }
                if (end) sb.append("$")
                Regex(sb.toString(), if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            }.getOrElse { Regex("(?!)") }
        }

    private fun explicitRegex(filter: String, caseSensitive: Boolean): Regex =
        regexCache.getOrPut((if (caseSensitive) "R1:" else "R0:") + filter) {
            runCatching { Regex(if (caseSensitive) filter else "(?i)$filter") }.getOrElse { Regex("(?!)") }
        }

    private fun hostIn(host: String, domains: List<String>): Boolean =
        domains.any { d -> host == d || host.endsWith(".$d") }

    private fun partyHost(host: String): String = host.lowercase().removePrefix("www.")

    private fun sameParty(a: String, b: String): Boolean {
        val x = partyHost(a); val y = partyHost(b)
        if (x.isEmpty() || y.isEmpty()) return true
        return x == y || x.endsWith(".$y") || y.endsWith(".$x")
    }

    /** Maps a WebView request destination + address to a declarativeNetRequest resource type. */
    fun resourceType(url: String, dest: String?, mainFrame: Boolean): String {
        if (mainFrame) return "main_frame"
        return when (dest?.lowercase()) {
            "iframe", "frame", "fencedframe" -> "sub_frame"
            "script", "worker", "sharedworker", "serviceworker" -> "script"
            "stylesheet" -> "stylesheet"
            "image" -> "image"
            "video", "audio", "track" -> "media"
            "font" -> "font"
            "object", "embed" -> "object"
            "empty" -> "xmlhttprequest"
            "report" -> "csp_report"
            "manifest", "document" -> if (dest == "document") "sub_frame" else "other"
            null, "" -> {
                val p = url.substringBefore('#').substringBefore('?').lowercase()
                val ext = p.substringAfterLast('/').substringAfterLast('.', "")
                when {
                    ext in setOf("m3u8", "m3u", "mp4", "webm", "mkv", "mov", "ts", "m4s", "mp3", "m4a", "aac", "ogg", "wav", "flac") -> "media"
                    ext == "js" || ext == "mjs" -> "script"
                    ext == "css" -> "stylesheet"
                    ext in setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "avif") -> "image"
                    ext in setOf("woff", "woff2", "ttf", "otf") -> "font"
                    else -> "other"
                }
            }
            else -> "other"
        }
    }

    private fun ruleMatches(r: NetRule, url: String, pageUrl: String, type: String, method: String): Boolean {
        val requestHost = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull().orEmpty()
        val initiatorHost = runCatching { java.net.URI(pageUrl).host?.lowercase() }.getOrNull().orEmpty()
        if (r.requestDomains.isNotEmpty() && !hostIn(requestHost, r.requestDomains)) return false
        if (r.excludedRequestDomains.isNotEmpty() && hostIn(requestHost, r.excludedRequestDomains)) return false
        if (r.initiatorDomains.isNotEmpty() && !hostIn(initiatorHost, r.initiatorDomains)) return false
        if (r.excludedInitiatorDomains.isNotEmpty() && hostIn(initiatorHost, r.excludedInitiatorDomains)) return false
        if (r.resourceTypes.isNotEmpty() && type !in r.resourceTypes) return false
        if (type in r.excludedResourceTypes) return false
        if (r.methods.isNotEmpty() && method.uppercase() !in r.methods) return false
        if (method.uppercase() in r.excludedMethods) return false
        if (r.domainType == "firstparty" && !sameParty(requestHost, initiatorHost)) return false
        if (r.domainType == "thirdparty" && sameParty(requestHost, initiatorHost)) return false
        if (r.urlFilter.isNotEmpty()) {
            if (!filterRegex(r.urlFilter, r.caseSensitive).containsMatchIn(url)) return false
        } else if (r.regexFilter.isNotEmpty()) {
            if (!explicitRegex(r.regexFilter, r.caseSensitive).containsMatchIn(url)) return false
        }
        return true
    }

    /**
     * Picks the winning rule for a request: higher priority first; allow beats redirect beats block at the
     * same priority. Returns null when nothing matches or the winner is an allow rule.
     */
    fun winningRule(rules: List<NetRule>, url: String, pageUrl: String, type: String, method: String): NetRule? {
        var best: NetRule? = null
        var bestScore = Int.MIN_VALUE
        for (r in rules) {
            if (!runCatching { ruleMatches(r, url, pageUrl, type, method) }.getOrDefault(false)) continue
            val rank = when (r.action) { "allow" -> 3; "redirect" -> 2; "block" -> 1; else -> 0 }
            val score = r.priority * 10 + rank
            if (score > bestScore) { bestScore = score; best = r }
        }
        return best?.takeIf { it.action != "allow" }
    }
}

/** Chrome Web Store links: the extension's id, and where its package is downloaded from. */
object WebStore {
    private val ID = Regex("^[a-p]{32}$")

    /** The id in a Chrome Web Store address (old and new store), or null. */
    fun idOf(url: String): String? {
        val u = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return null
        val host = u.host?.lowercase() ?: return null
        if (u.scheme != "https" || (host != "chromewebstore.google.com" && host != "chrome.google.com")) return null
        if (host == "chrome.google.com" && u.path?.startsWith("/webstore/") != true) return null
        return u.path.orEmpty().split('/').lastOrNull { ID.matches(it) }
    }

    fun packageUrl(id: String): String =
        "https://clients2.google.com/service/update2/crx?response=redirect&prodversion=130.0&acceptformat=crx2,crx3&x=id%3D$id%26uc"
}

/** Addresses that are extension packages to offer for installing. */
object ExtLinks {
    /** A .crx address (https or http). Zips are left alone: most are not extensions. */
    fun isPackageUrl(url: String): Boolean {
        val u = url.trim().substringBefore('#').substringBefore('?').lowercase()
        return (u.startsWith("https://") || u.startsWith("http://")) && u.endsWith(".crx")
    }
}
