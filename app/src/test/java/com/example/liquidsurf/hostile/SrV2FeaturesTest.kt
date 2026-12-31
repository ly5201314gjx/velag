package com.example.liquidsurf.hostile

import android.content.Context
import com.example.liquidsurf.data.NewsProviders
import com.example.liquidsurf.data.TabLock
import com.example.liquidsurf.ui.stepZoom
import com.example.liquidsurf.web.AiExtension
import com.example.liquidsurf.web.Extensions
import com.example.liquidsurf.web.ScriptMeta
import com.example.liquidsurf.web.SniffKind
import com.example.liquidsurf.web.SniffPreviewLoader
import com.example.liquidsurf.web.SniffedResource
import com.example.liquidsurf.web.UserScript
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.atomic.AtomicReference

/** 2.2 follow-up: tab lock, AI extension workshop, domestic news, preview kinds, active extensions. */
@RunWith(RobolectricTestRunner::class)
class SrV2FeaturesTest {
    private lateinit var context: Context

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("sr_tab_lock", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("sr_ai_ext", Context.MODE_PRIVATE).edit().clear().commit()
        TabLock.clearForTest()
        TabLock.init(context)
    }

    @After fun tearDown() {
        AiExtension.http = null
        TabLock.clearForTest()
        Extensions.scripts.clear()
    }

    @Test fun tabLockPasswordSessionAndPersistence() {
        assertFalse(TabLock.hasPassword)
        TabLock.setPassword(context, "2468")
        assertTrue(TabLock.hasPassword)
        assertFalse("new lock is hidden until the password is entered", TabLock.unlocked)
        TabLock.lock(context, listOf("trail-a", "trail-b"))
        assertTrue(TabLock.isLocked("trail-a"))
        assertTrue(TabLock.hidden("trail-a"))
        assertFalse(TabLock.isLocked("trail-c"))
        assertFalse(TabLock.unlock(context, "0000"))
        assertFalse(TabLock.unlocked)
        assertTrue(TabLock.hidden("trail-b"))
        assertTrue(TabLock.unlock(context, "2468"))
        assertTrue(TabLock.unlocked)
        // One entry unlocks every locked tab for this app session.
        assertFalse(TabLock.hidden("trail-a"))
        assertFalse(TabLock.hidden("trail-b"))
        // Simulate a fresh process: the session flag is gone, the locks and password remain.
        TabLock.resetSessionForTest()
        assertTrue(TabLock.hidden("trail-a"))
        assertFalse(TabLock.unlock(context, "wrong"))
        assertTrue(TabLock.unlock(context, "2468"))
        TabLock.unlockTab(context, "trail-a")
        assertFalse(TabLock.isLocked("trail-a"))
        assertTrue(TabLock.isLocked("trail-b"))
        assertEquals(setOf("trail-b"), context.getSharedPreferences("sr_tab_lock", Context.MODE_PRIVATE).getStringSet("locked", emptySet()))
    }

    @Test fun aiBaseNormalizationExtractionAndChecks() {
        assertEquals("https://api.example.com/v1", AiExtension.normalizeBase("https://api.example.com"))
        assertEquals("https://api.example.com/v1", AiExtension.normalizeBase("https://api.example.com/"))
        assertEquals("https://api.example.com/v1", AiExtension.normalizeBase("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1", AiExtension.normalizeBase("https://api.example.com/v1"))
        assertEquals("", AiExtension.normalizeBase("  "))
        assertEquals("https://x.test/v1/models", AiExtension.modelsUrl("https://x.test"))
        assertEquals("https://x.test/v1/chat/completions", AiExtension.chatUrl("https://x.test/"))

        val script = "// ==UserScript==\n// @name 测试脚本\n// @namespace sr.test\n// @version 1.0\n// @match *://*.example.com/*\n// ==/UserScript==\n(function(){document.body.dataset.x='1';})();"
        val reply = "这是脚本：\n```javascript\n$script\n```\n希望你喜欢"
        assertEquals(script, AiExtension.extractScript(reply))
        val good = AiExtension.testSource(script)
        assertTrue(good.ok)
        assertEquals("测试脚本", good.name)
        assertEquals("1.0", good.version)
        assertFalse(AiExtension.testSource("console.log('no metadata')").ok)
        val empty = AiExtension.testSource("// ==UserScript==\n// @name 空\n// ==/UserScript==\n")
        assertFalse(empty.ok)
        assertTrue(AiExtension.testSource(script + "\neval('1')").warnings.any { it.contains("eval") })
        val prompt = AiExtension.userPrompt("加一个按钮", existing = script, report = "缺少匹配")
        assertTrue(prompt.contains("加一个按钮") && prompt.contains(script) && prompt.contains("缺少匹配"))
    }

    @Test fun aiOpenAiCompatibleWireFormat() {
        val calls = ArrayList<Triple<String, String, Map<String, String>>>()
        val bodies = ArrayList<String?>()
        AiExtension.http = { url, method, headers, body ->
            calls += Triple(url, method, headers); bodies += body
            when {
                url.endsWith("/v1/models") -> 200 to JSONObject().put("data", JSONArray().put(JSONObject().put("id", "m-b")).put(JSONObject().put("id", "m-a"))).toString()
                url.endsWith("/v1/chat/completions") -> 200 to JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("role", "assistant").put("content", "```js\n// ==UserScript==\n// @name X\n// ==/UserScript==\n1;\n```")))).toString()
                else -> 404 to "{}"
            }
        }
        val base = "http://api.test"
        val models = AiExtension.fetchModels(base, "sk-test").getOrThrow()
        assertEquals(listOf("m-a", "m-b"), models)
        assertEquals("http://api.test/v1/models", calls[0].first)
        assertEquals("GET", calls[0].second)
        assertEquals("Bearer sk-test", calls[0].third["Authorization"])

        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", "写一个扩展"))
        val reply = AiExtension.chat(base, "sk-test", "m-a", messages).getOrThrow()
        assertTrue(reply.contains("==UserScript=="))
        assertEquals("http://api.test/v1/chat/completions", calls[1].first)
        assertEquals("POST", calls[1].second)
        assertEquals("Bearer sk-test", calls[1].third["Authorization"])
        val sent = JSONObject(bodies[1]!!)
        assertEquals("m-a", sent.getString("model"))
        assertEquals("写一个扩展", sent.getJSONArray("messages").getJSONObject(0).getString("content"))

        // Already ending in /v1 (with a slash) is not doubled.
        assertTrue(AiExtension.fetchModels(base + "/v1/", "sk-test").isSuccess)
        assertEquals("http://api.test/v1/models", calls[2].first)
    }

    @Test fun domesticNewsSourcesForChinese() {
        val zh = NewsProviders.forLanguage("zh")
        assertTrue(zh.isNotEmpty())
        assertTrue(zh.all { it.id in setOf("china", "chinanews", "sina", "sspai", "ithome") })
        assertFalse(zh.any { it.id == "google" || it.id == "bbc" || it.id == "dw" })
        assertTrue(NewsProviders.forLanguage("en").any { it.id == "bbc" })
        assertTrue(NewsProviders.byId("china")!!.extra["zh"].orEmpty().size >= 2)
    }

    @Test fun previewKindsCoverImageMediaTextAndDocuments() {
        fun r(u: String, k: SniffKind, mime: String = "") = SniffedResource(u, k, mime)
        assertEquals(com.example.liquidsurf.web.PreviewKind.IMAGE, SniffPreviewLoader.previewKind(r("https://x/a.jpg", SniffKind.IMAGE)))
        assertEquals(com.example.liquidsurf.web.PreviewKind.MEDIA, SniffPreviewLoader.previewKind(r("https://x/a.mp4", SniffKind.VIDEO)))
        assertEquals(com.example.liquidsurf.web.PreviewKind.TEXT, SniffPreviewLoader.previewKind(r("https://x/a.txt", SniffKind.DOCUMENT)))
        assertEquals(com.example.liquidsurf.web.PreviewKind.TEXT, SniffPreviewLoader.previewKind(r("https://x/a.csv", SniffKind.DOCUMENT)))
        assertEquals(com.example.liquidsurf.web.PreviewKind.PDF, SniffPreviewLoader.previewKind(r("https://x/a.pdf", SniffKind.DOCUMENT)))
        assertEquals(com.example.liquidsurf.web.PreviewKind.DOCX, SniffPreviewLoader.previewKind(r("https://x/a.docx", SniffKind.DOCUMENT)))
        assertEquals(com.example.liquidsurf.web.PreviewKind.SHEET, SniffPreviewLoader.previewKind(r("https://x/a.xlsx", SniffKind.DOCUMENT)))
        assertEquals(com.example.liquidsurf.web.PreviewKind.UNSUPPORTED, SniffPreviewLoader.previewKind(r("https://x/a.zip", SniffKind.DOCUMENT)))
    }

    @Test fun forcedZoomRangeGoesFromTinyToHuge() {
        assertEquals(25, stepZoom(25, -1))
        assertEquals(33, stepZoom(25, 1))
        assertEquals(100, stepZoom(90, 1))
        assertEquals(500, stepZoom(500, 1))
        assertEquals(400, stepZoom(500, -1))
        assertEquals(25, stepZoom(1, -1))
        assertEquals(500, stepZoom(9999, 1))
    }

    @Test fun activeExtensionsFollowSiteSwitch() {
        val meta = ScriptMeta(name = "测试扩展", namespace = "t", version = "1", matches = listOf("*://*.example.com/*"))
        val s = UserScript(id = "s1", meta = meta, source = "// ==UserScript==\n// ==/UserScript==\n", enabled = true)
        Extensions.scripts.add(s)
        assertTrue(Extensions.active("https://www.example.com/a").any { it.id == "s1" })
        assertTrue(Extensions.active("https://example.com/a", private = false).isNotEmpty())
        assertTrue("private tabs skip it until allowed", Extensions.active("https://example.com/a", private = true).isEmpty())
        Extensions.setOffOn("s1", "example.com", true)
        assertTrue(Extensions.active("https://example.com/a").isEmpty())
        assertTrue(Extensions.matching("https://example.com/a").isNotEmpty())
        Extensions.setEnabled("s1", false)
        assertTrue(Extensions.active("https://example.com/a").isEmpty())
    }
}
