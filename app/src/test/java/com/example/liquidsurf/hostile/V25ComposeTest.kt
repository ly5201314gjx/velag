package com.example.liquidsurf.hostile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 2.4.5: the reading shelf sheet, the script-manager Extensions page with its floating code panel, and the Start Page entry. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class V25ComposeTest : ScreenTestBase() {
    @Before fun resetPanels() {
        com.example.liquidsurf.ui.ScriptPanels.codeId = null
        com.example.liquidsurf.ui.ScriptPanels.aiId = null
    }

    @After fun clearPanels() {
        com.example.liquidsurf.ui.ScriptPanels.codeId = null
        com.example.liquidsurf.ui.ScriptPanels.aiId = null
    }

    @Test fun shelfSheetShowsBooksFoldersAndSelectsOnLongPress() {
        val shelf = store.bookshelf
        shelf.add("https://a.example/book", "斗破苍穹", author = "天蚕土豆", kind = "novel", source = "a.example")
        shelf.add("https://b.example/2", "第二本书")
        shelf.addFolder("玄幻")
        var opened: String? = null
        var dismissed = false
        show {
            com.example.liquidsurf.ui.ShelfSheet(onOpen = { opened = it }, onDismiss = { dismissed = true })
        }
        rule.waitForIdle()
        assertTrue(exists("阅读书架"))
        assertTrue(exists("斗破苍穹"))
        assertTrue(exists("第二本书"))
        assertTrue(exists("玄幻"))
        // Tapping a cover opens the book and closes the shelf.
        tap("斗破苍穹")
        rule.waitForIdle()
        assertEquals("https://a.example/book", opened)
        assertTrue(dismissed)
        // Long-pressing a cover starts multi-select mode.
        rule.onAllNodesWithText("第二本书", useUnmergedTree = true)[0].performTouchInput { longClick() }
        rule.waitForIdle()
        assertTrue(exists("全选"))
        assertTrue(exists("完成"))
    }

    @Test fun extensionsPageIsAScriptManagerWithFloatingCodePanel() {
        com.example.liquidsurf.web.Extensions.init(context)
        com.example.liquidsurf.web.Extensions.scripts.clear()
        com.example.liquidsurf.web.Extensions.installScript(
            "// ==UserScript==\n// @name Test Script\n// @version 1.0\n// @match *://*/*\n// ==/UserScript==\nconsole.log('hi');\n",
            "https://example.test/t.user.js",
        )
        show {
            com.example.liquidsurf.ui.SettingsScreen(model, "extensions", onPage = {}, onDownloads = {}, onDismiss = {})
        }
        rule.waitForIdle()
        assertTrue(exists("脚本管理器"))
        assertTrue(exists("Test Script"))
        // The list is long: bring the script into view, then hold it — the manager's action sheet opens.
        rule.onAllNodesWithText("Test Script", useUnmergedTree = true)[0].performScrollTo()
        rule.waitForIdle()
        rule.onAllNodesWithText("Test Script", useUnmergedTree = true)[0].performTouchInput { longClick() }
        rule.waitForIdle()
        assertTrue(exists("查看 / 编辑代码"))
        assertTrue(exists("AI 修改 / 优化"))
        assertTrue(exists("删除"))
        // Open the floating code panel: the full source shows, with expand / copy / share / edit controls.
        tap("查看 / 编辑代码")
        rule.waitForIdle()
        assertTrue(exists("console.log('hi');"))
        assertTrue(rule.onAllNodesWithContentDescription("展开", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(exists("复制"))
        assertTrue(exists("分享"))
        assertTrue(exists("编辑"))
        // Expand it, then close.
        com.example.liquidsurf.ui.ScriptPanels.codeId = null
        rule.waitForIdle()
        assertTrue(!exists("console.log('hi');"))
    }

    @Test fun startPageShelfEntryOpensShelfAndCanBeHidden() {
        var opened = false
        show {
            com.example.liquidsurf.ui.StartPage(
                androidx.compose.ui.unit.Dp(100f), emptyList(), onOpen = {}, onSearch = {},
                onOpenLibrary = {}, onOpenNewTab = {}, feed = com.example.liquidsurf.ui.FeedState(),
                backdrop = com.example.liquidsurf.ui.glass.rememberGlassBackdrop(), onOpenShelf = { opened = true },
            )
        }
        rule.waitForIdle()
        assertTrue(exists("阅读书架"))
        tap("阅读书架")
        rule.waitForIdle()
        assertTrue(opened)
        // Turned off in Settings → Start Page, the entry disappears.
        store.settings.updateStartShelf(false)
        rule.waitForIdle()
        assertTrue(!exists("阅读书架"))
        assertTrue(store.settings.startShelf == false)
    }
}
