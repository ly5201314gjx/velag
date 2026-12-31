package com.example.liquidsurf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.liquidsurf.data.LocalStore
import com.example.liquidsurf.data.ShelfBook
import com.example.liquidsurf.data.ShelfFolder
import com.example.liquidsurf.ui.glass.GlassBackdrop
import com.example.liquidsurf.ui.theme.AppTheme

/** Deterministic, calm cover gradients (hue picked from the title so every book looks distinct but harmonious). */
internal fun coverBrush(key: String): Brush {
    val hues = listOf(
        listOf(Color(0xFF1E6BFF), Color(0xFF2EE6D6)),
        listOf(Color(0xFF6A5CFF), Color(0xFFB18CFF)),
        listOf(Color(0xFF0F9D8A), Color(0xFF7BE0B8)),
        listOf(Color(0xFFFF8A3D), Color(0xFFFFC46B)),
        listOf(Color(0xFFE5487A), Color(0xFFFF9BB5)),
        listOf(Color(0xFF2F80ED), Color(0xFF56CCF2)),
        listOf(Color(0xFF7B5CFF), Color(0xFF4FD1FF)),
        listOf(Color(0xFF3A7D44), Color(0xFFA8D5A2)),
    )
    val h = (key.hashCode() and 0x7fffffff) % hues.size
    return Brush.linearGradient(hues[h])
}

@Composable
private fun TextPromptDialog(title: String, initial: String, placeholder: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val c = AppTheme.colors
    var text by remember { mutableStateOf(initial) }
    AppDialog(
        onDismiss = onDismiss,
        title = title,
        content = {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (c.isDark) Color.White.copy(0.07f) else Color.Black.copy(0.05f))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            ) {
                BasicTextField(
                    text, { text = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    decorationBox = { inner -> if (text.isEmpty()) Text(placeholder, style = AppTheme.type.callout, color = c.tertiaryLabel); inner() },
                )
            }
        },
        actions = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.weight(1f), height = 42.dp, onClick = onDismiss)
                DialogButton(confirm, filled = true, tint = c.accent, modifier = Modifier.weight(1f), height = 42.dp, enabled = text.isNotBlank()) { onConfirm(text.trim()) }
            }
        },
    )
}

/**
 * 阅读书架: a 起点 / 番茄 style bookshelf matching the browser's liquid-glass look. Covers in a 3-column grid,
 * folders as tabs, search, pinning, reading progress, and long-press multi-select to move, pin or delete.
 */
@Composable
fun ShelfSheet(onOpen: (String) -> Unit, onDismiss: () -> Unit, backdrop: GlassBackdrop? = null) {
    val c = AppTheme.colors
    val shelf = LocalStore.current.bookshelf
    var folderId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var selectMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var sortMode by remember { mutableIntStateOf(0) }          // 0 最近阅读, 1 最新加入, 2 书名
    var newFolder by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf<ShelfFolder?>(null) }
    var renameFolder by remember { mutableStateOf<ShelfFolder?>(null) }
    var renameBook by remember { mutableStateOf<ShelfBook?>(null) }
    var moveOpen by remember { mutableStateOf(false) }
    var createInMove by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)

    fun exitSelect() { selectMode = false; selected.clear() }

    // Keep the selected folder valid if it was deleted.
    if (folderId != null && shelf.folders.none { it.id == folderId }) folderId = null

    val list = remember(shelf.books.toList(), shelf.folders.toList(), folderId, query, sortMode) {
        val base = shelf.ordered(folderId, query)
        when (sortMode) {
            1 -> base.sortedWith(compareByDescending<ShelfBook> { it.pinned }.thenByDescending { it.addedAt })
            2 -> base.sortedWith(compareByDescending<ShelfBook> { it.pinned }.thenBy { it.title.lowercase() })
            else -> base
        }
    }

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // ---- Header
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (c.isDark) Color.White.copy(0.12f) else Color.White)
                        .bounceClick(pressedScale = 0.86f, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = c.accent, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (selectMode) "已选 " + selected.size + " 项" else "阅读书架", style = AppTheme.type.title2.copy(fontWeight = FontWeight.Bold), color = c.label, maxLines = 1)
                    Text(if (selectMode) "点按选择，长按可多选" else shelf.books.size.toString() + " 本 · 长按封面可多选", style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
                }
                if (selectMode) {
                    Text("全选", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                        modifier = Modifier.clip(CircleShape).bounceClick(pressedScale = 0.9f) {
                            if (selected.size == list.size) selected.clear() else { selected.clear(); selected.addAll(list.map { it.id }) }
                        }.padding(horizontal = 10.dp, vertical = 8.dp))
                    Text("完成", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                        modifier = Modifier.clip(CircleShape).bounceClick(pressedScale = 0.9f, onClick = { exitSelect() }).padding(horizontal = 10.dp, vertical = 8.dp))
                } else {
                    Box(Modifier.size(38.dp).clip(CircleShape).bounceClick(pressedScale = 0.88f) { searching = !searching; if (!searching) query = "" }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Search, "搜索书架", tint = c.accent, modifier = Modifier.size(21.dp))
                    }
                    Box(Modifier.size(38.dp).clip(CircleShape).bounceClick(pressedScale = 0.88f) { sortMode = (sortMode + 1) % 3 }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Sort, "排序", tint = c.accent, modifier = Modifier.size(21.dp))
                    }
                    Box(Modifier.size(38.dp).clip(CircleShape).bounceClick(pressedScale = 0.86f, onClick = { newFolder = true }), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, "新建文件夹", tint = c.accent, modifier = Modifier.size(24.dp))
                    }
                }
            }
            if (searching) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (c.isDark) Color.White.copy(0.08f) else Color.White.copy(0.75f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = c.secondaryLabel, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        query, { query = it }, singleLine = true, modifier = Modifier.weight(1f),
                        textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                        decorationBox = { inner -> if (query.isEmpty()) Text("搜索书名、作者或网址", style = AppTheme.type.callout, color = c.tertiaryLabel); inner() },
                    )
                    if (query.isNotEmpty()) Box(Modifier.size(28.dp).clip(CircleShape).bounceClick(pressedScale = 0.86f, onClick = { query = "" }), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, "清除", tint = c.secondaryLabel, modifier = Modifier.size(17.dp))
                    }
                }
            }
            // ---- Folder tabs
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                FolderChip("全部", shelf.books.size, folderId == null) { folderId = null }
                shelf.folders.forEach { f ->
                    FolderChip(f.name, shelf.countIn(f.id), folderId == f.id, onLong = { folderMenu = f }) { folderId = f.id }
                }
                Row(
                    Modifier.clip(CircleShape).border(1.dp, c.separator.copy(alpha = 0.6f), CircleShape)
                        .bounceClick(pressedScale = 0.9f, onClick = { newFolder = true }).padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, null, tint = c.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("文件夹", style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                }
            }
            if (list.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(92.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(if (query.isNotBlank()) Icons.Rounded.Search else Icons.AutoMirrored.Rounded.MenuBook, null, tint = c.accent, modifier = Modifier.size(44.dp))
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(if (query.isNotBlank()) "没有找到匹配的书" else if (folderId != null) "这个文件夹还是空的" else "书架还是空的", style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (query.isNotBlank()) "换个关键词试试" else "在阅读模式或菜单中把网页、小说加入书架，长按封面可多选、移动或删除。",
                        style = AppTheme.type.subhead, color = c.secondaryLabel, textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(list, key = { it.id }) { b ->
                        val on = b.id in selected
                        BookCover(
                            book = b, selected = on, selecting = selectMode,
                            folderName = b.folderId?.let { id -> shelf.folders.firstOrNull { it.id == id }?.name },
                            onLong = {
                                if (!selectMode) { selectMode = true; selected.clear(); selected.add(b.id) }
                                else if (!on) selected.add(b.id)
                            },
                            onClick = {
                                if (selectMode) { if (on) selected.remove(b.id) else selected.add(b.id); if (selected.isEmpty()) selectMode = false }
                                else { shelf.touch(b.id); onDismiss(); onOpen(b.url) }
                            },
                        )
                    }
                }
            }
        }

        // ---- Selection action bar
        if (selectMode && selected.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(if (c.isDark) Color(0xFF1C1C1E) else Color.White)
                    .border(0.75.dp, c.separator.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                ShelfAction("移动", Icons.Rounded.DriveFileMove, Modifier.weight(1f)) { moveOpen = true }
                val one = shelf.books.firstOrNull { it.id in selected }
                ShelfAction(if (one?.pinned == true) "取消置顶" else "置顶", Icons.Rounded.PushPin, Modifier.weight(1f)) {
                    val pinAll = one?.pinned != true
                    selected.toList().forEach { id -> val b = shelf.books.firstOrNull { it.id == id }; if (b != null && b.pinned != pinAll) shelf.togglePin(id) }
                }
                if (selected.size == 1 && one != null) ShelfAction("重命名", Icons.Rounded.MoreHoriz, Modifier.weight(1f)) { renameBook = one }
                ShelfAction("删除", Icons.Rounded.Delete, Modifier.weight(1f), danger = true) {
                    val n = selected.size
                    Confirm.ask("删除选中的 " + n + " 本书？", "只会从阅读书架移除，不会清除浏览器书签和浏览记录。", "删除") {
                        shelf.remove(selected.toSet()); exitSelect()
                    }
                }
            }
        }

        // ---- Dialogs
        if (newFolder) {
            TextPromptDialog("新建文件夹", "", "文件夹名称，例如：玄幻 / 都市 / 待看", "创建", onDismiss = { newFolder = false }) { name ->
                val f = shelf.addFolder(name); newFolder = false
                if (f != null) folderId = f.id
            }
        }
        createInMove.let { open ->
            if (open) TextPromptDialog("新建文件夹", "", "文件夹名称", "创建", onDismiss = { createInMove = false }) { name ->
                val f = shelf.addFolder(name); createInMove = false
                if (f != null) { shelf.move(selected.toSet(), f.id); exitSelect(); folderId = f.id }
            }
        }
        renameFolder?.let { f ->
            TextPromptDialog("重命名文件夹", f.name, "文件夹名称", "保存", onDismiss = { renameFolder = null }) { name ->
                shelf.renameFolder(f.id, name); renameFolder = null
            }
        }
        renameBook?.let { b ->
            TextPromptDialog("重命名书籍", b.title, "书名", "保存", onDismiss = { renameBook = null }) { name ->
                shelf.rename(b.id, name); renameBook = null
            }
        }
        folderMenu?.let { f ->
            val c2 = AppTheme.colors
            AppDialog(
                onDismiss = { folderMenu = null },
                title = "文件夹 · " + f.name,
                message = shelf.countIn(f.id).toString() + " 本书",
                actions = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DialogButton("重命名文件夹", filled = false, tint = c2.label, modifier = Modifier.fillMaxWidth(), height = 42.dp) { folderMenu = null; renameFolder = f }
                        DialogButton("删除文件夹", filled = true, tint = Color(0xFFFF453A), modifier = Modifier.fillMaxWidth(), height = 42.dp) {
                            folderMenu = null
                            Confirm.ask("删除文件夹“" + f.name + "”？", "文件夹里的 " + shelf.countIn(f.id) + " 本书会回到“全部”，不会被删除。", "删除文件夹") {
                                shelf.removeFolder(f.id); if (folderId == f.id) folderId = null
                            }
                        }
                        DialogButton("取消", filled = false, tint = c2.label, modifier = Modifier.fillMaxWidth(), height = 42.dp) { folderMenu = null }
                    }
                },
            )
        }
        if (moveOpen) {
            AppDialog(
                onDismiss = { moveOpen = false },
                title = "移动到文件夹",
                message = "已选 " + selected.size + " 本",
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MoveTarget("全部（不分组）", Icons.Rounded.FolderOpen, folderId == null) {
                            shelf.move(selected.toSet(), null); moveOpen = false; exitSelect(); folderId = null
                        }
                        shelf.folders.forEach { f ->
                            MoveTarget(f.name, Icons.Rounded.Folder, false) {
                                shelf.move(selected.toSet(), f.id); moveOpen = false; exitSelect(); folderId = f.id
                            }
                        }
                        MoveTarget("新建文件夹并移入…", Icons.Rounded.Add, false) { moveOpen = false; createInMove = true }
                    }
                },
                actions = {
                    DialogButton("取消", filled = false, tint = c.label, modifier = Modifier.fillMaxWidth(), height = 42.dp) { moveOpen = false }
                },
            )
        }
    }
}

@Composable
private fun FolderChip(label: String, count: Int, on: Boolean, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = CircleShape
    Row(
        Modifier.clip(shape)
            .background(if (on) c.accent else if (c.isDark) Color.White.copy(0.08f) else Color.White.copy(0.72f))
            .border(0.75.dp, if (on) Color.Transparent else c.separator.copy(alpha = 0.35f), shape)
            .bounceClick(pressedScale = 0.92f, onLongClick = onLong, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = if (on) Color.White else c.label, maxLines = 1)
        Spacer(Modifier.width(5.dp))
        Text(count.toString(), style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = if (on) Color.White.copy(0.8f) else c.tertiaryLabel)
    }
}

@Composable
private fun BookCover(book: ShelfBook, selected: Boolean, selecting: Boolean, folderName: String?, onLong: () -> Unit, onClick: () -> Unit) {
    val c = AppTheme.colors
    val coverShape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.72f).clip(coverShape)
                .background(coverBrush(book.title + book.url))
                .border(if (selected) 3.dp else 0.5.dp, if (selected) c.accent else Color.White.copy(alpha = 0.18f), coverShape)
                .bounceClick(pressedScale = 0.94f, onLongClick = onLong, onClick = onClick),
        ) {
            // Book spine shading and a soft sheen for a shelf look.
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.20f), Color.Transparent, Color.White.copy(alpha = 0.10f)))))
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                if (book.pinned) {
                    Icon(Icons.Rounded.PushPin, "已置顶", tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
                Text(book.title, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold, lineHeight = 17.sp), color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(book.author.ifBlank { book.source.ifBlank { book.kind } }, style = AppTheme.type.caption2, color = Color.White.copy(0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (book.progress > 0.01f) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.22f))) {
                    Box(Modifier.fillMaxWidth(book.progress).height(3.dp).background(Color.White.copy(alpha = 0.9f)))
                }
            }
            if (selecting || selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape)
                        .background(if (selected) c.accent else Color.Black.copy(alpha = 0.35f))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
            folderName?.let { f ->
                Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Text(f, style = AppTheme.type.caption2, color = Color.White, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(book.title, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(book.source.ifBlank { "网页" } + (if (book.progress > 0.01f) " · " + (book.progress * 100).toInt() + "%" else ""), style = AppTheme.type.caption2, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ShelfAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val c = AppTheme.colors
    val tint = if (danger) Color(0xFFFF453A) else c.accent
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).bounceClick(pressedScale = 0.9f, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1)
    }
}

/**
 * The fixed "阅读书架" entry on the Start Page: a calm glass card with the shelf icon, how many books are on it,
 * what was read last and a small fan of recent covers. Hidden from Settings → Start Page.
 */
@Composable
internal fun ShelfEntryCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val shelf = LocalStore.current.bookshelf
    val recent = remember(shelf.books.toList(), shelf.folders.toList()) { shelf.ordered().take(3) }
    val cardShape = RoundedCornerShape(22.dp)
    Row(
        modifier.fillMaxWidth().clip(cardShape)
            .background(if (c.isDark) Color.White.copy(0.075f) else Color.White.copy(0.72f))
            .border(0.75.dp, if (c.isDark) Color.White.copy(0.10f) else Color.Black.copy(0.05f), cardShape)
            .bounceClick(pressedScale = 0.97f, onClick = onOpen)
            .padding(start = 11.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(c.accent, Color(0xFF6A5CFF)))),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = Color.White, modifier = Modifier.size(23.dp)) }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("阅读书架", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = c.label, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                if (recent.isEmpty()) "把网页和小说加入书架，随时接着读"
                else shelf.books.size.toString() + " 本 · 最近：" + recent.first().title,
                style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (recent.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            // A little fan of the most recent covers, newest in front.
            Box(Modifier.width(44.dp).height(44.dp)) {
                recent.reversed().forEachIndexed { i, b ->
                    Box(
                        Modifier.align(Alignment.CenterEnd).padding(end = (i * 9).dp).size(width = 30.dp, height = 42.dp)
                            .clip(RoundedCornerShape(6.dp)).background(coverBrush(b.title + b.url))
                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp)),
                    ) {
                        Text(
                            b.title, style = AppTheme.type.caption2.copy(fontSize = 7.sp, lineHeight = 8.sp), color = Color.White,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(3.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun MoveTarget(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, current: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).bounceClick(pressedScale = 0.96f, onClick = onClick)
            .background(if (c.isDark) Color.White.copy(0.06f) else Color.Black.copy(0.04f))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = AppTheme.type.callout, color = c.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (current) Icon(Icons.Rounded.Check, null, tint = c.accent, modifier = Modifier.size(18.dp))
    }
}
