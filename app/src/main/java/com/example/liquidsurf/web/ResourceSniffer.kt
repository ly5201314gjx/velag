package com.example.liquidsurf.web

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.MimeTypeMap
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/** What kind of thing a sniffed address points at. */
enum class SniffKind { VIDEO, AUDIO, IMAGE, DOCUMENT, OTHER }

/** One resource found on a page: a video or audio stream, a picture, a document or another downloadable file. */
data class SniffedResource(
    val url: String,
    val kind: SniffKind,
    val mime: String = "",
    val source: String = "",
    val title: String = "",
    val pageUrl: String = "",
    val foundAt: Long = System.currentTimeMillis(),
) {
    val id: String get() = url
    val host: String get() = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().removePrefix("www.")
    val extension: String get() = Sniffer.extOf(url)
    val isHls: Boolean get() = extension == "m3u8" || extension == "m3u" || mime.contains("mpegurl", true)
    val isDash: Boolean get() = extension == "mpd" || mime.contains("dash+xml", true)
    val isMedia: Boolean get() = kind == SniffKind.VIDEO || kind == SniffKind.AUDIO
    val displayName: String get() = Sniffer.fileNameOf(url, mime)
}

/**
 * Resource sniffer: collects the public video, audio, HLS, image and document addresses a page loads.
 * Two sources feed one deduplicated list per tab: the engine's network callback (every request, any frame)
 * and a small script in the page (media elements, performance entries, fetch / XHR when the built-in
 * enhancement plugin is on). Nothing is decrypted and DRM-protected streams stay unplayable; only what the
 * page itself fetches is listed.
 */
object Sniffer {
    private const val PREFS = "ls_sniffer"
    private const val KEY_ON = "enabled"
    private const val MAX_PER_PAGE = 80

    /** On by default; saved across restarts. */
    var enabled by mutableStateOf(true)
        private set

    private var prefs: SharedPreferences? = null
    private val main = Handler(Looper.getMainLooper())
    private val views = WeakHashMap<WebView, ScriptHandler?>()
    private val pageSeen = ConcurrentHashMap<String, MutableSet<String>>()
    private val HOOK_JS: String by lazy { hookScript(true) }

    private val VIDEO = setOf("mp4", "webm", "mkv", "mov", "m4v", "flv", "ts", "m2ts", "m4s", "3gp", "avi", "ogv", "mpd")
    private val AUDIO = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "aiff", "ape")
    private val IMAGE = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif")
    private val DOC = setOf("pdf", "epub", "mobi", "azw3", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "rar", "7z", "tar", "gz", "apk", "xapk", "ipa", "csv", "srt", "vtt", "ass", "torrent")
    private val MEDIA_EXT = VIDEO + AUDIO + setOf("m3u8", "m3u")
    private val INTERESTING_EXT = MEDIA_EXT + IMAGE + DOC

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        enabled = p.getBoolean(KEY_ON, true)
    }

    /** Turns the sniffer on or off; saved now and applied to open tabs for their next page. */
    fun setEnabled(context: Context, on: Boolean) {
        if (enabled == on) return
        enabled = on
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putBoolean(KEY_ON, on).apply()
        refresh()
    }

    // ---- classification ----

    fun extOf(url: String): String {
        val path = url.substringBefore('#').substringBefore('?').lowercase(Locale.ROOT)
        val last = path.substringAfterLast('/')
        if (!last.contains('.')) return ""
        return last.substringAfterLast('.').take(8)
    }

    /** The kind of resource an address names, or null when it looks like a page asset we don't list. */
    fun classify(url: String): SniffKind? {
        val ext = extOf(url)
        if (ext.isNotEmpty()) {
            return when (ext) {
                // HLS/DASH segments are pieces of a stream, not something to play or download on their own.
                "ts", "m2ts", "m4s" -> null
                in VIDEO, "m3u8", "m3u", "mpd" -> SniffKind.VIDEO
                in AUDIO -> SniffKind.AUDIO
                in IMAGE -> SniffKind.IMAGE
                in DOC -> SniffKind.DOCUMENT
                else -> null
            }
        }
        // A media address hidden in a query parameter or a path without an extension (e.g. /play?file=abc.mp4).
        val low = url.substringBefore('#').lowercase(Locale.ROOT)
        val m = MEDIA_IN_URL.find(low) ?: return null
        return if (m.groupValues[1] in AUDIO) SniffKind.AUDIO else SniffKind.VIDEO
    }

    private val MEDIA_IN_URL = Regex("""\.(m3u8|m3u|mpd|mp4|webm|mkv|mov|m4v|mp3|m4a|aac|flac|wav|ogg|opus)(?:$|[?&#/])""")

    /**
     * The kind of media a response's Content-Type says it is. Extensionless stream addresses (very common on
     * video sites) carry no hint in the URL, but their Content-Type does: HLS, DASH, video, audio.
     * Plain web pages, JSON and scripts deliberately return null so they never flood the list.
     */
    fun kindForMime(mime: String): SniffKind? {
        val m = mime.substringBefore(';').trim().lowercase(Locale.ROOT)
        if (m.isEmpty()) return null
        return when {
            m.contains("mpegurl") || m == "application/vnd.apple.mpegurl" || m == "application/x-mpegurl" -> SniffKind.VIDEO
            m.contains("dash+xml") || m.contains("ms-sstr") -> SniffKind.VIDEO
            m == "video/iso.segment" || m == "video/mp2t" -> null
            m.startsWith("video/") -> SniffKind.VIDEO
            m.startsWith("audio/") -> SniffKind.AUDIO
            m == "application/pdf" || m == "application/epub+zip" || m == "application/zip" || m == "application/x-rar-compressed"
                || m == "application/vnd.android.package-archive" || m == "application/msword" || m == "application/vnd.ms-excel"
                || m == "application/vnd.ms-powerpoint" || m.startsWith("application/vnd.openxmlformats-officedocument") -> SniffKind.DOCUMENT
            m.startsWith("image/") -> SniffKind.IMAGE
            else -> null
        }
    }

    private fun extForMime(mime: String): String {
        val m = mime.substringBefore(';').trim().lowercase(Locale.ROOT)
        return when {
            m.contains("mpegurl") -> "m3u8"
            m.contains("dash+xml") -> "mpd"
            m == "video/mp4" -> "mp4"
            m == "video/webm" -> "webm"
            m == "video/quicktime" -> "mov"
            m == "video/x-matroska" -> "mkv"
            m == "audio/mpeg" -> "mp3"
            m == "audio/mp4" || m == "audio/x-m4a" -> "m4a"
            m == "audio/aac" -> "aac"
            m == "audio/webm" -> "weba"
            m == "audio/ogg" -> "ogg"
            m == "audio/wav" || m == "audio/x-wav" -> "wav"
            m == "audio/flac" -> "flac"
            m == "application/pdf" -> "pdf"
            m.startsWith("image/") -> m.substringAfter('/').substringBefore('+')
            else -> runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(m) }.getOrNull().orEmpty()
        }
    }

    /** Query parameters that only vary the byte range of one media file; stripping them keeps the list tidy. */
    private val RANGE_PARAM = Regex("""([?&])(range|rn|rbuf|range_start|range_end|bytestart|byteend)=[^&#]*""", RegexOption.IGNORE_CASE)
    private fun dedupeKey(url: String): String =
        url.substringBefore('#').replace(RANGE_PARAM, "$1").replace("?&", "?").replace(Regex("&&+"), "&").trimEnd('?', '&')

    /** Quick check used on the engine's network threads before allocating anything. */
    fun interesting(url: String): Boolean = classify(url) != null

    fun mimeOf(url: String): String {
        val ext = extOf(url)
        return when (ext) {
            "m3u8" -> "application/vnd.apple.mpegurl"
            "m3u" -> "audio/mpegurl"
            "mpd" -> "application/dash+xml"
            "ts", "m2ts" -> "video/mp2t"
            "m4s" -> "video/iso.segment"
            "mkv" -> "video/x-matroska"
            "flv" -> "video/x-flv"
            "m4a" -> "audio/mp4"
            "flac" -> "audio/flac"
            "opus" -> "audio/opus"
            "epub" -> "application/epub+zip"
            "apk" -> "application/vnd.android.package-archive"
            "xapk" -> "application/octet-stream"
            "7z" -> "application/x-7z-compressed"
            else -> runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }.getOrNull()
                ?: when {
                    ext in VIDEO -> "video/$ext"
                    ext in AUDIO -> "audio/$ext"
                    ext in IMAGE -> "image/$ext"
                    else -> "application/octet-stream"
                }
        }
    }

    fun fileNameOf(url: String, mime: String = ""): String {
        val last = runCatching { Uri.parse(url).lastPathSegment }.getOrNull().orEmpty().substringAfterLast('/')
        val decoded = runCatching { Uri.decode(last) }.getOrDefault(last).trim().ifBlank { "resource" }
        if (decoded.contains('.')) return decoded.take(120)
        val ext = extOf(url).ifBlank { extForMime(mime) }.ifBlank { "bin" }
        return decoded.take(120) + "." + ext
    }

    // ---- collecting ----

    private fun seenFor(page: String): MutableSet<String> = pageSeen.getOrPut(page) { ConcurrentHashMap.newKeySet() }

    /**
     * Offers a candidate address for the page open in [tab]. Safe from any thread. [pageUrl] is the page
     * that loaded it; when the tab has already moved on it is dropped.
     */
    fun offer(tab: BrowserTab, rawUrl: String, kind: SniffKind? = null, source: String = "页面", pageUrl: String? = null, title: String = "", mime: String = "") {
        if (!enabled) return
        val u = rawUrl.trim()
        if (u.length !in 8..8192 || !(u.startsWith("http://") || u.startsWith("https://"))) return
        val cleanMime = mime.substringBefore(';').trim()
        val lowMime = cleanMime.lowercase(Locale.ROOT)
        val ext = extOf(u)
        // HLS/DASH segment files are pieces of a stream; the playlist itself is the thing to play or download.
        if (ext == "ts" || ext == "m2ts" || ext == "m4s" || lowMime == "video/iso.segment") return
        val k = classify(u) ?: kind ?: kindForMime(lowMime) ?: return
        // Only the page's own main images are listed. UI pictures (icons, logos, avatars, sprites, buttons) from
        // the engine's network callback are deliberately not sniffed; main images arrive from the page probe with
        // their size and role checked.
        if (k == SniffKind.IMAGE && source != "主图" && source != "OG 图片") return
        // A response's type wins when the address has no extension (e.g. video/mp4 on /stream?id=…).
        val resolvedMime = when {
            k == SniffKind.VIDEO && (ext == "m3u8" || ext == "m3u" || lowMime.contains("mpegurl")) -> "application/vnd.apple.mpegurl"
            k == SniffKind.VIDEO && (ext == "mpd" || lowMime.contains("dash+xml")) -> "application/dash+xml"
            cleanMime.isNotBlank() && lowMime != "application/octet-stream" -> cleanMime
            else -> mimeOf(u)
        }
        val page = pageUrl ?: tab.sniffPageUrl.ifBlank { tab.url }
        if (page.isBlank()) return
        // Also stores the address without byte-range-only parameters, so the player and downloader get the whole file.
        val cleanUrl = dedupeKey(u)
        if (!seenFor(page).add(cleanUrl)) return
        val res = SniffedResource(cleanUrl, k, resolvedMime, source, title.ifBlank { fileNameOf(cleanUrl, resolvedMime) }, page)
        if (Looper.myLooper() == Looper.getMainLooper()) add(tab, res) else main.post { add(tab, res) }
    }

    private fun add(tab: BrowserTab, res: SniffedResource) {
        if (!enabled) return
        val current = tab.sniffPageUrl.ifBlank { tab.url }
        // Page changed while this was queued: forget it so a back navigation can find it again.
        if (current.isNotBlank() && res.pageUrl.isNotBlank() && current != res.pageUrl) {
            pageSeen[res.pageUrl]?.remove(res.url)
            return
        }
        if (tab.sniffed.any { it.url == res.url }) return
        tab.sniffed.add(0, res)
        trim(tab.sniffed)
    }

    /** Caps the list, dropping the oldest pictures and documents before any media. */
    private fun trim(list: SnapshotStateList<SniffedResource>) {
        while (list.size > MAX_PER_PAGE) {
            val drop = list.indexOfLast { it.kind == SniffKind.IMAGE } .let { if (it >= 0) it else list.indexOfLast { it.kind == SniffKind.DOCUMENT } }
                .let { if (it >= 0) it else list.indexOfLast { it.kind == SniffKind.OTHER } }
                .let { if (it >= 0) it else list.lastIndex }
            if (drop < 0) break
            list.removeAt(drop)
        }
    }

    /** Called when a new document starts in [tab]: its old page's resources are no longer current. */
    fun reset(tab: BrowserTab, pageUrl: String?) {
        tab.sniffed.clear()
        tab.nowPlaying.clear()
        val old = tab.sniffPageUrl
        if (old.isNotBlank()) pageSeen.remove(old)
        tab.sniffPageUrl = pageUrl.orEmpty()
    }

    /** Drops a closed tab's bookkeeping. */
    fun forget(tab: BrowserTab) {
        val old = tab.sniffPageUrl.ifBlank { tab.url }
        if (old.isNotBlank()) pageSeen.remove(old)
        tab.sniffed.clear()
        tab.nowPlaying.clear()
        tab.sniffPageUrl = ""
    }

    /**
     * Asks the page what it has now (media elements, performance entries, hooked requests), and again a
     * moment later for players that create their video lazily. Safe to call from page callbacks.
     */
    fun scan(tab: BrowserTab, pageUrl: String, delays: List<Long> = listOf(250L, 1300L, 3800L)) {
        if (!enabled || pageUrl.isBlank() || pageUrl == "about:blank") return
        val view = tab.webView
        for (delay in delays) {
            val run = Runnable {
                if (!enabled || tab.sniffPageUrl != pageUrl) return@Runnable
                runCatching {
                    // Re-run the guarded hook: a page loaded before the sniffer was switched on gets hooked too.
                    view.evaluateJavascript(HOOK_JS, null)
                    view.evaluateJavascript(READ) { raw -> ingest(tab, raw, pageUrl) }
                    view.evaluateJavascript(PLAYING) { raw -> ingestPlaying(tab, raw, pageUrl) }
                }
            }
            if (delay <= 0L) run.run() else main.postDelayed(run, delay)
        }
    }

    /** Parses the page probe result and offers everything new. */
    fun ingest(tab: BrowserTab, raw: String?, pageUrl: String) {
        if (!enabled) return
        if (raw.isNullOrBlank() || raw == "null") return
        val inner = runCatching { if (raw.startsWith("\"")) JSONArray("[$raw]").getString(0) else raw }.getOrNull() ?: return
        val arr = runCatching { JSONArray(inner) }.getOrNull() ?: return
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val u = o.optString("u")
            if (u.isBlank()) continue
            val k = when (o.optString("k")) {
                "IMAGE" -> SniffKind.IMAGE
                "VIDEO" -> SniffKind.VIDEO
                "AUDIO" -> SniffKind.AUDIO
                "DOCUMENT" -> SniffKind.DOCUMENT
                else -> null
            }
            offer(tab, u, kind = k, source = o.optString("s").ifBlank { "页面" }, pageUrl = pageUrl, mime = o.optString("m"))
        }
    }

    // ---- currently playing media (live while the sniffer card is open) ----

    /** Probe for media elements that are playing right now; returns a JSON array of {u,k,t,cur,dur}. */
    const val PLAYING = "(function(){try{var out=[],M=document.querySelectorAll('video,audio');" +
        "for(var i=0;i<M.length;i++){var m=M[i];var u=m.currentSrc||m.src||'';" +
        "if(!u||m.ended||m.paused||m.readyState<2)continue;" +
        "out.push({u:u,k:m.tagName.toLowerCase()==='audio'?'audio':'video',t:(m.title||document.title||''),cur:Math.floor(m.currentTime||0),dur:Math.floor(m.duration||0)});}" +
        "return JSON.stringify(out);}catch(e){return '[]';}})()"

    /** Asks the page which media is playing now; safe from the main thread. */
    fun pollPlaying(tab: BrowserTab, pageUrl: String = tab.sniffPageUrl.ifBlank { tab.url }) {
        if (!enabled || pageUrl.isBlank() || pageUrl == "about:blank") { tab.nowPlaying.clear(); return }
        runCatching { tab.webView.evaluateJavascript(PLAYING) { raw -> ingestPlaying(tab, raw, pageUrl) } }
    }

    /** Parses the playing probe and mirrors it into [BrowserTab.nowPlaying] (and into the sniffed list). */
    fun ingestPlaying(tab: BrowserTab, raw: String?, pageUrl: String) {
        if (!enabled) return
        if (raw.isNullOrBlank() || raw == "null") { tab.nowPlaying.clear(); return }
        val inner = runCatching { if (raw.startsWith("\"")) JSONArray("[$raw]").getString(0) else raw }.getOrNull() ?: return
        val arr = runCatching { JSONArray(inner) }.getOrNull() ?: return
        val current = tab.sniffPageUrl.ifBlank { tab.url }
        if (current.isNotBlank() && current != pageUrl) return
        val playing = ArrayList<SniffedResource>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val u = o.optString("u")
            if (u.isBlank()) continue
            // A blob: address only lives inside the page's own media player; never offer it to the external player.
            if (u.startsWith("blob:") || u.startsWith("data:")) continue
            val kind = classify(u) ?: if (o.optString("k") == "audio") SniffKind.AUDIO else SniffKind.VIDEO
            val title = o.optString("t").ifBlank { fileNameOf(u) }
            offer(tab, u, kind, source = "正在播放", pageUrl = pageUrl, title = title)
            val res = tab.sniffed.firstOrNull { it.url == u } ?: SniffedResource(u, kind, mimeOf(u), "正在播放", title, pageUrl)
            playing.add(res)
        }
        tab.nowPlaying.clear()
        tab.nowPlaying.addAll(playing)
    }

    // ---- jumping to a resource on the page and marking it with a soft red outline ----

    private const val LOCATE_JS = """(function(){try{
var u=__URL__, k=__KIND__;
function norm(s){try{return decodeURIComponent(String(s||''));}catch(e){return String(s||'');}}
var target=norm(u), base=target.split('#')[0].split('?')[0];
var sel=k==='IMAGE'?'img':(k==='AUDIO'?'audio,video':'video,audio,img');
var cand=document.querySelectorAll(sel), el=null;
for(var i=0;i<cand.length&&!el;i++){
  var m=cand[i], us=[];
  if(m.currentSrc)us.push(m.currentSrc); if(m.src)us.push(m.src); if(m.href)us.push(m.href);
  if(m.querySelectorAll){var ss=m.querySelectorAll('source');for(var j=0;j<ss.length;j++){if(ss[j].src)us.push(ss[j].src);}}
  for(var q=0;q<us.length;q++){var x=norm(us[q]); if(x===target||x.split('#')[0].split('?')[0]===base||(base.length>16&&x.indexOf(base)>=0)){el=m;break;}}
}
if(!el)return '0';
try{el.scrollIntoView({behavior:'smooth',block:'center',inline:'center'});}catch(e){}
try{
  if(window.__lsHit){var p=window.__lsHit;try{if(p.el&&p.el.isConnected){p.el.style.outline=p.outline;p.el.style.outlineOffset=p.offset;p.el.style.boxShadow=p.shadow;p.el.style.borderRadius=p.radius;}}catch(e){}clearTimeout(p.timer);}
  var old={el:el,outline:el.style.outline,offset:el.style.outlineOffset,shadow:el.style.boxShadow,radius:el.style.borderRadius};
  el.style.setProperty('outline','3px solid rgba(255,105,105,.78)','important');
  el.style.setProperty('outline-offset','3px','important');
  el.style.setProperty('box-shadow','0 0 0 6px rgba(255,105,105,.16), 0 0 22px rgba(255,105,105,.45)','important');
  if(k==='IMAGE')el.style.setProperty('border-radius','6px','important');
  window.__lsHit=old;
  old.timer=setTimeout(function(){try{if(old.el&&old.el.isConnected){old.el.style.outline=old.outline;old.el.style.outlineOffset=old.offset;old.el.style.boxShadow=old.shadow;old.el.style.borderRadius=old.radius;}}catch(e){} if(window.__lsHit===old)window.__lsHit=null;},2800);
}catch(e){}
return '1';}catch(e){return '0';}})()"""

    /** Scrolls the page to the element that carries [r] and marks it with a temporary soft red frame. */
    fun locate(tab: BrowserTab, r: SniffedResource, onResult: (Boolean) -> Unit) {
        if (!enabled) { onResult(false); return }
        val js = LOCATE_JS.replace("__URL__", JSONObject.quote(r.url)).replace("__KIND__", JSONObject.quote(r.kind.name))
        runCatching {
            tab.webView.evaluateJavascript(js) { raw -> onResult(raw?.trim('"') == "1") }
        }.onFailure { onResult(false) }
    }

    fun download(tab: BrowserTab, r: SniffedResource) {
        val context = tab.webView.context
        DownloaderStart.download(tab, r)
    }

    // ---- page script ----

    /**
     * Page probe: media elements, their sources, direct media links, performance entries and the
     * fetch / XHR addresses captured by [hookScript]. Returns a JSON array of {u, s}.
     */
    const val READ = "(function(){try{var out=[],seen={};" +
        "function add(u,s,k,m){try{if(!u||typeof u!=='string')return;u=u.trim();if(u.indexOf('//')===0)u=location.protocol+u;" +
        "else if(u.charAt(0)==='/'){try{u=new URL(u,document.baseURI).href;}catch(e){return;}}" +
        "if(u.indexOf('http')!==0||seen[u])return;seen[u]=1;var o={u:u,s:s||'页面'};if(k)o.k=k;if(m)o.m=m;out.push(o);}catch(e){}}" +
        "var M=document.querySelectorAll('video,audio');for(var i=0;i<M.length;i++){var m=M[i];var mk=m.tagName.toLowerCase()==='audio'?'AUDIO':'VIDEO';add(m.currentSrc,'媒体元素',mk,m.getAttribute&&m.getAttribute('type')||'');add(m.src,'媒体元素',mk);" +
        "var S=m.querySelectorAll('source');for(var j=0;j<S.length;j++){add(S[j].src,'媒体元素',mk,S[j].type||'');add(S[j].getAttribute('src'),'媒体元素',mk);}}" +
        "try{if(window.__lsNet){var N=window.__lsNet;for(var q=0;q<N.length;q++){var n=N[q];if(!n)continue;if(typeof n==='string'){add(n,'网络请求');}else{add(n.u,'网络请求','',n.ct||'');}}}}catch(e){}" +
        "try{var E=performance.getEntriesByType?performance.getEntriesByType('resource'):[];for(var q=0;q<E.length&&q<400;q++){var e=E[q];if(!e||!e.name)continue;" +
        "var t=e.initiatorType;if(t==='video'||t==='audio'||t==='xmlhttprequest'||t==='fetch'||t==='beacon'||t==='other'||t==='')add(e.name,'页面');}}catch(e){}" +
        "try{var A=document.querySelectorAll('a[href]');for(var a=0;a<A.length&&a<600;a++){var h=A[a].href;if(h&&/\\.(m3u8|m3u|mpd|mp4|webm|mkv|mov|m4v|mp3|m4a|aac|flac|wav|ogg|opus|pdf|epub|zip|rar|apk|torrent)(\\?|#|$)/i.test(h))add(h,'页面链接');}}catch(e){}" +
        // Main images only: big enough to be content, a sane shape, and not a UI picture by address/class/alt.
        "function ui(u,el){var s=((u||'')+' '+(el.className||'')+' '+(el.id||'')+' '+(el.alt||'')).toLowerCase();" +
        "return /(icon|logo|avatar|emoji|sprite|badge|button|arrow|star|rating|pixel|spacer|blank|placeholder|loading|spinner|favicon|qr[-_]?code)/.test(s);}" +
        "try{var I=document.querySelectorAll('img'),n=0;for(var i=0;i<I.length&&n<24;i++){var im=I[i];" +
        "var u=im.currentSrc||im.src||im.getAttribute('data-src')||im.getAttribute('data-original')||'';if(!u)continue;" +
        "var nw=im.naturalWidth||0,nh=im.naturalHeight||0,rw=im.clientWidth||0,rh=im.clientHeight||0;var w=Math.max(nw,rw),h=Math.max(nh,rh);" +
        "if(w<280||h<160||w*h<60000)continue;var ar=w/h;if(ar<0.22||ar>4.6)continue;if(ui(u,im)||/\\.svg(\\?|#|$)/i.test(u))continue;" +
        "add(u,'主图','IMAGE');n++;}}catch(e){}" +
        "try{var ms=document.querySelectorAll(\"meta[property='og:image'],meta[name='twitter:image'],meta[property='og:image:secure_url']\");" +
        "for(var q=0;q<ms.length;q++){var v=ms[q].content;if(v)add(v,'OG 图片','IMAGE');}}catch(e){}" +
        "return JSON.stringify(out);}catch(e){return '[]';}})()"

    /**
     * Document-start hook, active whenever the sniffer is on (the "enhancement" plugin keeps its extra
     * switches, but basic fetch / XHR / response Content-Type capture is never optional). It records:
     *  - fetch() and XMLHttpRequest addresses, plus the response Content-Type when the request finishes;
     *  - performance resource entries (streams started before the hook ran);
     *  - media elements added or changed later, and loadstart events.
     * The page probe then combines these with the DOM and hands them to [offer], which classifies by
     * extension first and by Content-Type second. That is what catches extensionless HLS / DASH / MP4
     * addresses which URL-only sniffers miss.
     */
    fun hookScript(pro: Boolean): String {
        return "(function(){try{if(window.__lsSniffHook)return;window.__lsSniffHook=1;var N=window.__lsNet=window.__lsNet||[];" +
            "function abs(u){try{if(!u||typeof u!=='string')return '';u=u.trim();if(u.indexOf('blob:')===0||u.indexOf('data:')===0)return '';return new URL(u,location.href).href;}catch(e){return '';}}" +
            "function push(u,t,ct){try{var a=abs(u);if(!a||a.indexOf('http')!==0)return;ct=(ct||'').split(';')[0].trim();" +
            "for(var i=0;i<N.length;i++){if(N[i]&&N[i].u===a){if(ct)N[i].ct=ct;return;}}" +
            "if(N.length>160)N.shift();N.push({u:a,t:t||'',ct:ct||''});" +
            // A player inside a cross-origin iframe cannot be read from the top document: pass its streams up.
            "if(window.top!==window){try{window.top.postMessage({__lsSniff:1,u:a,ct:ct||''},'*');}catch(e){}}}catch(e){}}" +
            "try{window.addEventListener('message',function(ev){try{var d=ev.data;if(d&&d.__lsSniff&&d.u)push(d.u,'frame',d.ct||'');}catch(e){}});}catch(e){}" +
            "try{var of=window.fetch;if(of){window.fetch=function(){var u='';try{var a=arguments[0];u=typeof a==='string'?a:(a&&a.url);if(u)push(u,'fetch','');}catch(e){}" +
            "var p=of.apply(this,arguments);try{if(u&&p&&p.then){p.then(function(r){try{var ct=r&&r.headers&&r.headers.get('content-type');if(ct)push(u,'fetch',ct);}catch(e){}});}}catch(e){}return p;};}}catch(e){}" +
            "try{var ox=XMLHttpRequest.prototype.open;XMLHttpRequest.prototype.open=function(m,u){try{this.__lsU=u;}catch(e){}return ox.apply(this,arguments);};" +
            "var os=XMLHttpRequest.prototype.send;XMLHttpRequest.prototype.send=function(){try{var x=this;if(!x.__lsH){x.__lsH=1;x.addEventListener('loadend',function(){try{var ct=x.getResponseHeader('content-type');if(ct)push(x.responseURL||x.__lsU,'xhr',ct);}catch(e){}});}if(x.__lsU)push(x.__lsU,'xhr','');}catch(e){}return os.apply(this,arguments);};}catch(e){}" +
            "try{if(window.PerformanceObserver){var po=new PerformanceObserver(function(l){try{l.getEntries().forEach(function(e){if(e&&e.name&&e.initiatorType!=='img')push(e.name,'obs','');});}catch(e){}});po.observe({entryTypes:['resource']});}}catch(e){}" +
            "try{var scan=function(root){try{if(!root||!root.querySelectorAll)return;var S=root.querySelectorAll('video,audio,source');for(var i=0;i<S.length;i++){var m=S[i];push(m.currentSrc||m.src||'','dom','');}}catch(e){}};" +
            "if(window.MutationObserver){var mo=new MutationObserver(function(ls){for(var i=0;i<ls.length;i++){var a=ls[i];if(a.type==='attributes'){scan(a.target.parentNode||a.target);}else if(a.addedNodes){for(var j=0;j<a.addedNodes.length;j++)scan(a.addedNodes[j]);}}});" +
            "var start=function(){try{scan(document);mo.observe(document.documentElement||document,{childList:true,subtree:true,attributes:true,attributeFilter:['src']});}catch(e){}};" +
            "if(document.documentElement)start();else document.addEventListener('DOMContentLoaded',start,{once:true});}" +
            "document.addEventListener('loadstart',function(e){try{var m=e.target;if(m&&(m.tagName==='VIDEO'||m.tagName==='AUDIO'))push(m.currentSrc||m.src||'','dom','');}catch(e){}},true);}catch(e){}" +
            "}catch(e){}})();"
    }

    // ---- per-WebView document-start script ----

    fun prepare(webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        synchronized(views) { views[webView] = register(webView) }
    }

    private fun register(webView: WebView): ScriptHandler? {
        if (!enabled) return null
        val script = HOOK_JS
        return runCatching { WebViewCompat.addDocumentStartJavaScript(webView, script, setOf("*")) }.getOrNull()
    }

    /** Re-registers the start hook on every tracked WebView (after the sniffer or its enhancement plugin toggles). */
    fun refresh() {
        val work = {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) synchronized(views) {
                for (v in views.keys.toList()) {
                    runCatching { views[v]?.remove() }
                    views[v] = register(v)
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) work() else main.post(work)
    }
}

/** Small indirection so the sniffer file stays independent of download internals. */
internal object DownloaderStart {
    fun download(tab: BrowserTab, r: SniffedResource) {
        val context = tab.webView.context
        com.example.liquidsurf.data.Downloader.start(
            context, r.url, tab.webView.settings.userAgentString, null, r.mime.takeIf { it.isNotBlank() },
            r.pageUrl.ifBlank { tab.url }, private = tab.incognito, optimize = true,
        )
    }
}
