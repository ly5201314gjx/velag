package com.example.liquidsurf.web

import android.content.Context
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * A hostname-based ad / tracker blocker with two layers:
 *  - **Network:** requests to a blocked host (or any subdomain of one) are answered with an empty
 *    response, so the page never fetches them. The list is a bundled set of ~3,500 well-known ad,
 *    tracking and malware hosts (Peter Lowe's list) plus a hand-picked set of the biggest networks.
 *  - **Cosmetic:** after a page paints, common ad containers and their leftover gaps are hidden.
 * Can be switched off per site (Site Settings → Ad & Tracker Blocking).
 */
object AdBlock {
    @Volatile
    var blockedCount: Long = 0L
        private set

    private val hosts: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    @Volatile private var loaded = false

    private val builtIn = listOf(
        "doubleclick.net", "googlesyndication.com", "google-analytics.com", "googleadservices.com",
        "googletagmanager.com", "googletagservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
        "amazon-adsystem.com", "adnxs.com", "criteo.com", "criteo.net", "scorecardresearch.com",
        "taboola.com", "outbrain.com", "moatads.com", "adsrvr.org", "rubiconproject.com", "pubmatic.com",
        "casalemedia.com", "2mdn.net", "serving-sys.com", "zedo.com", "quantserve.com", "quantcount.com",
        "bidswitch.net", "33across.com", "ads-twitter.com", "bat.bing.com", "adroll.com", "hotjar.com",
        "mixpanel.com", "mopub.com", "applovin.com", "chartboost.com", "inmobi.com", "smartadserver.com",
        "teads.tv", "spotxchange.com", "openx.net", "yieldmo.com", "media.net", "revcontent.com", "mgid.com",
        "adcolony.com", "agkn.com", "demdex.net", "everesttech.net", "adsymptotic.com", "crwdcntrl.net",
        "bluekai.com", "rlcdn.com", "sharethrough.com", "contextweb.com", "gumgum.com", "indexww.com",
        "districtm.io", "nativo.com", "krxd.net", "exelator.com", "tapad.com", "adform.net", "smaato.net",
        "vungle.com", "adtelligent.com", "yieldlab.net", "3lift.com", "sitescout.com", "mathtag.com",
        "simpli.fi", "tremorhub.com", "undertone.com", "adsafeprotected.com", "doubleverify.com", "nr-data.net",
    )

    /** Load the bundled host list (cheap; safe to call more than once). */
    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            hosts.addAll(builtIn)
            runCatching {
                context.assets.open("adhosts.txt").bufferedReader().useLines { lines ->
                    lines.forEach { l -> val h = l.trim().lowercase(); if (h.isNotEmpty() && !h.startsWith("#")) hosts.add(h) }
                }
            }
            loadUpdated(context)
            loaded = true
        }
    }

    private fun updatedFile(context: Context) = java.io.File(context.filesDir, "adhosts-updated.txt")

    private fun loadUpdated(context: Context) {
        runCatching {
            val f = updatedFile(context)
            if (f.exists()) f.bufferedReader().useLines { lines -> lines.forEach { h -> if (h.isNotBlank()) hosts.add(h.trim()) } }
        }
    }

    private val SOURCES = listOf(
        "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext",
        "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
    )

    /**
     * Download fresh ad / tracker lists (Peter Lowe's and Steven Black's hosts files), keep them on the device and
     * add them to the live list. Returns how many hosts the lists hold, or -1 if nothing could be fetched.
     */
    fun update(context: Context): Int {
        val fresh = HashSet<String>()
        for (src in SOURCES) {
            runCatching {
                val c = java.net.URL(src).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 15000
                c.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val l = raw.substringBefore('#').trim()
                        if (l.startsWith("0.0.0.0 ") || l.startsWith("127.0.0.1 ")) {
                            val h = l.substringAfter(' ').trim().lowercase()
                            if (h.contains('.') && !h.contains(' ') && h != "localhost" && !h.endsWith(".localdomain")) fresh.add(h)
                        }
                    }
                }
                c.disconnect()
            }
        }
        if (fresh.size < 1000) return -1
        runCatching { updatedFile(context).writeText(fresh.joinToString("\n")) }
        hosts.addAll(fresh)
        return fresh.size
    }

    /** Extra video / mobile ad and analytics networks added by the bundled "强力广告拦截" plugin. */
    private val pluginHosts = setOf(
        "ad.m.iqiyi.com", "t7z.cupid.iqiyi.com", "ad.youku.com", "atm.youku.com", "ad.api.3g.youku.com",
        "ad.qq.com", "gdt.qq.com", "e.qq.com", "ads.com.qq.com", "adsmind.gdtimg.com", "ad.toutiao.com",
        "ad.oceanengine.com", "ad.ixigua.com", "ad.bytedance.com", "ads.tiktok.com", "ads-api.tiktok.com",
        "analytics.tiktok.com", "ads.tiktokv.com", "ad.douyu.com", "ad.huya.com", "ads.mi.com", "ads.miui.com",
        "ad.xiaomi.com", "ad1.xiaomi.com", "ad.xiaomi.net", "ads.oppo.com", "ads.vivo.com.cn", "ad.vivo.com.cn",
        "ads.huawei.com", "ads.hicloud.com", "ad.samsungadhub.com", "ads.samsung.com", "ads.yahoo.com",
        "advertising.com", "ad.yieldmanager.com", "ads.linkedin.com", "ads.pinterest.com", "ads.reddit.com",
        "ads.x.com", "ads.twitter.com", "ads.facebook.com", "an.facebook.com", "ads.instagram.com",
        "ad.mail.ru", "top-fwz1.mail.ru", "rating.mail.ru", "ads.vk.com", "an.yandex.ru", "mc.yandex.ru",
        "metrika.yandex.ru", "umeng.com", "cnzz.com", "51.la", "hm.baidu.com", "pos.baidu.com",
        "cpro.baidustatic.com", "eclick.baidu.com", "sentry.io", "amplitude.com", "segment.io", "segment.com",
        "fullstory.com", "mouseflow.com", "clarity.ms", "adsrvr.org", "adnxs.com", "criteo.com", "taboola.com",
        "outbrain.com", "mgid.com", "propellerads.com", "popads.net", "adcash.com", "exoclick.com",
        "juicyads.com", "trafficjunky.com", "onclickads.net", "revcontent.com", "bidvertiser.com",
    )

    /** True when the bundled ad-block enhancement is on. */
    private fun pluginOn(): Boolean = BuiltinPlugins.enabled(BuiltinPlugins.ADBLOCK_PLUS)

    /** True when ad blocking is on for the page whose host is [pageHost]. */
    fun enabledFor(pageHost: String?): Boolean =
        WebPrefs.adBlock && (pageHost == null || SitePrefs.get(pageHost, SitePrefs.ADS) != SitePrefs.OFF)

    /** Whether [host] is on the list (without counting it as a blocked request). */
    fun isListed(host: String?): Boolean {
        // "doubleclick.net." (with the root dot) is the same host and must not slip through.
        var h = host?.lowercase()?.trimEnd('.') ?: return false
        val extra = pluginOn()
        while (true) {
            if (h in hosts || (extra && h in pluginHosts)) return true
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false
            h = h.substring(dot + 1)
        }
    }

    fun shouldBlock(host: String?): Boolean {
        if (host.isNullOrEmpty()) return false
        var h = host.lowercase().trimEnd('.')
        val extra = pluginOn()
        // Walk up the domain: a.b.example.com -> b.example.com -> example.com
        while (true) {
            if (h in hosts || (extra && h in pluginHosts)) { blockedCount++; return true }
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false   // never test a bare TLD
            h = h.substring(dot + 1)
        }
    }

    /** A fresh empty 2xx response (new stream each call — a reused stream would be consumed). */
    fun blockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /** The cosmetic filter for the current built-in plugin state (base rules plus the extra ad slots). */
    fun cosmeticJs(): String =
        if (pluginOn()) COSMETIC_JS + EXTRA_COSMETIC_JS else COSMETIC_JS

    private const val EXTRA_COSMETIC_JS = """
(function(){try{
 if(document.getElementById('ls-cosmetic-plus'))return;
 var s=document.createElement('style');s.id='ls-cosmetic-plus';
 s.textContent='[class*="float-ad"],[id*="float-ad"],[class*="fixed-ad"],[id*="fixed-ad"],'
  +'[class*="popup-ad"],[id*="popup-ad"],[class*="chapter-ad"],[class*="read-ad"],[class*="novel-ad"],'
  +'[class*="video-ad"],[id*="video-ad"],[class*="player-ad"],[id*="player-ad"],[class*="ad-overlay"],'
  +'[class*="ad-float"],[class*="adsbygoogle"],[id^="BAIDU_SSP"],[class^="ec-tuiguang"],'
  +'[id^="tanx-"],[class*="tanx-"],[id*="google_ads_iframe"],[class*="sponsored"],[data-ad-client],'
  +'[data-ad-slot],[aria-label="广告"],[aria-label="Advertisement"]'
  +'{display:none!important;height:0!important;min-height:0!important;max-height:0!important;margin:0!important;padding:0!important;overflow:hidden!important;}';
 (document.head||document.documentElement).appendChild(s);
}catch(e){}})();
"""

    /** Hides ad slots (and the blank gaps they leave) once a page has painted. */
    const val COSMETIC_JS = """
(function(){try{
 if(document.getElementById('ls-cosmetic'))return;
 var s=document.createElement('style');s.id='ls-cosmetic';
 s.textContent='ins.adsbygoogle,.adsbygoogle,[id^="google_ads"],[id^="div-gpt-ad"],[id*="-ad-slot"],[class*="ad-slot"],'
  +'[class*="advert"],[id*="advert"],[class~="ad-banner"],[class~="ad-container"],[class~="ads-container"],[class="ad"],[id="ad"],'
  +'[aria-label="Advertisement"],[data-ad-slot],[data-google-query-id],iframe[src*="doubleclick"],iframe[src*="googlesyndication"],'
  +'iframe[id^="google_ads"],.sponsored-content,.taboola,.outbrain,#taboola-below-article,.OUTBRAIN{display:none!important;height:0!important;min-height:0!important;margin:0!important;padding:0!important}';
 (document.head||document.documentElement).appendChild(s);
}catch(e){}})();
"""
}
