package com.example.liquidsurf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.data.LocalStore
import com.example.liquidsurf.ui.theme.AppTheme

/** A pending "add bookmark" request: one or more pages waiting for the folder the user picks. */
class BookmarkPromptState {
    var pages by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    val visible: Boolean get() = pages.isNotEmpty()
    fun ask(url: String, title: String) { if (url.isNotBlank()) pages = listOf(url to title) }
    fun askAll(items: List<Pair<String, String>>) { pages = items.filter { it.first.isNotBlank() } }
    fun clear() { pages = emptyList() }
}

/** One shared prompt so any screen (menu, toolbar, tab switcher) can ask for a bookmark folder. */
object BookmarkPrompts {
    val state = BookmarkPromptState()
    fun ask(url: String, title: String) = state.ask(url, title)
    fun askAll(items: List<Pair<String, String>>) = state.askAll(items)
}

/**
 * Adding a bookmark always asks where it goes: the top level, an existing folder, or a new folder typed below.
 * Works for one page (••• menu, bookmark button) and for several pages at once (Bookmark All Tabs).
 */
@Composable
internal fun BookmarkFolderDialog(state: BookmarkPromptState = BookmarkPrompts.state) {
    val pages = state.pages
    if (pages.isEmpty()) return
    val c = AppTheme.colors
    val context = LocalContext.current
    val library = LocalStore.current.library
    val folders = library.folders()
    var picked by remember(pages) { mutableStateOf("") }
    var newName by remember(pages) { mutableStateOf("") }
    val title = if (pages.size == 1) "Add Bookmark" else "Bookmark All Tabs"
    val subject = if (pages.size == 1) pages.first().second.ifBlank { pages.first().first } else pages.size.toString() + " 个标签页"

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = { state.clear() }),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 24.dp).widthIn(max = 520.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(if (c.isDark) c.elevated else c.background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
        ) {
            Text(title, style = AppTheme.type.title3, color = c.label)
            Spacer(Modifier.height(4.dp))
            Text("为 " + subject + " 选择文件夹", style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))

            Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                // Top level.
                FolderChoice(label = "Top Level", count = library.bookmarks.count { (it.folder ?: "").isEmpty() }, selected = newName.isBlank() && picked.isEmpty()) {
                    picked = ""; newName = ""
                }
                folders.forEach { name ->
                    FolderChoice(
                        label = name,
                        count = library.bookmarks.count { it.folder == name },
                        selected = newName.isBlank() && picked == name,
                    ) { picked = name; newName = "" }
                }
            }
            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (c.isDark) Color.White.copy(0.08f) else Color.Black.copy(0.05f))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CreateNewFolder, null, tint = if (newName.isNotBlank()) c.accent else c.tertiaryLabel, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                BasicTextField(
                    value = newName, onValueChange = { newName = it }, singleLine = true, modifier = Modifier.weight(1f),
                    textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                    decorationBox = { inner ->
                        if (newName.isEmpty()) Text("New Folder", style = AppTheme.type.callout, color = c.tertiaryLabel, maxLines = 1)
                        inner()
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (newName.isNotBlank()) "将新建文件夹：" + newName.trim() else "或者在上方输入新文件夹名称。",
                style = AppTheme.type.caption, color = if (newName.isNotBlank()) c.accent else c.secondaryLabel,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton("Cancel", filled = false, tint = c.label, modifier = Modifier.weight(1f)) { state.clear() }
                DialogButton("Save", filled = true, tint = c.accent, modifier = Modifier.weight(1f)) {
                    val target = newName.trim().ifEmpty { picked }
                    var added = 0
                    for ((url, pageTitle) in pages) if (library.addBookmark(url, pageTitle, target.ifEmpty { null })) added++
                    state.clear()
                    val msg = when {
                        added > 0 -> "已添加到书签 · " + (if (target.isEmpty()) "顶层" else target)
                        pages.size == 1 -> "该地址已在书签中"
                        else -> "已在书签中"
                    }
                    localToast(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
private fun FolderChoice(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(c.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Folder, null, tint = c.accent, modifier = Modifier.size(19.dp)) }
        Spacer(Modifier.width(11.dp))
        Text(label, style = AppTheme.type.callout.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(count.toString(), style = AppTheme.type.footnote, color = c.secondaryLabel)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(20.dp).clip(CircleShape).background(if (selected) c.accent else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) { if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
    }
}
