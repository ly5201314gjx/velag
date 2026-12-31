package com.example.liquidsurf.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.liquidsurf.ui.glass.GlassBackdrop
import com.example.liquidsurf.ui.glass.liquidGlass
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.ui.theme.chromeGlass
import com.example.liquidsurf.web.BrowserTab
import com.example.liquidsurf.web.PreviewData
import com.example.liquidsurf.web.PreviewKind
import com.example.liquidsurf.web.SniffKind
import com.example.liquidsurf.web.SniffPreviewLoader
import com.example.liquidsurf.web.SniffedResource
import com.example.liquidsurf.web.Sniffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The floating glass chip above the bar: how many page resources (and media items) have been found. */
@Composable
internal fun SniffChip(tab: BrowserTab, backdrop: GlassBackdrop, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val c = AppTheme.colors
    val list = tab.sniffed
    val count = list.size
    val media = list.count { it.isMedia }
    Row(
        modifier.height(32.dp).clip(CircleShape).liquidGlass(backdrop, chromeGlass(c.isDark)).bounceClick(pressedScale = 0.88f, onClick = onOpen)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.VideoLibrary, null, tint = c.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            if (media > 0) "视频 " + media + " · 共 " + count else "资源 " + count,
            style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1,
        )
    }
}

private fun kindLabel(k: SniffKind): String = when (k) {
    SniffKind.VIDEO -> "视频"
    SniffKind.AUDIO -> "音频"
    SniffKind.IMAGE -> "图片"
    SniffKind.DOCUMENT -> "文档"
    SniffKind.OTHER -> "其他"
}

private fun kindColor(k: SniffKind): Color = when (k) {
    SniffKind.VIDEO -> Color(0xFF0A84FF)
    SniffKind.AUDIO -> Color(0xFFFF9F0A)
    SniffKind.IMAGE -> Color(0xFF30D158)
    SniffKind.DOCUMENT -> Color(0xFFBF5AF2)
    SniffKind.OTHER -> Color(0xFF64D2FF)
}

private fun kindIcon(k: SniffKind): ImageVector = when (k) {
    SniffKind.VIDEO -> Icons.Rounded.VideoLibrary
    SniffKind.AUDIO -> Icons.Rounded.Audiotrack
    SniffKind.IMAGE -> Icons.Rounded.Image
    SniffKind.DOCUMENT -> Icons.Rounded.Description
    SniffKind.OTHER -> Icons.Rounded.InsertDriveFile
}

private fun copyAddress(context: Context, url: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cb.setPrimaryClip(ClipData.newPlainText("url", url))
    localToast(context, "已复制资源地址", android.widget.Toast.LENGTH_SHORT).show()
}

/**
 * The resource panel: a switch for the sniffer, a live "正在播放" strip (always visible while a
 * video/audio is playing on the page, even when browsing another filter), kind filters and every
 * detected item. Tapping a media/image row jumps to it on the page and draws a temporary soft red
 * outline; other rows open an in-memory preview (image, text, PDF, DOCX, XLSX) without downloading.
 */
@Composable
internal fun SnifferPanel(
    visible: Boolean, tab: BrowserTab, backdrop: GlassBackdrop, bottom: Dp,
    onDismiss: () -> Unit, onPlay: (SniffedResource) -> Unit,
) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val haptic = rememberHaptics()
    var filter by remember { mutableStateOf<SniffKind?>(null) }
    var preview by remember { mutableStateOf<SniffedResource?>(null) }
    val all = tab.sniffed
    val playing = tab.nowPlaying
    val shown = if (filter == null) all else all.filter { it.kind == filter }
    val mediaCount = all.count { it.isMedia }

    // Live while the card is open: ask the page which media is playing now, only while the app is in front.
    val lifeOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(visible, Sniffer.enabled, tab, tab.url) {
        if (!visible || !Sniffer.enabled) return@LaunchedEffect
        // Look again at the page as the card opens: catches pictures and players that appeared after the first scan.
        val pageUrl = tab.sniffPageUrl.ifBlank { tab.url }
        if (pageUrl.isNotBlank() && pageUrl != "about:blank") Sniffer.scan(tab, pageUrl, listOf(0L, 700L))
        while (true) {
            if (lifeOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                Sniffer.pollPlaying(tab)
                // Keep reading the page's request log while the card is open, so streams that start now show up.
                if (pageUrl.isNotBlank() && pageUrl != "about:blank") Sniffer.scan(tab, pageUrl, listOf(0L))
            }
            delay(1500)
        }
    }

    fun activate(r: SniffedResource) {
        when (SniffPreviewLoader.previewKind(r)) {
            PreviewKind.MEDIA, PreviewKind.IMAGE -> Sniffer.locate(tab, r) { found ->
                if (found) onDismiss()
                else if (r.isMedia) onPlay(r) else preview = r
            }
            else -> preview = r
        }
    }

    PopScrim(visible, onDismiss) {
        Column(
            Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = bottom).fillMaxWidth()
                .popCard(backdrop, 26.dp, TransformOrigin(0.5f, 1f))
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(c.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.VideoLibrary, null, tint = c.accent, modifier = Modifier.size(21.dp)) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("资源嗅探", style = AppTheme.type.headline, color = c.label)
                    Text(
                        if (Sniffer.enabled) "已发现 " + all.size + " 项资源 · 其中媒体 " + mediaCount + " 项"
                        else "已关闭 · 开启后自动识别视频、音频与下载资源",
                        style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = Sniffer.enabled,
                    onCheckedChange = { on -> Sniffer.setEnabled(context, on); haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = c.accent, checkedThumbColor = Color.White, checkedBorderColor = c.accent,
                        uncheckedThumbColor = Color.White, uncheckedTrackColor = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f),
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(32.dp).clip(CircleShape).bounceClick(pressedScale = 0.88f, onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, "关闭", tint = c.secondaryLabel, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            if (!Sniffer.enabled) {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.VideoLibrary, null, tint = c.tertiaryLabel, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("资源嗅探已关闭", style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label)
                    Spacer(Modifier.height(4.dp))
                    Text("打开右上角开关即可在当前页面重新启用。", style = AppTheme.type.caption, color = c.secondaryLabel)
                }
            } else {
                // Live "playing now" strip: stays visible even while another category is selected.
                if (playing.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(c.accent.copy(alpha = 0.11f)).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("正在播放 " + playing.size + " 项", style = AppTheme.type.caption.copy(fontWeight = FontWeight.Bold), color = c.accent)
                            Spacer(Modifier.weight(1f))
                            Text("实时", style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                        }
                        playing.forEach { r ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.background.copy(alpha = 0.55f))
                                    .clickable { onPlay(r) }.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                                    Icon(if (r.kind == SniffKind.AUDIO) Icons.Rounded.Audiotrack else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(r.displayName, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(kindLabel(r.kind) + (if (r.host.isNotBlank()) " · " + r.host else ""), style = AppTheme.type.caption2, color = c.secondaryLabel, maxLines = 1)
                                }
                                Box(
                                    Modifier.height(28.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.16f)).clickable { onPlay(r) }.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text("打开播放器", style = AppTheme.type.caption2.copy(fontWeight = FontWeight.SemiBold), color = c.accent, maxLines = 1) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val opts = listOf<SniffKind?>(null) + SniffKind.entries
                    opts.forEach { k ->
                        val on = filter == k
                        val n = if (k == null) all.size else all.count { it.kind == k }
                        Box(
                            Modifier.height(30.dp).clip(CircleShape)
                                .background(if (on) c.accent else if (c.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                .clickable {
                                    filter = k
                                    haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                }.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text((if (k == null) "全部" else kindLabel(k)) + " " + n,
                                style = AppTheme.type.caption.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                                color = if (on) Color.White else c.label, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (shown.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.VideoLibrary, null, tint = c.tertiaryLabel, modifier = Modifier.size(38.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(if (all.isEmpty()) "暂未发现当前页面的媒体资源" else "这个分类下暂时没有资源", style = AppTheme.type.callout, color = c.secondaryLabel)
                        Spacer(Modifier.height(4.dp))
                        Text("请先播放视频或刷新页面；也可以点下方按钮重新扫描。", style = AppTheme.type.caption, color = c.secondaryLabel, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier.height(34.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.14f))
                                .clickable {
                                    val u = tab.sniffPageUrl.ifBlank { tab.url }
                                    if (u.isNotBlank() && u != "about:blank") {
                                        Sniffer.scan(tab, u, listOf(0L, 500L))
                                        localToast(context, "正在重新扫描页面资源…", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("重新扫描", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.accent) }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (playing.isEmpty()) 360.dp else 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(shown, key = { it.url }) { r ->
                            SniffRow(tab, r, onOpen = { activate(r) }, onPreview = {
                                if (r.isMedia) onPlay(r) else preview = r
                            })
                        }
                    }
                }
                Text("点击媒体或图片会跳到页面对应位置并浅红框高亮；其他文件点击即可实时预览，不会保存到下载目录。",
                    style = AppTheme.type.caption2, color = c.secondaryLabel, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
            }
        }
    }

    preview?.let { r ->
        SniffPreviewDialog(tab, r, onDismiss = { preview = null }, onPlay = { preview = null; onPlay(r) })
    }
}

@Composable
private fun SniffRow(tab: BrowserTab, r: SniffedResource, onOpen: () -> Unit, onPreview: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val haptic = rememberHaptics()
    val bg = if (c.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
    val pk = SniffPreviewLoader.previewKind(r)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
            .clickable { onOpen() }
            .padding(start = 9.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(kindColor(r.kind).copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) { Icon(kindIcon(r.kind), null, tint = kindColor(r.kind), modifier = Modifier.size(19.dp)) }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(r.displayName, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(kindLabel(r.kind), r.host, r.source).filter { it.isNotBlank() }.joinToString(" · "),
                style = AppTheme.type.caption2, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            r.isMedia -> SmallGlassAction(Icons.Rounded.PlayArrow, "播放", c.accent, filled = true) { onPreview() }
            pk == PreviewKind.IMAGE || pk == PreviewKind.TEXT || pk == PreviewKind.PDF || pk == PreviewKind.DOCX || pk == PreviewKind.SHEET ->
                SmallGlassAction(Icons.Rounded.Visibility, "预览", c.accent) { onPreview() }
        }
        SmallGlassAction(Icons.Rounded.Download, "下载") {
            Sniffer.download(tab, r)
            haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            localToast(context, "已开始优化下载：" + r.displayName, android.widget.Toast.LENGTH_SHORT).show()
        }
        SmallGlassAction(Icons.Rounded.ContentCopy, "复制地址") { copyAddress(context, r.url) }
    }
}

@Composable
private fun SmallGlassAction(
    icon: ImageVector, label: String,
    tint: Color? = null, filled: Boolean = false, onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val col = tint ?: c.label
    Box(
        Modifier.size(34.dp).clip(CircleShape)
            .background(if (filled) c.accent else Color.Transparent)
            .bounceClick(pressedScale = 0.86f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (filled) Color.White else col, modifier = Modifier.size(19.dp)) }
}

private fun timeText(ms: Long): String = timeText(ms.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())

private fun timeText(ms: Int): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

/** In-memory preview for a sniffed image, text, PDF, DOCX or XLSX — nothing is written to Downloads. */
@Composable
private fun SniffPreviewDialog(tab: BrowserTab, r: SniffedResource, onDismiss: () -> Unit, onPlay: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val haptic = rememberHaptics()
    var data by remember(r.url) { mutableStateOf<PreviewData?>(null) }
    var error by remember(r.url) { mutableStateOf<String?>(null) }
    var reload by remember(r.url) { mutableIntStateOf(0) }
    LaunchedEffect(r.url, reload) {
        data = null; error = null
        val res = withContext(Dispatchers.IO) { SniffPreviewLoader.load(context, tab, r) }
        res.onSuccess { data = it }.onFailure { error = it.message ?: "预览加载失败" }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(c.background)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(c.fill), contentAlignment = Alignment.Center) {
                        Icon(kindIcon(r.kind), null, tint = kindColor(r.kind), modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.displayName, style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(kindLabel(r.kind) + (if (r.host.isNotBlank()) " · " + r.host else ""), style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
                    }
                    Box(Modifier.size(36.dp).clip(CircleShape).background(c.fill).bounceClick(pressedScale = 0.88f, onClick = onDismiss), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, "关闭预览", tint = c.label, modifier = Modifier.size(20.dp))
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        error != null -> Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.InsertDriveFile, null, tint = c.tertiaryLabel, modifier = Modifier.size(46.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(error ?: "预览加载失败", style = AppTheme.type.callout, color = c.label, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                DialogButton("重试", false, c.label, Modifier.width(110.dp)) { reload++ }
                                DialogButton("下载", true, c.accent, Modifier.width(110.dp)) { Sniffer.download(tab, r) }
                            }
                        }
                        data == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = c.accent, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("正在实时加载预览…", style = AppTheme.type.caption, color = c.secondaryLabel)
                        }
                        else -> when (val d = data) {
                            is PreviewData.Image -> ImagePreview(d.bitmap)
                            is PreviewData.Text -> TextPreview(d, c)
                            is PreviewData.Pdf -> PdfPreview(d)
                            is PreviewData.Unsupported -> Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.InsertDriveFile, null, tint = c.tertiaryLabel, modifier = Modifier.size(46.dp))
                                Spacer(Modifier.height(10.dp))
                                Text(d.message, style = AppTheme.type.callout, color = c.label, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    DialogButton("下载", true, c.accent, Modifier.width(120.dp)) { Sniffer.download(tab, r) }
                                    DialogButton("复制地址", false, c.label, Modifier.width(120.dp)) { copyAddress(context, r.url) }
                                }
                            }
                            null -> {}
                        }
                    }
                }
                // Bottom actions stay within reach on every screen.
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DialogButton("复制地址", false, c.label, Modifier.weight(1f)) { copyAddress(context, r.url) }
                    DialogButton("下载到本机", true, c.accent, Modifier.weight(1f)) {
                        Sniffer.download(tab, r)
                        haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        localToast(context, "已开始优化下载：" + r.displayName, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

@Composable
private fun ImagePreview(bitmap: Bitmap) {
    val c = AppTheme.colors
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Image(
            bitmap.asImageBitmap(), null,
            Modifier.fillMaxSize()
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }
                .pointerInput(bitmap) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 8f)
                        offset = if (scale <= 1.01f) Offset.Zero else offset + pan
                    }
                }
                .pointerInput(bitmap) { detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero }) },
            contentScale = ContentScale.Fit,
        )
        Text("双指缩放 · 拖动查看 · 双击复位", style = AppTheme.type.caption2, color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
    }
}

@Composable
private fun TextPreview(d: PreviewData.Text, c: com.example.liquidsurf.ui.theme.AppColors) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (d.truncated) Text("内容较长，已截取前一部分预览；完整内容可下载查看。", style = AppTheme.type.caption, color = c.secondaryLabel, modifier = Modifier.padding(bottom = 6.dp))
        SelectionContainer(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(d.text.ifBlank { "（空文件）" }, style = AppTheme.type.footnote.copy(fontFamily = FontFamily.Monospace, lineHeight = AppTheme.type.footnote.lineHeight * 1.25f), color = c.label)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PdfPreview(d: PreviewData.Pdf) {
    val c = AppTheme.colors
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("共 " + d.pageCount + " 页" + (if (d.pageCount > d.pages.size) " · 预览前 " + d.pages.size + " 页" else ""),
                style = AppTheme.type.caption, color = c.secondaryLabel, modifier = Modifier.padding(vertical = 4.dp))
        }
        items(d.pages.size) { i ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(d.pages[i].asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White), contentScale = ContentScale.FillWidth)
                Text("第 " + (i + 1) + " 页", style = AppTheme.type.caption2, color = c.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
    }
}

/**
 * The sniffed-resource player: ExoPlayer (Media3) with HLS support and the tab's own User-Agent, Referer and
 * Cookie headers, so streams that the old platform VideoView refused (HLS playlists, fragmented MP4, some
 * codecs) play here. Play/pause, seek, ±10s, speed, volume, loop, fit/fill, fullscreen, and download in both
 * the top bar and the error card.
 */
@Composable
internal fun SnifferPlayer(tab: BrowserTab, r: SniffedResource, onDismiss: () -> Unit, onDownload: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val activity = remember(context) { context.activityOrNull() }
    var engine by remember { mutableStateOf<ExoPlayer?>(null) }
    val lifeOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val resumeAfterBackground = remember { booleanArrayOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    var controls by remember { mutableStateOf(true) }
    var fullscreen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var speed by remember { mutableFloatStateOf(1f) }
    var volume by remember { mutableFloatStateOf(1f) }
    var muted by remember { mutableStateOf(false) }
    var loop by remember { mutableStateOf(false) }
    var fill by remember { mutableStateOf(false) }
    val rotated = remember { booleanArrayOf(false) }
    val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

    fun applyAudio() { engine?.volume = if (muted) 0f else volume.coerceIn(0f, 1f) }
    fun applySpeed() { runCatching { engine?.setPlaybackSpeed(speed) } }
    fun applyLoop() { engine?.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { engine?.release() }
            engine = null
            if (rotated[0]) activity?.let { runCatching { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
        }
    }

    // Never decode video behind the home screen: pause on stop, and pick the stream back up on return if it was playing.
    DisposableEffect(engine, lifeOwner) {
        val e = engine
        if (e == null) onDispose {} else {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                        runCatching { if (e.isPlaying) { resumeAfterBackground[0] = true; e.pause() } }
                    }
                    androidx.lifecycle.Lifecycle.Event.ON_START -> {
                        runCatching { if (resumeAfterBackground[0]) { resumeAfterBackground[0] = false; e.play() } }
                    }
                    else -> {}
                }
            }
            lifeOwner.lifecycle.addObserver(obs)
            onDispose { lifeOwner.lifecycle.removeObserver(obs) }
        }
    }

    // Keep the seek bar and play state in step with the player.
    LaunchedEffect(engine, prepared) {
        while (engine != null) {
            val e = engine
            if (e != null && lifeOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                runCatching {
                    if (!dragging) position = e.currentPosition.coerceAtLeast(0L)
                    if (e.duration > 0) duration = e.duration
                    if (e.playbackState == Player.STATE_READY) prepared = true
                    playing = e.isPlaying
                    buffering = e.playbackState == Player.STATE_BUFFERING
                }
            }
            delay(200)
        }
    }

    // Controls fade away while playing; any tap brings them back.
    LaunchedEffect(controls, playing, prepared, error) {
        if (controls && playing && error == null) {
            delay(3800)
            if (playing) controls = false
        }
    }

    fun toggleFullscreen() {
        val act = activity ?: return
        fullscreen = !fullscreen
        if (fullscreen) {
            rotated[0] = true
            runCatching { act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
        } else {
            rotated[0] = false
            runCatching { act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        }
        controls = true
    }

    fun togglePlay() {
        val e = engine ?: return
        runCatching {
            if (e.isPlaying) e.pause()
            else {
                if (e.playbackState == Player.STATE_ENDED) e.seekTo(0)
                e.play()
                applySpeed()
            }
            playing = e.isPlaying
        }
        controls = true
    }

    fun seekTo(ms: Long) {
        val e = engine ?: return
        val to = ms.coerceIn(0L, duration.coerceAtLeast(0L))
        runCatching { e.seekTo(to) }
        position = to
        controls = true
    }

    fun retry() {
        runCatching { engine?.release() }
        engine = null
        prepared = false; playing = false; buffering = false; error = null; duration = 0L; position = 0L
        retryKey++
        controls = true
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            androidx.compose.runtime.key(retryKey) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            setResizeMode(if (fill) AspectRatioFrameLayout.RESIZE_MODE_FILL else AspectRatioFrameLayout.RESIZE_MODE_FIT)
                            val headers = HashMap<String, String>()
                            headers["Accept"] = "*/*"
                            val ua = tab.webView.settings.userAgentString?.takeIf { it.isNotBlank() }
                            if (ua != null) headers["User-Agent"] = ua
                            val ref = r.pageUrl.ifBlank { tab.url }.takeIf { it.startsWith("http") }
                            if (ref != null) {
                                headers["Referer"] = ref
                                runCatching { java.net.URI(ref).let { uri -> headers["Origin"] = uri.scheme + "://" + uri.authority } }
                            }
                            runCatching { android.webkit.CookieManager.getInstance().getCookie(r.url) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { headers["Cookie"] = it }
                            val dataSource = DefaultHttpDataSource.Factory()
                                .setDefaultRequestProperties(headers)
                                .setAllowCrossProtocolRedirects(true)
                                .setConnectTimeoutMs(20_000)
                                .setReadTimeoutMs(45_000)
                                .apply { if (ua != null) setUserAgent(ua) }
                            val exo = ExoPlayer.Builder(ctx)
                                .setMediaSourceFactory(DefaultMediaSourceFactory(ctx).setDataSourceFactory(dataSource))
                                .build()
                            exo.addListener(object : Player.Listener {
                                override fun onPlaybackStateChanged(state: Int) {
                                    when (state) {
                                        Player.STATE_READY -> {
                                            prepared = true; buffering = false; error = null
                                            duration = exo.duration.coerceAtLeast(0L)
                                            applyAudio(); applySpeed(); applyLoop()
                                        }
                                        Player.STATE_BUFFERING -> buffering = true
                                        Player.STATE_ENDED -> { playing = false; position = duration.coerceAtLeast(0L); controls = true }
                                        else -> {}
                                    }
                                }
                                override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                                override fun onPlayerError(e: PlaybackException) {
                                    prepared = false; playing = false; buffering = false
                                    error = "播放失败：" + (e.errorCodeName ?: "未知错误") + "。可重试、下载到本机或用其他播放器打开。"
                                    controls = true
                                }
                            })
                            val item = MediaItem.Builder().setUri(r.url).apply {
                                when {
                                    r.isHls -> setMimeType(MimeTypes.APPLICATION_M3U8)
                                    r.isDash -> setMimeType(MimeTypes.APPLICATION_MPD)
                                }
                            }.build()
                            exo.setMediaItem(item)
                            exo.prepare()
                            exo.playWhenReady = true
                            this.player = exo
                            engine = exo
                        }
                    },
                    update = { view ->
                        view.setResizeMode(if (fill) AspectRatioFrameLayout.RESIZE_MODE_FILL else AspectRatioFrameLayout.RESIZE_MODE_FIT)
                        if (view.player !== engine) view.player = engine
                    },
                )
            }
            // Tapping the picture shows or hides the controls.
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                ) { controls = !controls },
            )
            if (!prepared && error == null) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("正在加载 " + r.displayName, style = AppTheme.type.caption, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                }
            }
            if (buffering && prepared && error == null) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center).size(38.dp))
            }
            error?.let { msg ->
                Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(kindIcon(r.kind), null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(46.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(msg, style = AppTheme.type.callout, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text("也可以下载到本机，或用其他播放器打开。", style = AppTheme.type.caption, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).bounceClick(pressedScale = 0.9f, onClick = { retry() }).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("重试", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
                        }
                        Box(Modifier.height(40.dp).clip(CircleShape).background(c.accent).bounceClick(pressedScale = 0.9f, onClick = { onDownload() }).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Download, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("下载到本机", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
                        }
                        Box(Modifier.height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).bounceClick(pressedScale = 0.9f, onClick = {
                            // Some streams (DRM-free HLS in another app, or a container ExoPlayer lacks) play better elsewhere.
                            val ok = runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(r.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                if (r.mime.isNotBlank()) intent.setDataAndType(Uri.parse(r.url), r.mime)
                                context.startActivity(intent)
                            }.isSuccess
                            if (!ok) localToast(context, "没有可用的外部播放器", android.widget.Toast.LENGTH_SHORT).show()
                        }).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.OpenInNew, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("其他播放器", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
                        }
                    }
                }
            }
            // Paused: a big centre play button.
            if (prepared && !playing && error == null && !buffering && !controls) {
                Box(Modifier.align(Alignment.Center).size(66.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).bounceClick(pressedScale = 0.88f, onClick = { togglePlay() }), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, "播放", tint = Color.White, modifier = Modifier.size(38.dp))
                }
            }
            AnimatedVisibility(
                visible = controls || !playing,
                enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Top bar: name, kind, download and close.
                    Row(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding()
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(r.displayName, style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(kindLabel(r.kind) + (if (r.host.isNotBlank()) " · " + r.host else "") + (if (prepared) " · " + timeText(position) + " / " + timeText(duration) else ""),
                                style = AppTheme.type.caption, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
                        }
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).bounceClick(pressedScale = 0.88f, onClick = onDownload),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Download, "下载", tint = Color.White, modifier = Modifier.size(20.dp)) }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).bounceClick(pressedScale = 0.88f, onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, "关闭", tint = Color.White, modifier = Modifier.size(20.dp)) }
                    }
                    // Bottom controls.
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        val max = duration.coerceAtLeast(1L)
                        val cur = (if (dragging) dragPos.coerceIn(0f, max.toFloat()) else position.toFloat().coerceIn(0f, max.toFloat())).toLong()
                        Slider(
                            value = cur.toFloat(), valueRange = 0f..max.toFloat(),
                            enabled = prepared && error == null,
                            onValueChange = { dragging = true; dragPos = it; controls = true },
                            onValueChangeFinished = {
                                seekTo(dragPos.toLong())
                                dragging = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White, activeTrackColor = c.accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f), disabledActiveTrackColor = Color.White.copy(alpha = 0.2f),
                                disabledInactiveTrackColor = Color.White.copy(alpha = 0.15f), disabledThumbColor = Color.White.copy(alpha = 0.4f),
                            ),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(timeText(cur) + " / " + timeText(duration), style = AppTheme.type.caption, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            PlayerIconButton(Icons.Rounded.Replay10, "后退 10 秒", enabled = prepared) { seekTo(position - 10_000) }
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.20f))
                                    .bounceClick(pressedScale = 0.88f, onClick = { togglePlay() }),
                                contentAlignment = Alignment.Center,
                            ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "暂停" else "播放", tint = Color.White, modifier = Modifier.size(26.dp)) }
                            Spacer(Modifier.width(6.dp))
                            PlayerIconButton(Icons.Rounded.Forward10, "前进 10 秒", enabled = prepared) { seekTo(position + 10_000) }
                            Spacer(Modifier.weight(1f))
                            PlayerIconButton(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (fullscreen) "退出全屏" else "全屏") { toggleFullscreen() }
                        }
                        // Secondary tools: speed, volume/mute, loop, fit/fill, download, copy.
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PlayerChip(Icons.Rounded.Speed, "倍速 " + speedLabel(speed)) {
                                speed = speeds[(speeds.indexOf(speed).coerceAtLeast(0) + 1) % speeds.size]
                                applySpeed(); controls = true
                            }
                            PlayerIconButton(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, if (muted) "取消静音" else "静音", tint = if (muted) Color(0xFFFF9F0A) else Color.White) {
                                muted = !muted; applyAudio(); controls = true
                            }
                            Box(Modifier.width(92.dp)) {
                                Slider(
                                    value = if (muted) 0f else volume, valueRange = 0f..1f,
                                    onValueChange = { volume = it; muted = false; applyAudio(); controls = true },
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White.copy(alpha = 0.85f), inactiveTrackColor = Color.White.copy(alpha = 0.25f)),
                                )
                            }
                            PlayerChip(Icons.Rounded.Repeat, if (loop) "循环开" else "循环关", tint = if (loop) c.accent else Color.White) {
                                loop = !loop; applyLoop(); controls = true
                            }
                            PlayerChip(Icons.Rounded.AspectRatio, if (fill) "画面填充" else "适应画面", tint = if (fill) c.accent else Color.White) {
                                fill = !fill; controls = true
                            }
                            PlayerChip(Icons.Rounded.Download, "下载") { onDownload() }
                            PlayerChip(Icons.Rounded.ContentCopy, "复制地址") { copyAddress(context, r.url) }
                        }
                    }
                }
            }
            // While the controls are hidden (a playing video), the download button and close stay a tap away.
            if (!(controls || !playing)) {
                Row(
                    Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).bounceClick(pressedScale = 0.88f, onClick = onDownload),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Download, "下载", tint = Color.White, modifier = Modifier.size(20.dp)) }
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).bounceClick(pressedScale = 0.88f, onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Close, "关闭", tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

@Composable
private fun PlayerIconButton(icon: ImageVector, label: String, enabled: Boolean = true, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = if (enabled) 0.16f else 0.07f))
            .bounceClick(pressedScale = 0.86f, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(21.dp)) }
}

@Composable
private fun PlayerChip(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.height(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
            .bounceClick(pressedScale = 0.9f, onClick = onClick).padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1)
    }
}

private fun speedLabel(s: Float): String = when (s) {
    0.5f -> "0.5×"
    0.75f -> "0.75×"
    1f -> "1.0×"
    1.25f -> "1.25×"
    1.5f -> "1.5×"
    2f -> "2.0×"
    else -> String.format(java.util.Locale.ROOT, "%.2f×", s)
}
