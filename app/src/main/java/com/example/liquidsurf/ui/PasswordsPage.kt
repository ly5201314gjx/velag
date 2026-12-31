package com.example.liquidsurf.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.data.FormVault
import com.example.liquidsurf.data.LocalStore
import com.example.liquidsurf.data.PasswordStore
import com.example.liquidsurf.data.SavedForm
import com.example.liquidsurf.data.SavedLogin
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.web.WebHostBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun say(context: Context, message: String) = localToast(context, message, android.widget.Toast.LENGTH_LONG).show()

internal fun copy(context: Context, label: String, text: String, secret: Boolean) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    // Keeps the text out of the clipboard preview the system shows.
    if (secret && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    manager.setPrimaryClip(clip)
}

/** Asks for the fingerprint or screen lock before something secret is shown (used by private-tab locks). */
internal fun unlocked(title: String? = null, then: () -> Unit) {
    val ask = WebHostBridge.authenticate
    WebHostBridge.authTitle = title
    if (ask == null) then() else ask { ok -> if (ok) then() }
    WebHostBridge.authTitle = null
}

/**
 * Picks a CSV exported by another browser's password manager and saves what is in it.
 * Not tied to the screen, so leaving Settings doesn't abandon an import.
 */
@Composable
internal fun rememberPasswordImport(): () -> Unit {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            say(context, "正在导入…")
            MainScope().launch {
                val text = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull() }
                if (text == null) { say(context, "无法读取该文件"); return@launch }
                val done = PasswordStore.importCsv(context, text)
                val lang = Languages.effective(context.getSharedPreferences("liquidsurf", Context.MODE_PRIVATE).getInt("appLanguage", 5))
                android.widget.Toast.makeText(
                    context,
                    if (done.count == 0) I18n.tr("No passwords found in that file", lang) else I18n.trf("{n} passwords imported. Delete the CSV file now: it is not encrypted.", lang, done.count),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    return { picker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/vnd.ms-excel", "text/plain", "*/*")) }
}

private fun formSummary(f: SavedForm): String {
    val labels = f.fields.map { it.label.ifBlank { it.key } }.distinct()
    return labels.take(3).joinToString("、") + (if (labels.size > 3) " 等 ${labels.size} 项" else "")
}

/**
 * The password manager: saved sign-ins and every saved form-fill (addresses, identity details, survey answers…)
 * in one place. Opening it, viewing and copying need no extra password; private tabs never offer to save.
 */
@Composable
internal fun ColumnScope.PasswordsPage() {
    val c = AppTheme.colors
    val context = LocalContext.current
    PasswordStore.ensure(context)
    FormVault.ensure(context)
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<SavedLogin?>(null) }
    var openForm by remember { mutableStateOf<SavedForm?>(null) }
    var confirmExport by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val importCsv = rememberPasswordImport()
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) say(context, if (com.example.liquidsurf.data.writeText(context, uri, PasswordStore.exportCsv())) "密码已导出" else "导出失败")
    }

    val all = PasswordStore.logins
    val forms = FormVault.forms
    val q = query.trim()
    val shown = all.filter { q.isEmpty() || it.host.contains(q, true) || it.username.contains(q, true) || it.name.contains(q, true) }.sortedBy { it.host }
    val shownForms = forms.filter { f ->
        q.isEmpty() || f.host.contains(q, true) || f.title.contains(q, true) ||
            f.fields.any { it.label.contains(q, true) || it.value.contains(q, true) }
    }.sortedBy { it.host }

    if (all.isNotEmpty() || forms.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(c.fill).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("搜索已保存的密码和填写内容", style = AppTheme.type.body, color = c.tertiaryLabel)
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    textStyle = AppTheme.type.body.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                )
            }
        }
    }

    GroupLabel(if (all.isEmpty()) "Saved Passwords" else "Saved Passwords · ${all.size}")
    if (shown.isEmpty()) {
        Group {
            Text(
                if (all.isEmpty()) "尚未保存密码。在网站登录后，velag（浏览器） 会提示保存；也可以在下方导入文件。" else "No matches",
                style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(16.dp),
            )
        }
    } else {
        Group {
            shown.forEachIndexed { i, login ->
                if (i > 0) RowDivider()
                Row(
                    Modifier.fillMaxWidth().clickable { open = login }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SiteIcon("https://${login.host}/", Modifier.size(34.dp), corner = 9.dp, fetch = true)
                    Spacer(Modifier.size(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(login.host, style = AppTheme.type.callout, color = c.label, maxLines = 1)
                        Text(login.username.ifBlank { "No user name" }, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
                    }
                    PasswordStore.warning(login, all)?.let { Text(it, style = AppTheme.type.footnote, color = Color(0xFFFF9F0A)) }
                }
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    GroupLabel(if (forms.isEmpty()) "已保存的填写内容" else "已保存的填写内容 · ${forms.size}")
    if (shownForms.isEmpty()) {
        Group {
            Text(
                if (forms.isEmpty()) "在网页表单中填写内容后（例如身份信息、地址、问卷与回答），velag（浏览器） 会弹出保存提示；点“保存”后就会出现在这里，下次填写同类表单时会提示使用。"
                else "没有匹配的填写内容",
                style = AppTheme.type.subhead, color = c.secondaryLabel, modifier = Modifier.padding(16.dp),
            )
        }
    } else {
        Group {
            shownForms.forEachIndexed { i, form ->
                if (i > 0) RowDivider()
                Row(
                    Modifier.fillMaxWidth().clickable { openForm = form }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SiteIcon("https://${form.host}/", Modifier.size(34.dp), corner = 9.dp, fetch = true)
                    Spacer(Modifier.size(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(form.title.ifBlank { form.host }, style = AppTheme.type.callout, color = c.label, maxLines = 1)
                        Text(form.host + " · " + formSummary(form), style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 2)
                    }
                    Text(form.fields.size.toString() + " 项", style = AppTheme.type.footnote, color = c.tertiaryLabel)
                }
            }
        }
    }
    Note("保存在本机，由手机安全存储加密；打开、查看和复制都不需要额外密码。仅在私密标签页中不会提示保存。")

    GroupLabel("Import & Export")
    Group {
        ActionRow("Import Passwords (CSV)…", Icons.Rounded.FileDownload) { importCsv() }
        RowDivider()
        ActionRow("Export Passwords (CSV)…", Icons.Rounded.FileUpload) { if (all.isNotEmpty()) confirmExport = true else say(context, "没有可导出的密码") }
    }
    Note("可导入其他浏览器或密码管理器导出的 CSV 密码文件。")
    GroupLabel("Tools")
    Group {
        ActionRow("Copy a Strong Password", Icons.Rounded.Key) { copy(context, "Password", PasswordStore.generate(), true); say(context, "已复制") }
    }
    if (all.isNotEmpty() || forms.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Group { ActionRow("删除全部已保存内容…", null, destructive = true) { confirmDeleteAll = true } }
    }

    open?.let { login ->
        var reveal by remember(login.id) { mutableStateOf(false) }
        AppDialog(
            onDismiss = { open = null }, title = login.host,
            content = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SiteIcon("https://${login.host}/", Modifier.size(30.dp), corner = 8.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(login.host, style = AppTheme.type.headline, color = c.label, maxLines = 1)
                }
                VaultInfoRow("账号", login.username)
                VaultInfoRow("密码", if (reveal) login.password else "", masked = !reveal)
                if (login.note.isNotBlank()) VaultInfoRow("备注", login.note)
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (login.username.isNotBlank()) DialogButton("复制账号", filled = false, tint = c.label, modifier = Modifier.weight(1f)) { copy(context, "User name", login.username, false); say(context, "已复制") }
                    DialogButton("复制密码", filled = true, tint = c.accent, modifier = Modifier.weight(1f)) { copy(context, "Password", login.password, true); say(context, "已复制") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton(if (reveal) "隐藏" else "显示", filled = false, tint = c.label, modifier = Modifier.weight(1f)) { reveal = !reveal }
                    DialogButton("删除", filled = true, tint = Color(0xFFFF453A), modifier = Modifier.weight(1f)) {
                        open = null
                        Confirm.ask("删除密码？", "将从本机移除该账号保存的密码，此操作无法撤销。", "删除") { PasswordStore.delete(context, login.id) }
                    }
                }
                DialogButton("关闭", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth()) { open = null }
            },
        )
    }

    openForm?.let { form ->
        AppDialog(
            onDismiss = { openForm = null }, title = form.title.ifBlank { "已保存的填写内容" },
            content = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SiteIcon("https://${form.host}/", Modifier.size(30.dp), corner = 8.dp)
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(form.host, style = AppTheme.type.headline, color = c.label, maxLines = 1)
                        Text(form.url, style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
                    }
                }
                form.fields.forEach { f -> VaultInfoRow(f.label.ifBlank { f.key }, f.value) }
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("复制全部", filled = false, tint = c.label, modifier = Modifier.weight(1f)) {
                        copy(context, "Form", form.fields.joinToString("\n") { (it.label.ifBlank { it.key }) + "：" + it.value }, false)
                        say(context, "已复制")
                    }
                    DialogButton("删除", filled = true, tint = Color(0xFFFF453A), modifier = Modifier.weight(1f)) {
                        openForm = null
                        Confirm.ask("删除已保存的填写内容？", "将从本机移除这份填写内容，此操作无法撤销。", "删除") { FormVault.delete(context, form.id) }
                    }
                }
                DialogButton("关闭", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth()) { openForm = null }
            },
        )
    }

    if (confirmExport) {
        AppDialog(
            onDismiss = { confirmExport = false }, title = "导出密码？",
            message = "导出的文件以明文保存所有密码，任何拿到文件的人都能读取。使用后请删除该文件。",
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.weight(1f)) { confirmExport = false }
                    DialogButton("导出", filled = true, tint = c.accent, modifier = Modifier.weight(1f)) { confirmExport = false; exportCsv.launch("liquidsurf-passwords.csv") }
                }
            },
        )
    }
    if (confirmDeleteAll) {
        AppDialog(
            onDismiss = { confirmDeleteAll = false }, title = "删除全部已保存内容？",
            message = "所有已保存的密码和填写内容都会从本机移除，此操作无法撤销。",
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.weight(1f)) { confirmDeleteAll = false }
                    DialogButton("删除", filled = true, tint = Color(0xFFFF453A), modifier = Modifier.weight(1f)) {
                        confirmDeleteAll = false; PasswordStore.deleteAll(context); FormVault.deleteAll(context); say(context, "已删除")
                    }
                }
            },
        )
    }
}
