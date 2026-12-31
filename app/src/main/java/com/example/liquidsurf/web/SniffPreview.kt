package com.example.liquidsurf.web

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/** What a sniffed resource can be previewed as without saving it to Downloads. */
enum class PreviewKind { IMAGE, MEDIA, TEXT, PDF, DOCX, SHEET, UNSUPPORTED }

sealed interface PreviewData {
    data class Image(val bitmap: Bitmap) : PreviewData
    data class Text(val text: String, val format: String, val truncated: Boolean) : PreviewData
    data class Pdf(val pages: List<Bitmap>, val pageCount: Int) : PreviewData
    data class Unsupported(val message: String) : PreviewData
}

/** Fetches and decodes a sniffed resource in memory (or a temporary cache file for PDF pages). */
object SniffPreviewLoader {
    private const val MAX_TEXT = 1_500_000
    private const val MAX_IMAGE = 14_000_000
    private const val MAX_DOC = 24_000_000

    private val TEXT_EXT = setOf(
        "txt", "text", "md", "markdown", "csv", "tsv", "json", "xml", "log", "ini", "conf", "yaml", "yml",
        "srt", "vtt", "ass", "ssa", "js", "mjs", "css", "java", "kt", "kts", "py", "c", "h", "cpp", "hpp",
        "sh", "bat", "sql", "properties", "toml",
    )

    fun previewKind(r: SniffedResource): PreviewKind {
        if (r.isMedia) return PreviewKind.MEDIA
        if (r.kind == SniffKind.IMAGE) return PreviewKind.IMAGE
        val ext = r.extension.lowercase(Locale.ROOT)
        val mime = r.mime.lowercase(Locale.ROOT)
        return when {
            ext == "pdf" || mime == "application/pdf" -> PreviewKind.PDF
            ext == "docx" -> PreviewKind.DOCX
            ext == "xlsx" -> PreviewKind.SHEET
            ext in TEXT_EXT || mime.startsWith("text/") || mime.contains("json") || mime.contains("xml") -> PreviewKind.TEXT
            else -> PreviewKind.UNSUPPORTED
        }
    }

    suspend fun load(context: Context, tab: BrowserTab, r: SniffedResource): Result<PreviewData> = runCatching {
        val kind = previewKind(r)
        val ua = runCatching { tab.webView.settings.userAgentString }.getOrNull().orEmpty()
        val referer = r.pageUrl.ifBlank { tab.url }
        when (kind) {
            PreviewKind.MEDIA -> PreviewData.Unsupported("音视频请直接使用播放器预览")
            PreviewKind.UNSUPPORTED -> PreviewData.Unsupported("该格式暂不支持内嵌预览，可直接下载或复制地址。")
            PreviewKind.IMAGE -> PreviewData.Image(decodeImage(fetch(r.url, ua, referer, MAX_IMAGE).first))
            PreviewKind.TEXT -> {
                val (bytes, truncated) = fetch(r.url, ua, referer, MAX_TEXT)
                PreviewData.Text(decodeText(bytes, r.mime), r.extension.ifBlank { "text" }.uppercase(Locale.ROOT), truncated)
            }
            PreviewKind.PDF -> renderPdf(context, fetch(r.url, ua, referer, MAX_DOC))
            PreviewKind.DOCX -> {
                val (bytes, truncated) = fetch(r.url, ua, referer, MAX_DOC)
                PreviewData.Text(docxText(bytes), "DOCX", truncated)
            }
            PreviewKind.SHEET -> {
                val (bytes, truncated) = fetch(r.url, ua, referer, MAX_DOC)
                PreviewData.Text(sheetText(bytes), "XLSX", truncated)
            }
        }
    }

    /** Opens the URL with the tab's own identity and returns at most [maxBytes] bytes + truncation flag. */
    private fun fetch(url: String, ua: String, referer: String, maxBytes: Int): Pair<ByteArray, Boolean> {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000; readTimeout = 45_000; instanceFollowRedirects = true
            setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            if (ua.isNotBlank()) setRequestProperty("User-Agent", ua)
            if (referer.isNotBlank() && referer.startsWith("http")) {
                setRequestProperty("Referer", referer)
                runCatching { java.net.URI(referer).let { setRequestProperty("Origin", it.scheme + "://" + it.authority) } }
            }
            runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Cookie", it) }
        }
        try {
            val code = c.responseCode
            if (code !in 200..299) error("无法读取资源（HTTP $code）")
            val raw = c.inputStream
            val stream = if ((c.contentEncoding ?: "").contains("gzip", true)) GZIPInputStream(raw) else raw
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                var truncated = false
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (total + n > maxBytes) {
                        val keep = (maxBytes - total).coerceAtLeast(0)
                        if (keep > 0) out.write(buf, 0, keep)
                        truncated = true
                        break
                    }
                    out.write(buf, 0, n); total += n
                }
                return out.toByteArray() to truncated
            }
        } finally { c.disconnect() }
    }

    private fun decodeImage(bytes: ByteArray): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth; val h = bounds.outHeight
        val mime = bounds.outMimeType.orEmpty().lowercase(Locale.ROOT)
        // A format BitmapFactory can't even measure (AVIF / HEIC / animated WebP): try the platform decoder on 28+.
        if (w <= 0 || h <= 0) {
            if (Build.VERSION.SDK_INT >= 28) return runCatching { decodeWithImageDecoder(bytes) }.getOrElse {
                error(if (mime.contains("avif") || mime.contains("heic") || mime.contains("heif")) "该图片格式（AVIF/HEIC）系统暂不支持解码，可下载后用相册打开。" else "图片解码失败，可下载后查看。")
            }
            error("图片解码失败，可下载后查看。")
        }
        var sample = 1
        while (w / sample > 1600 || h / sample > 1600) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull()
        if (bitmap != null) return bitmap
        // Out of memory on a huge picture, or a codec BitmapFactory lacks: one more try through ImageDecoder, smaller.
        if (Build.VERSION.SDK_INT >= 28) return runCatching { decodeWithImageDecoder(bytes) }.getOrElse {
            error("图片解码失败（可能格式不受支持或文件太大），可下载后查看。")
        }
        error("图片解码失败（可能格式不受支持或文件太大），可下载后查看。")
    }

    /** Platform image decoder: handles AVIF/HEIC and animated images' first frame on Android 9+, downsampled to 1600 px. */
    private fun decodeWithImageDecoder(bytes: ByteArray): Bitmap {
        if (Build.VERSION.SDK_INT < 28) error("图片解码失败")
        val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width; val h = info.size.height
            var sample = 1
            while (w / sample > 1600 || h / sample > 1600) sample *= 2
            if (sample > 1) decoder.setTargetSampleSize(sample)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
        }
    }

    private fun decodeText(bytes: ByteArray, mime: String): String {
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        return text.replace("\r\n", "\n").replace('\r', '\n')
    }

    private fun renderPdf(context: Context, pair: Pair<ByteArray, Boolean>): PreviewData.Pdf {
        val bytes = pair.first
        val file = File(context.cacheDir, "sniff_preview_${System.nanoTime()}.pdf")
        try {
            file.writeBytes(bytes)
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            fd.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    val pages = ArrayList<Bitmap>()
                    val n = minOf(count, 12)
                    for (i in 0 until n) {
                        renderer.openPage(i).use { page ->
                            val targetW = 1240
                            val targetH = (targetW.toFloat() * page.height / page.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages.add(bmp)
                        }
                    }
                    return PreviewData.Pdf(pages, count)
                }
            }
        } finally { runCatching { file.delete() } }
    }

    private fun zipEntry(bytes: ByteArray, name: String): String? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.name == name) {
                    val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
                    while (true) { val n = zip.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > 8_000_000) break }
                    return out.toString(Charsets.UTF_8.name())
                }
            }
        }
        return null
    }

    /** Extracts readable paragraphs from a .docx (word/document.xml) without saving it. */
    private fun docxText(bytes: ByteArray): String {
        val xml = zipEntry(bytes, "word/document.xml") ?: error("无法读取 DOCX 文档内容")
        val out = StringBuilder()
        val re = Regex("""<w:t(?:\s[^>]*)?>(.*?)</w:t>|</w:p>|<w:tab\s*/>|<w:br\s*/>""", RegexOption.DOT_MATCHES_ALL)
        for (m in re.findAll(xml)) {
            val v = m.value
            if (v == "</w:p>") out.append('\n')
            else if (v.startsWith("<w:tab")) out.append('\t')
            else if (v.startsWith("<w:br")) out.append('\n')
            else out.append(unescapeXml(m.groupValues[1]))
            if (out.length > 600_000) break
        }
        return out.toString().replace(Regex("\n{3,}"), "\n\n").trim().ifBlank { "（文档没有可提取的文字）" }
    }

    /** Extracts strings from an .xlsx workbook (sharedStrings + inline values are not always present). */
    private fun sheetText(bytes: ByteArray): String {
        val shared = zipEntry(bytes, "xl/sharedStrings.xml")
        val out = StringBuilder()
        if (shared != null) {
            val re = Regex("""<t(?:\s[^>]*)?>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
            var n = 0
            for (m in re.findAll(shared)) {
                out.append(unescapeXml(m.groupValues[1])).append('\n')
                if (++n > 20_000) break
            }
        }
        if (out.isBlank()) out.append("（工作簿没有可预览的文本，可直接下载后用表格应用打开）")
        return out.toString().trim()
    }

    private fun unescapeXml(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
        .replace("&#39;", "'").replace("&amp;", "&")
        .replace(Regex("""&#x([0-9a-fA-F]+);""")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value }
        .replace(Regex("""&#([0-9]+);""")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value }
}
