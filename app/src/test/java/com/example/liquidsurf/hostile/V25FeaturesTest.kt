package com.example.liquidsurf.hostile

import android.content.Context
import com.example.liquidsurf.data.Bookshelf
import com.example.liquidsurf.data.ToolbarConfig
import com.example.liquidsurf.web.Pwa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.UUID

/** 2.4.5: the reading shelf (books, folders, multi-select moves) and PWA manifest detection for the home screen. */
@RunWith(RobolectricTestRunner::class)
class V25FeaturesTest {
    private fun ctx(): Context = RuntimeEnvironment.getApplication()
    private fun freshShelf(): Bookshelf =
        Bookshelf(ctx(), ctx().getSharedPreferences("t-" + UUID.randomUUID(), Context.MODE_PRIVATE))

    @Test fun shelfAddsUpdatesAndPersists() {
        val prefs = ctx().getSharedPreferences("t-" + UUID.randomUUID(), Context.MODE_PRIVATE)
        val shelf = Bookshelf(ctx(), prefs)
        assertTrue(shelf.ordered().isEmpty())
        val b = shelf.add("https://example.com/a", "第一章 测试", author = "作者", kind = "novel", source = "example.com")
        assertEquals(1, shelf.books.size)
        assertTrue(shelf.contains("https://example.com/a"))
        // Adding the same address again refreshes the title instead of duplicating it.
        shelf.add("https://example.com/a", "新的标题")
        assertEquals(1, shelf.books.size)
        assertEquals("新的标题", shelf.books.first().title)
        shelf.setProgress(b.id, 0.42f)
        shelf.togglePin(b.id)
        assertTrue(shelf.books.first().pinned)
        assertEquals(0.42f, shelf.books.first().progress, 0.001f)
        // A second shelf on the same prefs sees exactly the same books and folders.
        shelf.addFolder("玄幻")
        val again = Bookshelf(ctx(), prefs)
        assertEquals(1, again.books.size)
        assertEquals(1, again.folders.size)
        assertEquals("玄幻", again.folders.first().name)
        assertEquals("新的标题", again.books.first().title)
        assertTrue(again.books.first().pinned)
    }

    @Test fun shelfFoldersMoveAndDelete() {
        val shelf = freshShelf()
        val a = shelf.add("https://a.example/1", "A")
        val b = shelf.add("https://b.example/2", "B")
        val f = shelf.addFolder("都市")
        assertNotNull(f)
        // A blank or duplicate folder name is refused.
        assertNull(shelf.addFolder("  "))
        assertNull(shelf.addFolder("都市"))
        shelf.move(setOf(a.id, b.id), f!!.id)
        assertEquals(2, shelf.countIn(f.id))
        assertEquals(2, shelf.countIn(null))   // "全部" counts every book on the shelf
        assertEquals(2, shelf.ordered(f.id).size)
        // Renaming keeps the folder; deleting it sends its books back to "全部" rather than deleting them.
        shelf.renameFolder(f.id, "都市生活")
        assertEquals("都市生活", shelf.folders.first().name)
        shelf.removeFolder(f.id)
        assertTrue(shelf.folders.isEmpty())
        assertEquals(2, shelf.books.size)
        assertTrue(shelf.books.all { it.folderId == null })
        // Deleting selected books removes only those.
        shelf.remove(setOf(a.id))
        assertEquals(listOf("B"), shelf.books.map { it.title })
    }

    @Test fun shelfOrderPinsThenRecencyAndSearches() {
        val shelf = freshShelf()
        val a = shelf.add("https://a.example/1", "旧书")
        shelf.add("https://b.example/2", "新书")
        shelf.togglePin(a.id)
        assertEquals("旧书", shelf.ordered().first().title)
        shelf.togglePin(a.id)
        shelf.touch(a.id)
        assertEquals("旧书", shelf.ordered().first().title)
        assertEquals(listOf("新书"), shelf.ordered(query = "新").map { it.title })
        assertEquals(listOf("旧书"), shelf.ordered(query = "a.example").map { it.title })
        shelf.rename(a.id, "改名")
        assertEquals("改名", shelf.books.first { it.id == a.id }.title)
    }

    @Test fun menuHasAShelfRowAndKeepsItsDefaultOrder() {
        val d = ToolbarConfig.DEFAULT_MENU
        assertTrue(com.example.liquidsurf.data.MenuBlock.SHELF in d)
        assertEquals(d, ToolbarConfig.menu(""))
        assertEquals(d.toSet(), ToolbarConfig.menu("settings,bookmark").toSet())
        // A menu order saved before the shelf existed is repaired with the new row, once.
        assertEquals(d.size, ToolbarConfig.menu("settings,bookmark").size)
    }

    @Test fun pwaManifestIsFoundAndParsed() {
        val html = """<html><head><link rel="manifest" href="/app/manifest.webmanifest"><title>X</title></head></html>"""
        assertEquals("https://site.example/app/manifest.webmanifest", Pwa.manifestUrl(html, "https://site.example/page"))
        // Relative hrefs and single quotes work too; a page without a manifest has none.
        assertEquals("https://site.example/m.json", Pwa.manifestUrl("<link rel='manifest' href='m.json'>", "https://site.example/page"))
        assertNull(Pwa.manifestUrl("<html><body>no manifest</body></html>", "https://site.example/"))
        val json = """{"name":"Example App","short_name":"Example","start_url":"./start","display":"standalone",
            "theme_color":"#112233","icons":[{"src":"/i-48.png","sizes":"48x48"},{"src":"i-512.png","sizes":"512x512"}]}"""
        val info = Pwa.parse(json, "https://site.example/app/manifest.webmanifest", "https://site.example/app/")
        assertNotNull(info)
        assertEquals("Example App", info!!.name)
        assertEquals("Example", info.shortName)
        assertTrue(info.installable)
        assertEquals("https://site.example/app/start", info.startUrl)
        assertEquals("https://site.example/app/i-512.png", info.iconUrl)
        // No display mode (or a plain browser one) is not installable as an app: it stays a shortcut.
        assertFalse(Pwa.parse("""{"name":"Plain","start_url":"/"}""", "https://site.example/manifest.json")!!.installable)
        assertFalse(Pwa.parse("""{"name":"Plain","start_url":"/","display":"browser"}""", "https://site.example/manifest.json")!!.installable)
        assertNull(Pwa.parse("not json", "https://site.example/manifest.json"))
        // detect(): page -> manifest link -> manifest JSON, through the fetch seam.
        val files = mapOf(
            "https://pwa.example/" to "<link rel=\"manifest\" href=\"/m.json\">",
            "https://pwa.example/m.json" to """{"short_name":"P","start_url":"/","display":"minimal-ui"}""",
        )
        val found = Pwa.detect("https://pwa.example/") { files[it] }
        assertNotNull(found)
        assertTrue(found!!.installable)
        assertEquals("P", found.startName)
        assertNull(Pwa.detect("https://none.example/") { null })
    }
}
