package com.example.liquidsurf.ui

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.draggable
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.MoreVert
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.liquidsurf.data.Bookmark
import com.example.liquidsurf.ui.glass.liquidGlass
import com.example.liquidsurf.data.Backgrounds
import com.example.liquidsurf.data.Favorite
import com.example.liquidsurf.data.LocalStore
import com.example.liquidsurf.ui.glass.glassChip
import com.example.liquidsurf.ui.glass.glassSource
import com.example.liquidsurf.ui.theme.groupFill
import com.example.liquidsurf.ui.theme.softEdge
import com.example.liquidsurf.ui.theme.softFill
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.web.displayHost

/** How far the news feed sheet is open (0..1), shared so the search bar can step aside; plus a "close" request. */
@androidx.compose.runtime.Stable
class FeedState {
    var progress by mutableStateOf(0f)
    var closeRequest by mutableStateOf(0)
}

@Composable
fun StartPage(
    bottomInset: androidx.compose.ui.unit.Dp,
    bookmarks: List<Bookmark>,
    onOpen: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenNewTab: (String) -> Unit,
    feed: FeedState,
    backdrop: com.example.liquidsurf.ui.glass.GlassBackdrop,
    modifier: Modifier = Modifier,
    /**
     * The Start Page of a neighbouring tab, drawn live beside the page in front so a tab swipe shows the real page.
     * It shows the same data but has no side effects on the screen (feed position, edit mode, Back handling, the
     * glass); the same instance becomes the front page when the swipe lands, so nothing is rebuilt.
     */
    preview: Boolean = false,
    /** Room for the address bar when it is at the top of the screen (below the status bar). */
    topInset: androidx.compose.ui.unit.Dp = 0.dp,
    /** Opens the reading shelf (阅读书架) from its fixed card on this page. */
    onOpenShelf: () -> Unit = {},
) {
    val c = AppTheme.colors
    val store = LocalStore.current
    val history = store.library.history
    val reading = store.library.readingList
    val st = store.settings
    val card = if (c.isDark) Color.White.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.72f)
    val cardEdge = if (c.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f)

    // Sites ranked by how often you visit them.
    // Worked out at once when the page is first shown (its tiles are there from the first frame), and off the main
    // thread whenever the history changes after that: thousands of addresses are read for it.
    var ranked by remember { mutableStateOf(rankSites(history.toList())) }
    val rankedAt = remember { intArrayOf(history.size) }
    LaunchedEffect(history.size) {
        if (rankedAt[0] == history.size) return@LaunchedEffect
        rankedAt[0] = history.size
        val visits = history.toList()
        ranked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { rankSites(visits) }
    }
    // "Most Visited": the sites you open most, as big cards.
    val frequent = remember(ranked, st.startFrequentCount) { ranked.take(st.startFrequentCount) }

    var newsRefresh by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val appLang = LocalLang.current
    // News language follows the app unless you picked one; the provider must offer that language.
    val newsLang = if (st.newsLanguage == 0) appLang else Languages.codes.getOrElse(st.newsLanguage) { appLang }.ifEmpty { appLang }
    val newsProvider = com.example.liquidsurf.data.NewsProviders.byId(st.newsProvider)?.takeIf { newsLang in it.feeds }?.id
        ?: com.example.liquidsurf.data.NewsProviders.forLanguage(newsLang).firstOrNull()?.id ?: "china"
    val newsTopics = st.newsTopics.split(',').filter { it.isNotBlank() }
    // "For You": the few words your own browsing keeps coming back to (computed on this device).
    val interests = remember(history.size / 12, newsTopics.contains("FORYOU")) { if (newsTopics.contains("FORYOU")) interestsFrom(history) else emptyList() }
    val newsCfg = com.example.liquidsurf.data.NewsConfig(newsLang, newsProvider, newsTopics, st.newsCount, interests)
    val news by androidx.compose.runtime.produceState<List<com.example.liquidsurf.data.NewsItem>?>(null, newsRefresh, newsCfg, st.startNews) {
        if (!st.startNews) { value = emptyList(); return@produceState }
        value = null                                  // show "Loading…" so a refresh / change is visibly doing something
        value = runCatching { com.example.liquidsurf.data.NewsRepo.load(newsCfg, force = newsRefresh > 0) }.getOrDefault(emptyList())
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sheet = remember { androidx.compose.animation.core.Animatable(0f) }
    if (!preview) {
        LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { sheet.value }.collect { feed.progress = it.coerceIn(0f, 1f) } }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { feed.progress = 0f } }
        LaunchedEffect(feed.closeRequest) { if (feed.closeRequest > 0) sheet.animateTo(0f, androidx.compose.animation.core.spring(0.9f, 300f)) }
    } else LaunchedEffect(Unit) { sheet.snapTo(0f) }   // a neighbour shows its page at rest (feed lowered)

    // The cards and pills take a tint from the wallpaper (none: the plain greys), changing smoothly with it and the theme.
    val washNow = if (st.startWash) com.example.liquidsurf.data.Backgrounds.list.getOrNull(st.startWashStyle) else null
    val tintNow = com.example.liquidsurf.data.StartTints.of(com.example.liquidsurf.data.StartTints.colorOf(washNow), c.isDark)
    val tFill by androidx.compose.animation.animateColorAsState(tintNow?.fill ?: com.example.liquidsurf.ui.theme.softFill(c.isDark), Motion.theme(), label = "startFill")
    val tGroup by androidx.compose.animation.animateColorAsState(tintNow?.group ?: com.example.liquidsurf.ui.theme.groupFill(c.isDark), Motion.theme(), label = "startGroup")
    val tEdge by androidx.compose.animation.animateColorAsState(tintNow?.edge ?: com.example.liquidsurf.ui.theme.softEdge(c.isDark), Motion.theme(), label = "startEdge")
    androidx.compose.runtime.CompositionLocalProvider(LocalStartTint provides com.example.liquidsurf.data.StartTint(tFill, tGroup, tEdge)) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().background(c.background)) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val topGap = 0.dp      // the open feed takes the whole screen
        val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // Resting position: the feed's top (header + the first card's edge) shows just above the search bar.
        val peek = if (st.startNews) 64.dp else 0.dp
        // Resting just above the one-line bar (pill and round buttons) with a little air.
        // (The room the bar leaves at the bottom: none with the bar on top, more with the tab bar.)
        val travel = with(density) { (maxHeight - topGap - bottomInset + 6.dp - peek).toPx() }.coerceAtLeast(1f)
        // The feed comes after everything else: while more of the page is still below the screen, its header
        // is that much further down, and it arrives as you reach the end.
        val pageScroll = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        val screenPx = with(density) { maxHeight.toPx() }
        val belowFold = remember(screenPx) {
            androidx.compose.runtime.derivedStateOf {
                val info = pageScroll.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()
                when {
                    last == null -> 0f
                    last.index < info.totalItemsCount - 1 -> screenPx
                    else -> (last.offset.y + last.size.height + info.afterContentPadding - info.viewportEndOffset).toFloat().coerceAtLeast(0f)
                }
            }
        }
        val sheetSpring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.86f, stiffness = 260f)

        // Pulling up past the end of the Start Page drags the feed up — with resistance, so a flick
        // doesn't throw it open; it commits once you've pulled substantially, then eases almost full-screen.
        val realHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        fun tick() { if (st.hapticFeedback) realHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
        val meter = remember { SpeedMeter() }
        val UserInput = androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput

        /** Move the feed by [delta] (fraction of its travel), ticking when it crosses [mark]. */
        fun nudge(delta: Float, mark: Float) {
            val old = sheet.value
            val v = (old + delta).coerceIn(0f, 1f)
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { sheet.snapTo(v) }
            if ((old < mark) != (v < mark)) tick()
        }
        /** Where the feed would end up if it kept moving for a moment at the release speed. */
        fun projected(vy: Float): Float = sheet.value + (-vy) * 0.09f / travel
        suspend fun settleTo(target: Float, vy: Float) {
            sheet.animateTo(target, sheetSpring, initialVelocity = (-vy * 0.55f / travel).coerceIn(-6f, 6f))
        }

        // Pulling up past the end of the Start Page: slow = it resists, fast = it gives way. The harder and
        // faster you swipe, the less it holds you back — and the release speed counts toward opening.
        val pullUp = remember(travel) {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (source == UserInput && available.y < -0.5f && sheet.value < 1f) {
                        val speed = meter.update(available.y)
                        val give = 0.10f + 0.80f * (speed / 4200f).coerceIn(0f, 1f)          // faster = easier
                        nudge((-available.y) * give * (1f - 0.35f * sheet.value) / travel, 0.3f)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }
                override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (source == UserInput && available.y > 0.5f && sheet.value > 0f) {
                        val speed = meter.update(available.y)
                        nudge(-available.y * (0.3f + 0.6f * (speed / 4200f).coerceIn(0f, 1f)) / travel, 0.3f)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }
                private suspend fun settle(vy: Float) { meter.reset(); settleTo(if (projected(vy) > 0.4f) 1f else 0f, vy) }
                override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    if (sheet.value > 0f && sheet.value < 1f) { settle(available.y); return available }
                    meter.reset(); return androidx.compose.ui.unit.Velocity.Zero
                }
                override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    if (sheet.value > 0f && sheet.value < 1f) settle(available.y)
                    meter.reset(); return androidx.compose.ui.unit.Velocity.Zero
                }
            }
        }
        // The open feed pulled down past its top: same idea — a fast swipe lowers it easily.
        val pullDown = remember(travel) {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (source == UserInput && available.y > 0.5f) {
                        val speed = meter.update(available.y)
                        nudge(-available.y * (0.3f + 0.6f * (speed / 4200f).coerceIn(0f, 1f)) / travel, 0.7f)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }
                override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (source == UserInput && available.y < -0.5f && sheet.value < 1f) {
                        val speed = meter.update(available.y)
                        nudge((-available.y) * (0.3f + 0.6f * (speed / 4200f).coerceIn(0f, 1f)) / travel, 0.7f)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }
                private suspend fun settle(vy: Float) { meter.reset(); settleTo(if (projected(vy) < 0.7f) 0f else 1f, vy) }
                override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    if (sheet.value < 1f) { settle(available.y); return available }
                    meter.reset(); return androidx.compose.ui.unit.Velocity.Zero
                }
                override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                    if (sheet.value < 1f) settle(available.y)
                    meter.reset(); return androidx.compose.ui.unit.Velocity.Zero
                }
            }
        }

        // A neighbour records into its own backdrop: the bars' glass refracts only the page in front.
        val ownBackdrop = com.example.liquidsurf.ui.glass.rememberGlassBackdrop()
        val pageHeight = maxHeight
        Box(Modifier.fillMaxSize().glassSource(if (preview) ownBackdrop else backdrop, c.background)) {
        // Soft, colourful wash behind everything — the page's "wallpaper".
        // Changing it crossfades from the old one to the new one (Motion.theme), never a hard switch.
        androidx.compose.animation.Crossfade(
            targetState = if (st.startWash) st.startWashStyle else -1,
            animationSpec = Motion.theme(),
            label = "wash",
        ) { style ->
            Box(
                Modifier.fillMaxSize().drawBehind {
                    if (style < 0) return@drawBehind
                    val wash = Backgrounds.list.getOrNull(style) ?: Backgrounds.list.firstOrNull() ?: return@drawBehind
                    drawRect(Backgrounds.base(wash, c.background, c.isDark))
                    with(Backgrounds) { paint(wash, c.accent, c.isDark) }
                },
            )
        }
        LazyVerticalGrid(
            state = pageScroll,
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxSize()
                .then(if (st.startNews) Modifier.nestedScroll(pullUp) else Modifier)
                .graphicsLayer {
                    // The page scrolls away above the feed, as one long page.
                    val p = sheet.value.coerceAtLeast(0f)      // moves with the feed, which stops at closed
                    translationY = -p * travel
                    alpha = (1f - p * 1.15f).coerceIn(0f, 1f)
                },
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = bottomInset + 24.dp + peek),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- Header (greeting and date)
            fullSpan {
                Column(Modifier.statusBarsPadding().padding(top = 26.dp + topInset.coerceAtLeast(0.dp))) {
                    val now = remember { java.util.Calendar.getInstance() }
                    val greeting = when (now.get(java.util.Calendar.HOUR_OF_DAY)) {
                        in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; in 18..22 -> "Good evening"; else -> "Good night"
                    }
                    val date = remember(appLang) { java.text.SimpleDateFormat("EEEE, d MMMM", Languages.locale(appLang)).format(java.util.Date()).uppercase(Languages.locale(appLang)) }
                    if (st.startDate) Text(date, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp), color = c.secondaryLabel)
                    if (st.startDate && st.startGreeting) Spacer(Modifier.height(2.dp))
                    if (st.startGreeting) Text(greeting, style = AppTheme.type.largeTitle.copy(fontWeight = FontWeight.Bold), color = c.label)
                }
            }
            // ---- Carry on with what another device was looking at, on the same flat pill.
            store.sync.continuation()?.let { last ->
                fullSpan {
                    val site = com.example.liquidsurf.web.displayHost(last.page.url)
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(CircleShape)
                            .background(startFill())
                            .border(0.75.dp, softEdge(c.isDark), CircleShape)
                            .clickable { store.sync.hideContinuation(last); onOpen(last.page.url) }
                            .padding(start = 14.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SiteIcon(last.page.url, Modifier.size(36.dp), fetch = true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(I18n.continueOn(site, LocalLang.current), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = c.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(I18n.fromDevice(last.device, LocalLang.current), style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        Box(Modifier.size(38.dp).clip(CircleShape).clickable { store.sync.hideContinuation(last) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, "Dismiss", tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            // ---- Pages sent from your other devices: they wait here until opened or dismissed,
            // on a flat pill.
            store.sync.received.toList().forEach { page ->
                fullSpan {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(CircleShape)
                            .background(startFill())
                            .border(0.75.dp, softEdge(c.isDark), CircleShape)
                            .padding(start = 22.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(page.title.ifBlank { page.url }, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = c.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text("${I18n.tr("Sent from", LocalLang.current)} ${page.fromDevice}", style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
                        }
                        Text(
                            "Open", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Bold), color = c.accent,
                            modifier = Modifier.clip(CircleShape).clickable { store.sync.dismiss(page); onOpen(page.url) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        Box(Modifier.size(38.dp).clip(CircleShape).clickable { store.sync.dismiss(page) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, "Dismiss", tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            // ---- Reading shelf (阅读书架): a fixed entry, hidden in Settings → Start Page.
            if (st.startShelf) {
                fullSpan {
                    ShelfEntryCard(onOpen = onOpenShelf, modifier = Modifier.padding(top = 2.dp))
                }
            }
            // ---- Most Visited (big cards tinted by each site's icon colour)
            if (st.startFrequent) {
                fullSpan { Box(Modifier.padding(top = 10.dp)) { SectionHeader("Most Visited", trailing = null) {} } }
                if (frequent.isEmpty()) {
                    fullSpan {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(startGroup()).padding(18.dp)) {
                            Text("Sites you visit often will appear here.", style = AppTheme.type.callout, color = c.secondaryLabel)
                        }
                    }
                } else {
                    items(frequent.size, span = { GridItemSpan(2) }) { i ->
                        FrequentCard(frequent[i]) { onOpen(frequent[i].url) }
                    }
                }
            }

            // ---- Reading List
            if (st.startReading && reading.isNotEmpty()) {
                fullSpan { Box(Modifier.padding(top = 10.dp)) { SectionHeader("Reading List", trailing = null) {} } }
                fullSpan {
                    ListCard(card, cardEdge) {
                        reading.take(st.startReadingCount).forEachIndexed { i, b ->
                            if (i > 0) CardDivider()
                            ListRow(b.title, b.url) { onOpen(b.url) }
                        }
                    }
                }
            }

            // ---- Bookmarks
            if (st.startBookmarks && bookmarks.isNotEmpty()) {
                fullSpan { Box(Modifier.padding(top = 10.dp)) { SectionHeader("Bookmarks", trailing = "See All") { onOpenLibrary() } } }
                fullSpan {
                    ListCard(card, cardEdge) {
                        bookmarks.take(st.startBookmarkCount).forEachIndexed { i, b ->
                            if (i > 0) CardDivider()
                            ListRow(b.title, b.url) { onOpen(b.url) }
                        }
                    }
                }
            }
        }

        // ---- The news feed: its top is visible from the start; pull up (with resistance) to open it.
        // Inside the glass source, so the bars refract the feed as they refract a web page.
        val open by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { sheet.value > 0.5f } }
        if (st.startNews && open) {
            // Tapping the strip of Start Page left at the top lowers the feed.
            Box(
                Modifier.fillMaxWidth().height(topGap + 24.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        scope.launch { sheet.animateTo(0f, sheetSpring) }
                    },
            )
        }
        if (st.startNews) NewsSheet(
            // Opened, its header stops below the status bar and, with the address bar on top, below the bar too.
            statusTop = statusTop + topInset.coerceAtLeast(0.dp),
            news = news,
            height = pageHeight - topGap,
            travel = travel,
            // Never below closed: a flick shut can make the spring dip under 0 for a moment.
            progress = { sheet.value.coerceAtLeast(0f) },
            belowFold = { belowFold.value },
            bottomInset = bottomInset,
            pullDown = pullDown,
            onOpen = onOpen,
            onOpenNewTab = onOpenNewTab,
            onToggle = { scope.launch { sheet.animateTo(if (sheet.value > 0.5f) 0f else 1f, sheetSpring) } },
            onRefresh = { newsRefresh++ },
            // Grabbing the feed's top moves it exactly with your finger — no resistance.
            onDirectDrag = { dy -> scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { sheet.snapTo((sheet.value + dy / -travel).coerceIn(0f, 1f)) } },
            onDirectEnd = { vy ->
                scope.launch {
                    val ahead = sheet.value + (-vy) * 0.12f / travel          // where the finger's momentum is taking it
                    settleTo(if (ahead > 0.5f) 1f else 0f, vy * 1.8f)
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        }
    }
    }
}

private fun timeAgo(t: Long): String {
    if (t <= 0L) return ""
    val m = ((System.currentTimeMillis() - t) / 60_000L).coerceAtLeast(0)
    return when {
        m < 1 -> "now"
        m < 60 -> "${m}m"
        m < 24 * 60 -> "${m / 60}h"
        else -> "${m / (24 * 60)}d"
    }
}

@Composable
private fun NewsArt(item: com.example.liquidsurf.data.NewsItem, modifier: Modifier, big: Boolean) {
    val st = LocalStore.current.settings
    if (st.newsImages && item.image.isNotBlank()) {
        val pic by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(com.example.liquidsurf.data.NewsImages.cached(item.image), item.image) {
            if (value == null) value = com.example.liquidsurf.data.NewsImages.load(item.image)
        }
        val bmp = pic
        if (bmp != null) {
            Image(bmp.asImageBitmap(), null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            return
        }
    }
    val tint = rememberIconColor(item.sourceUrl.ifBlank { "https://news.google.com" }) ?: AppTheme.colors.accent
    Box(
        modifier
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.95f), tint.copy(alpha = 0.50f))))
            .drawBehind {
                // Soft shapes so the art reads as a picture, not a flat swatch.
                drawCircle(Color.White.copy(alpha = 0.10f), radius = size.minDimension * 0.62f, center = Offset(size.width * 0.85f, size.height * 0.15f))
                drawCircle(Color.Black.copy(alpha = 0.08f), radius = size.minDimension * 0.5f, center = Offset(size.width * 0.1f, size.height * 1.0f))
            },
        contentAlignment = Alignment.Center,
    ) {
        SiteIcon(item.sourceUrl, Modifier.size(if (big) 64.dp else 40.dp), corner = if (big) 18.dp else 12.dp, fetch = true, iconPadding = if (big) 9.dp else 6.dp)
    }
}

@Composable
private fun NewsCard(
    item: com.example.liquidsurf.data.NewsItem,
    hero: Boolean,
    first: Boolean,
    last: Boolean,
    onOpen: (String) -> Unit,
    onOpenNewTab: (String) -> Unit,
) {
    val c = AppTheme.colors
    val st = LocalStore.current.settings
    val context = androidx.compose.ui.platform.LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(
        topStart = if (first) 22.dp else 0.dp, topEnd = if (first) 22.dp else 0.dp,
        bottomStart = if (last) 22.dp else 0.dp, bottomEnd = if (last) 22.dp else 0.dp,
    )

    @Composable
    fun Meta() {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Source and time take all the room left of ⋮, which therefore sits at the same place on every card.
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (st.newsShowSource) {
                if (item.sourceUrl.isNotBlank()) {
                    SiteIcon(item.sourceUrl, Modifier.size(18.dp), corner = 5.dp, fetch = true, iconPadding = 2.dp)
                    Spacer(Modifier.width(7.dp))
                }
                Text(item.source, style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                val ago = timeAgo(item.time)
                if (ago.isNotEmpty()) Text("  ·  $ago", style = AppTheme.type.caption, color = c.tertiaryLabel, maxLines = 1, softWrap = false)
            }
            }
            Box {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { menu = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.MoreVert, "More", tint = c.tertiaryLabel, modifier = Modifier.size(20.dp)) }
                if (menu) androidx.compose.material3.DropdownMenu(
                    expanded = true, onDismissRequest = { menu = false },
                    shape = RoundedCornerShape(18.dp), containerColor = c.elevated, tonalElevation = 0.dp, shadowElevation = 12.dp,
                ) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Open in New Tab", style = AppTheme.type.callout, color = c.label) }, onClick = { menu = false; onOpenNewTab(item.link) })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Share", style = AppTheme.type.callout, color = c.label) }, onClick = {
                        menu = false
                        val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, item.link) }
                        runCatching { context.startActivity(android.content.Intent.createChooser(i, trApp(context, "Share")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Copy Link", style = AppTheme.type.callout, color = c.label) }, onClick = {
                        menu = false
                        val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cb.setPrimaryClip(android.content.ClipData.newPlainText("url", item.link))
                    })
                }
            }
        }
    }

    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape).background(startGroup())
            .bounceClick(pressedScale = 0.99f) { onOpen(item.link) },
    ) {
        if (!last) androidx.compose.material3.HorizontalDivider(
            Modifier.align(Alignment.BottomCenter).padding(start = 16.dp), thickness = 0.5.dp, color = c.separator.copy(alpha = 0.5f),
        )
        if (hero && st.newsHero) {
            Column {
                NewsArt(item, Modifier.fillMaxWidth().height(150.dp), big = true)
                Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
                    Text(item.title, style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    Meta()
                }
            }
        } else {
            Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(10.dp))
                    Meta()
                }
                Spacer(Modifier.width(12.dp))
                NewsArt(item, Modifier.size(92.dp).clip(RoundedCornerShape(16.dp)), big = false)
            }
        }
    }
}

@Composable
private fun NewsSheet(
    statusTop: androidx.compose.ui.unit.Dp,
    news: List<com.example.liquidsurf.data.NewsItem>?,
    height: androidx.compose.ui.unit.Dp,
    travel: Float,
    progress: () -> Float,
    belowFold: () -> Float,
    bottomInset: androidx.compose.ui.unit.Dp,
    pullDown: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
    onOpen: (String) -> Unit,
    onOpenNewTab: (String) -> Unit,
    onToggle: () -> Unit,
    onRefresh: () -> Unit,
    onDirectDrag: (Float) -> Unit,
    onDirectEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    // No card of its own: the feed is simply the next part of the page.
    Column(
        modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { translationY = (1f - progress()) * (travel + belowFold()) },
    ) {
        // Header (tap it, or drag it, to open / close)
        Column(
            Modifier
                .draggable(
                    orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                    state = androidx.compose.foundation.gestures.rememberDraggableState { dy -> onDirectDrag(dy) },
                    onDragStopped = { v -> onDirectEnd(v) },
                )
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle),
        ) {
            // Room for the status bar grows as the header arrives at the top.
            androidx.compose.foundation.layout.Spacer(
                Modifier.layout { measurable, constraints ->
                    // Clamped: a negative height would crash the layout.
                    val h = (statusTop.toPx() * progress().coerceIn(0f, 1f)).toInt()
                    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = h))
                    layout(constraints.maxWidth, h) { placeable.place(0, 0) }
                },
            )
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("News Feed", style = AppTheme.type.title2.copy(fontWeight = FontWeight.Bold), color = c.label, modifier = Modifier.weight(1f))
                val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "spin")
                val deg by spin.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(tween(900, easing = androidx.compose.animation.core.LinearEasing)), label = "deg")
                Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onRefresh), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Refresh, "Refresh", tint = c.secondaryLabel, modifier = Modifier.size(22.dp).graphicsLayer { if (news == null) rotationZ = deg })
                }
                Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.KeyboardArrowUp, "Open or close", tint = c.accent, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = progress() * 180f })
                }
            }
        }
        // Stories rise in one after another the first time the feed is opened (or loads while open); never again
        // when you scroll back to them.
        val stagger = remember { Stagger() }
        val opened by remember { androidx.compose.runtime.derivedStateOf { progress() > 0.3f } }
        androidx.compose.foundation.lazy.LazyColumn(
            // At rest only the header shows; the stories fade in as the feed rises (not behind the bars).
            Modifier.fillMaxSize().graphicsLayer { alpha = (progress() * 3f).coerceIn(0f, 1f) }.nestedScroll(pullDown),
            contentPadding = PaddingValues(top = 2.dp, bottom = bottomInset + 24.dp),
        ) {
            when {
                news == null -> item { Text("Loading the news…", style = AppTheme.type.callout, color = c.secondaryLabel, modifier = Modifier.padding(20.dp)) }
                news.isEmpty() -> item { Text("Couldn't load the news. Check your connection and tap refresh.", style = AppTheme.type.callout, color = c.secondaryLabel, modifier = Modifier.padding(20.dp)) }
                else -> items(news.size, key = { "${it}-${news[it].link}" }, contentType = { if (it == 0) 0 else 1 }) { i ->
                    val link = news[i].link
                    val shown = remember(link) { androidx.compose.animation.core.Animatable(if (stagger.seen(link)) 1f else 0f) }
                    LaunchedEffect(link, opened) {
                        if (opened && shown.value < 1f) {
                            kotlinx.coroutines.delay(stagger.delayFor(link, android.os.SystemClock.uptimeMillis()).toLong())
                            shown.animateTo(1f, Motion.standard())
                        }
                    }
                    Box(Modifier.graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 12.dp.toPx() }) {
                        NewsCard(news[i], hero = i == 0, first = i == 0, last = i == news.lastIndex, onOpen = onOpen, onOpenNewTab = onOpenNewTab)
                    }
                }
            }
        }
    }
}

private class FrequentSite(val host: String, val title: String, val url: String)

/** A small pill-shaped button, like the ones beside the tabs. */
@Composable
private fun PillChip(onClick: () -> Unit, content: @Composable () -> Unit) {
    val dark = AppTheme.colors.isDark
    Box(
        Modifier.height(36.dp).clip(CircleShape).background(startFill()).border(0.75.dp, startEdge(), CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun SectionHeader(title: String, trailing: String?, onTrailing: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = c.label, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(
                trailing,
                style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                modifier = Modifier.clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTrailing)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ListCard(card: Color, edge: Color, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(startGroup())) { content() }
}

@Composable
private fun CardDivider() {
    androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = AppTheme.colors.separator.copy(alpha = 0.4f))
}

@Composable
private fun ListRow(title: String, url: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.99f, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteIcon(url, Modifier.size(32.dp), corner = 9.dp, fetch = true, iconPadding = 5.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title.ifBlank { displayHost(url) }, style = AppTheme.type.callout, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(displayHost(url), style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val IconColors = java.util.concurrent.ConcurrentHashMap<String, Color>()

/** Words your own browsing keeps coming back to — the seed for the "For You" news topic. Stays on the device. */
private val StopWords = setOf(
    "google", "youtube", "search", "login", "sign", "home", "page", "about", "with", "from", "that", "this", "your", "what", "which",
    "https", "http", "mobile", "online", "news", "haber", "haberler", "ve", "için", "ile", "olarak", "daha", "nasıl", "nedir", "oder", "nicht",
    "eine", "einer", "über", "sind", "para", "como", "sobre", "desde", "entre", "wikipedia", "reddit", "github", "giriş", "anasayfa",
)

private fun rankSites(history: List<com.example.liquidsurf.data.HistoryEntry>): List<FrequentSite> =
    history.groupBy { displayHost(it.url) }
        .filterKeys { it.isNotBlank() }
        .entries.sortedByDescending { it.value.size }
        .map { (host, visits) ->
            val name = visits.firstOrNull { it.title.isNotBlank() && !it.title.startsWith("about:") }?.title ?: host
            FrequentSite(host, name, visits.first().url)
        }

private fun interestsFrom(history: List<com.example.liquidsurf.data.HistoryEntry>): List<String> {
    val counts = HashMap<String, Int>()
    for (h in history.take(300)) {
        for (w in h.title.lowercase().split(Regex("[^\\p{L}]+"))) {
            if (w.length >= 5 && w !in StopWords) counts[w] = (counts[w] ?: 0) + 1
        }
    }
    return counts.entries.filter { it.value >= 2 }.sortedByDescending { it.value }.take(3).map { it.key }
}

/** A site's average icon colour, used to tint its card. */
@Composable
private fun rememberIconColor(url: String): Color? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val color by androidx.compose.runtime.produceState<Color?>(IconColors[url], url) {
        if (value != null) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val bmp = com.example.liquidsurf.data.FaviconCache.ensure(context, url) ?: return@withContext null
            runCatching {
                val px = android.graphics.Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0)
                Color(px).copy(alpha = 1f)
            }.getOrNull()
        }?.also { IconColors[url] = it }
    }
    return color
}

@Composable
private fun FrequentCard(site: FrequentSite, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(CircleShape)
            .background(startFill())
            .border(0.75.dp, softEdge(c.isDark), CircleShape)
            .bounceClick(pressedScale = 0.96f, onClick = onClick)
            .padding(start = 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteIcon(site.url, Modifier.size(40.dp), corner = 20.dp, fetch = true, soft = true)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val name = com.example.liquidsurf.web.SiteNames.name(site.host)
            Text(name, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(site.host, style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun LazyGridScope.fullSpan(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

/** Measures how fast a drag is moving (px/s, smoothed) from successive scroll deltas. */
private class SpeedMeter {
    private var lastNs = 0L
    private var speed = 0f
    fun update(dy: Float): Float {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.004f, 0.2f)
        lastNs = now
        val inst = kotlin.math.abs(dy) / dt
        speed = if (speed == 0f || dt > 0.12f) inst else speed * 0.55f + inst * 0.45f
        return speed
    }
    fun reset() { lastNs = 0L; speed = 0f }
}

/** Background colour washes for the Start Page. */

/**
 * Staggered first appearances: items starting within 300 ms of each other form one wave, each [Motion.STAGGER] ms
 * after the one before; an item is only ever introduced once ([seen] afterwards).
 */
internal class Stagger {
    private val done = HashSet<String>()
    private var waveStart = Long.MIN_VALUE / 2
    private var inWave = 0

    fun seen(key: String): Boolean = key in done

    /** The delay before [key] appears, asked at [now] (ms); marks it seen. */
    fun delayFor(key: String, now: Long): Int {
        done += key
        if (now - waveStart > 300) { waveStart = now; inWave = 0 }
        return Motion.staggerDelay(inWave++)
    }
}



/** The Start Page's container colours, tinted by its wallpaper (see StartTints); the plain greys without one. */
internal val LocalStartTint = androidx.compose.runtime.compositionLocalOf<com.example.liquidsurf.data.StartTint?> { null }

@Composable
internal fun startFill(): Color = LocalStartTint.current?.fill ?: com.example.liquidsurf.ui.theme.softFill(AppTheme.colors.isDark)
@Composable
internal fun startEdge(): Color = LocalStartTint.current?.edge ?: com.example.liquidsurf.ui.theme.softEdge(AppTheme.colors.isDark)
@Composable
internal fun startGroup(): Color = LocalStartTint.current?.group ?: com.example.liquidsurf.ui.theme.groupFill(AppTheme.colors.isDark)
