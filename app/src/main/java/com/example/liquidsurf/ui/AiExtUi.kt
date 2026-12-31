package com.example.liquidsurf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.web.AiCheck
import com.example.liquidsurf.web.AiExtension
import com.example.liquidsurf.web.Extensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
private fun AiField(
    label: String, value: String, placeholder: String, onChange: (String) -> Unit,
    password: Boolean = false, multiline: Boolean = false, mono: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text, imeAction: ImeAction = ImeAction.Next, onDone: () -> Unit = {},
) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
        Text(label, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel, modifier = Modifier.padding(bottom = 5.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(if (c.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f))
                .then(if (multiline) Modifier.heightIn(min = 88.dp, max = 220.dp) else Modifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = value, onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().then(if (multiline) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                singleLine = !multiline,
                textStyle = AppTheme.type.callout.copy(color = c.label, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default),
                cursorBrush = SolidColor(c.accent),
                visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType, imeAction = if (multiline) ImeAction.Default else imeAction),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                decorationBox = { inner ->
                    if (value.isEmpty()) Text(placeholder, style = AppTheme.type.callout, color = c.tertiaryLabel, maxLines = if (multiline) 2 else 1, overflow = TextOverflow.Ellipsis)
                    inner()
                },
            )
        }
    }
}

@Composable
private fun ChoiceChip(label: String, on: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Text(
        label, style = AppTheme.type.caption.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
        color = if (on) c.accent else c.label, maxLines = 1,
        modifier = Modifier.clip(CircleShape)
            .background(if (on) c.accent.copy(alpha = 0.16f) else if (c.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

private fun checkSummary(chk: AiCheck): String = buildString {
    append(if (chk.ok) "检查通过" else "检查未通过")
    if (chk.name.isNotBlank()) append(" · ").append(chk.name)
    if (chk.version.isNotBlank()) append(" v").append(chk.version)
    if (chk.matches.isNotEmpty()) append(" · 匹配 ").append(chk.matches.take(3).joinToString(", "))
}

/**
 * AI 扩展工坊 UI: an OpenAI-compatible endpoint/key/model, a prompt box, optional editing of an
 * installed script, and one-click generate → check → auto-repair → apply → reload. The model list
 * is fetched from `{base}/v1/models`; `/v1` never has to be typed.
 */
@Composable
internal fun AiExtensionSection(onReload: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf(AiExtension.baseUrl) }
    var key by remember { mutableStateOf(AiExtension.apiKey) }
    var chosen by remember { mutableStateOf(AiExtension.model) }
    var prompt by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var source by remember { mutableStateOf("") }
    var check by remember { mutableStateOf<AiCheck?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val models = AiExtension.models
    val scripts = Extensions.scripts
    val editScript = scripts.firstOrNull { it.id == editId }

    fun persist() = AiExtension.saveConfig(context, base, key, chosen)
    fun toast(msg: String) = localToast(context, msg, android.widget.Toast.LENGTH_SHORT).show()

    fun fetchModels() {
        if (busy) return
        if (base.isBlank()) { status = "请先填写接口地址"; return }
        persist(); busy = true; status = "正在获取模型列表…"
        scope.launch {
            val res = withContext(Dispatchers.IO) { AiExtension.fetchModels(base, key) }
            res.onSuccess { list ->
                AiExtension.updateModels(list)
                status = "已获取 " + list.size + " 个模型，点一下即可选用"
                if (chosen.isBlank() && list.isNotEmpty()) { chosen = list.first(); persist() }
            }.onFailure { status = "获取模型失败：" + (it.message ?: "网络错误") }
            busy = false
        }
    }

    fun applyCurrent(notify: Boolean) {
        val chk = AiExtension.testSource(source)
        check = chk
        if (!chk.ok) {
            status = "检查未通过：" + chk.problems.joinToString("；")
            return
        }
        if (busy) return
        persist(); busy = true; status = "正在应用并生效…"
        scope.launch {
            val res = withContext(Dispatchers.IO) { AiExtension.applySource(source) }
            res.onSuccess { s ->
                status = "已应用并生效：" + s.meta.name + " v" + s.meta.version + "，当前页面已刷新"
                if (notify) toast("扩展已应用并生效")
                onReload()
            }.onFailure { status = "应用失败：" + (it.message ?: "未知错误") }
            busy = false
        }
    }

    fun runAi(instruction: String, existingSource: String, autoApply: Boolean) {
        if (busy) return
        if (base.isBlank() || chosen.isBlank()) { status = "请先填写接口地址并选择模型"; return }
        if (instruction.isBlank() && existingSource.isBlank()) { status = "请先描述想要的功能"; return }
        persist(); busy = true
        val sys = AiExtension.systemPrompt()
        scope.launch {
            var current = existingSource
            var report = ""
            try {
                var ok = false
                for (attempt in 0 until 3) {
                    status = if (attempt == 0) "AI 正在编写扩展…" else "检查未通过，AI 正在自动修复（第 " + attempt + " 轮）…"
                    val messages = JSONArray()
                        .put(JSONObject().put("role", "system").put("content", sys))
                        .put(JSONObject().put("role", "user").put("content", AiExtension.userPrompt(instruction, current, report)))
                    val reply = withContext(Dispatchers.IO) { AiExtension.chat(base, key, chosen, messages) }.getOrThrow()
                    val extracted = AiExtension.extractScript(reply)
                    if (extracted.isNotBlank()) source = extracted
                    val chk = AiExtension.testSource(source)
                    check = chk
                    if (chk.ok) { ok = true; break }
                    report = (chk.problems + chk.warnings).joinToString("；").ifBlank { "脚本未通过检查" }
                    current = source
                }
                if (!ok) {
                    status = "生成完成但检查未通过，请查看下方问题后点“修复并应用”"
                    return@launch
                }
                if (autoApply) {
                    status = "检查通过，正在应用并生效…"
                    val res = withContext(Dispatchers.IO) { AiExtension.applySource(source) }
                    res.onSuccess { s ->
                        status = "已应用并生效：" + s.meta.name + " v" + s.meta.version + "，当前页面已刷新"
                        toast("扩展已应用并生效")
                        onReload()
                    }.onFailure { status = "应用失败：" + (it.message ?: "未知错误") }
                } else {
                    status = "已生成预览并通过检查，可手动修改后点击“应用当前代码”"
                }
            } catch (e: Exception) {
                status = "AI 请求失败：" + (e.message ?: "网络错误")
            } finally { busy = false }
        }
    }

    GroupLabel("AI 扩展工坊")
    Note("填写兼容 OpenAI 协议的接口地址（不用输入 /v1，会自动补全）、密钥并获取模型；让模型直接编写、修改或修复用户脚本，一键应用后实时生效并刷新当前页面。密钥只保存在本机。")
    Group {
        AiField("接口地址", base, "例如 https://api.openai.com 或 https://api.deepseek.com", { base = it; check = null },
            keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next) { persist() }
        RowDivider()
        AiField("接口密钥", key, "sk-…", { key = it }, password = true, imeAction = ImeAction.Next) { persist() }
        RowDivider()
        AiField("模型", chosen, "先获取模型，或手动填写模型名", { chosen = it; AiExtension.chooseModel(it) }, imeAction = ImeAction.Done) { persist() }
        RowDivider()
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            DialogButton(if (busy) "处理中…" else "获取模型", filled = false, tint = c.accent, modifier = Modifier.weight(1f), enabled = !busy) { fetchModels() }
            Text("自动补全 /v1", style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
        }
    }
    if (models.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            models.take(80).forEach { m -> ChoiceChip(m, chosen == m) { chosen = m; AiExtension.chooseModel(m); persist(); check = null } }
        }
    }

    GroupLabel("编写或修改扩展")
    Group {
        if (scripts.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChoiceChip("新建扩展", editId == null) { editId = null; source = ""; check = null; status = "" }
                scripts.forEach { s ->
                    ChoiceChip(s.meta.name, editId == s.id) {
                        editId = s.id; source = s.source; check = AiExtension.testSource(s.source); status = "已载入现有扩展，可直接描述修改要求"
                    }
                }
            }
            RowDivider()
        }
        AiField(
            if (editScript != null) "修改要求" else "功能描述",
            prompt,
            if (editScript != null) "例如：保留原有功能，增加深色模式适配并修复按钮错位" else "例如：在百度搜索结果页隐藏推广广告，并增加一键复制结果标题的按钮",
            { prompt = it }, multiline = true,
        )
        RowDivider()
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DialogButton(if (busy) "处理中…" else "AI 生成并应用", filled = true, tint = c.accent, modifier = Modifier.weight(1f), enabled = !busy) {
                runAi(prompt, editScript?.source.orEmpty(), autoApply = true)
            }
            DialogButton("仅生成预览", filled = false, tint = c.label, modifier = Modifier.weight(1f), enabled = !busy) {
                runAi(prompt, editScript?.source.orEmpty(), autoApply = false)
            }
        }
    }

    if (status.isNotBlank()) {
        Text(status, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium), color = if (status.contains("失败") || status.contains("未通过")) Color(0xFFFF453A) else c.accent,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    }

    check?.let { chk ->
        Group {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(checkSummary(chk), style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = if (chk.ok) Color(0xFF30D158) else Color(0xFFFF453A))
                chk.problems.forEach { Text("问题：" + it, style = AppTheme.type.caption, color = Color(0xFFFF453A)) }
                chk.warnings.forEach { Text("提示：" + it, style = AppTheme.type.caption, color = Color(0xFFFF9F0A)) }
            }
        }
    }

    GroupLabel("脚本代码")
    Group {
        AiField("可直接手动修改，保存前会自动检查", source, "AI 生成的用户脚本会出现在这里，也可以自己粘贴或编辑", { source = it; check = null }, multiline = true, mono = true)
        RowDivider()
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DialogButton("测试代码", filled = false, tint = c.label, modifier = Modifier.weight(1f), enabled = !busy && source.isNotBlank()) {
                check = AiExtension.testSource(source)
                status = if (check?.ok == true) "测试通过，可以应用" else "测试未通过，请查看下方问题"
            }
            DialogButton("应用当前代码", filled = true, tint = c.accent, modifier = Modifier.weight(1f), enabled = !busy && source.isNotBlank()) { applyCurrent(notify = true) }
        }
        RowDivider()
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DialogButton("让 AI 修复并应用", filled = false, tint = c.accent, modifier = Modifier.weight(1f), enabled = !busy && source.isNotBlank()) {
                val chk = AiExtension.testSource(source)
                check = chk
                val report = (chk.problems + chk.warnings).joinToString("；").ifBlank { "请优化代码结构、兼容性与稳定性，确保可直接运行" }
                val instruction = prompt.ifBlank { "修复这个扩展脚本，保留原有功能并确保在 velag（浏览器）中稳定运行。" }
                // Reuse the repair path: existing source + report, auto-apply when the repaired script passes.
                if (busy) return@DialogButton
                if (base.isBlank() || chosen.isBlank()) { status = "请先填写接口地址并选择模型"; return@DialogButton }
                persist(); busy = true; status = "AI 正在修复脚本…"
                scope.launch {
                    try {
                        val messages = JSONArray()
                            .put(JSONObject().put("role", "system").put("content", AiExtension.systemPrompt()))
                            .put(JSONObject().put("role", "user").put("content", AiExtension.userPrompt(instruction, source, report)))
                        val reply = withContext(Dispatchers.IO) { AiExtension.chat(base, key, chosen, messages) }.getOrThrow()
                        val extracted = AiExtension.extractScript(reply)
                        if (extracted.isNotBlank()) source = extracted
                        val chk2 = AiExtension.testSource(source)
                        check = chk2
                        if (!chk2.ok) {
                            status = "修复后仍未通过检查：" + chk2.problems.joinToString("；")
                        } else {
                            status = "修复通过检查，正在应用并生效…"
                            val res = withContext(Dispatchers.IO) { AiExtension.applySource(source) }
                            res.onSuccess { s ->
                                status = "已修复并应用：" + s.meta.name + " v" + s.meta.version + "，当前页面已刷新"
                                toast("扩展已修复并生效"); onReload()
                            }.onFailure { status = "应用失败：" + (it.message ?: "未知错误") }
                        }
                    } catch (e: Exception) { status = "AI 请求失败：" + (e.message ?: "网络错误") }
                    finally { busy = false }
                }
            }
            DialogButton("清空", filled = false, tint = c.label, modifier = Modifier.width(92.dp), enabled = !busy) {
                source = ""; check = null; status = ""; editId = null
            }
        }
    }
}
