package com.example.liquidsurf.hostile

import android.content.Context
import com.example.liquidsurf.data.HistoryEntry
import com.example.liquidsurf.data.Library
import com.example.liquidsurf.data.QuickAction
import com.example.liquidsurf.data.ToolbarConfig
import com.example.liquidsurf.data.formatDownloadEta
import com.example.liquidsurf.data.formatDownloadDate
import com.example.liquidsurf.data.formatDownloadSize
import com.example.liquidsurf.data.formatDownloadSpeed
import com.example.liquidsurf.data.dedupeDownloadName
import com.example.liquidsurf.ui.HistoryRanges
import com.example.liquidsurf.ui.filterHistorySites
import com.example.liquidsurf.ui.fuzzySiteMatch
import com.example.liquidsurf.ui.historyForHost
import com.example.liquidsurf.ui.historyForPage
import com.example.liquidsurf.ui.historyForQuery
import com.example.liquidsurf.ui.recentSearches
import com.example.liquidsurf.web.Pip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.UUID

/** 2.4.0: history clearing by site/range, search dropdown helpers, quick-row reorder, PiP gate, download formatting. */
@RunWith(RobolectricTestRunner::class)
class V24FeaturesTest {
    private fun ctx(): Context = RuntimeEnvironment.getApplication()
    private fun freshLibrary(): Library {
        val prefs = ctx().getSharedPreferences("t-" + UUID.randomUUID(), Context.MODE_PRIVATE)
        return Library(ctx(), prefs, "h-${UUID.randomUUID()}.db")
    }

    @Test fun historyRangesCoverRequestedSpans() {
        assertEquals(
            listOf("Last Hour", "3 Hours", "12 Hours", "24 Hours", "7 Days", "All Time"),
            HistoryRanges.map { it.first },
        )
        assertEquals(3_600_000L, HistoryRanges[0].second)
        assertEquals(10_800_000L, HistoryRanges[1].second)
        assertEquals(43_200_000L, HistoryRanges[2].second)
        assertEquals(86_400_000L, HistoryRanges[3].second)
        assertEquals(604_800_000L, HistoryRanges[4].second)
        assertEquals(0L, HistoryRanges[5].second)
    }

    @Test fun fuzzySiteSearchMatchesSubsequencesAndTokens() {
        assertTrue(fuzzySiteMatch("", "github.com", "GitHub"))
        assertTrue(fuzzySiteMatch("ghb", "github.com", "GitHub"))
        assertTrue(fuzzySiteMatch("git hub", "github.com", "GitHub"))
        assertTrue(fuzzySiteMatch("新闻", "news.sina.com.cn", "新浪新闻"))
        assertFalse(fuzzySiteMatch("zzz", "github.com", "GitHub"))
        assertFalse(fuzzySiteMatch("comx", "github.com", "GitHub"))
        val sites = listOf(
            com.example.liquidsurf.data.HistorySite("news.sina.com.cn", "新浪新闻", 12, 3L),
            com.example.liquidsurf.data.HistorySite("github.com", "GitHub", 5, 2L),
            com.example.liquidsurf.data.HistorySite("sina.com.cn", "新浪", 30, 1L),
        )
        val filtered = filterHistorySites(sites, "sina")
        assertEquals(listOf("sina.com.cn", "news.sina.com.cn"), filtered.map { it.host })
        assertEquals(sites, filterHistorySites(sites, "  "))
    }

    @Test fun clearHistoryBySiteAndTimeRange() {
        val lib = freshLibrary()
        lib.addHistory("https://a.example/one", "A one")
        lib.addHistory("https://b.example/two", "B two")
        lib.addHistory("https://a.example/three", "A three")
        assertEquals(2, lib.historySites().first { it.host == "a.example" }.count)
        lib.clearHistory(0L, setOf("a.example"))
        assertEquals(listOf("b.example"), lib.history.map { it.url.substringAfter("https://").substringBefore('/') })
        // A future cutoff removes nothing; the past cutoff removes everything.
        lib.clearHistory(System.currentTimeMillis() + 60_000L)
        assertEquals(1, lib.history.size)
        lib.clearHistory(System.currentTimeMillis() - 60_000L)
        assertTrue(lib.history.isEmpty())
    }

    @Test fun addBookmarkPlacesItInChosenFolder() {
        val lib = freshLibrary()
        lib.addFolder("News")
        assertTrue(lib.addBookmark("https://example.com/a", "A", "news"))
        assertFalse(lib.addBookmark("https://example.com/a", "A again", "News"))
        assertEquals("News", lib.bookmarks.single().folder)
        assertTrue(lib.addBookmark("https://example.com/b", "B", null))
        assertEquals("", lib.bookmarks.first { it.url.endsWith("/b") }.folder)
        assertTrue(lib.addBookmark("https://example.com/c", "C", "Reading"))
        assertTrue("Reading" in lib.folders())
    }

    @Test fun searchHistoryHelpers() {
        val history = listOf(
            HistoryEntry("https://www.google.com/search?q=kotlin+news", "kotlin news - Google", 5),
            HistoryEntry("https://github.com/org/repo", "Repo", 4),
            HistoryEntry("https://github.com/org/repo/issues", "Issues", 3),
            HistoryEntry("https://news.sina.com.cn/", "新浪", 2),
            HistoryEntry("https://www.google.com/search?q=kotlin+news", "again", 1),
        )
        assertEquals(listOf("kotlin news"), recentSearches(history))
        assertEquals(2, historyForQuery(history, "Kotlin News").size)
        assertEquals(0, historyForQuery(history, "other").size)
        assertEquals(1, historyForPage(history, "https://github.com/org/repo").size)
        assertEquals(2, historyForPage(history, "https://github.com").size)
        assertEquals(1, historyForHost(history, "news.sina.com.cn").size)
    }

    @Test fun quickRowHasNoFavoriteAndReorderPersistsOrder() {
        assertFalse(QuickAction.entries.any { it.id == "favorite" })
        assertEquals(4, ToolbarConfig.DEFAULT_QUICK.size)
        // Stored rows from older versions lose the removed "favorite" action and are repaired to four.
        val repaired = ToolbarConfig.quick("newtab,favorite,private,share")
        assertEquals(4, repaired.size)
        assertEquals(4, repaired.toSet().size)
        val moved = ToolbarConfig.moveQuick(ToolbarConfig.DEFAULT_QUICK, 0, 3)
        assertEquals(ToolbarConfig.DEFAULT_QUICK[1], moved[0])
        assertEquals(ToolbarConfig.DEFAULT_QUICK[0], moved[3])
        assertEquals(ToolbarConfig.DEFAULT_QUICK, ToolbarConfig.moveQuick(ToolbarConfig.DEFAULT_QUICK, 2, 2))
        assertEquals(ToolbarConfig.DEFAULT_QUICK, ToolbarConfig.moveQuick(ToolbarConfig.DEFAULT_QUICK, -1, 9))
    }

    @Test fun pipOnlyForPlayingSniffedMedia() {
        assertTrue(Pip.sniffedPlaying(snifferEnabled = true, playingMedia = true))
        assertFalse(Pip.sniffedPlaying(snifferEnabled = false, playingMedia = true))
        assertFalse(Pip.sniffedPlaying(snifferEnabled = true, playingMedia = false))
    }

    @Test fun downloadFormatting() {
        assertEquals("", formatDownloadSpeed(0))
        assertEquals("512 B/s", formatDownloadSpeed(512))
        assertEquals("1.5 KB/s", formatDownloadSpeed(1536))
        assertEquals("2.0 MB/s", formatDownloadSpeed(2L * 1024 * 1024))
        assertEquals("12s", formatDownloadEta(12))
        assertEquals("3m 5s", formatDownloadEta(185))
        assertEquals("1h 4m", formatDownloadEta(3840))
        assertEquals("", formatDownloadEta(-1))
        assertEquals("—", formatDownloadSize(0))
        assertEquals("1.5 KB", formatDownloadSize(1536))
        assertEquals("2.0 MB", formatDownloadSize(2L * 1024 * 1024))
        assertTrue(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""").matches(formatDownloadDate(1_798_636_256_000L)))
    }

    @Test fun duplicateDownloadNamesGetNumbered() {
        assertEquals("video.mp4", dedupeDownloadName("video.mp4", emptySet()))
        assertEquals("video (1).mp4", dedupeDownloadName("video.mp4", setOf("video.mp4")))
        assertEquals("video (2).mp4", dedupeDownloadName("video.mp4", setOf("Video.mp4", "video (1).MP4")))
        assertEquals("README (1)", dedupeDownloadName("README", setOf("readme")))
    }

    @Test fun snifferHidesSegmentsAndOnlyTakesMainImages() {
        assertEquals(null, com.example.liquidsurf.web.Sniffer.classify("https://cdn.example/hls/seg-001.ts"))
        assertEquals(null, com.example.liquidsurf.web.Sniffer.classify("https://cdn.example/hls/chunk.m4s"))
        assertEquals(com.example.liquidsurf.web.SniffKind.VIDEO, com.example.liquidsurf.web.Sniffer.classify("https://cdn.example/hls/index.m3u8"))
        assertEquals(com.example.liquidsurf.web.SniffKind.IMAGE, com.example.liquidsurf.web.Sniffer.classify("https://cdn.example/photo.jpg"))
        assertTrue(com.example.liquidsurf.web.Sniffer.READ.contains("主图"))
        assertFalse(com.example.liquidsurf.web.Sniffer.READ.contains("initiatorType==='img'"))
        // Response Content-Type is carried from the page hook into the probe result, so extensionless streams classify.
        assertTrue(com.example.liquidsurf.web.Sniffer.READ.contains("n.ct"))
        assertTrue(com.example.liquidsurf.web.Sniffer.READ.contains("if(m)o.m=m"))
    }

    @Test fun sniffingClassifiesExtensionlessMediaByContentType() {
        val s = com.example.liquidsurf.web.Sniffer
        assertEquals(com.example.liquidsurf.web.SniffKind.VIDEO, s.kindForMime("video/mp4"))
        assertEquals(com.example.liquidsurf.web.SniffKind.VIDEO, s.kindForMime("application/vnd.apple.mpegurl; charset=utf-8"))
        assertEquals(com.example.liquidsurf.web.SniffKind.VIDEO, s.kindForMime("application/dash+xml"))
        assertEquals(com.example.liquidsurf.web.SniffKind.AUDIO, s.kindForMime("audio/mpeg"))
        assertEquals(com.example.liquidsurf.web.SniffKind.DOCUMENT, s.kindForMime("application/pdf"))
        assertEquals(null, s.kindForMime("text/html"))
        assertEquals(null, s.kindForMime("application/json"))
        assertEquals(null, s.kindForMime("video/iso.segment"))
        assertEquals("stream.mp4", s.fileNameOf("https://cdn.example/stream?id=1", "video/mp4"))
        assertEquals("index.m3u8", s.fileNameOf("https://cdn.example/index", "application/vnd.apple.mpegurl"))
        val hls = com.example.liquidsurf.web.SniffedResource("https://cdn.example/play?id=1", com.example.liquidsurf.web.SniffKind.VIDEO, "application/vnd.apple.mpegurl")
        assertTrue(hls.isHls); assertFalse(hls.isDash)
        val dash = com.example.liquidsurf.web.SniffedResource("https://cdn.example/manifest", com.example.liquidsurf.web.SniffKind.VIDEO, "application/dash+xml")
        assertTrue(dash.isDash)
        // The fetch / XHR / Content-Type hook is always active, even with the optional enhancement plugin off.
        val hook = s.hookScript(false)
        assertTrue(hook.contains("XMLHttpRequest"))
        assertTrue(hook.contains("content-type"))
        assertTrue(hook.contains("PerformanceObserver"))
        assertTrue(s.classify("https://cdn.example/manifest.mpd") == com.example.liquidsurf.web.SniffKind.VIDEO)
        assertTrue(com.example.liquidsurf.data.Downloader.Hls.playlistUrl("https://cdn.example/play?id=1", "application/vnd.apple.mpegurl"))
        assertFalse(com.example.liquidsurf.data.Downloader.Hls.playlistUrl("https://cdn.example/movie.mp4", "video/mp4"))
        assertTrue(s.hookScript(false).contains("__lsSniff"))
    }

    @Test fun menuOrderHelpersReorderAndRepair() {
        val d = ToolbarConfig.DEFAULT_MENU
        assertEquals(d, ToolbarConfig.menu(""))
        assertEquals(d.toSet(), ToolbarConfig.menu("settings,nonsense,bookmark").toSet())
        // Unknown ids are dropped and every default row is present exactly once.
        val decoded = ToolbarConfig.menu("settings,bookmark")
        assertEquals(d.size, decoded.size)
        assertEquals(com.example.liquidsurf.data.MenuBlock.SETTINGS, decoded.first())
        assertEquals(com.example.liquidsurf.data.MenuBlock.BOOKMARK, decoded[1])
        assertEquals(d, ToolbarConfig.menu(ToolbarConfig.encodeMenu(d)))
        // Moving a visible row swaps only visible slots; hidden rows keep their slots.
        val visible = d.filter { it == com.example.liquidsurf.data.MenuBlock.SETTINGS || it == com.example.liquidsurf.data.MenuBlock.DOWNLOADS || it == com.example.liquidsurf.data.MenuBlock.BOOKMARK }
        assertEquals(listOf(com.example.liquidsurf.data.MenuBlock.BOOKMARK, com.example.liquidsurf.data.MenuBlock.DOWNLOADS, com.example.liquidsurf.data.MenuBlock.SETTINGS), visible)
        val moved = ToolbarConfig.moveMenu(d, visible, 0, 2)
        // Visible rows rotate through their original slots: BOOKMARK's slot gets DOWNLOADS, DOWNLOADS' gets SETTINGS, SETTINGS' gets BOOKMARK.
        assertEquals(com.example.liquidsurf.data.MenuBlock.DOWNLOADS, moved[d.indexOf(com.example.liquidsurf.data.MenuBlock.BOOKMARK)])
        assertEquals(com.example.liquidsurf.data.MenuBlock.SETTINGS, moved[d.indexOf(com.example.liquidsurf.data.MenuBlock.DOWNLOADS)])
        assertEquals(com.example.liquidsurf.data.MenuBlock.BOOKMARK, moved[d.indexOf(com.example.liquidsurf.data.MenuBlock.SETTINGS)])
        assertEquals(d, ToolbarConfig.moveMenu(d, visible, -1, 9))
        assertEquals(d, ToolbarConfig.moveMenu(d, visible, 1, 1))
    }

    @Test fun startupModeAndMenuOrderPersist() {
        val p = ctx().getSharedPreferences("t-" + UUID.randomUUID(), Context.MODE_PRIVATE)
        val s = com.example.liquidsurf.data.AppSettings(p)
        assertEquals(0, s.startupMode)
        assertEquals("", s.menuOrder)
        s.updateStartupMode(2)
        s.updateStartupMode(9)
        assertEquals(2, s.startupMode)
        assertEquals(2, p.getInt("startupMode", -1))
        s.updateMenuOrder(listOf(com.example.liquidsurf.data.MenuBlock.SETTINGS, com.example.liquidsurf.data.MenuBlock.BOOKMARK))
        assertEquals("settings,bookmark", p.getString("menuOrder", ""))
        val again = com.example.liquidsurf.data.AppSettings(p)
        assertEquals(2, again.startupMode)
        assertEquals("settings,bookmark", again.menuOrder)
        s.resetAll()
        assertEquals(0, s.startupMode)
        assertEquals("", s.menuOrder)
    }

    @Test fun vaultPromptSitsOppositeTheFocusedField() {
        val low = com.example.liquidsurf.web.FieldRect(10f, 700f, 200f, 40f, 2.5f)
        val high = com.example.liquidsurf.web.FieldRect(10f, 80f, 200f, 40f, 2.5f)
        // WebView 2000 px tall at density 2.5 = 800 CSS px: lower-half field -> card at the top.
        assertTrue(com.example.liquidsurf.ui.vaultPromptAtTop(low, 2000, 2.5f))
        assertFalse(com.example.liquidsurf.ui.vaultPromptAtTop(high, 2000, 2.5f))
        assertFalse(com.example.liquidsurf.ui.vaultPromptAtTop(null, 2000, 2.5f))
        assertFalse(com.example.liquidsurf.ui.vaultPromptAtTop(low, 0, 2.5f))
    }

    @Test fun homepageStartupKeepsEveryTab() {
        val m = com.example.liquidsurf.web.BrowserModel(ctx())
        m.newTab(url = "https://a.example/"); m.newTab(url = "https://b.example/")
        val before = m.tabs.size
        m.startHomepage(true)
        // Both real tabs stay; the blank Start Page tab is brought to the front (none is removed or added).
        assertEquals(before, m.tabs.size)
        assertEquals(2, m.tabs.count { it.url.startsWith("https://") })
        assertTrue(m.current?.isBlank == true)
        // Choosing Homepage again reuses that Start Page instead of piling up blank tabs.
        m.startHomepage(true)
        assertEquals(before, m.tabs.size)
        assertTrue(m.current?.isBlank == true)
        // With no blank tab left, one is added in front and every real tab still stays.
        m.closeTab(m.current!!)
        val withoutBlank = m.tabs.size
        m.startHomepage(true)
        assertEquals(withoutBlank + 1, m.tabs.size)
        assertEquals(2, m.tabs.count { it.url.startsWith("https://") })
        assertTrue(m.current?.isBlank == true)
    }

    @Test fun readerModePluginIsBuiltInAndOnByDefault() {
        val p = com.example.liquidsurf.web.BuiltinPlugins.all.firstOrNull { it.id == com.example.liquidsurf.web.BuiltinPlugins.READER_AUTO }
        assertTrue(p != null && p.defaultOn)
        assertTrue(com.example.liquidsurf.web.BuiltinPlugins.enabled(com.example.liquidsurf.web.BuiltinPlugins.READER_AUTO))
    }
}
