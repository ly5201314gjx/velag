package com.example.liquidsurf.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.RemoteViews
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.liquidsurf.R
import com.example.liquidsurf.web.DownloadActionReceiver
import com.example.liquidsurf.web.DownloadService
import com.example.liquidsurf.web.WebPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class DownloadStatus { RUNNING, PAUSED, DONE, FAILED }

class Download(
    val id: Int, val url: String, name: String, @Volatile var mime: String,
    val userAgent: String, val referer: String, val uri: Uri,
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** What the server said identifies this version of the file, so a resume can't splice two versions. */
    @Volatile var version: String = ""
    /** Started from a private tab: uses that tab's cookies, and only while the session lasts. */
    @Volatile var private: Boolean = false
    /** Use the optimized path: parallel range chunks for large files, or HLS variant/segment merging. */
    @Volatile var optimize: Boolean = false
    /** The source address is an HLS playlist, even when it has no .m3u8 suffix and its MIME was later changed. */
    @Volatile var sourceHls: Boolean = false
    var name by mutableStateOf(name)
    var total by mutableStateOf(0L)
    var done by mutableStateOf(0L)
    var status by mutableStateOf(DownloadStatus.RUNNING)
    /** Live transfer speed in bytes per second (0 when idle, paused or done). */
    var speed by mutableStateOf(0L)
    /** Main-thread sampling state for [speed]. */
    internal var speedBytes: Long = 0L
    internal var speedAt: Long = 0L
    val percent: Int get() = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
    /** Seconds left at the current speed, or -1 when unknown. */
    val etaSeconds: Long get() = if (status == DownloadStatus.RUNNING && speed > 0 && total > 0) ((total - done).coerceAtLeast(0) / speed) else -1
}

/** Bytes per second in a compact unit (B/s, KB/s, MB/s, GB/s); "" for zero. */
internal fun formatDownloadSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    val units = arrayOf("B/s", "KB/s", "MB/s", "GB/s")
    var v = bytesPerSec.toDouble(); var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return (if (v >= 100 || i == 0) "%.0f".format(v) else "%.1f".format(v)) + " " + units[i]
}

/** A remaining time in compact form ("12s", "3m 05s", "1h 04m"); "" when unknown. */
internal fun formatDownloadEta(seconds: Long): String {
    if (seconds < 0) return ""
    if (seconds < 60) return seconds.toString() + "s"
    val m = seconds / 60; val s = seconds % 60
    if (m < 60) return m.toString() + "m " + s.toString() + "s"
    return (m / 60).toString() + "h " + (m % 60).toString() + "m"
}

/** File size in B / KB / MB / GB; "—" for zero. */
internal fun formatDownloadSize(bytes: Long): String {
    if (bytes <= 0) return "—"
    val units = arrayOf("B", "KB", "MB", "GB")
    var v = bytes.toDouble(); var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return (if (v >= 100 || i == 0) "%.0f".format(v) else "%.1f".format(v)) + " " + units[i]
}

/** The download's date and time to the minute, in the phone's own format (e.g. 2026-12-30 21:16). */
internal fun formatDownloadDate(timestamp: Long): String =
    java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp))

/**
 * A free file name: the name itself, or "name (1).ext", "name (2).ext"… when it is already taken (case-insensitive),
 * so downloading the same file twice keeps both copies distinguishable.
 */
internal fun dedupeDownloadName(name: String, taken: Collection<String>): String {
    val clean = name.trim().ifBlank { "download" }
    if (taken.none { it.equals(clean, true) }) return clean
    val dot = clean.lastIndexOf('.')
    val stem = if (dot > 0) clean.substring(0, dot) else clean
    val ext = if (dot > 0) clean.substring(dot) else ""
    var i = 1
    while (true) {
        val candidate = stem + " (" + i + ")" + ext
        if (taken.none { it.equals(candidate, true) }) return candidate
        i++
    }
}

/**
 * The app's downloader: files go to the public Downloads folder, can be paused and resumed (HTTP range
 * requests), and show a notification with an accent-coloured progress bar. All state changes happen on the
 * main thread; each transfer runs on its own thread.
 */
object Downloader {
    const val ACTION_PAUSE = "download.PAUSE"
    const val ACTION_RESUME = "download.RESUME"
    const val ACTION_CANCEL = "download.CANCEL"
    private const val CHANNEL_PROGRESS = "downloads_progress"
    private const val CHANNEL_DONE = "downloads_done"
    private const val ID_BASE = 4000

    val items = mutableStateListOf<Download>()
    /** The app's accent colour, for the notification's progress bar and buttons. */
    @Volatile var accent: Int = 0xFF0A84FF.toInt()

    private val main = Handler(Looper.getMainLooper())
    private val stops = HashMap<Int, AtomicBoolean>()
    private val threads = HashMap<Int, Thread>()
    private lateinit var app: Context
    private var loaded = false

    private fun prefs() = app.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private fun manager() = app.getSystemService(NotificationManager::class.java)
    fun notificationId(d: Download) = ID_BASE + d.id

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        app = context.applicationContext
        accent = prefs().getInt("accent", accent)
        manager().createNotificationChannel(NotificationChannel(CHANNEL_PROGRESS, com.example.liquidsurf.ui.trApp(app, "Downloads in progress"), NotificationManager.IMPORTANCE_LOW))
        manager().createNotificationChannel(NotificationChannel(CHANNEL_DONE, com.example.liquidsurf.ui.trApp(app, "Finished downloads"), NotificationManager.IMPORTANCE_DEFAULT))
        runCatching {
            val a = JSONArray(prefs().getString("items", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val d = Download(o.getInt("id"), o.getString("url"), o.getString("name"), o.optString("mime"), o.optString("ua"), o.optString("ref"), Uri.parse(o.getString("uri")), o.optLong("created", System.currentTimeMillis()))
                d.total = o.optLong("total"); d.done = o.optLong("done"); d.version = o.optString("v"); d.private = o.optBoolean("p"); d.optimize = o.optBoolean("opt"); d.sourceHls = o.optBoolean("hls")
                // Anything still "running" was cut off when the app was closed: offer to resume it.
                d.status = DownloadStatus.valueOf(o.optString("status", "PAUSED")).let { if (it == DownloadStatus.RUNNING) DownloadStatus.PAUSED else it }
                items.add(d)
            }
        }
    }

    fun updateAccent(color: Int) {
        accent = color
        if (loaded) prefs().edit().putInt("accent", color).apply()
    }

    private fun save() {
        val a = JSONArray()
        // A download from a private tab is listed only while the app runs: its address isn't written to storage.
        items.filterNot { it.private }.forEach { d ->
            a.put(JSONObject().put("id", d.id).put("url", d.url).put("name", d.name).put("mime", d.mime).put("ua", d.userAgent)
                .put("ref", d.referer).put("uri", d.uri.toString()).put("total", d.total).put("done", d.done).put("status", d.status.name).put("v", d.version).put("p", d.private).put("opt", d.optimize).put("hls", d.sourceHls).put("created", d.createdAt))
        }
        prefs().edit().putString("items", a.toString()).apply()
    }

    private fun onWifi(): Boolean = !app.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /** File names already used by this app's downloads and by files in the phone's Downloads folder. */
    private fun takenNames(): Set<String> {
        val out = HashSet<String>(items.map { it.name })
        runCatching {
            app.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null,
            )?.use { c -> while (c.moveToNext()) c.getString(0)?.takeIf { it.isNotBlank() }?.let(out::add) }
        }
        return out
    }

    private fun resetSpeed(d: Download) { d.speed = 0L; d.speedBytes = 0L; d.speedAt = 0L }

    /** Main thread only: smooth the transfer speed from progress reports spaced at least ~350 ms apart. */
    private fun noteSpeed(d: Download, done: Long) {
        val now = System.currentTimeMillis()
        if (d.speedAt == 0L) { d.speedAt = now; d.speedBytes = done; return }
        val dt = now - d.speedAt
        if (dt < 350) return
        val delta = done - d.speedBytes
        if (delta >= 0) {
            val inst = delta * 1000L / dt
            d.speed = if (d.speed <= 0L) inst else (d.speed * 2 + inst) / 3
        }
        d.speedBytes = done; d.speedAt = now
    }

    fun start(context: Context, url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, referer: String?, private: Boolean = false, optimize: Boolean = false) {
        init(context)
        if (url.startsWith("data:")) { saveData(url, mimeType); return }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            com.example.liquidsurf.ui.localToast(app, "Couldn't start download", Toast.LENGTH_SHORT).show(); return
        }
        // Ask for notification permission so the progress notification (and the live capsule) can stay up.
        main.post { runCatching { com.example.liquidsurf.web.WebHostBridge.requestNotification?.invoke() } }
        runCatching {
            val hls = optimize && Hls.playlistUrl(url, mimeType.orEmpty())
            val guessed = FileNames.guess(url, contentDisposition, mimeType)
            val name = dedupeDownloadName(if (hls) Hls.outputName(guessed) else guessed, takenNames())
            val mime = if (hls) "video/mp2t" else FileNames.mime(name, mimeType)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            val id = (items.maxOfOrNull { it.id } ?: 0) + 1
            val d = Download(id, url, name, mime, userAgent.orEmpty(), referer.orEmpty(), uri)
            d.private = private
            d.optimize = optimize
            d.sourceHls = hls
            items.add(0, d)
            com.example.liquidsurf.ui.localToast(app, com.example.liquidsurf.ui.trApp(app, "Downloading {name}").replace("{name}", name), Toast.LENGTH_SHORT).show()
            resume(app, id)
        }.onFailure { com.example.liquidsurf.ui.localToast(app, "Couldn't start download", Toast.LENGTH_SHORT).show() }
    }

    /** A file the page made itself and handed over inside the link. */
    private fun saveData(url: String, mimeType: String?) {
        runCatching {
            val head = url.substringAfter("data:").substringBefore(',')
            val body = url.substringAfter(',')
            val mime = mimeType?.takeIf { it.isNotBlank() } ?: head.substringBefore(';').ifBlank { "text/plain" }
            val bytes = if (head.endsWith(";base64", ignoreCase = true)) android.util.Base64.decode(body, android.util.Base64.DEFAULT) else Uri.decode(body).toByteArray()
            val extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
            val name = dedupeDownloadName("download.$extension", takenNames())
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
            val d = Download((items.maxOfOrNull { it.id } ?: 0) + 1, "data:", name, mime, "", "", uri)
            d.total = bytes.size.toLong(); d.done = d.total; d.status = DownloadStatus.DONE
            items.add(0, d)
            save(); show(d)
            com.example.liquidsurf.ui.localToast(app, "Download complete", Toast.LENGTH_SHORT).show()
        }.onFailure { com.example.liquidsurf.ui.localToast(app, "Couldn't start download", Toast.LENGTH_SHORT).show() }
    }

    fun failed(context: Context) {
        com.example.liquidsurf.ui.localToast(context.applicationContext, "Couldn't start download", Toast.LENGTH_SHORT).show()
    }

    /** A file whose bytes the app writes itself, a piece at a time. */
    class Pieces internal constructor(private val d: Download, private val out: java.io.OutputStream) {
        fun write(bytes: ByteArray): Boolean = runCatching { out.write(bytes); d.done += bytes.size }.isSuccess

        fun finish() {
            runCatching {
                out.close()
                complete(d)
            }
            d.total = d.done; d.status = DownloadStatus.DONE
            save(); show(d)
            com.example.liquidsurf.ui.localToast(app, "Download complete", Toast.LENGTH_SHORT).show()
        }

        fun cancel() {
            runCatching { out.close() }
            remove(app, d.id)
            failed(app)
        }
    }

    fun create(context: Context, suggested: String, mimeType: String): Pieces? {
        init(context)
        return runCatching {
            val extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.ifBlank { "application/octet-stream" }) ?: "bin"
            val name = dedupeDownloadName(suggested.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('.').take(120).ifBlank { "download.$extension" }, takenNames())
            val mime = FileNames.mime(name, mimeType)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            val d = Download((items.maxOfOrNull { it.id } ?: 0) + 1, "blob:", name, mime, "", "", uri)
            items.add(0, d)
            Pieces(d, app.contentResolver.openOutputStream(uri, "wt")!!)
        }.onFailure { failed(app) }.getOrNull()
    }

    fun resume(context: Context, id: Int) {
        init(context)
        val d = items.firstOrNull { it.id == id } ?: return
        if (WebPrefs.downloadWifiOnly && !onWifi()) {
            com.example.liquidsurf.ui.localToast(app, "Waiting for Wi-Fi — resume when you're connected", Toast.LENGTH_LONG).show()
            d.status = DownloadStatus.PAUSED; save(); show(d); return
        }
        stops[id]?.set(true)
        val previous = threads[id]
        val stop = AtomicBoolean(false)
        stops[id] = stop
        d.status = DownloadStatus.RUNNING
        resetSpeed(d)
        save(); show(d)
        runCatching { app.startForegroundService(Intent(app, DownloadService::class.java)) }
        threads[id] = Thread {
            previous?.join(15_000)       // never two writers on one file
            transfer(d, stop)
        }.also { it.start() }
    }

    fun pause(context: Context, id: Int) {
        init(context)
        val d = items.firstOrNull { it.id == id } ?: return
        if (d.status != DownloadStatus.RUNNING) return
        stops[id]?.set(true)
        d.status = DownloadStatus.PAUSED
        resetSpeed(d)
        save(); DownloadService.refresh(); show(d)
    }

    fun pauseAll() { items.filter { it.status == DownloadStatus.RUNNING }.forEach { pause(app, it.id) } }

    /** Stops a download (or forgets a finished one) and deletes its file. */
    fun remove(context: Context, id: Int) {
        init(context)
        val d = items.firstOrNull { it.id == id } ?: return
        stops[id]?.set(true)
        items.remove(d)
        save(); DownloadService.refresh()
        manager().cancel(notificationId(d))
        runCatching { app.contentResolver.delete(d.uri, null, null) }
    }

    /** Rename a finished file. Keeps the extension if the new name leaves it off. */
    fun rename(context: Context, id: Int, newName: String): Boolean {
        init(context)
        val d = items.firstOrNull { it.id == id } ?: return false
        var name = newName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (name.isEmpty()) return false
        val ext = d.name.substringAfterLast('.', "")
        if (ext.isNotEmpty() && !name.contains('.')) name = "$name.$ext"
        return runCatching {
            // A new ending is a new type: "x.bin" renamed to "x.apk" opens as an app.
            val mime = if (name.substringAfterLast('.', "").equals(ext, true)) d.mime else FileNames.typeOf(name) ?: d.mime
            val ok = app.contentResolver.update(d.uri, ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                if (mime != d.mime) put(MediaStore.Downloads.MIME_TYPE, mime)
            }, null, null) > 0
            if (ok) { d.name = name; d.mime = mime; save(); manager().cancel(notificationId(d)) }
            ok
        }.getOrDefault(false)
    }

    /**
     * The whole file is here: it stops being pending, and one whose name says nothing (".bin") gets the name the
     * server's last answer gave it, or the ending its own bytes show.
     */
    private fun complete(d: Download, disposition: String? = null) {
        val named = FileNames.fromDisposition(disposition)?.takeIf { FileNames.better(d.name, "x") != null && FileNames.better(it, "x") == null }
        val name = named ?: FileNames.better(d.name, runCatching {
            app.contentResolver.openFileDescriptor(d.uri, "r")!!.use { p -> java.io.FileInputStream(p.fileDescriptor).channel.use(FileNames::sniff) }
        }.getOrNull())
        if (name != null) {
            val mime = FileNames.typeOf(name) ?: d.mime
            val ok = runCatching {
                app.contentResolver.update(d.uri, ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, mime); put(MediaStore.Downloads.IS_PENDING, 0)
                }, null, null) > 0
            }.getOrDefault(false)
            if (ok) {
                d.mime = mime
                val shown = { d.name = name; save() }
                if (Looper.myLooper() == Looper.getMainLooper()) shown() else main.post { shown() }
                return
            }
        }
        app.contentResolver.update(d.uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    }

    private enum class OptResult { HANDLED, FALLBACK, FAILED }

    /**
     * Entry point for a running transfer. An optimized download first tries HLS merging or parallel range
     * chunks; anything the server won't support falls back to the classic resumable single connection.
     */
    private fun transfer(d: Download, stop: AtomicBoolean) {
        if (d.optimize) {
            val r = runCatching { optimized(d, stop) }.getOrElse { e ->
                if (Hls.playlistUrl(d.url, d.mime) || d.sourceHls) OptResult.FAILED else OptResult.FALLBACK
            }
            when (r) {
                OptResult.HANDLED -> return
                OptResult.FAILED -> {
                    main.post { finish(d, stop, DownloadStatus.FAILED, d.done) }
                    return
                }
                OptResult.FALLBACK -> {}
            }
        }
        transferSingle(d, stop)
    }

    private fun optimized(d: Download, stop: AtomicBoolean): OptResult =
        if (Hls.playlistUrl(d.url, d.mime) || d.sourceHls) transferHls(d, stop) else transferParallel(d, stop)

    /** Opens [address] (following redirects by hand, so cookies stay on their own site) with the download's headers. */
    private fun openFor(d: Download, address: URL, range: String? = null, ifRange: String? = null): HttpURLConnection {
        var current = address
        var hops = 0
        while (true) {
            val c = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 25_000; instanceFollowRedirects = false
                if (d.userAgent.isNotBlank()) setRequestProperty("User-Agent", d.userAgent)
                if (d.referer.isNotBlank()) {
                    setRequestProperty("Referer", d.referer)
                    runCatching { java.net.URI(d.referer).let { setRequestProperty("Origin", it.scheme + "://" + it.authority) } }
                }
                val jar = com.example.liquidsurf.web.PrivateProfile.jar(d.private)
                jar.getCookie(current.toString())?.let { setRequestProperty("Cookie", it) }
                setRequestProperty("Accept-Encoding", "identity")
                if (range != null) setRequestProperty("Range", range)
                if (ifRange != null && ifRange.isNotBlank()) setRequestProperty("If-Range", ifRange)
            }
            val code = c.responseCode
            val location = c.getHeaderField("Location")
            if (code !in 300..399 || location == null) return c
            if (++hops > 10) { c.disconnect(); error("Too many redirects") }
            val target = URL(current, location)
            if (current.protocol == "https" && target.protocol != "https") { c.disconnect(); error("Redirect to an insecure address") }
            current = target
            c.disconnect()
        }
    }

    private fun fetchSmall(d: Download, url: String, max: Int): ByteArray {
        val c = openFor(d, URL(url))
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val data = c.inputStream.use { it.readNBytes(max + 1) }
            if (data.size > max) error("Reply too large")
            return data
        } finally { c.disconnect() }
    }

    // ---- HLS (m3u8): pick the best variant, fetch segments in parallel, decrypt and merge ----

    internal data class HlsKey(val method: String, val uri: String, val iv: String)
    internal data class HlsSegment(val url: String, val key: HlsKey?, val range: String?, val sequence: Long)
    internal data class HlsPlaylist(val segments: List<HlsSegment>, val map: HlsSegment?, val fmp4: Boolean)

    private fun transferHls(d: Download, stop: AtomicBoolean): OptResult {
        val pool = Executors.newFixedThreadPool(5)
        try {
            var playlistUrl = d.url
            var text = fetchSmall(d, playlistUrl, 4 * 1024 * 1024).toString(Charsets.UTF_8)
            // Master playlists point at media playlists: follow the highest-bandwidth variant.
            var guard = 0
            while (text.contains("#EXT-X-STREAM-INF")) {
                if (++guard > 3) error("Too many nested playlists")
                var bestBandwidth = -1L
                var bestUrl: String? = null
                val lines = text.lines()
                for (i in lines.indices) {
                    val line = lines[i].trim()
                    if (!line.startsWith("#EXT-X-STREAM-INF")) continue
                    val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val next = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.trimStart().startsWith("#") }?.trim() ?: continue
                    if (bw > bestBandwidth) { bestBandwidth = bw; bestUrl = URL(URL(playlistUrl), next).toString() }
                }
                playlistUrl = bestUrl ?: error("Empty HLS master playlist")
                text = fetchSmall(d, playlistUrl, 4 * 1024 * 1024).toString(Charsets.UTF_8)
            }
            val playlist = Hls.parse(text, playlistUrl) ?: error("Can't read HLS playlist")
            if (playlist.segments.isEmpty()) error("HLS playlist has no segments")
            if (playlist.segments.size > 4000) error("HLS playlist is too long")
            val fmp4 = playlist.map != null || playlist.fmp4
            val baseName = Hls.outputName(d.name).let { if (fmp4) it.substringBeforeLast('.') + ".mp4" else it }
            val mime = if (fmp4) "video/mp4" else "video/mp2t"
            renameOutput(d, baseName, mime)
            main.post { d.done = 0; d.total = 0; d.name = baseName; d.mime = mime }
            val keyCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
            val totalSegments = playlist.segments.size + (if (playlist.map != null) 1 else 0)
            val doneCount = java.util.concurrent.atomic.AtomicInteger(0)
            fun fetch(seg: HlsSegment): ByteArray {
                val c = openFor(d, URL(seg.url), seg.range)
                try {
                    if (c.responseCode !in 200..299) error("HTTP ${c.responseCode} for segment")
                    val raw = c.inputStream.use { it.readBytes() }
                    val key = seg.key ?: return raw
                    if (key.method.equals("NONE", true)) return raw
                    if (!key.method.equals("AES-128", true)) error("Unsupported HLS encryption: ${key.method}")
                    val keyBytes = keyCache.getOrPut(key.uri) { fetchSmall(d, key.uri, 256).also { if (it.size != 16) error("Bad HLS key") } }
                    val iv = Hls.iv(key.iv, seg.sequence)
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                    return cipher.doFinal(raw)
                } finally { c.disconnect() }
            }
            val pfd = app.contentResolver.openFileDescriptor(d.uri, "rw") ?: error("No output file")
            FileOutputStream(pfd.fileDescriptor).use { fos ->
                fos.channel.use { channel ->
                    channel.truncate(0)
                    val out = fos
                    // EXT-X-MAP initialization segment goes first.
                    playlist.map?.let { map ->
                        if (stop.get()) return OptResult.HANDLED
                        out.write(fetch(map))
                        doneCount.incrementAndGet()
                    }
                    val workers = minOf(5, playlist.segments.size)
                    val futures = arrayOfNulls<Future<ByteArray>>(playlist.segments.size)
                    var next = 0
                    var write = 0
                    var bytesDone = 0L
                    var lastReport = 0L
                    while (write < playlist.segments.size) {
                        while (next < playlist.segments.size && next - write < workers && !stop.get()) {
                            val i = next++
                            futures[i] = pool.submit(Callable { fetch(playlist.segments[i]) })
                        }
                        if (stop.get()) return OptResult.HANDLED
                        val part = futures[write]!!.get()
                        futures[write] = null
                        if (stop.get()) return OptResult.HANDLED
                        out.write(part)
                        bytesDone += part.size
                        write++
                        doneCount.incrementAndGet()
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 350 || write == playlist.segments.size) {
                            lastReport = now
                            val at = bytesDone
                            val pct = (doneCount.get() * 100 / totalSegments).coerceIn(0, 100)
                            main.post { if (!stop.get() && d in items) { d.done = at; d.total = if (pct >= 100) at else 0; noteSpeed(d, at); show(d) } }
                            if (com.example.liquidsurf.web.WebPrefs.downloadWifiOnly && !onWifi()) main.post { pause(app, d.id) }
                        }
                    }
                    if (stop.get()) return OptResult.HANDLED
                    out.flush()
                    complete(d, null)
                    val at = bytesDone
                    main.post { finish(d, stop, DownloadStatus.DONE, at) }
                    return OptResult.HANDLED
                }
            }
        } catch (e: Exception) {
            if (stop.get()) {
                main.post { save(); if (d.status == DownloadStatus.PAUSED) show(d) }
                return OptResult.HANDLED
            }
            return OptResult.FAILED
        } finally {
            pool.shutdownNow()
            runCatching { pool.awaitTermination(2, TimeUnit.SECONDS) }
        }
    }

    /** Updates the pending MediaStore row's name/type (HLS output can change from .ts to .mp4 once parsed). */
    private fun renameOutput(d: Download, name: String, mime: String) {
        if (d.name == name && d.mime == mime) return
        runCatching {
            app.contentResolver.update(d.uri, ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, mime)
            }, null, null)
        }
    }

    // ---- Parallel range chunks for large direct files ----

    private fun transferParallel(d: Download, stop: AtomicBoolean): OptResult {
        var probe: HttpURLConnection? = null
        try {
            probe = openFor(d, URL(d.url), range = "bytes=0-0")
            val code = probe.responseCode
            if (code != 206) return OptResult.FALLBACK
            val cr = probe.getHeaderField("Content-Range").orEmpty()
            val m = Regex("bytes\\s+0-0/(\\d+)", RegexOption.IGNORE_CASE).find(cr) ?: return OptResult.FALLBACK
            val total = m.groupValues[1].toLongOrNull() ?: return OptResult.FALLBACK
            val version = probe.getHeaderField("ETag")?.takeIf { !it.startsWith("W/") } ?: probe.getHeaderField("Last-Modified").orEmpty()
            val disposition = probe.getHeaderField("Content-Disposition")
            probe.disconnect(); probe = null
            if (total < 1024 * 1024 || total > 16L * 1024 * 1024 * 1024) return OptResult.FALLBACK
            d.version = version
            val chunkSize = maxOf(1024L * 1024L, (total + 5) / 6)
            val count = ((total + chunkSize - 1) / chunkSize).toInt().coerceAtMost(12)
            val workers = minOf(6, count)
            main.post { resetSpeed(d); d.done = 0; d.total = total; show(d) }
            val pfd = app.contentResolver.openFileDescriptor(d.uri, "rw") ?: return OptResult.FALLBACK
            val channel = FileOutputStream(pfd.fileDescriptor).channel
            val abort = AtomicBoolean(false)
            val progress = AtomicLong(0L)
            val lastReport = AtomicLong(0L)
            val pool = Executors.newFixedThreadPool(workers)
            var finished = false
            try {
                channel.truncate(0)
                val futures = (0 until count).map { i ->
                    val start = i * chunkSize
                    val end = minOf(total - 1, start + chunkSize - 1)
                    pool.submit(Callable {
                        var hops = 0
                        var current = URL(d.url)
                        var c: HttpURLConnection? = null
                        while (true) {
                            c = openFor(d, current, range = "bytes=$start-$end", ifRange = version)
                            val rc = c.responseCode
                            val loc = c.getHeaderField("Location")
                            if (rc in 300..399 && loc != null && ++hops <= 10) { current = URL(current, loc); c.disconnect(); continue }
                            break
                        }
                        val conn = c!!
                        try {
                            if (conn.responseCode != 206) error("Range not supported")
                            val got = conn.getHeaderField("Content-Range").orEmpty()
                            if (!got.startsWith("bytes $start-", ignoreCase = true)) error("Wrong chunk range")
                            val tag = conn.getHeaderField("ETag")?.takeIf { !it.startsWith("W/") }
                            if (version.startsWith("\"") && tag != null && tag != version) error("File changed on server")
                            conn.inputStream.use { input ->
                                val buf = ByteArray(64 * 1024)
                                var pos = start
                                while (true) {
                                    if (stop.get() || abort.get()) return@Callable
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    var off = 0
                                    while (off < n) {
                                        val w = channel.write(ByteBuffer.wrap(buf, off, n - off), pos + off)
                                        if (w <= 0) error("Write failed")
                                        off += w
                                    }
                                    pos += n
                                    val nowDone = progress.addAndGet(n.toLong())
                                    val now = System.currentTimeMillis()
                                    val last = lastReport.get()
                                    if (now - last > 300 && lastReport.compareAndSet(last, now)) {
                                        main.post { if (!stop.get() && d in items) { d.done = nowDone; noteSpeed(d, nowDone); show(d) } }
                                        if (com.example.liquidsurf.web.WebPrefs.downloadWifiOnly && !onWifi()) main.post { pause(app, d.id) }
                                    }
                                }
                                if (pos != end + 1) error("Connection closed early")
                            }
                        } finally { conn.disconnect() }
                    })
                }
                try {
                    futures.forEach { it.get() }
                } catch (e: Exception) {
                    abort.set(true); futures.forEach { it.cancel(true) }
                    runCatching { pool.shutdownNow(); pool.awaitTermination(2, TimeUnit.SECONDS) }
                    runCatching { channel.truncate(0) }
                    if (stop.get()) {
                        main.post { d.done = 0; d.total = 0; save(); if (d.status == DownloadStatus.PAUSED) show(d) }
                        return OptResult.HANDLED
                    }
                    main.post { d.done = 0; d.total = 0 }
                    return OptResult.FALLBACK
                }
                if (stop.get()) {
                    // A partly written sparse file must not be resumed as if it were whole.
                    runCatching { channel.truncate(0) }
                    main.post { d.done = 0; d.total = 0; save(); if (d.status == DownloadStatus.PAUSED) show(d) }
                    return OptResult.HANDLED
                }
                runCatching { channel.force(false) }
                complete(d, disposition)
                finished = true
                val at = progress.get()
                main.post { finish(d, stop, DownloadStatus.DONE, at) }
                return OptResult.HANDLED
            } finally {
                // Any failure before the file is complete leaves nothing behind for the single-connection fallback to trust.
                if (!finished) runCatching { channel.truncate(0) }
                runCatching { channel.close() }; runCatching { pfd.close() }
                pool.shutdownNow()
            }
        } catch (e: Exception) {
            return if (stop.get()) OptResult.HANDLED else OptResult.FALLBACK
        } finally { runCatching { probe?.disconnect() } }
    }

    private fun transferSingle(d: Download, stop: AtomicBoolean) {
        var conn: HttpURLConnection? = null
        try {
            val onDisk = runCatching { app.contentResolver.openFileDescriptor(d.uri, "r")!!.use { it.statSize } }.getOrDefault(0L).coerceAtLeast(0L)
            // Redirects are followed by hand, so each site is only sent its own cookies.
            var address = URL(d.url)
            var code: Int
            var hops = 0
            while (true) {
                val next = (address.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 20_000; instanceFollowRedirects = false
                    if (d.userAgent.isNotBlank()) setRequestProperty("User-Agent", d.userAgent)
                    if (d.referer.isNotBlank()) {
                        setRequestProperty("Referer", d.referer)
                        runCatching { java.net.URI(d.referer).let { setRequestProperty("Origin", it.scheme + "://" + it.authority) } }
                    }
                    val jar = com.example.liquidsurf.web.PrivateProfile.jar(d.private)
                    jar.getCookie(address.toString())?.let { setRequestProperty("Cookie", it) }
                    setRequestProperty("Accept-Encoding", "identity")
                    if (onDisk > 0) {
                        setRequestProperty("Range", "bytes=$onDisk-")
                        // Changed on the server since: send the whole file again instead.
                        if (d.version.isNotBlank()) setRequestProperty("If-Range", d.version)
                    }
                }
                conn = next
                code = next.responseCode
                val location = next.getHeaderField("Location")
                if (code !in 300..399 || location == null) break
                if (++hops > 10) error("Too many redirects")
                val target = URL(address, location)
                // A secure download never goes on over plain http.
                if (address.protocol == "https" && target.protocol != "https") error("Redirect to an insecure address")
                address = target
                next.disconnect()
            }
            val connection = conn!!
            // "Nothing past the end": the file was already whole when it was paused.
            if (code == 416 && onDisk > 0 && connection.getHeaderField("Content-Range")?.substringAfter('/')?.trim()?.toLongOrNull() == onDisk) {
                complete(d)
                main.post { finish(d, stop, DownloadStatus.DONE, onDisk) }
                return
            }
            if (code !in 200..299) error("HTTP $code")
            // A part must start where the file on disk ends, or the two would be spliced into a broken file.
            if (code == 206 && onDisk > 0 && connection.getHeaderField("Content-Range")?.let { Regex("bytes\\s+(\\d+)-").find(it)?.groupValues?.get(1)?.toLongOrNull() } != onDisk)
                error("The server sent a different part")
            val appending = code == 206 && onDisk > 0        // a server without range support starts over
            val start = if (appending) onDisk else 0L
            val length = connection.contentLengthLong
            if (!appending) {
                // A weak tag ("W/…") can't be used to resume; the date can.
                d.version = connection.getHeaderField("ETag")?.takeIf { !it.startsWith("W/") }
                    ?: connection.getHeaderField("Last-Modified").orEmpty()
            }
            main.post { d.done = start; if (length > 0) d.total = start + length }
            var done = start
            var lastReport = 0L
            connection.inputStream.use { input ->
                app.contentResolver.openOutputStream(d.uri, if (appending) "wa" else "wt")!!.use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (!stop.get()) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 600) {
                            lastReport = now
                            val at = done
                            main.post { if (!stop.get() && d in items) { d.done = at; noteSpeed(d, at); show(d) } }
                            // "Wi-Fi only" also holds when Wi-Fi drops in the middle.
                            if (WebPrefs.downloadWifiOnly && !onWifi()) main.post { pause(app, d.id) }
                        }
                    }
                }
            }
            if (stop.get()) { val at = done; main.post { if (d in items) { d.done = at; save(); if (d.status == DownloadStatus.PAUSED) show(d) } }; return }
            if (length > 0 && done < start + length) error("Connection closed early")
            complete(d, connection.getHeaderField("Content-Disposition"))
            val at = done
            main.post { finish(d, stop, DownloadStatus.DONE, at) }
        } catch (e: Exception) {
            main.post { finish(d, stop, DownloadStatus.FAILED, d.done) }
        } finally {
            conn?.disconnect()
        }
    }

    private fun finish(d: Download, stop: AtomicBoolean, status: DownloadStatus, done: Long) {
        if (stop.get() || d !in items) return
        d.done = done
        if (status == DownloadStatus.DONE) d.total = done
        d.status = status
        resetSpeed(d)
        save()
        DownloadService.refresh()        // let go of this notification before replacing it
        show(d)
    }

    fun openIntent(d: Download): Intent = Intent(Intent.ACTION_VIEW).setDataAndType(d.uri, d.mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun action(d: Download, action: String): PendingIntent = PendingIntent.getBroadcast(
        app, notificationId(d), Intent(app, DownloadActionReceiver::class.java).setAction(action).setData(Uri.parse("download://${d.id}")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        app, 0, app.packageManager.getLaunchIntentForPackage(app.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun notification(d: Download): Notification {
        if (d.status == DownloadStatus.DONE) {
            val doneText = com.example.liquidsurf.ui.trApp(app, "Download complete · tap to open")
            return Notification.Builder(app, CHANNEL_DONE)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(d.name).setContentText(doneText)
                .setSubText(formatDownloadDate(d.createdAt) + " · " + formatDownloadSize(d.total.coerceAtLeast(d.done)))
                .setStyle(Notification.BigTextStyle().bigText(doneText + " · " + formatDownloadSize(d.total.coerceAtLeast(d.done))))
                .setWhen(d.createdAt).setShowWhen(true)
                .setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(accent).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(app, notificationId(d), openIntent(d), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .build()
        }
        val running = d.status == DownloadStatus.RUNNING
        val status = when (d.status) {
            DownloadStatus.PAUSED -> com.example.liquidsurf.ui.trApp(app, "Paused · {n}%").replace("{n}", d.percent.toString())
            DownloadStatus.FAILED -> com.example.liquidsurf.ui.trApp(app, "Failed · tap ▶ to retry")
            else -> if (d.total > 0) com.example.liquidsurf.ui.trApp(app, "Downloading · {n}%").replace("{n}", d.percent.toString()) else com.example.liquidsurf.ui.trApp(app, "Downloading…")
        }
        val detail = when {
            running && d.speed > 0 && d.total > 0 ->
                formatDownloadSpeed(d.speed) + " · " + formatDownloadSize(d.done) + " / " + formatDownloadSize(d.total) +
                    " · " + com.example.liquidsurf.ui.trApp(app, "ETA") + " " + formatDownloadEta(d.etaSeconds)
            running && d.speed > 0 -> formatDownloadSpeed(d.speed) + " · " + formatDownloadSize(d.done)
            running && d.total > 0 -> formatDownloadSize(d.done) + " / " + formatDownloadSize(d.total)
            d.status == DownloadStatus.PAUSED && d.total > 0 -> formatDownloadSize(d.done) + " / " + formatDownloadSize(d.total)
            else -> ""
        }
        val pauseLabel = com.example.liquidsurf.ui.trApp(app, if (running) "Pause" else "Resume")
        val cancelLabel = com.example.liquidsurf.ui.trApp(app, "Cancel")
        // Android 16+ Live Updates (rendered as Honor's Magic Capsule / other live islands): a standard ProgressStyle
        // ongoing notification asking to be promoted. Falls back to the decorated card on older systems.
        if (Build.VERSION.SDK_INT >= 36) {
            val style = Notification.ProgressStyle()
                .setStyledByProgress(true)
                .setProgress(d.percent.coerceIn(0, 100))
                .setProgressIndeterminate(running && d.total <= 0)
            val b = Notification.Builder(app, CHANNEL_PROGRESS)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(d.name)
                .setContentText(status)
                .setStyle(style)
                .setProgress(100, d.percent, running && d.total <= 0)
                .setColor(accent)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setOngoing(running)
                .setRequestPromotedOngoing(running)
                .setContentIntent(openApp())
                .addAction(Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(app, if (running) R.drawable.ic_dl_pause else R.drawable.ic_dl_play),
                    pauseLabel, action(d, if (running) ACTION_PAUSE else ACTION_RESUME),
                ).build())
                .addAction(Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(app, R.drawable.ic_dl_close),
                    cancelLabel, action(d, ACTION_CANCEL),
                ).build())
            if (detail.isNotBlank()) b.setSubText(detail)
            if (running) b.setShortCriticalText(if (d.total > 0) d.percent.toString() + "%" else "下载中")
            return b.build()
        }
        val tint = ColorStateList.valueOf(accent)
        val views = RemoteViews(app.packageName, R.layout.notif_download).apply {
            setTextViewText(R.id.title, d.name)
            setTextViewText(R.id.status, status)
            setTextViewText(R.id.detail, detail)
            setViewVisibility(R.id.detail, if (detail.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)
            setProgressBar(R.id.progress, 100, d.percent, running && d.total <= 0)
            setColorStateList(R.id.progress, "setProgressTintList", tint)
            setColorStateList(R.id.progress, "setIndeterminateTintList", tint)
            setImageViewResource(R.id.toggle, if (running) R.drawable.ic_dl_pause else R.drawable.ic_dl_play)
            setColorStateList(R.id.toggle, "setImageTintList", tint)
            setColorStateList(R.id.cancel, "setImageTintList", tint)
            setOnClickPendingIntent(R.id.toggle, action(d, if (running) ACTION_PAUSE else ACTION_RESUME))
            setOnClickPendingIntent(R.id.cancel, action(d, ACTION_CANCEL))
        }
        return Notification.Builder(app, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(d.name).setContentText(status)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(views).setCustomBigContentView(views)
            .setColor(accent).setOnlyAlertOnce(true).setOngoing(running)
            .setCategory(Notification.CATEGORY_PROGRESS).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .build()
    }

    private fun show(d: Download) {
        if (d.status == DownloadStatus.DONE && !WebPrefs.downloadNotify) { manager().cancel(notificationId(d)); return }
        runCatching { manager().notify(notificationId(d), notification(d)) }
    }

    /** HLS playlist helpers: URL detection, tag parsing and AES-128 IVs. */
    internal object Hls {
        fun playlistUrl(url: String, mime: String = ""): Boolean {
            if (mime.contains("mpegurl", true)) return true
            val path = url.substringBefore('#').substringBefore('?').lowercase()
            return path.endsWith(".m3u8") || path.endsWith(".m3u")
        }

        fun outputName(name: String): String {
            val base = name.substringBeforeLast('.', name).trim().ifBlank { "video" }
            return base + ".ts"
        }

        private fun attrs(s: String): Map<String, String> {
            val out = HashMap<String, String>()
            Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)").findAll(s).forEach { m ->
                out[m.groupValues[1]] = m.groupValues[2].trim().trim('"')
            }
            return out
        }

        fun parse(text: String, baseUrl: String): HlsPlaylist? {
            if (!text.contains("#EXTINF") && !text.contains("#EXT-X-MAP") && !text.contains("#EXT-X-TARGETDURATION")) return null
            var mediaSequence = 0L
            var key: HlsKey? = null
            var map: HlsSegment? = null
            var pendingRange: String? = null
            var rangeEnd = 0L
            var pendingRangeLen = -1L
            val segments = ArrayList<HlsSegment>()
            var fmp4 = false
            for (raw in text.lines()) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    continue
                }
                if (line.startsWith("#EXT-X-KEY:")) {
                    val a = attrs(line.substringAfter(':'))
                    val method = a["METHOD"].orEmpty().uppercase()
                    val format = a["KEYFORMAT"].orEmpty()
                    key = when {
                        method.isEmpty() || method == "NONE" -> null
                        method == "AES-128" && (format.isEmpty() || format.equals("identity", true)) && !a["URI"].isNullOrBlank() ->
                            HlsKey("AES-128", URL(URL(baseUrl), a["URI"]!!).toString(), a["IV"].orEmpty())
                        else -> HlsKey("UNSUPPORTED:" + method, "", "")
                    }
                    continue
                }
                if (line.startsWith("#EXT-X-MAP:")) {
                    val a = attrs(line.substringAfter(':'))
                    val uri = a["URI"] ?: continue
                    val r = a["BYTERANGE"]?.let { br ->
                        val n = br.substringBefore('@').toLongOrNull() ?: return@let null
                        val start = br.substringAfter('@', "0").toLongOrNull() ?: 0L
                        rangeEnd = start + n
                        "bytes=$start-${start + n - 1}"
                    }
                    map = HlsSegment(URL(URL(baseUrl), uri).toString(), key, r, mediaSequence)
                    fmp4 = true
                    continue
                }
                if (line.startsWith("#EXT-X-BYTERANGE:")) {
                    val v = line.substringAfter(':').trim()
                    val n = v.substringBefore('@').toLongOrNull()
                    if (n != null && n > 0) {
                        pendingRangeLen = n
                        val explicit = v.contains('@')
                        val start = if (explicit) v.substringAfter('@').toLongOrNull() ?: 0L else rangeEnd
                        rangeEnd = start + n
                        pendingRange = "bytes=$start-${start + n - 1}"
                    }
                    continue
                }
                if (line.startsWith("#")) continue
                val url = runCatching { URL(URL(baseUrl), line).toString() }.getOrNull() ?: continue
                if (url.lowercase().substringBefore('?').endsWith(".m4s") || url.lowercase().substringBefore('?').endsWith(".mp4")) {
                    // Only treat .mp4/.m4s as fMP4 when the playlist also carries a map; a bare MP4 in HLS is still progressive.
                    if (map != null) fmp4 = true
                }
                segments += HlsSegment(url, key, pendingRange, mediaSequence + segments.size)
                pendingRange = null
                pendingRangeLen = -1L
            }
            return HlsPlaylist(segments, map, fmp4)
        }

        fun iv(hex: String, sequence: Long): ByteArray {
            val out = ByteArray(16)
            val h = hex.trim().removePrefix("0x").removePrefix("0X")
            if (h.length >= 32 && h.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                val start = h.length - 32
                for (i in 0 until 16) out[i] = h.substring(start + i * 2, start + i * 2 + 2).toInt(16).toByte()
            } else {
                var v = sequence
                for (i in 15 downTo 0) { out[i] = (v and 0xff).toByte(); v = v ushr 8 }
            }
            return out
        }
    }
}
