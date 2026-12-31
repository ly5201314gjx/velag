package com.example.liquidsurf.ui

import android.content.Intent
import androidx.compose.material.icons.rounded.ContentCopy
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Close
import com.example.liquidsurf.data.UpdateState
import com.example.liquidsurf.data.UpdateManager
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.HelpOutline
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import com.example.liquidsurf.ui.glass.GlassBackdrop
import com.example.liquidsurf.ui.glass.liquidGlass
import com.example.liquidsurf.ui.theme.chromeGlass
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.liquidsurf.web.CustomSearchIndex
import com.example.liquidsurf.web.SitePrefs
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.liquidsurf.data.LocalStore
import com.example.liquidsurf.ui.theme.AccentPalette
import com.example.liquidsurf.ui.theme.AppTheme
import com.example.liquidsurf.web.BrowserModel
import com.example.liquidsurf.web.SearchEngines
import com.example.liquidsurf.web.syncWebPrefs

// ---------------------------------------------------------------- clear dialog

/** The Settings screen's glass backdrop: cards refract the same ambient page as the browser's bottom bar. */
internal val LocalSettingsBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

internal val ClearRanges = HistoryRanges

@Composable
internal fun ClearDataDialog(
    onDismiss: () -> Unit,
    onClear: (history: Boolean, cookies: Boolean, cache: Boolean, since: Long, everywhere: Boolean, sites: Set<String>) -> Unit,
) {
    val c = AppTheme.colors
    val store = LocalStore.current
    var history by remember { mutableStateOf(true) }
    var cookies by remember { mutableStateOf(true) }
    var cache by remember { mutableStateOf(true) }
    var rangeIdx by remember { mutableStateOf(0) }
    var everywhere by remember { mutableStateOf(false) }
    var sites by remember { mutableStateOf(emptySet<String>()) }
    var pickerOpen by remember { mutableStateOf(false) }
    val historySites = remember(store.library.history.size) { store.library.historySites() }
    val bySite = sites.isNotEmpty()
    val any = history || cookies || cache

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 30.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(if (c.isDark) c.elevated else c.background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
        ) {
            Text("Clear Browsing Data", style = AppTheme.type.title3, color = c.label)
            Spacer(Modifier.height(4.dp))
            Text("Choose a time range and what to remove.", style = AppTheme.type.footnote, color = c.secondaryLabel)
            Spacer(Modifier.height(14.dp))

            // Time range chips.
            Row(
                Modifier.fillMaxWidth().edgeFadeScroll(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClearRanges.forEachIndexed { i, (label, _) ->
                    val sel = i == rangeIdx && !bySite
                    Box(
                        Modifier.clip(CircleShape)
                            .background(
                                when {
                                    sel -> c.accent
                                    bySite -> if (c.isDark) Color.White.copy(0.04f) else Color.Black.copy(0.03f)
                                    else -> if (c.isDark) Color.White.copy(0.08f) else Color.Black.copy(0.05f)
                                },
                            )
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { rangeIdx = i; sites = emptySet() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(label, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                            color = if (sel) Color.White else if (bySite) c.tertiaryLabel else c.label, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (history) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (c.isDark) Color.White.copy(0.06f) else Color.Black.copy(0.04f))
                        .clickable { pickerOpen = true }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Specific Websites", style = AppTheme.type.callout, color = c.label)
                        Text(
                            when {
                                sites.isEmpty() -> "All websites (" + historySites.size + ")"
                                sites.size == 1 -> sites.first()
                                else -> sites.size.toString() + " websites selected"
                            },
                            style = AppTheme.type.footnote, color = if (bySite) c.accent else c.secondaryLabel,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    Text(if (sites.isEmpty()) "Choose" else "Change", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                        modifier = Modifier.clip(CircleShape).padding(horizontal = 6.dp, vertical = 4.dp))
                }
            }
            Spacer(Modifier.height(14.dp))

            CheckRow("History", "${store.library.history.size} entries", history) { history = !history }
            CheckRow("Cookies & Site Data", "Signs you out of sites", cookies) { cookies = !cookies }
            CheckRow("Cached Files", "Images and files saved for speed", cache) { cache = !cache }
            if (cookies || cache) {
                val ranged = !bySite && ClearRanges[rangeIdx].second > 0L
                val note = when {
                    !ranged -> null
                    cookies && !com.example.liquidsurf.web.PrivateProfile.siteCookies ->
                        "Your Android System WebView is too old to clear cookies by time, so they are cleared completely. Update it to use the time range."
                    cookies -> "Cookies are removed for the sites you visited in this time range. Cached files are always cleared completely, because the web engine can't clear them by time."
                    else -> "Cached files are always cleared completely, because the web engine can't clear them by time."
                }
                if (note != null) Text(note, style = AppTheme.type.caption, color = c.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
            }
            if (bySite) {
                Text("Every visit to the selected websites is cleared, whatever the time range.", style = AppTheme.type.caption, color = c.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
            }
            if (history && store.sync.signedIn) {
                Spacer(Modifier.height(12.dp))
                Text("Clear history from", style = AppTheme.type.footnote, color = c.secondaryLabel)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogButton("This Phone", filled = !everywhere, tint = if (!everywhere) c.accent else c.label, modifier = Modifier.weight(1f)) { everywhere = false }
                    DialogButton("All Devices", filled = everywhere, tint = if (everywhere) c.accent else c.label, modifier = Modifier.weight(1f)) { everywhere = true }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton("Cancel", filled = false, tint = c.label, modifier = Modifier.weight(1f), onClick = onDismiss)
                DialogButton("Clear", filled = true, tint = Color(0xFFFF453A), enabled = any, modifier = Modifier.weight(1f)) {
                    val millis = if (bySite) 0L else ClearRanges[rangeIdx].second
                    val since = if (millis == 0L) 0L else System.currentTimeMillis() - millis
                    onClear(history, cookies, cache, since, everywhere, sites)
                }
            }
        }
        if (pickerOpen) {
            SitePickerDialog(sites = historySites, selected = sites, onSelected = { sites = it }, onDismiss = { pickerOpen = false })
        }
    }
}

@Composable
internal fun CheckRow(title: String, subtitle: String, checked: Boolean, onToggle: () -> Unit) {
    val c = AppTheme.colors
    val fill by animateColorAsState(if (checked) c.accent else Color.Transparent, Motion.quick(), label = "checkFill")
    val edge by animateColorAsState(if (checked) c.accent else c.separator, Motion.quick(), label = "checkEdge")
    val pop by animateFloatAsState(if (checked) 1f else 0.92f, Motion.bouncy(), label = "checkPop")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).bounceClick(pressedScale = 0.97f, onClick = onToggle).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).graphicsLayer { scaleX = pop; scaleY = pop }.clip(CircleShape).background(fill)
                .border(1.5.dp, edge, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.callout, color = c.label)
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
    }
}

@Composable
internal fun DialogButton(label: String, filled: Boolean, tint: Color, modifier: Modifier = Modifier, enabled: Boolean = true, height: androidx.compose.ui.unit.Dp = 46.dp, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val fill by animateColorAsState(
        when {
            !enabled -> if (c.isDark) Color.White.copy(0.06f) else Color.Black.copy(0.05f)
            filled -> tint.copy(alpha = 0.18f)
            else -> if (c.isDark) Color.White.copy(0.10f) else Color.White.copy(0.62f)
        },
        Motion.quick(), label = "dialogButtonFill",
    )
    val edge = if (filled && enabled) tint.copy(alpha = 0.34f) else c.separator.copy(alpha = if (c.isDark) 0.35f else 0.22f)
    Box(
        modifier.height(height).clip(shape).background(fill).border(0.6.dp, edge, shape)
            .bounceClick(pressedScale = 0.94f, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = AppTheme.type.headline, color = if (enabled) tint else c.tertiaryLabel)
    }
}

/**
 * The app's own dialog, for pages that sit inside a list: the dimmed screen and rounded card of Clear Browsing Data,
 * in a window of its own so it can be opened from anywhere. [actions] are [DialogButton]s, one [Row] per line.
 */
@Composable
internal fun AppDialog(
    onDismiss: () -> Unit,
    title: String,
    message: String? = null,
    /** Shows a secret: kept out of screenshots and the recent-apps picture, and not closed by a tap beside it. */
    secret: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {},
    actions: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val c = AppTheme.colors
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false, dismissOnClickOutside = !secret,
            securePolicy = if (secret) androidx.compose.ui.window.SecureFlagPolicy.SecureOn else androidx.compose.ui.window.SecureFlagPolicy.Inherit,
        ),
    ) {
        // The same dimming as the other dialogs, not the system's heavier one.
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect { window?.setDimAmount(0.32f) }
        Column(
            Modifier.padding(horizontal = 30.dp, vertical = 16.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(if (c.isDark) c.elevated else c.background)
                .padding(20.dp),
        ) {
            // Too long for the screen (a phone on its side, large text): the words scroll, the buttons stay in reach.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(title, style = AppTheme.type.title3, color = c.label)
                if (message != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(message, style = AppTheme.type.footnote, color = c.secondaryLabel)
                }
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
            }
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { actions() }
        }
    }
}

// ---------------------------------------------------------------- building blocks

@Composable
internal fun GroupLabel(text: String) {
    Text(
        I18n.header(text, LocalLang.current),
        style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        color = AppTheme.colors.secondaryLabel,
        modifier = Modifier.padding(start = Gutter + 4.dp, end = Gutter, top = 22.dp, bottom = 7.dp),
    )
}

@Composable
internal fun Group(content: @Composable () -> Unit) {
    val c = AppTheme.colors
    val backdrop = LocalSettingsBackdrop.current
    val shape = RoundedCornerShape(20.dp)
    val base = Modifier.padding(horizontal = Gutter).fillMaxWidth().clip(shape)
    val card = if (backdrop != null) {
        // The same liquid-glass material and clarity as the browser's bottom bar.
        base.liquidGlass(backdrop, chromeGlass(c.isDark), corner = 20.dp)
    } else {
        base.background(if (c.isDark) c.elevated else c.background)
    }
    Column(card) { content() }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = AppTheme.colors.separator.copy(alpha = 0.5f))
}

@Composable
internal fun PaddedRow(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
internal fun ActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    destructive: Boolean = false,
    chip: Color? = null,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val tint = if (destructive) Color(0xFFFF453A) else c.label
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.97f, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chip != null && icon != null) {
            // One unified accent tone instead of a different colour per row.
            Box(
                Modifier.size(30.dp).clip(shape)
                    .background(c.accent.copy(alpha = if (c.isDark) 0.24f else 0.13f))
                    .border(0.6.dp, c.accent.copy(alpha = 0.28f), shape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = if (destructive) Color(0xFFFF453A) else c.accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(13.dp))
        }
        Text(label, style = AppTheme.type.callout, color = tint, modifier = Modifier.weight(1f))
        if (chip == null && icon != null) Icon(icon, null, tint = if (destructive) tint else c.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

/** The iOS-style switch used across Settings: springy thumb, unified accent track, q-弹 press. */
@Composable
internal fun GlassSwitch(checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    val c = AppTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val track by animateColorAsState(
        if (checked) c.accent else if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f),
        Motion.quick(), label = "switchTrack",
    )
    val thumbX by animateDpAsState(if (checked) 20.dp else 0.dp, Motion.bouncy(), label = "switchThumb")
    val press by animateFloatAsState(if (pressed && enabled) 1.13f else 1f, Motion.press(), label = "switchPress")
    Box(
        Modifier.width(51.dp).height(31.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(CircleShape).background(track)
            .border(0.5.dp, if (c.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f), CircleShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, interactionSource = source, indication = null, onValueChange = onCheckedChange)
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = thumbX).size(27.dp)
                .graphicsLayer { scaleX = press; scaleY = press }
                .clip(CircleShape).background(Color.White)
                .border(0.5.dp, Color.Black.copy(alpha = 0.08f), CircleShape),
        )
    }
}

@Composable
internal fun ToggleRow(title: String, subtitle: String? = null, checked: Boolean, enabled: Boolean = true, onToggle: (Boolean) -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.985f, enabled = enabled) { if (enabled) onToggle(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Air between the words and the switch, so a long subtitle never runs into it.
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = AppTheme.type.callout, color = if (enabled) c.label else c.tertiaryLabel)
            if (subtitle != null) Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
        GlassSwitch(checked = checked, enabled = enabled, onCheckedChange = onToggle)
    }
}

@Composable
internal fun RadioRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val ring by animateColorAsState(if (selected) c.accent else c.tertiaryLabel, Motion.quick(), label = "radioRing")
    val dot by animateFloatAsState(if (selected) 1f else 0f, Motion.bouncy(), label = "radioDot")
    Row(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.97f, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = AppTheme.type.callout, color = c.label)
            // A row without a subtitle is one line, centred (no empty line under it).
            if (subtitle.isNotEmpty()) Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
        Box(Modifier.size(22.dp).clip(CircleShape).border(1.6.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(12.dp).graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }
                    .clip(CircleShape).background(c.accent),
            )
        }
    }
}

@Composable
internal fun SegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = AppTheme.colors
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticsOn = com.example.liquidsurf.data.LocalStore.current.settings.hapticFeedback
    // The accent pill slides to the chosen option (spring); the labels change colour as it passes.
    val pos by androidx.compose.animation.core.animateFloatAsState(selected.toFloat(), Motion.soft(), label = "segment")
    val trackShape = RoundedCornerShape(14.dp)
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().height(42.dp).clip(trackShape)
            .background(if (c.isDark) Color.White.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.55f))
            .border(0.6.dp, if (c.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f), trackShape)
            .padding(3.dp),
    ) {
        val n = options.size.coerceAtLeast(1)
        val gap = 3.dp
        val cell = (maxWidth - gap * (n - 1)) / n
        val pillShape = RoundedCornerShape(11.dp)
        Box(
            Modifier
                .graphicsLayer { translationX = segmentPillX(pos, cell.toPx(), gap.toPx()) }
                .width(cell).fillMaxHeight().clip(pillShape)
                .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(c.accent, Color.White, 0.14f), c.accent)))
                .border(0.5.dp, Color.White.copy(alpha = 0.22f), pillShape),
        )
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            options.forEachIndexed { i, label ->
                val on = (1f - kotlin.math.abs(pos - i)).coerceIn(0f, 1f)
                Box(
                    Modifier.weight(1f).fillMaxSize()
                        .bounceClick(pressedScale = 0.92f) {
                            if (i != selected && hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onSelect(i)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    FitText(label, AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), androidx.compose.ui.graphics.lerp(c.label, Color.White, on), Modifier.fillMaxWidth().padding(horizontal = 4.dp))
                }
            }
        }
    }
}

/** Where the segmented control's pill sits for a (possibly in-between) position [pos]: cells [cell] wide, [gap] apart. */
internal fun segmentPillX(pos: Float, cell: Float, gap: Float): Float = pos * (cell + gap)
