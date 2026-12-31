package com.example.liquidsurf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.ui.glass.GlassBackdrop
import com.example.liquidsurf.ui.glass.liquidGlass
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.web.BuiltinPlugins
import com.example.liquidsurf.web.ChromeExtensions
import com.example.liquidsurf.web.Extensions
import com.example.liquidsurf.web.ScriptMeta
import com.example.liquidsurf.web.UserScripts
import com.example.liquidsurf.web.WebStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Something waiting for "Install": a user script or a Chrome extension, as checked. */
sealed class PendingInstall {
    data class Script(val source: String, val url: String, val meta: ScriptMeta) : PendingInstall()
    data class Chrome(val manifest: JSONObject, val files: Map<String, ByteArray>, val url: String, val name: String, val version: String,
                      val works: List<String>, val broken: List<String>, val refuse: Boolean) : PendingInstall()
}

/** Installing: what is being asked about, and loading it from an address, a file or a download. */
object ExtInstall {
    var pending by mutableStateOf<PendingInstall?>(null)
    var busy by mutableStateOf(false)
    /** Opens the Extensions page (from the site panel or the menu); set by the screen. */
    var openPage: (() -> Unit)? = null

    /** An address: a user script (.user.js), a Chrome Web Store page, or a .crx / .zip. Fetched off the main thread. */
    suspend fun fromAddress(context: android.content.Context, url: String) {
        busy = true
        try {
            val storeId = WebStore.idOf(url)
            val pkgUrl = storeId?.let { WebStore.packageUrl(it) } ?: url.takeIf { u -> u.substringBefore('?').lowercase().let { it.endsWith(".crx") || it.endsWith(".zip") } }
            if (pkgUrl != null) {
                val bytes = withContext(Dispatchers.IO) { Extensions.fetchBytes(pkgUrl) }
                if (bytes == null) { toast(context, "Couldn't download the extension"); return }
                fromBytes(context, bytes, url)
                return
            }
            if (!url.startsWith("https://") && !url.startsWith("http://")) { toast(context, "Not a user script"); return }
            val text = withContext(Dispatchers.IO) { Extensions.fetchText(url) }
            val meta = text?.let { UserScripts.parse(it) }
            if (text == null || meta == null) { toast(context, "Not a user script"); return }
            pending = PendingInstall.Script(text, url, meta)
        } finally { busy = false }
    }

    /** A package's bytes (.crx / .zip): checked before anything is asked. */
    fun fromBytes(context: android.content.Context, bytes: ByteArray, source: String) {
        val got = Extensions.inspect(bytes)
        if (got == null) { toast(context, "Not a Chrome extension LiquidSurf can read"); return }
        val (manifest, files) = got
        val a = ChromeExtensions.assess(manifest)
        val msgs = ChromeExtensions.messages(files["_locales/${manifest.optString("default_locale")}/messages.json"]?.let { String(it) })
        pending = PendingInstall.Chrome(manifest, files, source, ChromeExtensions.localized(manifest.optString("name"), msgs).take(120),
            manifest.optString("version").take(40), a.works, a.broken, a.refuse)
    }

    private fun toast(context: android.content.Context, text: String) =
        localToast(context, text, android.widget.Toast.LENGTH_SHORT).show()
}

/** The letter badge of an extension (its first letter on a colour from its id). */
@Composable
private fun ExtBadge(name: String, id: String, size: androidx.compose.ui.unit.Dp = 34.dp) {
    val palette = listOf(0xFF5E5CE6, 0xFFFF9F0A, 0xFF30D158, 0xFF0A84FF, 0xFFFF375F, 0xFFBF5AF2, 0xFF64D2FF)
    val col = Color(palette[(id.hashCode() and 0x7fffffff) % palette.size])
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(col), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase().ifBlank { "?" }, style = AppTheme.type.headline, color = Color.White)
    }
}

@Composable
private fun KindChip(script: Boolean) {
    val c = AppTheme.colors
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.fill).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(if (script) "Script" else "Extension", style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel)
    }
}

/** Where it runs, in a few words: "runs on all sites", "youtube.com", "some parts don't work". */
@Composable
internal fun runsSummary(i: Extensions.Item): String {
    val lang = LocalLang.current
    if (i.broken.isNotEmpty()) return I18n.tr("some parts don't work", lang)
    val hosts = i.runs.map { r -> r.substringAfter("://").substringBefore('/').removePrefix("*.").removePrefix("www.") }.distinct()
    return if (hosts.any { it == "*" || it.isEmpty() || it == "<all_urls>" } || i.runs.any { it == "<all_urls>" || it == "*" }) I18n.tr("runs on all sites", lang)
    else hosts.take(2).joinToString(", ") + if (hosts.size > 2) " +${hosts.size - 2}" else ""
}

/** Which extension the detail page shows. */
object ExtNav { var selected by mutableStateOf<String?>(null) }

/** Settings → Extensions: the list with switches, adding by address or file, and where to find scripts. */
@Composable
internal fun ColumnScope.ExtensionsPage(onOpenPage: (String) -> Unit, onOpenUrl: (String) -> Unit, privateNow: Boolean = false, onReload: () -> Unit = {}) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = Extensions.items()
    // The script whose long-press menu is open.
    var actionId by remember { mutableStateOf<String?>(null) }
    // The "install from address" box under the header card.
    var addOpen by remember { mutableStateOf(false) }
    // A small summary card at the top: how many scripts / extensions are installed and on.
    val onCount = items.count { it.enabled }
    val scriptsCount = items.count { it.script }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c.accent.copy(alpha = 0.20f), Color(0xFF6A5CFF).copy(alpha = 0.14f))))
                .border(0.75.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoStories, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("脚本管理器", style = AppTheme.type.callout.copy(fontWeight = FontWeight.Bold), color = c.label)
                Text(
                    "已安装 " + items.size + " 个（脚本 " + scriptsCount + " · 扩展 " + (items.size - scriptsCount) + "）· 已启用 " + onCount,
                    style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            // Quick install: opens the address box further down.
            Text(
                "安装脚本", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Color.White,
                modifier = Modifier.clip(CircleShape).background(c.accent).bounceClick(pressedScale = 0.9f) { addOpen = !addOpen }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
    if (addOpen) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        var url by remember { mutableStateOf("") }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (c.isDark) Color.White.copy(0.07f) else Color.Black.copy(0.05f))
                .padding(horizontal = 12.dp, vertical = 11.dp),
        ) {
            BasicTextField(url, { url = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                decorationBox = { inner -> if (url.isEmpty()) Text(SAMPLE_SCRIPT, style = AppTheme.type.callout, color = c.tertiaryLabel, maxLines = 1); inner() })
        }
        Spacer(Modifier.height(8.dp))
        val ok = url.startsWith("https://") || url.startsWith("http://")
        Box(
            Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(if (ok && !ExtInstall.busy) c.accent else c.fill)
                .clickable(enabled = ok && !ExtInstall.busy) { scope.launch { ExtInstall.fromAddress(context, url); addOpen = false } },
            contentAlignment = Alignment.Center,
        ) { Text(if (ExtInstall.busy) "Loading…" else "Continue", style = AppTheme.type.headline, color = if (ok) Color.White else c.tertiaryLabel) }
        Spacer(Modifier.height(6.dp))
    }
    GroupLabel("内置插件")
    Group {
        BuiltinPlugins.all.forEachIndexed { n, p ->
            if (n > 0) RowDivider()
            val on = BuiltinPlugins.enabled(p.id)
            val icon = when (p.id) {
                BuiltinPlugins.ADBLOCK_PLUS -> Icons.Rounded.Block
                BuiltinPlugins.SNIFFER_PRO -> Icons.Rounded.VideoLibrary
                BuiltinPlugins.SEARCH_CLEAN -> Icons.Rounded.Search
                BuiltinPlugins.MOBILE_CLEAN -> Icons.Rounded.PhoneAndroid
                BuiltinPlugins.VIDEO_ENHANCE -> Icons.Rounded.PlayCircle
                else -> Icons.Rounded.AutoStories
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, null, tint = c.accent, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1)
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.accent.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text("内置 · v" + p.version, style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                        }
                    }
                    Text(p.description, style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = on,
                    onCheckedChange = { BuiltinPlugins.setEnabled(context, p.id, it); onReload() },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = c.accent, checkedThumbColor = Color.White, checkedBorderColor = c.accent,
                        uncheckedThumbColor = Color.White, uncheckedTrackColor = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f),
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }
        }
    }
    Text(
        "内置插件随应用提供，无需下载；切换后刷新页面生效。",
        style = AppTheme.type.caption, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
    GroupLabel("已安装脚本与扩展")
    Text(
        "长按任意脚本或扩展可查看 / 编辑全部代码、让 AI 修改优化，或删除；点按右侧开关即时启用或停用。",
        style = AppTheme.type.caption, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
    )
    Spacer(Modifier.height(6.dp))
    Group {
        if (items.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(c.accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AutoStories, null, tint = c.accent, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text("还没有安装脚本", style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label)
                Spacer(Modifier.height(3.dp))
                Text("从地址或文件安装，或在下方 AI 扩展工坊里让 AI 直接写一个。", style = AppTheme.type.caption, color = c.secondaryLabel,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        items.forEachIndexed { n, i ->
            if (n > 0) RowDivider()
            Row(
                Modifier.fillMaxWidth().bounceClick(pressedScale = 0.985f, onLongClick = { actionId = i.id }) { ExtNav.selected = i.id; onOpenPage("extension") }
                    .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExtBadge(i.name, i.id)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(i.name, style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(6.dp)); KindChip(i.script)
                    }
                    Text(listOf(i.version, runsSummary(i)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Switch(i.enabled, { Extensions.setEnabled(i.id, it); onReload() }, colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = Color.White, checkedBorderColor = c.accent, uncheckedThumbColor = Color.White, uncheckedTrackColor = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f), uncheckedBorderColor = Color.Transparent))
            }
        }
    }
    actionId?.let { id -> items.firstOrNull { it.id == id }?.let { item ->
        ScriptActionSheet(item, onDismiss = { actionId = null }, onOpenDetail = { ExtNav.selected = item.id; onOpenPage("extension") }, onChanged = onReload)
    } }
    GroupLabel("添加")
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readNBytes(ChromeExtensions.MAX_PACKAGE + 1) } }.getOrNull()
            }
            if (bytes == null || bytes.size > ChromeExtensions.MAX_PACKAGE) localToast(context, "Not a Chrome extension LiquidSurf can read", android.widget.Toast.LENGTH_SHORT).show()
            else ExtInstall.fromBytes(context, bytes, "")
        }
    }
    Group {
        // The store asks Greasy Fork for listings: not from a private tab.
        if (!privateNow) { ExtNavRow("脚本与扩展商店") { onOpenPage("store") }; RowDivider() }
        ExtNavRow("从网址安装脚本…") { addOpen = true }
        RowDivider()
        ExtNavRow("从文件安装扩展…", trailing = CRX_ZIP) { pick.launch(arrayOf("application/x-chrome-extension", "application/zip", "application/octet-stream")) }
        RowDivider()
        ExtNavRow("在 Greasy Fork 上找脚本") { onOpenUrl(GREASY_FORK) }
    }
    AiExtensionSection(onReload = onReload)
    Note("支持 Tampermonkey / Violentmonkey 用户脚本的常用 GM 接口；私密标签页默认不运行，可在每个扩展里单独允许。脚本能读取并修改它运行的网站。Chrome 扩展只能部分工作：页面脚本和样式可以运行，工具栏按钮与后台部分不可用。")
}

@Composable
private fun ExtNavRow(label: String, trailing: String? = null, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = AppTheme.type.callout, color = c.label, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = AppTheme.type.subhead, color = c.secondaryLabel)
        androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

/** Settings → Extensions → one of them: where it runs, what it may do, private tabs, sites it is off on, updates, remove. */
@Composable
internal fun ColumnScope.ExtensionDetailPage(onBack: () -> Unit) {
    val c = AppTheme.colors
    val lang = LocalLang.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val i = ExtNav.selected?.let { Extensions.item(it) }
    if (i == null) { Text("Nothing installed yet.", style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(16.dp)); return }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ExtBadge(i.name, i.id, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(i.name, style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (i.version.isNotBlank()) { Text(i.version, style = AppTheme.type.caption, color = c.secondaryLabel); Spacer(Modifier.width(6.dp)) }
                KindChip(i.script)
            }
        }
    }
    if (i.description.isNotBlank()) Text(i.description, style = AppTheme.type.subhead, color = c.secondaryLabel,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    Group {
        ToggleRow("On", null, i.enabled) { Extensions.setEnabled(i.id, it) }
        RowDivider()
        ToggleRow("Allow in Private Tabs", "Off unless you turn it on", i.allowPrivate) { Extensions.setAllowPrivate(i.id, it) }
    }
    GroupLabel("Runs On")
    Group { InfoLines(i.runs.map { if (it == "*") I18n.tr("All sites", lang) else it }, i.notOn) }
    if (i.permissions.isNotEmpty() || i.connects.isNotEmpty() || i.requires.isNotEmpty()) {
        GroupLabel("Permissions")
        Group {
            InfoLines(i.permissions.map { grantLabel(it, lang) }.distinct(), emptyList())
            if (i.connects.isNotEmpty()) { RowDivider(); LabeledLines("Connects To", i.connects) }
            if (i.requires.isNotEmpty()) { RowDivider(); LabeledLines("Also Loads", i.requires) }
        }
    }
    if (i.unsupported.isNotEmpty() || i.broken.isNotEmpty()) {
        GroupLabel("Not Available Here")
        Group { InfoLines(i.unsupported + i.broken.map { I18n.tr(it, lang) }, emptyList(), color = Color(0xFFFF453A)) }
    }
    if (i.offSites.isNotEmpty()) {
        GroupLabel("Turned Off On")
        Group {
            i.offSites.sorted().forEachIndexed { n, site ->
                if (n > 0) RowDivider()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(site, style = AppTheme.type.callout, color = c.label, modifier = Modifier.weight(1f))
                    Text("Turn On", style = AppTheme.type.subhead, color = c.accent,
                        modifier = Modifier.clip(CircleShape).clickable { Extensions.setOffOn(i.id, site, false) }.padding(horizontal = 10.dp, vertical = 8.dp))
                }
            }
        }
    }
    Group {
        if (i.script) {
            ActionRow("查看 / 编辑代码", null) { ScriptPanels.codeId = i.id }
            RowDivider()
            ActionRow("AI 修改 / 优化", null) { ScriptPanels.aiId = i.id }
            RowDivider()
            var checking by remember { mutableStateOf(false) }
            ActionRow(if (checking) "Checking…" else "Check for Updates", null) {
                if (!checking) { checking = true; scope.launch {
                    val updated = withContext(Dispatchers.IO) { Extensions.checkNow(i.id) }
                    checking = false
                    localToast(context, if (updated) "Updated" else "Up to date", android.widget.Toast.LENGTH_SHORT).show()
                } }
            }
            RowDivider()
        }
        ActionRow("Remove", null, destructive = true) {
            Confirm.ask(I18n.fmt("Remove “{n}”?", lang, "n" to i.name), I18n.tr("Its saved data goes too.", lang), "Remove") {
                Extensions.remove(i.id); onBack()
            }
        }
    }
    if (i.sourceUrl.isNotBlank()) Note(I18n.fmt("From {u}", lang, "u" to i.sourceUrl))
}

/** A GM permission in plain words. */
internal fun grantLabel(g: String, lang: String): String = I18n.tr(when (g.removePrefix("GM_").removePrefix("GM.").lowercase()) {
    "getvalue", "setvalue", "deletevalue", "listvalues" -> "Its own storage"
    "addstyle" -> "Add styles"
    "info" -> "Its own details"
    "setclipboard" -> "Copy to the clipboard"
    "openintab" -> "Open tabs"
    "unsafewindow" -> "The page's own scripts"
    "xmlhttprequest" -> "Connect to other sites"
    else -> "Window controls"
}, lang)

@Composable
private fun InfoLines(lines: List<String>, notOn: List<String>, color: Color? = null) {
    val c = AppTheme.colors
    val lang = LocalLang.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        lines.take(30).forEach { Text(it, style = AppTheme.type.subhead, color = color ?: c.label) }
        if (notOn.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(I18n.tr("Not on:", lang) + " " + notOn.take(10).joinToString(" · "), style = AppTheme.type.caption, color = c.secondaryLabel)
        }
    }
}

@Composable
private fun LabeledLines(label: String, lines: List<String>) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel)
        lines.take(20).forEach { Text(it, style = AppTheme.type.subhead, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

/** The install confirmation for a script or extension, and the "can't be installed" card. */
@Composable
fun ExtInstallDialog(backdrop: GlassBackdrop) {
    val p = latestNonNull(ExtInstall.pending)
    val c = AppTheme.colors
    val lang = LocalLang.current
    val context = LocalContext.current
    PopScrim(ExtInstall.pending != null, onDismiss = { ExtInstall.pending = null }) {
        if (p == null) return@PopScrim
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 20.dp).fillMaxWidth()
                .popCard(backdrop, 28.dp, androidx.compose.ui.graphics.TransformOrigin.Center)
                .heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(18.dp),
        ) {
            when (p) {
                is PendingInstall.Script -> {
                    val m = p.meta
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ExtBadge(m.name, m.namespace + m.name, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(I18n.fmt("Install “{n}”?", lang, "n" to m.name), style = AppTheme.type.headline, color = c.label)
                            Text(listOfNotNull(I18n.tr("User script", lang), m.version.ifBlank { null },
                                m.author.ifBlank { null }?.let { I18n.fmt("by {a}", lang, "a" to it) }).joinToString(" · "),
                                style = AppTheme.type.caption, color = c.secondaryLabel)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Warning("Scripts can read and change everything on the sites they run on. Only install scripts you trust.", Color(0xFFFF9F0A))
                    if (m.description.isNotBlank()) Section("What It Does", listOf(m.description))
                    Section("Runs On", (m.matches + m.includes).ifEmpty { listOf(I18n.tr("All sites", lang)) },
                        (m.excludes + m.excludeMatches).takeIf { it.isNotEmpty() }?.let { I18n.tr("Not on:", lang) + " " + it.joinToString(" · ") })
                    val perms = m.supportedGrants.filter { it != "none" }.map { grantLabel(it, lang) }.distinct()
                    if (perms.isNotEmpty()) Section("Permissions", listOf(perms.joinToString(" · ")))
                    if (m.connects.isNotEmpty()) Section("Connects To", m.connects, I18n.tr("No cookies are sent.", lang))
                    if (m.requires.isNotEmpty()) Section("Also Loads (Pinned Now)", m.requires)
                    if (m.unsupportedGrants.isNotEmpty()) Section("Not Available Here", m.unsupportedGrants, color = Color(0xFFFF453A))
                    Buttons("Install") {
                        ExtInstall.pending = null
                        Thread {
                            val r = Extensions.installScript(p.source, p.url)
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                localToast(context, if (r.isSuccess) "Installed" else "Couldn't install it", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }.start()
                    }
                }
                is PendingInstall.Chrome -> {
                    if (p.refuse) {
                        Text(I18n.fmt("“{n}” can't be installed", lang, "n" to p.name.ifBlank { "?" }), style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label)
                        Spacer(Modifier.height(10.dp))
                        Warning("This extension needs features LiquidSurf can't offer.", Color(0xFFFF453A))
                        if (p.broken.isNotEmpty()) Section("What It Needs", p.broken.map { "✕ " + I18n.tr(it, lang) }, color = Color(0xFFFF453A))
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(46.dp).clip(CircleShape).background(c.fill).clickable { ExtInstall.pending = null }, contentAlignment = Alignment.Center) {
                            Text("OK", style = AppTheme.type.headline, color = c.label)
                        }
                    } else {
                        val limits = p.broken.isNotEmpty()
                        Text(I18n.fmt(if (limits) "Install “{n}” with limits?" else "Install “{n}”?", lang, "n" to p.name),
                            style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label)
                        Text(listOf(I18n.tr("Chrome extension", lang), p.version).filter { it.isNotBlank() }.joinToString(" · "),
                            style = AppTheme.type.caption, color = c.secondaryLabel)
                        Spacer(Modifier.height(10.dp))
                        if (limits) Warning("Some parts won't work in LiquidSurf.", Color(0xFFFF9F0A))
                        Warning("Extensions can read and change everything on the sites they run on.", Color(0xFFFF9F0A))
                        Section("Works", p.works.map { "✓ " + I18n.tr(it, lang) }, color = Color(0xFF30D158))
                        if (limits) Section("Won't Work", p.broken.map { "✕ " + I18n.tr(it, lang) }, color = Color(0xFFFF453A))
                        Buttons(if (limits) "Install Anyway" else "Install") {
                            ExtInstall.pending = null
                            val e = Extensions.installExtension(p.manifest, p.files, p.url)
                            localToast(context, if (e != null) "Installed" else "Couldn't install it", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Warning(text: String, color: Color) {
    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(text, style = AppTheme.type.subhead, color = color)
    }
}

@Composable
private fun Section(label: String, lines: List<String>, foot: String? = null, color: Color? = null) {
    val c = AppTheme.colors
    Spacer(Modifier.height(8.dp))
    Text(I18n.header(label, LocalLang.current), style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel)
    lines.take(25).forEach { Text(it, style = AppTheme.type.subhead, color = color ?: c.label, maxLines = 3, overflow = TextOverflow.Ellipsis) }
    if (foot != null) Text(foot, style = AppTheme.type.caption, color = c.secondaryLabel)
}

@Composable
private fun Buttons(confirm: String, onConfirm: () -> Unit) {
    val c = AppTheme.colors
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).height(46.dp).clip(CircleShape).background(c.fill).clickable { ExtInstall.pending = null }, contentAlignment = Alignment.Center) {
            Text("Cancel", style = AppTheme.type.headline, color = c.label)
        }
        Box(Modifier.weight(1f).height(46.dp).clip(CircleShape).background(c.accent).clickable(onClick = onConfirm), contentAlignment = Alignment.Center) {
            Text(confirm, style = AppTheme.type.headline, color = Color.White)
        }
    }
}

/** The site panel's section: the extensions that run here, each with its switch for this site only. */
@Composable
internal fun SiteExtensions(url: String, privateTab: Boolean, onManage: () -> Unit, onChange: () -> Unit = {}) {
    val c = AppTheme.colors
    val list = Extensions.matching(url)
    if (list.isEmpty()) return
    val site = Extensions.siteOf(url)
    Text("Extensions on This Site", style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel,
        modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 2.dp))
    list.forEach { i ->
        val runsHere = i.enabled && site !in i.offSites && (!privateTab || i.allowPrivate)
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            ExtBadge(i.name, i.id, 28.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(i.name, style = AppTheme.type.callout, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!i.enabled) Text("Off everywhere", style = AppTheme.type.caption, color = c.secondaryLabel)
                else if (privateTab && !i.allowPrivate) Text("Off in private tabs", style = AppTheme.type.caption, color = c.secondaryLabel)
                else if (runsHere) Text("Running on this site", style = AppTheme.type.caption, color = Color(0xFF34C759))
                else Text("Off on this site", style = AppTheme.type.caption, color = c.secondaryLabel)
            }
            Switch(runsHere, { on -> Extensions.setOffOn(i.id, site, !on); onChange() }, enabled = i.enabled && (!privateTab || i.allowPrivate),
                colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = Color.White, checkedBorderColor = c.accent, uncheckedThumbColor = Color.White, uncheckedTrackColor = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f), uncheckedBorderColor = Color.Transparent))
        }
    }
    Row(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onManage)
        .padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Manage Extensions", style = AppTheme.type.subhead, color = c.accent)
    }
}

private const val CRX_ZIP = ".crx, .zip"
private const val GREASY_FORK = "https://greasyfork.org/"
private const val SAMPLE_SCRIPT = "https://…/script.user.js"
