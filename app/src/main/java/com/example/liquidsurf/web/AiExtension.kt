package com.example.liquidsurf.web

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Result of checking an AI-written (or hand-edited) userscript before it is applied. */
data class AiCheck(
    val ok: Boolean,
    val problems: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val name: String = "",
    val version: String = "",
    val matches: List<String> = emptyList(),
)

/**
 * AI 扩展工坊: an OpenAI-compatible client that writes, changes and repairs userscripts for this
 * browser. The base address is entered without `/v1` — it is appended automatically for `/models`
 * and `/chat/completions` — and the generated script is installed through [Extensions], so it runs
 * immediately on the next page load.
 */
object AiExtension {
    private const val PREFS = "sr_ai_ext"
    private const val KEY_BASE = "base"
    private const val KEY_API = "api_key"
    private const val KEY_MODEL = "model"

    private var prefs: SharedPreferences? = null

    var baseUrl by mutableStateOf(""); private set
    var apiKey by mutableStateOf(""); private set
    var model by mutableStateOf(""); private set
    var models by mutableStateOf<List<String>>(emptyList()); private set

    /** Test seam: replaces the real HTTP call with (url, method, headers, body) -> (status, response body). */
    internal var http: ((String, String, Map<String, String>, String?) -> Pair<Int, String>)? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        baseUrl = p.getString(KEY_BASE, "") ?: ""
        apiKey = p.getString(KEY_API, "") ?: ""
        model = p.getString(KEY_MODEL, "") ?: ""
    }

    fun saveConfig(context: Context, base: String, key: String, chosenModel: String) {
        init(context)
        baseUrl = base.trim(); apiKey = key.trim(); model = chosenModel.trim()
        prefs?.edit()?.putString(KEY_BASE, baseUrl)?.putString(KEY_API, apiKey)?.putString(KEY_MODEL, model)?.apply()
    }

    fun updateModels(list: List<String>) { models = list }
    fun chooseModel(name: String) { model = name.trim() }

    /**
     * Turns what people type into an OpenAI-compatible v1 base:
     * `https://api.example.com` → `https://api.example.com/v1`,
     * `https://api.example.com/v1/` → `https://api.example.com/v1`.
     * Empty stays empty.
     */
    fun normalizeBase(raw: String): String {
        var u = raw.trim().trimEnd('/')
        if (u.isEmpty()) return ""
        if (!u.endsWith("/v1", ignoreCase = true)) u += "/v1"
        return u
    }

    fun modelsUrl(base: String): String = normalizeBase(base) + "/models"
    fun chatUrl(base: String): String = normalizeBase(base) + "/chat/completions"

    /** System prompt shared by create, modify and repair. */
    fun systemPrompt(): String = """
你是 velag（浏览器）的扩展开发助手。请只输出一个可直接安装的完整用户脚本（UserScript），不要输出解释文字。
要求：
1. 用 ```javascript 代码块包住完整代码，第一行必须是 // ==UserScript==，最后一行是 // ==/UserScript==。
2. 元数据至少包含 @name、@namespace、@version、@description、@match（或 @include），按需声明 @grant、@run-at、@connect。
3. 代码运行在 Android WebView（Chromium）中，使用标准 JavaScript；不要使用 eval、new Function、外部 CDN 脚本或未声明的 chrome.* API。
4. 需要跨域请求时声明 @connect 并使用 GM_xmlhttpRequest；需要保存设置时声明 @grant GM_getValue / GM_setValue。
5. 界面文字使用简体中文；代码健壮，做好 try/catch，避免破坏页面原有功能，样式使用 !important 时注意作用范围。
6. 修改已有脚本时保留原来的 @name 和 @namespace，除非用户明确要求改名；版本号递增。
""".trimIndent()

    /** User prompt for a new script, a change to an existing script, or a repair round. */
    fun userPrompt(instruction: String, existing: String = "", report: String = ""): String = buildString {
        if (existing.isNotBlank()) {
            appendLine("请基于下面的现有用户脚本进行修改，保留原有功能并完成新的要求：")
            appendLine("```javascript")
            appendLine(existing.trim())
            appendLine("```")
        }
        if (report.isNotBlank()) {
            appendLine("上一次生成的脚本未通过检查，请修复下列问题并重新输出完整脚本：")
            appendLine(report)
        }
        appendLine("用户要求：")
        append(instruction.trim().ifBlank { if (existing.isNotBlank()) "优化这个脚本的稳定性与兼容性，修复潜在问题。" else "写一个实用的网页增强用户脚本。" })
    }

    /** Pulls the userscript out of a model reply (code fence, surrounding prose or bare code). */
    fun extractScript(reply: String): String {
        var text = reply.trim()
        val fence = Regex("```(?:javascript|js|user\\.js)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).findAll(text)
            .map { it.groupValues[1].trim() }
            .firstOrNull { it.contains("==UserScript==") }
        if (fence != null) text = fence
        val start = text.indexOf("// ==UserScript==")
        if (start > 0) text = text.substring(start)
        val endMarker = "// ==/UserScript=="
        val end = text.indexOf(endMarker)
        if (end >= 0) {
            val after = text.substring(end + endMarker.length)
            val nextLine = after.indexOf('\n')
            text = text.substring(0, end + endMarker.length) + if (nextLine >= 0) after.substring(nextLine) else ""
        }
        return text.trim()
    }

    /** Static pre-flight check; [installScript] still validates the metadata when applying. */
    fun testSource(source: String): AiCheck {
        val problems = ArrayList<String>()
        val warnings = ArrayList<String>()
        if (source.isBlank()) return AiCheck(false, listOf("脚本内容为空"))
        if (source.length > UserScripts.MAX_SCRIPT) problems += "脚本超过大小限制"
        val meta = UserScripts.parse(source)
        if (meta == null) {
            problems += "缺少有效的 // ==UserScript== 元数据块（至少需要 @name）"
            return AiCheck(false, problems, warnings)
        }
        val body = source.substringAfter("// ==/UserScript==", "").trim()
        if (body.isEmpty()) problems += "元数据块之后没有可执行代码"
        if (meta.version.isBlank()) warnings += "建议填写 @version，便于后续更新"
        if (meta.matches.isEmpty() && meta.includes.isEmpty()) warnings += "没有 @match/@include，脚本会在所有网站运行"
        if (meta.unsupportedGrants.isNotEmpty()) warnings += "部分 @grant 不受支持：" + meta.unsupportedGrants.joinToString(", ")
        if (Regex("""\beval\s*\(|new\s+Function\s*\(""").containsMatchIn(body)) warnings += "包含 eval/new Function，可能被严格页面拦截"
        if (Regex("""\bchrome\.(tabs|bookmarks|history|alarms|webRequest)\b""").containsMatchIn(body)) warnings += "使用了此浏览器不支持的 chrome.* 接口，运行时会无效"
        // Rough bracket balance outside strings is noisy; only flag a gross mismatch.
        val opens = body.count { it == '{' }; val closes = body.count { it == '}' }
        if (kotlin.math.abs(opens - closes) > 2) warnings += "花括号数量似乎不平衡，请检查代码完整性"
        return AiCheck(problems.isEmpty(), problems, warnings, meta.name, meta.version, meta.matches + meta.includes)
    }

    /** Fetches the model ids from `{base}/v1/models`; accepts both `{data:[{id}]}` and `{models:[...]}`. */
    fun fetchModels(base: String, key: String): Result<List<String>> = runCatching {
        val url = modelsUrl(base)
        require(normalizeBase(base).isNotEmpty()) { "请先填写接口地址" }
        val headers = LinkedHashMap<String, String>()
        headers["Accept"] = "application/json"
        if (key.isNotBlank()) headers["Authorization"] = "Bearer ${key.trim()}"
        val (code, text) = request(url, "GET", headers, null)
        if (code !in 200..299) error("接口返回 $code：" + apiError(text))
        val json = JSONObject(text)
        val out = LinkedHashSet<String>()
        json.optJSONArray("data")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(out::add)
        }
        json.optJSONArray("models")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i)
                (o?.optString("id") ?: o?.optString("name") ?: arr.optString(i)).takeIf { it.isNotBlank() }?.let(out::add)
            }
        }
        if (out.isEmpty()) error("接口没有返回可用模型")
        out.toList().sorted()
    }

    /** One chat completion turn. The caller builds the messages; this only speaks the OpenAI wire format. */
    fun chat(base: String, key: String, chosenModel: String, messages: JSONArray, temperature: Double = 0.2): Result<String> = runCatching {
        require(normalizeBase(base).isNotEmpty()) { "请先填写接口地址" }
        require(chosenModel.isNotBlank()) { "请先选择或填写模型" }
        val body = JSONObject().put("model", chosenModel.trim()).put("temperature", temperature).put("messages", messages).toString()
        val headers = LinkedHashMap<String, String>()
        headers["Content-Type"] = "application/json; charset=utf-8"
        headers["Accept"] = "application/json"
        if (key.isNotBlank()) headers["Authorization"] = "Bearer ${key.trim()}"
        val (code, text) = request(chatUrl(base), "POST", headers, body)
        if (code !in 200..299) error("接口返回 $code：" + apiError(text))
        val json = JSONObject(text)
        val choice = json.optJSONArray("choices")?.optJSONObject(0) ?: error("接口没有返回 choices")
        val msg = choice.optJSONObject("message")
        val content = msg?.opt("content")?.let { v ->
            when (v) {
                is String -> v
                is JSONArray -> (0 until v.length()).joinToString("") { i -> v.optJSONObject(i)?.optString("text").orEmpty() }
                else -> v.toString()
            }
        } ?: choice.optString("text")
        if (content.isBlank()) error("模型返回了空内容")
        content
    }

    /** Performs the HTTP call, or the [http] test seam when installed. */
    private fun request(url: String, method: String, headers: Map<String, String>, body: String?): Pair<Int, String> {
        http?.let { return it(url, method, headers, body) }
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 20_000; readTimeout = 180_000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) { doOutput = true; outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) } }
        }
        return try {
            val code = c.responseCode
            val text = (if (code >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            code to text
        } finally { c.disconnect() }
    }

    private fun apiError(text: String): String {
        val t = text.trim().ifBlank { "无详细信息" }
        return runCatching {
            val j = JSONObject(t)
            j.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: j.optString("message").takeIf { it.isNotBlank() }
                ?: j.optString("detail").takeIf { it.isNotBlank() }
                ?: t
        }.getOrDefault(t).take(400)
    }

    /** Installs or updates [source] as a user script, making it live for pages loaded afterwards. */
    fun applySource(source: String): Result<UserScript> =
        Extensions.installScript(source, "ai://sr-extension").onSuccess { Extensions.refresh() }
}
