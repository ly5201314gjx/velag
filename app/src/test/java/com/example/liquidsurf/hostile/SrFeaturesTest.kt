package com.example.liquidsurf.hostile

import com.example.liquidsurf.data.Downloader
import com.example.liquidsurf.web.ChromeExtensions
import com.example.liquidsurf.web.SniffKind
import com.example.liquidsurf.web.Sniffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SR browser additions: Chrome static network rules, HLS playlist parsing and resource classification. */
@RunWith(RobolectricTestRunner::class)
class SrFeaturesTest {

    private val manifest = JSONObject(
        """
        {
          "manifest_version": 3, "name": "Rule Only", "version": "1.0",
          "permissions": ["declarativeNetRequest"],
          "declarative_net_request": {
            "rule_resources": [
              {"id": "ads", "enabled": true, "path": "rules/ads.json"},
              {"id": "off", "enabled": false, "path": "rules/off.json"}
            ]
          }
        }
        """.trimIndent()
    )
    private val rulesJson = """
        [
          {"id": 1, "priority": 1, "action": {"type": "block"},
           "condition": {"urlFilter": "||ads.example^", "resourceTypes": ["script", "image"]}},
          {"id": 2, "priority": 2, "action": {"type": "allow"},
           "condition": {"urlFilter": "||ads.example/ok.js", "resourceTypes": ["script"]}},
          {"id": 3, "priority": 1, "action": {"type": "redirect", "redirect": {"extensionPath": "/blocked.html"}},
           "condition": {"urlFilter": "||track.example^", "resourceTypes": ["script"]}},
          {"id": 4, "priority": 1, "action": {"type": "block"},
           "condition": {"urlFilter": ".banner.", "domainType": "thirdparty", "requestDomains": ["cdn.test"]}},
          {"id": 5, "priority": 1, "action": {"type": "block"},
           "condition": {"regexFilter": "/pop[0-9]+\\.js"}},
          {"id": 6, "priority": 1, "action": {"type": "redirect", "redirect": {"regexSubstitution": "https://x/\\1"}},
           "condition": {"regexFilter": "x"}},
          {"id": 7, "priority": 1, "action": {"type": "upgradeScheme"}, "condition": {"urlFilter": "x"}}
        ]
    """.trimIndent()

    @Test fun static_rules_are_parsed_and_unusable_ones_skipped() {
        val rules = ChromeExtensions.networkRules(manifest, mapOf("rules/ads.json" to rulesJson.toByteArray()))
        assertEquals(5, rules.size)                                // regexSubstitution and upgradeScheme are skipped
        assertNotNull(rules.firstOrNull { it.redirectUrl == "ext:blocked.html" })
        assertTrue(ChromeExtensions.networkRules(JSONObject("{}"), emptyMap()).isEmpty())
        assertTrue(ChromeExtensions.networkRules(manifest, emptyMap()).isEmpty())
    }

    @Test fun rule_matching_follows_dnr_basics() {
        val rules = ChromeExtensions.networkRules(manifest, mapOf("rules/ads.json" to rulesJson.toByteArray()))
        fun winner(url: String, page: String, type: String = "script") =
            ChromeExtensions.winningRule(rules, url, page, type, "GET")

        assertEquals("block", winner("https://ads.example/x.js", "https://site.test/")?.action)
        assertEquals("block", winner("https://sub.ads.example/x.js", "https://site.test/")?.action)
        assertNull(winner("https://ads.example.evil.test/x.js", "https://site.test/"))
        assertNull(winner("https://ads.example/x.js", "https://site.test/", "stylesheet"))   // resourceTypes
        assertNull(winner("https://ads.example/ok.js", "https://site.test/"))               // allow outranks block
        assertEquals("ext:blocked.html", winner("https://track.example/t.js", "https://site.test/")?.redirectUrl)
        assertNull(winner("https://cdn.test/a.banner.png", "https://cdn.test/", "image"))   // first party
        assertEquals("block", winner("https://cdn.test/a.banner.png", "https://other.test/", "image")?.action)
        assertEquals("block", winner("https://x.test/pop42.js", "https://site.test/")?.action)

        // A rule without urlFilter/regexFilter still applies to its domains and types.
        val bare = ChromeExtensions.winningRule(
            listOf(com.example.liquidsurf.web.NetRule(action = "block", resourceTypes = setOf("media"))),
            "https://video.test/a.mp4", "https://site.test/", "media", "GET",
        )
        assertEquals("block", bare?.action)
        // Method and excluded-domain conditions are honoured too.
        val scoped = com.example.liquidsurf.web.NetRule(
            action = "block", methods = setOf("POST"),
            excludedRequestDomains = listOf("safe.test"), excludedResourceTypes = setOf("image"),
        )
        assertEquals("block", ChromeExtensions.winningRule(listOf(scoped), "https://video.test/a.mp4", "https://site.test/", "media", "POST")?.action)
        assertNull(ChromeExtensions.winningRule(listOf(scoped), "https://video.test/a.mp4", "https://site.test/", "media", "GET"))
        assertNull(ChromeExtensions.winningRule(listOf(scoped), "https://safe.test/a.mp4", "https://site.test/", "media", "POST"))
        assertNull(ChromeExtensions.winningRule(listOf(scoped), "https://video.test/a.png", "https://site.test/", "image", "POST"))
    }

    @Test fun assessment_accepts_static_network_rules() {
        val a = ChromeExtensions.assess(manifest)
        assertFalse(a.refuse)
        assertTrue(a.works.any { it.contains("Static network rules") })
        assertEquals(listOf("Some disabled network rulesets"), a.broken)

        val dynamic = ChromeExtensions.assess(JSONObject("""{"manifest_version":3,"name":"D","version":"1","permissions":["declarativeNetRequest"]}"""))
        assertTrue(dynamic.refuse)
        assertTrue(dynamic.broken.any { it.contains("Network rules") })

        val badRule = ChromeExtensions.winningRule(
            listOf(com.example.liquidsurf.web.NetRule(action = "block", regexFilter = "([unclosed")),
            "https://x.test/a", "https://site.test/", "script", "GET",
        )
        assertNull(badRule)
    }

    @Test fun hls_media_playlist_is_parsed() {
        val text = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:10
            #EXT-X-KEY:METHOD=AES-128,URI="key.bin",IV=0x000102030405060708090a0b0c0d0e0f
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:6,
            seg10.m4s
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:6,
            https://cdn2.test/seg11.m4s?t=1
        """.trimIndent()
        val p = Downloader.Hls.parse(text, "https://media.test/path/index.m3u8")!!
        assertTrue(p.fmp4)
        assertEquals(2, p.segments.size)
        assertEquals("https://media.test/path/init.mp4", p.map?.url)
        assertEquals("https://media.test/path/seg10.m4s", p.segments[0].url)
        assertEquals(10L, p.segments[0].sequence)
        assertEquals("AES-128", p.segments[0].key?.method)
        assertEquals("https://media.test/path/key.bin", p.segments[0].key?.uri)
        assertNull(p.segments[1].key)
        assertEquals(11L, p.segments[1].sequence)
        assertEquals("https://cdn2.test/seg11.m4s?t=1", p.segments[1].url)
        assertEquals((0..15).toList(), Downloader.Hls.iv("0x000102030405060708090a0b0c0d0e0f", 5).map { it.toInt() })
        assertEquals(listOf<Byte>(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2), Downloader.Hls.iv("", 258).toList())
        assertEquals("movie.ts", Downloader.Hls.outputName("movie.m3u8"))
        assertTrue(Downloader.Hls.playlistUrl("https://x.test/a.m3u8?token=1"))
        assertFalse(Downloader.Hls.playlistUrl("https://x.test/a.mp4"))
        assertNull(Downloader.Hls.parse("hello", "https://x.test/"))
    }

    @Test fun hls_byte_ranges_and_unsupported_keys() {
        val text = """
            #EXTM3U
            #EXT-X-TARGETDURATION:1
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="k"
            #EXT-X-BYTERANGE:100@0
            #EXTINF:1,
            all.ts
            #EXT-X-BYTERANGE:50
            #EXTINF:1,
            all.ts
        """.trimIndent()
        val p = Downloader.Hls.parse(text, "https://x.test/a/index.m3u8")!!
        assertEquals("https://x.test/a/all.ts", p.segments[0].url)
        assertEquals("bytes=0-99", p.segments[0].range)
        assertEquals("bytes=100-149", p.segments[1].range)
        assertTrue(p.segments[0].key?.method?.startsWith("UNSUPPORTED") == true)
        assertFalse(p.fmp4)
    }

    @Test fun resource_classification() {
        assertEquals(SniffKind.VIDEO, Sniffer.classify("https://x.test/a.m3u8?t=1"))
        assertEquals(SniffKind.VIDEO, Sniffer.classify("https://x.test/v.mp4"))
        assertEquals(SniffKind.AUDIO, Sniffer.classify("https://x.test/song.mp3"))
        assertEquals(SniffKind.IMAGE, Sniffer.classify("https://x.test/p.webp"))
        assertEquals(SniffKind.DOCUMENT, Sniffer.classify("https://x.test/b.pdf"))
        assertNull(Sniffer.classify("https://x.test/app.js"))
        assertNull(Sniffer.classify("https://x.test/"))
        assertEquals(SniffKind.VIDEO, Sniffer.classify("https://x.test/play?file=abc.mp4"))
        assertEquals("m3u8", Sniffer.extOf("https://x.test/a.M3U8?x=1"))
        assertEquals("video.bin", Sniffer.fileNameOf("https://x.test/video"))
        assertEquals("clip.mp4", Sniffer.fileNameOf("https://x.test/clip.mp4?t=1"))
    }
}
