package com.example.liquidsurf.ui

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.data.Download
import com.example.liquidsurf.data.DownloadStatus
import com.example.liquidsurf.data.Downloader
import com.example.liquidsurf.data.formatDownloadDate
import com.example.liquidsurf.data.formatDownloadEta
import com.example.liquidsurf.data.formatDownloadSize
import com.example.liquidsurf.data.formatDownloadSpeed
import com.example.liquidsurf.ui.theme.AppTheme
import kotlinx.coroutines.launch

/**
 * 下载内容：顶部显示正在下载的数量、总进度与总速度，支持搜索和筛选；每条卡片显示下载日期时间（精确到分钟）。
 * 左滑可删除单条，长按可多选批量删除。
 */
@Composable
fun DownloadsSheet(onDismiss: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    LaunchedEffect(Unit) { Downloader.init(context) }
    var query by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Download?>(null) }
    var filter by remember { mutableStateOf(0) }                    // 0 全部，1 进行中，2 已完成
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(emptySet<Int>()) }
    androidx.activity.compose.BackHandler(enabled = selecting || renaming != null) {
        if (renaming != null) renaming = null else { selecting = false; picked = emptySet() }
    }
    val items = Downloader.items
    val filtered = items.filter { d ->
        (query.isBlank() || d.name.contains(query.trim(), ignoreCase = true)) &&
            (filter == 0 || (filter == 1 && (d.status == DownloadStatus.RUNNING || d.status == DownloadStatus.PAUSED)) || (filter == 2 && d.status == DownloadStatus.DONE))
    }.sortedWith(compareByDescending<Download> { it.status == DownloadStatus.RUNNING }.thenByDescending { it.createdAt })
    val shown = filtered
    val running = items.filter { it.status == DownloadStatus.RUNNING }
    val totalSpeed = running.sumOf { it.speed }
    val totalDone = running.sumOf { it.done }
    val totalSize = running.sumOf { if (it.total > 0) it.total else it.done }
    val overall = if (totalSize > 0) (totalDone * 100 / totalSize).toInt().coerceIn(0, 100) else 0

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = Gutter, end = Gutter, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (selecting) "已选 " + picked.size + " 项" else "下载内容", style = AppTheme.type.largeTitle, color = c.label, modifier = Modifier.weight(1f))
                if (selecting) {
                    Text("删除", style = AppTheme.type.headline, color = Color(0xFFFF453A), modifier = Modifier.clip(CircleShape).clickable {
                        val gone = items.filter { it.id in picked }
                        if (gone.isNotEmpty()) Confirm.ask("删除下载内容？", "将从此手机删除 " + gone.size + " 个文件。", "删除") {
                            gone.forEach { Downloader.remove(context, it.id) }
                            picked = emptySet(); selecting = false
                        }
                    }.padding(horizontal = 10.dp, vertical = 4.dp))
                    Text("取消", style = AppTheme.type.headline, color = c.accent, modifier = Modifier.clip(CircleShape).clickable {
                        selecting = false; picked = emptySet()
                    }.padding(horizontal = 10.dp, vertical = 4.dp))
                } else {
                    Text("完成", style = AppTheme.type.headline, color = c.accent,
                        modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }

            if (running.isNotEmpty()) LiveSummary(totalSpeed = totalSpeed, count = running.size, overall = overall, totalDone = totalDone, totalSize = totalSize)

            if (items.isNotEmpty()) {
                SearchField(query) { query = it }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("全部", "进行中", "已完成").forEachIndexed { i, label ->
                        val on = filter == i
                        Box(
                            Modifier.clip(CircleShape).background(if (on) c.accent else if (c.isDark) Color.White.copy(0.08f) else Color.Black.copy(0.05f))
                                .clickable { filter = i }.padding(horizontal = 14.dp, vertical = 7.dp),
                        ) { Text(label, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = if (on) Color.White else c.label) }
                    }
                    Spacer(Modifier.weight(1f))
                    if (items.any { it.status == DownloadStatus.DONE }) {
                        Box(
                            Modifier.clip(CircleShape).clickable {
                                Confirm.ask("清除已完成记录？", "文件仍会保留在下载文件夹中，仅清除此列表。", "清除") {
                                    items.filter { it.status == DownloadStatus.DONE }.forEach { Downloader.remove(context, it.id) }
                                }
                            }.padding(horizontal = 8.dp, vertical = 7.dp),
                        ) { Text("清除已完成", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.accent) }
                    }
                }
            }

            when {
                items.isEmpty() -> EmptyDownloads()
                shown.isEmpty() -> Text(
                    if (query.isNotBlank()) "没有匹配的下载内容" else "这里没有下载内容",
                    style = AppTheme.type.subhead, color = c.secondaryLabel,
                    modifier = Modifier.padding(horizontal = Gutter + 4.dp, vertical = 20.dp),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.id }) { d ->
                        SwipeToDelete(
                            onDelete = { Downloader.remove(context, d.id) },
                            enabled = !selecting,
                            modifier = Modifier.padding(horizontal = Gutter, vertical = 5.dp),
                        ) {
                            DownloadCard(
                                d = d,
                                selecting = selecting,
                                picked = d.id in picked,
                                onOpen = { if (selecting) picked = if (d.id in picked) picked - d.id else picked + d.id },
                                onLongPress = { selecting = true; picked = picked + d.id },
                                onRename = { renaming = d },
                            )
                        }
                    }
                    item { Spacer(Modifier.navigationBarsPadding().height(24.dp)) }
                }
            }
        }
        renaming?.let { d -> RenameDialog(d) { renaming = null } }
    }
}

/** 顶部实时卡片：正在下载的数量、整体进度、总速度与已完成大小。 */
@Composable
private fun LiveSummary(totalSpeed: Long, count: Int, overall: Int, totalDone: Long, totalSize: Long) {
    val c = AppTheme.colors
    val accent = c.accent
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.08f))))
            .border(0.75.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Downloading, null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("正在下载 " + count + " 项", style = AppTheme.type.callout.copy(fontWeight = FontWeight.Bold), color = c.label, maxLines = 1)
                Text(if (totalSpeed > 0) "总速度 " + formatDownloadSpeed(totalSpeed) else formatDownloadSize(totalDone) + " / " + formatDownloadSize(totalSize),
                    style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
            }
            Text(overall.toString() + "%", style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = accent)
        }
        Spacer(Modifier.height(9.dp))
        LinearProgressIndicator(
            progress = { overall / 100f },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
            color = accent, trackColor = accent.copy(alpha = 0.18f),
        )
    }
}

@Composable
private fun EmptyDownloads() {
    val c = AppTheme.colors
    Column(
        Modifier.fillMaxSize().padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Download, null, tint = c.tertiaryLabel, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(14.dp))
        Text("暂无下载内容", style = AppTheme.type.title3, color = c.label)
        Spacer(Modifier.height(6.dp))
        Text("下载的文件会显示在这里，最新的排在最前。", style = AppTheme.type.subhead, color = c.secondaryLabel)
    }
}

/**
 * 跟随手指左滑的卡片，背后是红色“删除”层；滑过约三分之一松手即删除。静止时红色层完全不绘制，
 * 所以不会再出现整片发红的问题。普通点击和长按仍会传给下面的卡片。
 */
@Composable
private fun SwipeToDelete(enabled: Boolean, onDelete: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    Box(modifier.fillMaxWidth()) {
        if (offset.value < -0.5f) {
            Row(
                Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFF453A)),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Delete, "删除", tint = Color.White, modifier = Modifier.padding(end = 28.dp).size(24.dp))
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
                .then(
                    if (!enabled) Modifier else Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (offset.value < -width * 0.32f) scope.launch {
                                    offset.animateTo(-width, androidx.compose.animation.core.tween(150)); onDelete()
                                } else scope.launch { offset.animateTo(0f, Motion.soft()) }
                            },
                            onDragCancel = { scope.launch { offset.animateTo(0f, Motion.soft()) } },
                        ) { change, dx ->
                            change.consume()
                            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                offset.snapTo((offset.value + dx).coerceIn(-width, 0f))
                            }
                        }
                    },
                )
                .graphicsLayer { translationX = offset.value },
        ) { content() }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DownloadCard(d: Download, selecting: Boolean, picked: Boolean, onOpen: () -> Unit, onLongPress: () -> Unit, onRename: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val running = d.status == DownloadStatus.RUNNING
    val (icon, tint) = when (d.status) {
        DownloadStatus.DONE -> Icons.Rounded.CheckCircle to Color(0xFF34C759)
        DownloadStatus.FAILED -> Icons.Rounded.ErrorOutline to Color(0xFFFF453A)
        else -> Icons.Rounded.Downloading to c.accent
    }
    val sub = when (d.status) {
        DownloadStatus.DONE -> formatDownloadSize(d.total.coerceAtLeast(d.done))
        DownloadStatus.FAILED -> "下载失败"
        DownloadStatus.PAUSED -> "已暂停 · " + d.percent + "%"
        else -> if (d.total > 0) formatDownloadSize(d.done) + " / " + formatDownloadSize(d.total) + " · " + d.percent + "%" else "正在下载…"
    }
    val detail = when {
        running && d.speed > 0 && d.etaSeconds >= 0 -> formatDownloadSpeed(d.speed) + " · 剩余 " + formatDownloadEta(d.etaSeconds)
        running && d.speed > 0 -> formatDownloadSpeed(d.speed)
        else -> ""
    }
    // 不透明底色：卡片盖住后面的红色删除层，只有左滑时红色才从右侧露出来。
    val base = if (c.isDark) c.elevated else Color.White
    val bg by animateColorAsState(if (picked) lerp(base, c.accent, 0.18f) else base, label = "downloadCard")
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp)).background(bg)
            .combinedClickable(
                onClick = { if (selecting) onOpen() else if (d.status == DownloadStatus.DONE) runCatching { context.startActivity(Downloader.openIntent(d)) } },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 13.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name.ifBlank { "文件" }, style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatDownloadDate(d.createdAt) + " · " + sub, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium), color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) Text(detail, style = AppTheme.type.caption.copy(fontWeight = FontWeight.Medium), color = if (running) c.accent else c.secondaryLabel, maxLines = 1)
            }
            Spacer(Modifier.width(6.dp))
            if (selecting) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(if (picked) c.accent else Color.Transparent)
                        .border(1.5.dp, if (picked) c.accent else c.separator, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (picked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
            } else if (d.status == DownloadStatus.DONE) {
                CompletedMenu(d, onRename)
            } else {
                when (d.status) {
                    DownloadStatus.RUNNING -> RowButton(Icons.Rounded.Pause, "暂停") { Downloader.pause(context, d.id) }
                    DownloadStatus.PAUSED -> RowButton(Icons.Rounded.PlayArrow, "继续") { Downloader.resume(context, d.id) }
                    else -> RowButton(Icons.Rounded.Refresh, "重试") { Downloader.resume(context, d.id) }
                }
                RowButton(Icons.Rounded.Close, "取消") { Downloader.remove(context, d.id) }
            }
        }
        if (d.status == DownloadStatus.RUNNING || d.status == DownloadStatus.PAUSED) {
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { d.percent / 100f },
                    modifier = Modifier.weight(1f).height(6.dp).clip(CircleShape),
                    color = if (running) c.accent else c.secondaryLabel, trackColor = c.accent.copy(alpha = 0.16f),
                )
                Spacer(Modifier.width(10.dp))
                Text(d.percent.toString() + "%", style = AppTheme.type.caption.copy(fontWeight = FontWeight.Bold), color = c.label)
            }
        }
    }
}

/** 已完成下载的 ••• 菜单：分享、重命名、删除。 */
@Composable
private fun CompletedMenu(d: Download, onRename: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box {
        RowButton(Icons.Rounded.MoreVert, "更多") { open = true }
        androidx.compose.material3.DropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp), containerColor = c.elevated,
        ) {
            MenuEntry("分享…", Icons.Rounded.IosShare, c.label) {
                open = false
                runCatching {
                    val send = Intent(Intent.ACTION_SEND).setType(d.mime).putExtra(Intent.EXTRA_STREAM, d.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, "分享").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            MenuEntry("重命名", Icons.Rounded.Edit, c.label) { open = false; onRename() }
            MenuEntry("删除", Icons.Rounded.Delete, Color(0xFFFF453A)) {
                open = false
                Confirm.ask("删除这个下载？", "文件将从此手机删除。", "删除") { Downloader.remove(context, d.id) }
            }
        }
    }
}

@Composable
private fun MenuEntry(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(label, style = AppTheme.type.callout, color = tint) },
        trailingIcon = { Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp)) },
        onClick = onClick,
    )
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.padding(horizontal = Gutter, vertical = 4.dp).fillMaxWidth().height(42.dp).clip(CircleShape)
            .background(if (c.isDark) Color.White.copy(0.08f) else Color.Black.copy(0.05f)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = c.tertiaryLabel, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(9.dp))
        BasicTextField(
            value = query, onValueChange = onChange, singleLine = true, modifier = Modifier.weight(1f),
            textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
            decorationBox = { inner ->
                if (query.isEmpty()) Text("搜索下载内容", style = AppTheme.type.callout, color = c.tertiaryLabel, maxLines = 1)
                inner()
            },
        )
        if (query.isNotEmpty()) {
            Icon(Icons.Rounded.Close, "清除", tint = c.tertiaryLabel, modifier = Modifier.size(19.dp).clickable { onChange("") })
        }
    }
}

@Composable
private fun RenameDialog(d: Download, onDone: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    var name by remember(d.id) { mutableStateOf(d.name) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone,
        containerColor = c.elevated,
        title = { Text("重命名", style = AppTheme.type.headline, color = c.label) },
        text = {
            androidx.compose.foundation.text.BasicTextField(
                value = name, onValueChange = { name = it }, singleLine = true,
                textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (c.isDark) Color.White.copy(0.08f) else Color.Black.copy(0.05f)).padding(12.dp),
            )
        },
        confirmButton = {
            Text("保存", style = AppTheme.type.headline, color = c.accent, modifier = Modifier.clickable {
                if (Downloader.rename(context, d.id, name)) onDone()
                else localToast(context, "无法重命名文件", android.widget.Toast.LENGTH_SHORT).show()
            }.padding(8.dp))
        },
        dismissButton = { Text("取消", style = AppTheme.type.headline, color = c.secondaryLabel, modifier = Modifier.clickable(onClick = onDone).padding(8.dp)) },
    )
}

@Composable
private fun RowButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
    }
}

/** 下载完成时浏览器内的提示条：显示文件名、完成时间和大小，可一键打开。 */
@Composable
internal fun DownloadCompleteBanner(d: Download, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (c.isDark) c.elevated else Color.White)
            .border(0.75.dp, c.separator.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF34C759).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF34C759), modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(d.name.ifBlank { "文件" }, style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("下载完成 · " + formatDownloadDate(d.createdAt) + " · " + formatDownloadSize(d.total.coerceAtLeast(d.done)),
                style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("打开", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = c.accent,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 8.dp))
        Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "关闭", tint = c.tertiaryLabel, modifier = Modifier.size(18.dp))
        }
    }
}
