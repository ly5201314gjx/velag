package com.example.liquidsurf.ui

import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.web.AiCheck
import com.example.liquidsurf.web.AiExtension
import com.example.liquidsurf.web.Extensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Which script's panels are open. The code panel and the AI dialog live in their own windows, so any page
 * (the Extensions list, a detail page, the site panel) can open them by id.
 */
object ScriptPanels {
    var codeId by mutableStateOf<String?>(null)
    var aiId by mutableStateOf<String?>(null)
}

/** The long-press menu for a script or extension: code, AI modify, enable, details, delete. */
@Composable
internal fun ScriptActionSheet(item: Extensions.Item, onDismiss: () -> Unit, onOpenDetail: () -> Unit, onChanged: () -> Unit) {
    val c = AppTheme.colors
    val kind = if (item.script) "用户脚本" else "扩展"
    val meta = listOf(kind, if (item.version.isNotBlank()) "v" + item.version else "", runsSummary(item)).filter { it.isNotBlank() }.joinToString(" · ")
    AppDialog(
        onDismiss = onDismiss,
        title = item.name,
        message = meta,
        actions = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.script) {
                    DialogButton("查看 / 编辑代码", filled = true, tint = c.accent, modifier = Modifier.fillMaxWidth(), height = 44.dp) {
                        onDismiss(); ScriptPanels.codeId = item.id
                    }
                    DialogButton("AI 修改 / 优化", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth(), height = 44.dp) {
                        onDismiss(); ScriptPanels.aiId = item.id
                    }
                }
                DialogButton(if (item.enabled) "停用" else "启用", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth(), height = 44.dp) {
                    onDismiss(); Extensions.setEnabled(item.id, !item.enabled); onChanged()
                }
                DialogButton("详情与设置", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth(), height = 44.dp) {
                    onDismiss(); onOpenDetail()
                }
                DialogButton("删除", filled = true, tint = Color(0xFFFF453A), modifier = Modifier.fillMaxWidth(), height = 44.dp) {
                    onDismiss()
                    Confirm.ask("删除“" + item.name + "”？", "脚本及其保存的数据会一并删除，无法恢复。", "删除") {
                        Extensions.remove(item.id); onChanged()
                    }
                }
                DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth(), height = 44.dp, onClick = onDismiss)
            }
        },
    )
}

/** A small round icon button used by the floating panels. */
@Composable
private fun PanelIcon(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).bounceClick(pressedScale = 0.86f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(20.dp)) }
}

/**
 * The expandable floating code panel: a rounded card over the dimmed screen that can grow to (almost) the whole
 * screen, with the script's full source in a monospace, scrollable view. It can also be edited and saved (checked
 * first, exactly like an install) and copied or shared.
 */
@Composable
internal fun ScriptCodeDialog(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val id = ScriptPanels.codeId ?: return
    val c = AppTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val script = Extensions.scripts.firstOrNull { it.id == id }
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var text by remember(id) { mutableStateOf(script?.source.orEmpty()) }
    var status by remember(id) { mutableStateOf("") }
    var busy by remember(id) { mutableStateOf(false) }
    val frac by animateFloatAsState(if (expanded) 0.97f else 0.56f, Motion.soft(), label = "codePanelHeight")
    val shape = RoundedCornerShape(26.dp)
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    fun toast(msg: String) = localToast(context, msg, Toast.LENGTH_SHORT).show()
    fun copy() {
        runCatching {
            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText(script?.meta?.name ?: "script", text))
        }
        toast("已复制脚本代码")
    }
    fun share() {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
            context.startActivity(Intent.createChooser(send, "分享脚本"))
        }
    }
    fun save() {
        if (busy) return
        val chk = AiExtension.testSource(text)
        if (!chk.ok) { status = "检查未通过：" + chk.problems.joinToString("；"); return }
        busy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { Extensions.installScript(text, script?.sourceUrl.orEmpty()).getOrThrow() } }
            res.onSuccess {
                status = "已保存并生效"
                editing = false
                toast("脚本已保存并生效")
                onChanged()
            }.onFailure { status = "保存失败：" + (it.message ?: "未知错误") }
            busy = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        ) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 10.dp).fillMaxWidth().fillMaxHeight(frac)
                    .clip(shape).background(if (c.isDark) c.elevated else c.background)
                    .border(0.75.dp, c.separator.copy(alpha = 0.45f), shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .imePadding().navigationBarsPadding(),
            ) {
                // Drag handle: tap toggles the expanded panel.
                Box(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)
                        .bounceClick(pressedScale = 0.98f) { expanded = !expanded },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(c.tertiaryLabel.copy(alpha = 0.55f)))
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(script?.meta?.name ?: "脚本代码", style = AppTheme.type.headline, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val lines = text.count { it == '\n' } + 1
                        Text(
                            (if (script?.meta?.version.isNullOrBlank()) "" else "v" + script?.meta?.version + " · ") + lines + " 行 · " + text.length + " 字符 · " + (if (editing) "编辑中" else "只读"),
                            style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1,
                        )
                    }
                    PanelIcon(if (expanded) "收起" else "展开", if (expanded) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, c.accent) { expanded = !expanded }
                    PanelIcon("关闭", Icons.Rounded.Close, c.secondaryLabel, onDismiss)
                }
                if (status.isNotBlank()) {
                    Text(
                        status, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
                        color = if (status.contains("失败") || status.contains("未通过")) Color(0xFFFF453A) else c.accent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    )
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (c.isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.04f))
                        .then(if (editing) Modifier else Modifier.verticalScroll(vScroll).horizontalScroll(hScroll))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    val codeStyle = AppTheme.type.caption.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, color = c.label)
                    if (editing) {
                        BasicTextField(
                            value = text, onValueChange = { text = it; status = "" }, modifier = Modifier.fillMaxSize(),
                            textStyle = codeStyle, cursorBrush = SolidColor(c.accent),
                            decorationBox = { inner -> inner() },
                        )
                    } else {
                        Text(text.ifEmpty { "// 没有可显示的代码" }, style = codeStyle, softWrap = false)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    PanelAction("复制", Icons.Rounded.ContentCopy, Modifier.weight(1f)) { copy() }
                    PanelAction("分享", Icons.Rounded.IosShare, Modifier.weight(1f)) { share() }
                    if (editing) {
                        PanelAction(if (busy) "保存中…" else "保存", Icons.Rounded.Save, Modifier.weight(1f), tint = c.accent, filled = true) { save() }
                        PanelAction("取消", Icons.Rounded.Close, Modifier.weight(1f)) { editing = false; text = script?.source.orEmpty(); status = "" }
                    } else {
                        PanelAction("编辑", Icons.Rounded.Edit, Modifier.weight(1f)) { editing = true; expanded = true; status = "" }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelAction(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier,
    tint: Color = AppTheme.colors.label, filled: Boolean = false, onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val shape = CircleShape
    Row(
        modifier.height(42.dp).clip(shape)
            .background(if (filled) c.accent else if (c.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
            .border(0.75.dp, if (filled) Color.Transparent else c.separator.copy(alpha = 0.4f), shape)
            .bounceClick(pressedScale = 0.93f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (filled) Color.White else tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = if (filled) Color.White else tint, maxLines = 1)
    }
}

/**
 * "AI 修改 / 优化": hold any script and ask the configured OpenAI-compatible model to change it. The reply is
 * extracted, checked, retried with the problems up to three rounds, and only then applied — the existing
 * script is updated in place (same id, so its switches and stored data stay).
 */
@Composable
internal fun ScriptAiDialog(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val id = ScriptPanels.aiId ?: return
    val c = AppTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val script = Extensions.scripts.firstOrNull { it.id == id }
    var instruction by remember(id) { mutableStateOf("") }
    var status by remember(id) { mutableStateOf("") }
    var check by remember(id) { mutableStateOf<AiCheck?>(null) }
    var busy by remember(id) { mutableStateOf(false) }
    var result by remember(id) { mutableStateOf("") }
    val configured = AiExtension.baseUrl.isNotBlank() && AiExtension.model.isNotBlank()

    fun toast(msg: String) = localToast(context, msg, Toast.LENGTH_SHORT).show()

    fun run() {
        if (busy || script == null) return
        if (!configured) { status = "请先在「AI 扩展工坊」填写接口地址并选择模型"; return }
        busy = true; check = null; result = ""
        val base = AiExtension.baseUrl; val key = AiExtension.apiKey; val model = AiExtension.model
        val sys = AiExtension.systemPrompt()
        scope.launch {
            try {
                var current = script.source
                var report = ""
                var ok = false
                for (attempt in 0 until 3) {
                    status = if (attempt == 0) "AI 正在修改脚本…" else "检查未通过，AI 正在自动修复（第 " + attempt + " 轮）…"
                    val messages = JSONArray()
                        .put(JSONObject().put("role", "system").put("content", sys))
                        .put(JSONObject().put("role", "user").put("content", AiExtension.userPrompt(instruction, current, report)))
                    val reply = withContext(Dispatchers.IO) { AiExtension.chat(base, key, model, messages) }.getOrThrow()
                    val extracted = AiExtension.extractScript(reply)
                    if (extracted.isNotBlank()) current = extracted
                    val chk = AiExtension.testSource(current)
                    check = chk
                    if (chk.ok) { ok = true; break }
                    report = (chk.problems + chk.warnings).joinToString("；").ifBlank { "脚本未通过检查" }
                }
                if (!ok) { status = "生成完成但检查未通过，请重试或补充要求"; return@launch }
                result = current
                status = "检查通过，正在应用并生效…"
                val res = withContext(Dispatchers.IO) { runCatching { Extensions.installScript(current, script.sourceUrl).getOrThrow() } }
                res.onSuccess { s ->
                    status = "已应用并生效：" + s.meta.name + " v" + s.meta.version
                    toast("脚本已修改并生效")
                    onChanged()
                }.onFailure { status = "应用失败：" + (it.message ?: "未知错误") }
            } catch (e: Exception) {
                status = "AI 请求失败：" + (e.message ?: "网络错误")
            } finally { busy = false }
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!busy) onDismiss() }
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                    .background(if (c.isDark) c.elevated else c.background)
                    .border(0.75.dp, c.separator.copy(alpha = 0.4f), RoundedCornerShape(26.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding().padding(18.dp),
            ) {
                Text("AI 修改 / 优化脚本", style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label)
                Spacer(Modifier.height(4.dp))
                Text(script?.meta?.name ?: "", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                if (!configured) {
                    Text(
                        "还没有配置 AI 接口。请先到设置 → 扩展 → AI 扩展工坊填写接口地址、密钥并选择模型，再长按脚本使用。",
                        style = AppTheme.type.footnote, color = c.secondaryLabel,
                    )
                } else {
                    Text(
                        "描述你想怎么改（例如：修复在深色模式下的显示问题、增加快捷键、优化性能）；留空则让 AI 做一次稳定性优化。",
                        style = AppTheme.type.caption, color = c.secondaryLabel,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (c.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        BasicTextField(
                            instruction, { instruction = it }, modifier = Modifier.fillMaxSize(),
                            textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                            decorationBox = { inner ->
                                if (instruction.isEmpty()) Text("输入修改要求…", style = AppTheme.type.callout, color = c.tertiaryLabel)
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "模型：" + AiExtension.model + " · " + AiExtension.baseUrl.removePrefix("https://").removePrefix("http://").substringBefore('/'),
                        style = AppTheme.type.caption2, color = c.tertiaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        status, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
                        color = if (status.contains("失败") || status.contains("未通过")) Color(0xFFFF453A) else c.accent,
                    )
                }
                check?.let { chk ->
                    Spacer(Modifier.height(4.dp))
                    chk.problems.forEach { Text("问题：" + it, style = AppTheme.type.caption, color = Color(0xFFFF453A)) }
                    chk.warnings.take(3).forEach { Text("提示：" + it, style = AppTheme.type.caption, color = Color(0xFFFF9F0A)) }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.weight(1f), height = 44.dp, enabled = !busy) { onDismiss() }
                    if (configured) {
                        DialogButton(if (busy) "处理中…" else "AI 修改并应用", filled = true, tint = c.accent, modifier = Modifier.weight(1.4f), height = 44.dp, enabled = !busy && script != null) { run() }
                    } else {
                        DialogButton("去配置", filled = true, tint = c.accent, modifier = Modifier.weight(1.4f), height = 44.dp) {
                            onDismiss()
                            ScriptPanels.codeId = null
                            ExtInstall.openPage?.invoke()
                        }
                    }
                }
            }
        }
    }
}
