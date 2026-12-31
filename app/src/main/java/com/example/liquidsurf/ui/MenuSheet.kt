package com.example.liquidsurf.ui

import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Star
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.automirrored.rounded.ChromeReaderMode
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.liquidsurf.data.LocalStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import android.os.SystemClock
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.Dp
import com.example.liquidsurf.ui.glass.GlassBackdrop
import com.example.liquidsurf.ui.glass.GlassStyle
import com.example.liquidsurf.ui.glass.glassSource
import com.example.liquidsurf.ui.glass.glassSourceLive
import com.example.liquidsurf.ui.glass.liquidGlass
import com.example.liquidsurf.ui.glass.rememberGlassBackdrop
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.ui.theme.chromeGlass
import com.example.liquidsurf.web.BrowserModel
import com.example.liquidsurf.web.BrowserTab
import com.example.liquidsurf.web.displayHost

@Composable
internal fun MenuSheet(
    tab: BrowserTab?,
    model: BrowserModel,
    backdrop: GlassBackdrop,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onDownloads: () -> Unit,
    onFind: () -> Unit,
    onSiteSettings: () -> Unit,
    onRecent: () -> Unit,
    onSniffer: () -> Unit,
    onShelf: () -> Unit = {},
) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val library = LocalStore.current.library
    val sync = LocalSync.current
    val translateLang = LocalStore.current.settings.translateLang
    val uiLang = LocalLang.current
    val speakLang = com.example.liquidsurf.ui.Languages.effective(LocalStore.current.settings.appLanguage)
    val hasPage = tab?.isBlank == false
    val bookmarked = hasPage && library.isBookmarked(tab!!.url)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = 0.74f, stiffness = 500f), label = "menuCard")
    Box(
        Modifier
            .fillMaxSize()
            .background(if (c.isDark) Color.Black.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.05f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        // The menu comes out of the ••• it was opened from: downward from a bar at the top, upward from one at the
        // bottom, on that button's side.
        val density = androidx.compose.ui.platform.LocalDensity.current
        val bars = WindowInsets.systemBars
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val place = with(density) {
            PopPlacement.of(PopAnchors.menu, maxWidth.toPx(), maxHeight.toPx(), bars.getTop(this).toFloat(), bars.getBottom(this).toFloat(),
                18.dp.toPx(), 14.dp.toPx())
        }
        val cardW = 252.dp
        Column(
            Modifier
                .offset {
                    val wPx = cardW.roundToPx()
                    androidx.compose.ui.unit.IntOffset(
                        (if (place.fromLeft) place.x else place.x - wPx).toInt(),
                        if (place.down) place.y.toInt() else 0,
                    )
                }
                .then(if (place.down) Modifier else Modifier.align(Alignment.BottomStart).padding(bottom = with(density) { (constraints.maxHeight - place.y).coerceAtLeast(0f).toDp() }))
                .graphicsLayer {
                    alpha = appear
                    val s = 0.85f + 0.15f * appear
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(place.originX, place.originY)
                }
                .width(cardW)
                .heightIn(max = with(density) { place.room.toDp() }.coerceAtMost(540.dp))
                .clip(RoundedCornerShape(22.dp))
                .liquidGlass(backdrop, chromeGlass(c.isDark).copy(blur = 16.dp), corner = 22.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
        ) {
            // The four most used actions, side by side: on a page, the four chosen in Customize Toolbar (hold and
            // drag a tile to reorder them right here; the order is saved); on the Start Page, its places.
            val st = LocalStore.current.settings
            if (!hasPage) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                    QuickAction("New Tab", Icons.Rounded.Add, Modifier.weight(1f)) { onDismiss(); model.newTab(select = true) }
                    QuickAction("Private", Icons.Rounded.VisibilityOff, Modifier.weight(1f)) { onDismiss(); model.newTab(select = true, incognito = true) }
                    QuickAction("Downloads", Icons.Rounded.Download, Modifier.weight(1f)) { onDownloads() }
                    QuickAction("Bookmarks", Icons.Rounded.Bookmarks, Modifier.weight(1f)) { onLibrary() }
                }
            } else {
                MenuQuickRow(
                    actions = st.quickRow,
                    onAction = { q ->
                        when (q) {
                            com.example.liquidsurf.data.QuickAction.NEW_TAB -> { onDismiss(); model.newTab(select = true) }
                            com.example.liquidsurf.data.QuickAction.PRIVATE -> { onDismiss(); model.newTab(select = true, incognito = true) }
                            com.example.liquidsurf.data.QuickAction.SHARE -> { onDismiss(); tab?.let { shareUrl(it) } }
                            com.example.liquidsurf.data.QuickAction.BOOKMARKS, com.example.liquidsurf.data.QuickAction.HISTORY -> onLibrary()
                            com.example.liquidsurf.data.QuickAction.DOWNLOADS -> onDownloads()
                            com.example.liquidsurf.data.QuickAction.FIND -> { onDismiss(); onFind() }
                            com.example.liquidsurf.data.QuickAction.READER -> { onDismiss(); tab?.toggleReader() }
                            com.example.liquidsurf.data.QuickAction.TRANSLATE -> { onDismiss(); tab?.let { translatePage(it, translateLang) } }
                            com.example.liquidsurf.data.QuickAction.DESKTOP -> { onDismiss(); tab?.toggleDesktopSite() }
                            com.example.liquidsurf.data.QuickAction.READ_ALOUD -> { onDismiss(); tab?.let { com.example.liquidsurf.web.PageSpeaker.toggle(it, context, speakLang) } }
                        }
                    },
                    onReorder = { st.updateMenuQuickRow(it) },
                )
                Text(
                    "Hold and drag a tile to reorder",
                    style = AppTheme.type.caption2, color = c.tertiaryLabel,
                    modifier = Modifier.fillMaxWidth().padding(top = 0.dp, bottom = 2.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            MenuDivider()
            // The feature rows below can be held and dragged up/down in any order; the order is saved (Store.menuOrder).
            val speechNow = com.example.liquidsurf.web.PageSpeaker.state
            val menuOrder = com.example.liquidsurf.data.ToolbarConfig.menu(st.menuOrder)
            fun menuVisible(b: com.example.liquidsurf.data.MenuBlock): Boolean = when (b) {
                com.example.liquidsurf.data.MenuBlock.BOOKMARK, com.example.liquidsurf.data.MenuBlock.READING, com.example.liquidsurf.data.MenuBlock.SHELF,
                com.example.liquidsurf.data.MenuBlock.FIND, com.example.liquidsurf.data.MenuBlock.READER,
                com.example.liquidsurf.data.MenuBlock.TRANSLATE, com.example.liquidsurf.data.MenuBlock.DESKTOP,
                com.example.liquidsurf.data.MenuBlock.SNIFFER, com.example.liquidsurf.data.MenuBlock.KERNEL,
                com.example.liquidsurf.data.MenuBlock.SITE_SETTINGS, com.example.liquidsurf.data.MenuBlock.COPY_LINK,
                com.example.liquidsurf.data.MenuBlock.WATCH, com.example.liquidsurf.data.MenuBlock.LOCK,
                com.example.liquidsurf.data.MenuBlock.ADD_HOME, com.example.liquidsurf.data.MenuBlock.PRINT -> hasPage
                com.example.liquidsurf.data.MenuBlock.LISTEN -> hasPage || speechNow != com.example.liquidsurf.web.SpeechState.IDLE
                com.example.liquidsurf.data.MenuBlock.STOP_LISTEN -> speechNow != com.example.liquidsurf.web.SpeechState.IDLE
                com.example.liquidsurf.data.MenuBlock.FORWARD -> !hasPage && tab?.canGoForward == true
                com.example.liquidsurf.data.MenuBlock.RELOAD -> hasPage && !st.barReload
                else -> true
            }
            val blocks = menuOrder.filter { menuVisible(it) }
            var dragBlock by remember { mutableStateOf<com.example.liquidsurf.data.MenuBlock?>(null) }
            var dragY by remember { mutableStateOf(0f) }
            val rects = remember { androidx.compose.runtime.mutableStateMapOf<com.example.liquidsurf.data.MenuBlock, androidx.compose.ui.geometry.Rect>() }
            val nowBlocks = rememberUpdatedState(blocks)
            val nowOrder = rememberUpdatedState(menuOrder)
            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            val hapticsOn = st.hapticFeedback
            blocks.forEachIndexed { index, b ->
                if (index > 0 && menuGroup(b) != menuGroup(blocks[index - 1])) MenuDivider()
                val lifted = dragBlock == b
                val lift by animateFloatAsState(if (lifted) 1.03f else 1f, Motion.bouncy(), label = "menuLift")
                androidx.compose.runtime.key(b) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth()
                            .onGloballyPositioned { rects[b] = it.boundsInRoot() }
                            .graphicsLayer {
                                scaleX = lift; scaleY = lift
                                translationY = if (lifted) dragY else 0f
                                shadowElevation = if (lifted) 16.dp.toPx() else 0f
                                alpha = if (dragBlock != null && !lifted) 0.9f else 1f
                            }
                            .zIndex(if (lifted) 2f else 0f)
                            .pointerInput(b) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragBlock = b; dragY = 0f
                                        if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, drag ->
                                        change.consume()
                                        dragY += drag.y
                                        val cur = nowBlocks.value
                                        val from = cur.indexOf(b)
                                        if (from < 0) return@detectDragGesturesAfterLongPress
                                        val me = rects[b] ?: return@detectDragGesturesAfterLongPress
                                        val center = me.center.y + dragY
                                        val other = cur.firstOrNull { it != b && rects[it]?.let { r -> center >= r.top && center <= r.bottom } == true }
                                        val to = if (other != null) cur.indexOf(other) else -1
                                        if (to >= 0 && to != from) {
                                            st.updateMenuOrder(com.example.liquidsurf.data.ToolbarConfig.moveMenu(nowOrder.value, cur, from, to))
                                            val target = rects[other]
                                            if (target != null) dragY += me.top - target.top
                                            if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = { dragBlock = null; dragY = 0f },
                                    onDragCancel = { dragBlock = null; dragY = 0f },
                                )
                            },
                    ) {
                        when (b) {
                            com.example.liquidsurf.data.MenuBlock.BOOKMARK -> MenuRow(
                                if (bookmarked) "Remove Bookmark" else "Add Bookmark",
                                if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                enabled = hasPage, longPressBounce = false,
                            ) {
                                onDismiss()
                                tab?.let { t -> if (library.isBookmarked(t.url)) library.toggleBookmark(t.url, t.title) else BookmarkPrompts.ask(t.url, t.title) }
                            }
                            com.example.liquidsurf.data.MenuBlock.READING -> {
                                val inReading = hasPage && library.isInReadingList(tab!!.url)
                                MenuRow(if (inReading) "Remove from Reading List" else "Add to Reading List", Icons.Rounded.Bookmarks, enabled = hasPage, longPressBounce = false) {
                                    onDismiss()
                                    tab?.let { t ->
                                        val app = t.webView.context.applicationContext
                                        val url = t.url
                                        if (library.toggleReadingList(url, t.title)) {
                                            // Keep a readable copy for when there is no connection.
                                            com.example.liquidsurf.data.Reader.extract(t.webView) { html -> if (html != null) com.example.liquidsurf.data.Reader.keep(app, url, html) }
                                        } else com.example.liquidsurf.data.Reader.forget(app, url)
                                    }
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.SHELF -> {
                                val shelf = LocalStore.current.bookshelf
                                val onShelf = hasPage && shelf.contains(tab!!.url)
                                MenuRow(if (onShelf) "已在阅读书架 · 打开书架" else "加入阅读书架", Icons.AutoMirrored.Rounded.MenuBook, enabled = hasPage, longPressBounce = false) {
                                    onDismiss()
                                    tab?.let { t ->
                                        if (!shelf.contains(t.url)) {
                                            shelf.add(t.url, t.title, kind = if (t.readerMode) "novel" else "web", source = displayHost(t.url))
                                        }
                                    }
                                    onShelf()
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.FIND -> MenuRow("Find on Page", Icons.Rounded.FindInPage, enabled = hasPage, longPressBounce = false) {
                                onDismiss(); onFind()
                            }
                            com.example.liquidsurf.data.MenuBlock.READER -> MenuRow(
                                if (tab?.readerMode == true) "Hide Reader" else "Show Reader",
                                Icons.AutoMirrored.Rounded.ChromeReaderMode,
                                enabled = hasPage, longPressBounce = false,
                            ) {
                                onDismiss(); tab?.toggleReader()
                            }
                            com.example.liquidsurf.data.MenuBlock.TRANSLATE -> MenuRow("Translate Page", Icons.Rounded.Translate, enabled = hasPage, longPressBounce = false) {
                                onDismiss()
                                tab?.let {
                                    val lang = translateLang.ifBlank { java.util.Locale.getDefault().language.ifBlank { "en" } }
                                    it.load("https://translate.google.com/translate?sl=auto&tl=$lang&u=" + android.net.Uri.encode(it.url))
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.LISTEN -> MenuRow(
                                when (speechNow) {
                                    com.example.liquidsurf.web.SpeechState.PLAYING -> "Pause Listening"
                                    com.example.liquidsurf.web.SpeechState.PAUSED -> "Resume Listening"
                                    else -> "Listen to Page"
                                },
                                Icons.AutoMirrored.Rounded.VolumeUp, enabled = hasPage || speechNow != com.example.liquidsurf.web.SpeechState.IDLE,
                                longPressBounce = false,
                            ) {
                                onDismiss()
                                tab?.let { com.example.liquidsurf.web.PageSpeaker.toggle(it, context, speakLang) }
                            }
                            com.example.liquidsurf.data.MenuBlock.STOP_LISTEN -> MenuRow("Stop Listening", Icons.Rounded.Close, longPressBounce = false) {
                                onDismiss(); com.example.liquidsurf.web.PageSpeaker.stop()
                            }
                            com.example.liquidsurf.data.MenuBlock.DESKTOP -> MenuRow(
                                if (tab?.desktopSite == true) "Request Mobile Site" else "Request Desktop Site",
                                if (tab?.desktopSite == true) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopWindows,
                                enabled = hasPage, longPressBounce = false,
                            ) {
                                onDismiss(); tab?.toggleDesktopSite()
                            }
                            com.example.liquidsurf.data.MenuBlock.SNIFFER -> MenuRow(
                                if (com.example.liquidsurf.web.Sniffer.enabled) "资源嗅探 · " + (tab?.sniffed?.size ?: 0) + " 项" else "资源嗅探（已关闭）",
                                Icons.Rounded.VideoLibrary, enabled = hasPage, longPressBounce = false,
                            ) { onSniffer() }
                            // Lg 自研内核: tap to cycle 智能混合 -> Chromium -> WebKit for this site.
                            com.example.liquidsurf.data.MenuBlock.KERNEL -> MenuRow(
                                "Lg 自研内核 · " + (tab?.engineLabel ?: com.example.liquidsurf.web.HybridKernel.labelOf(com.example.liquidsurf.web.HybridKernel.Mode.AUTO)),
                                Icons.Rounded.Memory, enabled = hasPage, longPressBounce = false,
                            ) {
                                onDismiss()
                                tab?.let { t ->
                                    t.cycleKernel()
                                    localToast(context, "内核已切换：" + I18n.tr(t.engineLabel, uiLang) + "，正在刷新页面", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.SITE_SETTINGS -> MenuRow("Site Settings", Icons.Rounded.Tune, enabled = hasPage, longPressBounce = false) { onSiteSettings() }
                            com.example.liquidsurf.data.MenuBlock.COPY_LINK -> MenuRow("Copy Link", Icons.Rounded.ContentCopy, enabled = hasPage, longPressBounce = false) {
                                onDismiss()
                                tab?.let {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("url", com.example.liquidsurf.web.LinkCleaner.cleanIfEnabled(it.url)))
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.WATCH -> {
                                val watched = hasPage && com.example.liquidsurf.data.PageWatch.isWatched(tab!!.url)
                                MenuRow(if (watched) "Stop Watching This Page" else "Tell Me When This Page Changes", Icons.Rounded.Notifications, enabled = hasPage && tab?.incognito == false, longPressBounce = false) {
                                    onDismiss()
                                    tab?.let { t ->
                                        if (watched) com.example.liquidsurf.data.PageWatch.remove(context, t.url)
                                        else if (com.example.liquidsurf.data.PageWatch.pages.size >= com.example.liquidsurf.data.PageWatch.LIMIT)
                                            localToast(context, "You can watch up to 10 pages", android.widget.Toast.LENGTH_SHORT).show()
                                        else if (com.example.liquidsurf.data.PageWatch.add(context, t.url, t.title)) {
                                            localToast(context, "You'll be told when this page changes", android.widget.Toast.LENGTH_SHORT).show()
                                            // Its text now, to compare with later.
                                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { com.example.liquidsurf.data.PageWatch.checkAll(context.applicationContext) }
                                        }
                                    }
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.LOCK -> MenuRow("Lock to This Tab", Icons.Rounded.Lock, enabled = hasPage, longPressBounce = false) {
                                onDismiss()
                                tab?.let { t ->
                                    Confirm.ask("Lock to This Tab?", "Only this page works, with Back and Forward: no other tabs, menu or settings, and links stay here. Hold the bar and use your fingerprint or screen lock to unlock.", "Lock") { model.lockTo(t) }
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.ADD_HOME -> MenuRow("Add to Home Screen", Icons.Rounded.AddToHomeScreen, enabled = hasPage, longPressBounce = false) {
                                onDismiss(); tab?.let { addToHomeScreenAsync(context, it.url, it.title, it.favicon) }
                            }
                            com.example.liquidsurf.data.MenuBlock.PRINT -> MenuRow("Print / Save as PDF", Icons.Rounded.Print, enabled = hasPage, longPressBounce = false) {
                                onDismiss()
                                tab?.let {
                                    runCatching {
                                        val pm = context.getSystemService(Context.PRINT_SERVICE) as android.print.PrintManager
                                        val name = it.title.ifBlank { "page" }
                                        pm.print(name, it.webView.createPrintDocumentAdapter(name), android.print.PrintAttributes.Builder().build())
                                    }
                                }
                            }
                            com.example.liquidsurf.data.MenuBlock.FORWARD -> MenuRow("Forward", Icons.AutoMirrored.Rounded.ArrowForwardIos, longPressBounce = false) { onDismiss(); tab?.goForwardSmart() }
                            com.example.liquidsurf.data.MenuBlock.LIBRARY -> MenuRow("Bookmarks & History", Icons.Rounded.Bookmarks, longPressBounce = false) { onLibrary() }
                            com.example.liquidsurf.data.MenuBlock.DOWNLOADS -> MenuRow("Downloads", Icons.Rounded.Download, longPressBounce = false) { onDownloads() }
                            com.example.liquidsurf.data.MenuBlock.RECENT -> MenuRow("Recently Closed Tabs", Icons.Rounded.History, enabled = model.recentlyClosed.isNotEmpty(), longPressBounce = false) { onRecent() }
                            com.example.liquidsurf.data.MenuBlock.EXTENSIONS -> MenuRow("Extensions", Icons.Rounded.Extension, longPressBounce = false) { onDismiss(); ExtInstall.openPage?.invoke() }
                            com.example.liquidsurf.data.MenuBlock.SETTINGS -> MenuRow("Settings", Icons.Rounded.Settings, longPressBounce = false) { onSettings() }
                            com.example.liquidsurf.data.MenuBlock.RELOAD -> MenuRow("Reload", Icons.Rounded.Refresh, enabled = hasPage, longPressBounce = false) { onDismiss(); tab?.webView?.reload() }
                        }
                    }
                }
            }
            MenuDivider()
            MenuRow("Close Tab", Icons.Rounded.Close, destructive = true) {
                onDismiss(); tab?.let { model.closeTab(it) }
            }
        }
        }
    }
}

/**
 * The menu's quick row: four tiles that can be reordered by holding one and dragging it sideways. The new order
 * is saved at once (so it persists and syncs like the one set in Customize Toolbar); tiles swap places as the
 * finger crosses them, with a lifted, springy tile and haptic ticks.
 */
@Composable
private fun MenuQuickRow(
    actions: List<com.example.liquidsurf.data.QuickAction>,
    onAction: (com.example.liquidsurf.data.QuickAction) -> Unit,
    onReorder: (List<com.example.liquidsurf.data.QuickAction>) -> Unit,
) {
    val c = AppTheme.colors
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticsOn = LocalStore.current.settings.hapticFeedback
    var dragging by remember { mutableStateOf<com.example.liquidsurf.data.QuickAction?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val rects = remember { androidx.compose.runtime.mutableStateMapOf<com.example.liquidsurf.data.QuickAction, androidx.compose.ui.geometry.Rect>() }
    val nowActions = rememberUpdatedState(actions)
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        actions.forEach { q ->
            androidx.compose.runtime.key(q) {
                val lifted = dragging == q
                val lift by animateFloatAsState(if (lifted) 1.14f else 1f, Motion.bouncy(), label = "quickLift")
                QuickAction(
                    label = q.label,
                    icon = quickIcon(q),
                    modifier = Modifier.weight(1f)
                        .onGloballyPositioned { rects[q] = it.boundsInRoot() }
                        .graphicsLayer {
                            scaleX = lift; scaleY = lift
                            translationX = if (lifted) dragOffset.x else 0f
                            translationY = if (lifted) dragOffset.y else 0f
                            shadowElevation = if (lifted) 14.dp.toPx() else 0f
                        }
                        .then(Modifier.zIndex(if (lifted) 1f else 0f))
                        .pointerInput(q) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragging = q; dragOffset = Offset.Zero
                                    if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    dragOffset += drag
                                    val center = rects[q]?.center?.plus(dragOffset) ?: return@detectDragGesturesAfterLongPress
                                    val list = nowActions.value
                                    val from = list.indexOf(q)
                                    val over = rects.entries.firstOrNull { it.key != q && it.value.contains(center) }?.key
                                    val to = if (over != null) list.indexOf(over) else -1
                                    if (from >= 0 && to >= 0 && to != from) {
                                        onReorder(com.example.liquidsurf.data.ToolbarConfig.moveQuick(list, from, to))
                                        val old = rects[q]; val target = rects[over]
                                        if (old != null && target != null) dragOffset += Offset(old.left - target.left, 0f)
                                        if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = { dragging = null; dragOffset = Offset.Zero },
                                onDragCancel = { dragging = null; dragOffset = Offset.Zero },
                            )
                        },
                    active = lifted,
                ) { onAction(q) }
            }
        }
    }
}

/** An icon with a short name underneath, for the row at the top of the menu. */
@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val tint = if (!enabled) c.tertiaryLabel else if (active) c.accent else c.label
    androidx.compose.foundation.layout.Column(
        modifier.clip(RoundedCornerShape(14.dp)).bounceClick(pressedScale = 0.9f, enabled = enabled, onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(23.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.height(5.dp))
        FitText(label, AppTheme.type.caption, tint, Modifier.fillMaxWidth().padding(horizontal = 2.dp), singleLine = true)
    }
}

@Composable
internal fun MenuDivider() {
    androidx.compose.material3.HorizontalDivider(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        thickness = 0.5.dp,
        color = AppTheme.colors.separator.copy(alpha = 0.5f),
    )
}

/** The visual section a menu block belongs to (a hairline divider is drawn between sections). */
private fun menuGroup(b: com.example.liquidsurf.data.MenuBlock): Int = when (b) {
    com.example.liquidsurf.data.MenuBlock.BOOKMARK, com.example.liquidsurf.data.MenuBlock.READING -> 0
    com.example.liquidsurf.data.MenuBlock.FIND, com.example.liquidsurf.data.MenuBlock.READER,
    com.example.liquidsurf.data.MenuBlock.TRANSLATE, com.example.liquidsurf.data.MenuBlock.LISTEN,
    com.example.liquidsurf.data.MenuBlock.STOP_LISTEN, com.example.liquidsurf.data.MenuBlock.DESKTOP,
    com.example.liquidsurf.data.MenuBlock.SNIFFER, com.example.liquidsurf.data.MenuBlock.KERNEL,
    com.example.liquidsurf.data.MenuBlock.SITE_SETTINGS -> 1
    com.example.liquidsurf.data.MenuBlock.COPY_LINK, com.example.liquidsurf.data.MenuBlock.WATCH,
    com.example.liquidsurf.data.MenuBlock.LOCK, com.example.liquidsurf.data.MenuBlock.ADD_HOME,
    com.example.liquidsurf.data.MenuBlock.PRINT, com.example.liquidsurf.data.MenuBlock.FORWARD -> 2
    else -> 3
}

@Composable
internal fun MenuRow(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    destructive: Boolean = false,
    longPressBounce: Boolean = true,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val tint = when {
        !enabled -> c.tertiaryLabel
        destructive -> Color(0xFFFF453A)
        else -> c.label
    }
    Row(
        Modifier
            .fillMaxWidth()
            .bounceClick(pressedScale = 0.97f, enabled = enabled, longPressBounce = longPressBounce, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = AppTheme.type.callout, color = tint, modifier = Modifier.weight(1f))
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    }
}
