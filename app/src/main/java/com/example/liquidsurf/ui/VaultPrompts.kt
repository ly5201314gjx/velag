package com.example.liquidsurf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.data.SavedField
import com.example.liquidsurf.ui.glass.GlassBackdrop
import com.example.liquidsurf.ui.glass.liquidGlass
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.ui.theme.chromeGlass
import com.example.liquidsurf.web.FieldRect
import com.example.liquidsurf.web.FormFillOffer
import com.example.liquidsurf.web.FormOffer
import com.example.liquidsurf.web.PasswordOffer

/** A rounded "label: value" row used by the vault prompts and the password manager's detail dialogs. */
@Composable
internal fun VaultInfoRow(label: String, value: String, masked: Boolean = false) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (c.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.width(64.dp), maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Text(
            if (masked) "••••••••" else value.ifBlank { "—" },
            style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium), color = c.label,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Whether the compact vault prompt should sit at the top of the screen: when the focused sign-in field is in the
 * lower part of the page (so the card at the top stays clear of the username/password boxes). No focused field
 * (for example after the form was submitted): the card sits at the bottom, above the browser bar.
 */
internal fun vaultPromptAtTop(field: FieldRect?, webHeightPx: Int, density: Float): Boolean {
    if (field == null || webHeightPx <= 0 || density <= 0f) return false
    val screenCssHeight = webHeightPx / density
    val center = field.y + field.h / 2f
    return center > screenCssHeight * 0.5f
}

/** A compact one-line field preview inside the mini card. */
@Composable
private fun VaultMiniField(label: String, value: String, masked: Boolean = false) {
    val c = AppTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label.ifBlank { "字段" }, style = AppTheme.type.caption, color = c.secondaryLabel, modifier = Modifier.width(52.dp), maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Text(
            if (masked) "••••••••" else value.ifBlank { "—" },
            style = AppTheme.type.caption.copy(fontWeight = FontWeight.Medium), color = c.label,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
    }
}

/**
 * The mini liquid-glass card shared by the autofill prompts: same clarity and material as the resource-sniffer
 * chip above the bar, sized to its content and parked at the top or bottom of the screen — never centred over
 * the account/password boxes. It is not modal: the page stays visible and usable around it.
 */
@Composable
private fun VaultMiniCard(
    backdrop: GlassBackdrop?,
    placeTop: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxSize()) {
        val base = Modifier
            .align(if (placeTop) Alignment.TopCenter else Alignment.BottomCenter)
            .padding(horizontal = 14.dp)
            .then(
                if (placeTop) Modifier.statusBarsPadding().padding(top = 8.dp)
                else Modifier.navigationBarsPadding().padding(bottom = 14.dp)
            )
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(shape)
        Column(
            (if (backdrop != null) base.liquidGlass(backdrop, chromeGlass(c.isDark), corner = 20.dp)
            else base.background(if (c.isDark) c.elevated else c.background))
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            content = content,
        )
    }
}

@Composable
private fun VaultPromptHeader(host: String, title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val c = AppTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(c.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(8.dp))
        SiteIcon("https://$host/", Modifier.size(18.dp), corner = 5.dp)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(host, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (title.isNotBlank() && title != host) {
                Text(title, style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun VaultActions(secondary: String, primary: String, accent: Color = AppTheme.colors.accent, onSecondary: () -> Unit, onPrimary: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DialogButton(secondary, filled = false, tint = c.label, height = 38.dp, modifier = Modifier.weight(1f), onClick = onSecondary)
        DialogButton(primary, filled = true, tint = accent, height = 38.dp, modifier = Modifier.weight(1f), onClick = onPrimary)
    }
}

/**
 * "Save password?" / "Update saved password?" — shown after a sign-in. Closing it (or tapping 否) never
 * blocks the site: the next sign-in with a password other than the saved one offers again, so a corrected
 * password can still be saved.
 */
@Composable
internal fun PasswordSavePrompt(
    offer: PasswordOffer,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop? = null,
    placeTop: Boolean = false,
) {
    VaultMiniCard(backdrop, placeTop) {
        VaultPromptHeader(offer.host, if (offer.update) "更新已保存的密码？" else "保存密码？", Icons.Rounded.Key)
        VaultMiniField("账号", offer.username)
        VaultMiniField("密码", "", masked = true)
        Text(
            if (offer.update) "将用新密码替换该账号已保存的旧密码。点“否”不会改动已保存的密码，下次输入不同密码时仍会提示。"
            else "保存在本机的密码管理器中，下次登录时会自动填入，无需验证。点“否”后下次仍会提示。",
            style = AppTheme.type.caption, color = AppTheme.colors.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        VaultActions("否", if (offer.update) "更新" else "保存", onSecondary = onDismiss, onPrimary = onSave)
    }
}

@Composable
private fun FieldsPreview(fields: List<SavedField>, limit: Int = 3) {
    val c = AppTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        fields.take(limit).forEach { f -> VaultMiniField(f.label.ifBlank { "字段" }, f.value.take(120)) }
        if (fields.size > limit) {
            Text("还有 ${fields.size - limit} 项已保存", style = AppTheme.type.caption, color = c.secondaryLabel)
        }
    }
}

/** "Save what you typed?" for any filled-in form: survey answers, address, registration details… */
@Composable
internal fun FormSavePrompt(
    offer: FormOffer,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop? = null,
    placeTop: Boolean = false,
) {
    VaultMiniCard(backdrop, placeTop) {
        VaultPromptHeader(offer.host, offer.title, Icons.Rounded.EditNote)
        FieldsPreview(offer.fields)
        Text(
            if (offer.update) "将更新本机密码管理器中这个表单的内容。点“否”不会改动，下次提交不同内容时仍会提示。"
            else "保存在本机密码管理器的“已保存的填写内容”中，打开和下次使用都不需要密码。",
            style = AppTheme.type.caption, color = AppTheme.colors.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        VaultActions("否", if (offer.update) "更新" else "保存", onSecondary = onDismiss, onPrimary = onSave)
    }
}

/** "Use the saved answers?" — shown when a page has a form the password manager already knows. */
@Composable
internal fun FormFillPrompt(
    offer: FormFillOffer,
    onUse: () -> Unit,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop? = null,
    placeTop: Boolean = false,
) {
    val matched = offer.form.fields.filter { it.key in offer.pageKeys }.ifEmpty { offer.form.fields }
    VaultMiniCard(backdrop, placeTop) {
        VaultPromptHeader(offer.host, offer.form.title, Icons.Rounded.EditNote)
        FieldsPreview(matched, limit = 3)
        Text("点“使用”会把这些内容填入当前页面，可以再手动修改。", style = AppTheme.type.caption, color = AppTheme.colors.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
        VaultActions("不用", "使用", onSecondary = onDismiss, onPrimary = onUse)
    }
}
