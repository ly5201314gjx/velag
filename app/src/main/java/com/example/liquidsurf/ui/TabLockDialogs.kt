package com.example.liquidsurf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.data.TabLock
import com.example.liquidsurf.ui.theme.AppTheme

/** What the global tab-lock dialog is asking for right now. */
internal sealed interface TabLockPrompt {
    /** First lock: choose the one global password, then lock [trailIds]. */
    data class SetPassword(val trailIds: List<String>, val then: (() -> Unit)? = null) : TabLockPrompt
    /** Opening or closing a locked tab: verify the password once for the whole app session. */
    data class Verify(val trailId: String, val action: () -> Unit) : TabLockPrompt
}

@Composable
private fun LockPasswordField(
    value: String, onChange: (String) -> Unit, placeholder: String,
    imeAction: ImeAction = ImeAction.Next, onDone: () -> Unit = {},
) {
    val c = AppTheme.colors
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(64)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .background(if (c.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
            .padding(horizontal = 13.dp, vertical = 12.dp),
        textStyle = AppTheme.type.callout.copy(color = c.label),
        cursorBrush = SolidColor(c.accent),
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(placeholder, style = AppTheme.type.callout, color = c.tertiaryLabel)
            inner()
        },
    )
}

/**
 * Global tab-lock dialog: set the one password (first lock) or verify it once to open/close any
 * locked card. The password itself is never stored — only a salted hash in [TabLock].
 */
@Composable
internal fun TabLockDialog(prompt: TabLockPrompt, onDismiss: () -> Unit, onDone: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    var p1 by remember(prompt) { mutableStateOf("") }
    var p2 by remember(prompt) { mutableStateOf("") }
    var error by remember(prompt) { mutableStateOf<String?>(null) }
    var busy by remember(prompt) { mutableStateOf(false) }

    fun submitSet() {
        if (busy) return
        when {
            p1.length < 4 -> { error = "密码至少需要 4 位"; return }
            p1 != p2 -> { error = "两次输入的密码不一致"; return }
        }
        busy = true
        runCatching {
            TabLock.setPassword(context, p1)
            if (prompt is TabLockPrompt.SetPassword) {
                TabLock.lock(context, prompt.trailIds)
                prompt.then?.invoke()
            }
        }.onFailure { error = it.message ?: "设置失败" }
        busy = false
        onDone()
    }

    fun submitVerify() {
        if (busy) return
        val p = prompt as? TabLockPrompt.Verify ?: return
        if (p1.isBlank()) { error = "请输入密码"; return }
        busy = true
        val ok = runCatching { TabLock.unlock(context, p1) }.getOrDefault(false)
        busy = false
        if (ok) {
            runCatching { p.action() }
            onDone()
        } else {
            error = "密码不正确，请重试"
            p1 = ""
        }
    }

    when (prompt) {
        is TabLockPrompt.SetPassword -> AppDialog(
            onDismiss = onDismiss,
            title = "设置标签组密码",
            message = "所有锁定的标签共用一个全局密码。锁定后，标签卡片会以马赛克遮挡，点开或划走都需要输入密码；进入应用后输入一次即可解锁全部锁定标签。",
            secret = true,
            content = {
                LockPasswordField(p1, { p1 = it; error = null }, "输入新密码（至少 4 位）", ImeAction.Next)
                LockPasswordField(p2, { p2 = it; error = null }, "再次输入密码", ImeAction.Done) { submitSet() }
                error?.let { Text(it, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium), color = Color(0xFFFF453A)) }
                Text("密码只保存在本机，无法找回，请牢记。", style = AppTheme.type.caption, color = c.secondaryLabel)
            },
            actions = {
                DialogButton("设置并锁定", filled = true, tint = c.accent, modifier = Modifier.fillMaxWidth(), enabled = !busy) { submitSet() }
                DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth()) { onDismiss() }
            },
        )
        is TabLockPrompt.Verify -> AppDialog(
            onDismiss = onDismiss,
            title = "解锁锁定标签",
            message = "输入一次全局密码后，本次使用期间所有锁定标签都可以直接打开或划走，无需重复输入。",
            secret = true,
            content = {
                LockPasswordField(p1, { p1 = it; error = null }, "输入全局密码", ImeAction.Done) { submitVerify() }
                error?.let { Text(it, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium), color = Color(0xFFFF453A)) }
                Spacer(Modifier.height(2.dp))
            },
            actions = {
                DialogButton("解锁", filled = true, tint = c.accent, modifier = Modifier.fillMaxWidth(), enabled = !busy) { submitVerify() }
                DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth()) { onDismiss() }
            },
        )
    }
}
