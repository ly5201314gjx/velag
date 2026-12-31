package com.example.liquidsurf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.liquidsurf.data.HistorySite
import com.example.liquidsurf.ui.theme.AppTheme

/** Fuzzy website search: every whitespace-separated token must be a substring or an in-order subsequence of a field. */
internal fun fuzzySiteMatch(query: String, vararg fields: String): Boolean {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return true
    return tokens.all { tok -> fields.any { fuzzyOne(tok, it.lowercase()) } }
}

private fun fuzzyOne(token: String, text: String): Boolean {
    if (text.contains(token)) return true
    var i = 0
    for (ch in text) if (i < token.length && ch == token[i]) i++
    return i == token.length
}

/** The websites matching [query], best matches first (prefix matches, then most visited). */
internal fun filterHistorySites(sites: List<HistorySite>, query: String): List<HistorySite> {
    val q = query.trim()
    if (q.isEmpty()) return sites
    return sites.filter { fuzzySiteMatch(q, it.host, it.title) }.sortedWith(
        compareByDescending<HistorySite> { it.host.startsWith(q, true) || it.title.startsWith(q, true) }
            .thenByDescending { it.count }
            .thenBy { it.host },
    )
}

/** Time ranges offered when clearing browsing data or history. */
internal val HistoryRanges = listOf(
    "Last Hour" to 3_600_000L,
    "3 Hours" to 10_800_000L,
    "12 Hours" to 43_200_000L,
    "24 Hours" to 86_400_000L,
    "7 Days" to 604_800_000L,
    "All Time" to 0L,
)

/** A searchable, multi-select list of the websites found in the history. */
@Composable
internal fun SitePickerDialog(
    sites: List<HistorySite>,
    selected: Set<String>,
    onSelected: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = AppTheme.colors
    var query by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf(selected) }
    val shown = remember(sites, query) { filterHistorySites(sites, query) }
    val allShownPicked = shown.isNotEmpty() && shown.all { it.host in draft }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 22.dp, vertical = 20.dp).widthIn(max = 520.dp).fillMaxWidth()
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(if (c.isDark) c.elevated else c.background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(18.dp),
        ) {
            Text("Choose Websites", style = AppTheme.type.title3, color = c.label)
            Spacer(Modifier.height(4.dp))
            Text("Search by site name or address, then pick the sites to clear.", style = AppTheme.type.footnote, color = c.secondaryLabel)
            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (c.isDark) Color.White.copy(0.08f) else Color.Black.copy(0.05f))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.tertiaryLabel, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.weight(1f),
                    textStyle = AppTheme.type.callout.copy(color = c.label), cursorBrush = SolidColor(c.accent),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Search websites", style = AppTheme.type.callout, color = c.tertiaryLabel, maxLines = 1)
                        inner()
                    },
                )
                if (query.isNotEmpty()) {
                    Text("Clear", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                        modifier = Modifier.clip(CircleShape).clickable { query = "" }.padding(horizontal = 6.dp, vertical = 4.dp))
                }
            }
            Spacer(Modifier.height(10.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (allShownPicked) "Select None" else "Select All", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                    modifier = Modifier.clip(CircleShape).clickable {
                        draft = if (allShownPicked) draft - shown.map { it.host }.toSet() else draft + shown.map { it.host }
                    }.padding(vertical = 6.dp, horizontal = 4.dp))
                Spacer(Modifier.weight(1f))
                Text("已选 " + draft.size + " 个网站", style = AppTheme.type.footnote, color = c.secondaryLabel)
            }
            Spacer(Modifier.height(4.dp))

            if (shown.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 140.dp), contentAlignment = Alignment.Center) {
                    Text("No matching websites", style = AppTheme.type.subhead, color = c.secondaryLabel)
                }
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    items(shown, key = { it.host }) { s ->
                        val on = s.host in draft
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { draft = if (on) draft - s.host else draft + s.host }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (on) c.accent else Color.Transparent)
                                    .border(1.5.dp, if (on) c.accent else c.separator, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                            Spacer(Modifier.width(11.dp))
                            SiteIcon("https://" + s.host, Modifier.size(32.dp), corner = 8.dp, iconPadding = 4.dp)
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.host, style = AppTheme.type.callout, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.title + " · " + s.count + " 条记录", style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton("Cancel", filled = false, tint = c.label, modifier = Modifier.weight(1f), onClick = onDismiss)
                DialogButton(if (draft.isEmpty()) "完成" else "完成（" + draft.size + "）", filled = true, tint = c.accent, modifier = Modifier.weight(1f)) {
                    onSelected(draft); onDismiss()
                }
            }
        }
    }
}

/**
 * Clear history by time range or by specific websites (chosen from a searchable list).
 * [onClear] gets the range in milliseconds (0 = all time) and the chosen hosts (empty = every website).
 */
@Composable
internal fun HistoryClearDialog(
    sites: List<HistorySite>,
    onDismiss: () -> Unit,
    onClear: (sinceMillis: Long, hosts: Set<String>) -> Unit,
) {
    val c = AppTheme.colors
    var rangeIdx by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var pickerOpen by remember { mutableStateOf(false) }
    val any = sites.isNotEmpty() || rangeIdx >= 0
    val bySite = picked.isNotEmpty()

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 26.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(if (c.isDark) c.elevated else c.background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
        ) {
            Text("Clear History", style = AppTheme.type.title3, color = c.label)
            Spacer(Modifier.height(4.dp))
            Text("Pick a time range, or choose specific websites to clear.", style = AppTheme.type.footnote, color = c.secondaryLabel)
            Spacer(Modifier.height(14.dp))

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryRanges.forEachIndexed { i, (label, _) ->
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
                            .clickable { rangeIdx = i; picked = emptySet() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(label, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                            color = if (sel) Color.White else if (bySite) c.tertiaryLabel else c.label, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (c.isDark) Color.White.copy(0.06f) else Color.Black.copy(0.04f))
                    .clickable { pickerOpen = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Specific Websites", style = AppTheme.type.callout, color = c.label)
                    Text(
                        when {
                            picked.isEmpty() -> "全部网站（" + sites.size + "）"
                            picked.size == 1 -> picked.first()
                            else -> "已选 " + picked.size + " 个网站"
                        },
                        style = AppTheme.type.footnote, color = if (bySite) c.accent else c.secondaryLabel,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(if (picked.isEmpty()) "Choose" else "Change", style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.accent,
                    modifier = Modifier.clip(CircleShape).padding(horizontal = 6.dp, vertical = 4.dp))
            }
            if (bySite) {
                Spacer(Modifier.height(8.dp))
                Text("Every visit to the selected websites is cleared, whatever the time range.", style = AppTheme.type.caption, color = c.secondaryLabel)
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton("Cancel", filled = false, tint = c.label, modifier = Modifier.weight(1f), onClick = onDismiss)
                DialogButton("Clear", filled = true, tint = Color(0xFFFF453A), enabled = any, modifier = Modifier.weight(1f)) {
                    val millis = if (bySite) 0L else HistoryRanges[rangeIdx].second
                    onClear(millis, picked)
                }
            }
        }

        if (pickerOpen) {
            SitePickerDialog(sites = sites, selected = picked, onSelected = { picked = it }, onDismiss = { pickerOpen = false })
        }
    }
}
