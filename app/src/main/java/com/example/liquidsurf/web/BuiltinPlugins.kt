package com.example.liquidsurf.web

import android.content.Context
import android.content.SharedPreferences
import android.webkit.WebView
import androidx.compose.runtime.mutableStateMapOf
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.WeakHashMap

/**
 * Plugins that ship inside velag（浏览器） and work without installing anything. They plug into the same
 * web engine as the user-installed userscripts and Chrome extensions, but are maintained by the app.
 */
object BuiltinPlugins {
    const val ADBLOCK_PLUS = "adblock_plus"
    const val SNIFFER_PRO = "sniffer_pro"
    const val NOVEL_CLEAN = "novel_clean"
    const val READER_AUTO = "reader_auto"
    const val SEARCH_CLEAN = "search_clean"
    const val READ_CLEAN = "read_clean"
    const val MOBILE_CLEAN = "mobile_clean"
    const val VIDEO_ENHANCE = "video_enhance"

    data class Plugin(
        val id: String,
        val name: String,
        val description: String,
        val version: String,
        val defaultOn: Boolean = true,
    )

    val all: List<Plugin> = listOf(
        Plugin(ADBLOCK_PLUS, "强力广告拦截", "在基础拦截之上追加常见视频贴片、悬浮广告与统计域名，并隐藏更多广告位。", "2.0", true),
        Plugin(SNIFFER_PRO, "视频与资源嗅探增强", "深度监听页面请求与动态插入的媒体元素，提高视频、音频和 HLS 流地址的识别率。", "1.2", true),
        Plugin(NOVEL_CLEAN, "小说阅读净化", "自动识别小说章节页，隐藏悬浮广告与无关模块，调整为护眼、舒适的阅读排版。", "1.1", true),
        Plugin(READER_AUTO, "阅读模式", "自动识别小说、文章、新闻等可阅读页面，在页面左下方弹出“阅读模式”小卡片，一键进入清爽阅读界面；可随时在此关闭。", "1.0", true),
        Plugin(SEARCH_CLEAN, "搜索引擎净化", "隐藏百度、必应、谷歌、搜狗、360 搜索结果里的推广广告与右侧推广栏，只留自然结果。", "1.0", true),
        Plugin(READ_CLEAN, "阅读模式增强", "在知乎、CSDN、掘金、简书、微信公众号等页面隐藏登录弹窗与悬浮工具条，自动展开全文，恢复文字选择与复制。", "1.0", true),
        Plugin(MOBILE_CLEAN, "移动端弹窗拦截", "隐藏网页里常见的“打开 APP”、下载客户端浮层与底部推广条，减少误触。", "1.0", true),
        Plugin(VIDEO_ENHANCE, "视频播放增强", "解除网页视频的画中画限制，支持空格播放、方向键快进快退与音量调节，并保留内联播放。", "1.0", true),
    )

    private val state = mutableStateMapOf<String, Boolean>()
    private var prefs: SharedPreferences? = null
    private val views = WeakHashMap<WebView, List<ScriptHandler>>()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("ls_plugins", Context.MODE_PRIVATE)
        prefs = p
        all.forEach { pl -> state[pl.id] = p.getBoolean(pl.id, pl.defaultOn) }
    }

    fun enabled(id: String): Boolean = state[id] ?: all.firstOrNull { it.id == id }?.defaultOn ?: false

    fun setEnabled(context: Context, id: String, on: Boolean) {
        if (enabled(id) == on) return
        state[id] = on
        val p = context.applicationContext.getSharedPreferences("ls_plugins", Context.MODE_PRIVATE)
        p.edit().putBoolean(id, on).apply()
        if (id == SNIFFER_PRO) Sniffer.refresh()
        refresh()
    }

    // ---- page scripts ----

    const val NOVEL_JS = """(function(){try{
  if(window.__lsNovel)return; window.__lsNovel=1;
  var SEL='#content,#chaptercontent,#booktxt,#BookText,#htmlContent,.content,.chapter-content,.read-content,.txtnav,.showtxt,.article-content,.novel-content,article';
  var JUNK='.ad,.ads,.advert,.adsbygoogle,ins.adsbygoogle,iframe[src*="ad"],iframe[src*="ads"],.chapter-ad,.read-ad,.novel-ad,.recommend-ad,.float-ad,.fixed-ad,[id^="ad_"],[id^="ad-"],[class^="ad-"],[class*=" ad-"],[class*="advert"],[id*="advert"]';
  var apply=function(){
    try{
      if(document.getElementById('ls-novel'))return;
      var best=null,score=0,list=document.querySelectorAll(SEL);
      for(var i=0;i<list.length;i++){var e=list[i];if(e.closest('nav,footer,header,aside'))continue;var t=(e.innerText||e.textContent||'').trim();if(t.length>score){score=t.length;best=e;}}
      if(!best||score<500)return;
      var title=document.title||'';
      var head=(document.body&&document.body.innerText||'').slice(0,1500);
      var novelish=/(\u7b2c\s*[0-9\u96f6\u4e00\u4e8c\u4e09\u56db\u4e94\u516d\u4e03\u516b\u4e5d\u5341\u767e\u5343\u4e07\u4e24]+\s*[\u7ae0\u8282\u56de\u5377\u8bdd]|chapter\s*\d+)/i.test(title)||/(\u7b2c\s*[0-9\u96f6\u4e00\u4e8c\u4e09\u56db\u4e94\u516d\u4e03\u516b\u4e5d\u5341\u767e\u5343\u4e07\u4e24]+\s*[\u7ae0\u8282\u56de\u5377\u8bdd])/.test(head);
      var known=(best.id&&/content|chapter|book|txt|read/i.test(best.id))||/(content|chapter|read|txt|book)/i.test(best.className||'');
      if(!novelish&&!known)return;
      var st=document.createElement('style'); st.id='ls-novel';
      st.textContent='#content,#chaptercontent,#booktxt,#BookText,#htmlContent,.content,.chapter-content,.read-content,.txtnav,.showtxt,.article-content,.novel-content{max-width:820px!important;margin-left:auto!important;margin-right:auto!important;font-size:19px!important;line-height:1.95!important;letter-spacing:.02em!important;color:#23201b!important;background:#f6f1e7!important;padding:18px 18px 34px!important;border-radius:14px!important;box-sizing:border-box!important;word-break:break-word!important;}'+
      'body{background:#efe8da!important;}'+
      '@media (prefers-color-scheme: dark){body{background:#121212!important;}#content,#chaptercontent,#booktxt,#BookText,#htmlContent,.content,.chapter-content,.read-content,.txtnav,.showtxt,.article-content,.novel-content{color:#e8e2d6!important;background:#1b1b1b!important;}}'+
      JUNK+'{display:none!important;height:0!important;min-height:0!important;margin:0!important;padding:0!important;}'+
      'html{scroll-behavior:smooth;}';
      (document.head||document.documentElement).appendChild(st);
    }catch(e){}
  };
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',apply,{once:true});else apply();
  setTimeout(function(){try{var s=document.getElementById('ls-novel');if(s&&!s.isConnected)apply();}catch(e){}},1200);
}catch(e){}})();"""

    const val SEARCH_CLEAN_JS = """(function(){try{
  if(window.__lsSearchClean)return; window.__lsSearchClean=1;
  var host=location.hostname, CSS='';
  if(/baidu\.com/.test(host)) CSS='#content_left .result-op[data-tuiguang],#content_left .ec_tuiguang_ppouter,.EC_result[data-tuiguang],#content_left [data-tuiguang],#content_left [class*="tuiguang"],#content_right,.cr-offset,.s_wrap .rs,.EC_ppim_top,.c-container .ec_tuiguang_pplink,.c-container:has([data-tuiguang]){display:none!important;}';
  else if(/bing\.com/.test(host)) CSS='#b_results > li.b_ad,#b_results > li.b_adTop,#b_results > li.b_adBottom,.b_ad,.b_adLastChild,#b_context .b_ans[data-tag*="Ad"],.b_adSlug{display:none!important;}';
  else if(/google\./.test(host)) CSS='#tads,#tadsb,#bottomads,.commercial-unit-desktop-top,.uEierd,.cu-container,.Krnil,.M8OgIe{display:none!important;}';
  else if(/sogou\.com/.test(host)) CSS='.vrwrap[data-md5],.rb[data-md5],.biz_vrwrap,.vrResult[data-md5],.results .vrwrap:has(.vurl){display:none!important;}';
  else if(/so\.com/.test(host)) CSS='.res-list[data-md5],.res-list:has(.e_clear),.business-res,.res-list:has([class*="ad"]),.e_clear{display:none!important;}';
  if(!CSS)return;
  var s=document.createElement('style');s.id='ls-search-clean';s.textContent=CSS;(document.head||document.documentElement).appendChild(s);
}catch(e){}})();"""

    const val READ_CLEAN_JS = """(function(){try{
  if(window.__lsReadClean)return; window.__lsReadClean=1;
  var host=location.hostname;
  if(!/zhihu\.com|csdn\.net|juejin\.cn|jianshu\.com|weixin\.qq\.com|cnblogs\.com|segmentfault\.com|51cto\.com|oschina\.net/.test(host))return;
  var s=document.createElement('style'); s.id='ls-read-clean';
  s.textContent='html,body{-webkit-user-select:text!important;user-select:text!important;}'+
  '.Post-Sub,.Post-SubTop,.RichContent-actions,.RecommendationListBox,.csdn-side-toolbar,.toolbar-inside,.passport-login-container,.passport-login-tip-container,.login-mask,.login-modal,.login-dialog,.signin-modal,.signin-dialog,.open-app,.app-open,.download-app,.fix-app,.bottom-app-bar,.global-app-download,.weixin-app-download,[class*="openApp"],[id*="openApp"],[class*="OpenApp"],[class*="app-download"],[class*="downloadApp"],.feed-to-app,.app-guide,.guide-app,.zhihu-app-promotion,.MobileModal,.Modal-wrapper{display:none!important;}'+
  'article,.Post-RichTextContainer,.article-content,.markdown-body,#content_views,.RichContent-inner{max-width:860px!important;margin-left:auto!important;margin-right:auto!important;line-height:1.85!important;font-size:17px!important;}'+
  'body{overflow:auto!important;}';
  (document.head||document.documentElement).appendChild(s);
  var unlock=function(){try{var all=document.querySelectorAll('body *');for(var i=0;i<all.length;i++){var e=all[i];var cs=getComputedStyle(e);if(cs.userSelect==='none'||cs.webkitUserSelect==='none'){e.style.setProperty('user-select','text','important');e.style.setProperty('-webkit-user-select','text','important');}}}catch(e){}};
  var expand=function(){try{var all=document.querySelectorAll('button,a,div,span');for(var i=0;i<all.length&&i<4000;i++){var t=(all[i].innerText||'').trim();if(t==='展开阅读全文'||t==='阅读全文'||t==='展开全部'||t==='显示全部'||t==='查看全文'){try{all[i].click();}catch(e){}}}}catch(e){}};
  var apply=function(){unlock();expand();};
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',apply,{once:true});else apply();
  setTimeout(apply,1200); setTimeout(unlock,3000);
}catch(e){}})();"""

    const val MOBILE_CLEAN_JS = """(function(){try{
  if(window.__lsMobileClean)return; window.__lsMobileClean=1;
  var CSS='.smart-app-banner,.open-app-btn,.open-app,.openApp,.app-open-btn,.download-app-btn,.app-download-bar,.app-download-banner,.m-open-app,.m-open-app-btn,.app-guide-bar,.guide-app-bar,.client-download,.client-download-bar,.app-promote,.app-promotion,.app-banner,[class*="open-app-"],[class*="openApp-"],[id*="open-app"],[id*="openApp"],[class*="download-app"],[class*="downloadApp"],[class*="app-download"],[class*="appDownload"]{display:none!important;}';
  var s=document.createElement('style');s.id='ls-mobile-clean';s.textContent=CSS;(document.head||document.documentElement).appendChild(s);
}catch(e){}})();"""

    const val VIDEO_ENHANCE_JS = """(function(){try{
  if(window.__lsVideoEnhance)return; window.__lsVideoEnhance=1;
  var fix=function(v){try{v.playsInline=true;v.setAttribute('playsinline','');v.removeAttribute('disablePictureInPicture');v.removeAttribute('controlslist');if(v.controlsList&&v.controlsList.remove){['nodownload','nofullscreen','noremoteplayback'].forEach(function(x){try{v.controlsList.remove(x)}catch(e){}});}}catch(e){}};
  var all=function(){try{var l=document.querySelectorAll('video,audio');for(var i=0;i<l.length;i++)fix(l[i]);}catch(e){}};
  var key=function(e){try{var t=e.target;if(t&&/INPUT|TEXTAREA|SELECT/.test(t.tagName)||t&&t.isContentEditable)return;var vs=document.querySelectorAll('video');if(!vs.length)return;var v=null;for(var i=0;i<vs.length;i++){var r=vs[i].getBoundingClientRect();if(r.width>100&&r.height>80){v=vs[i];break;}}if(!v)v=vs[0];if(e.code==='Space'){e.preventDefault();if(v.paused)v.play();else v.pause();}else if(e.code==='ArrowRight'){v.currentTime=Math.min(v.duration||1e9,v.currentTime+5);}else if(e.code==='ArrowLeft'){v.currentTime=Math.max(0,v.currentTime-5);}else if(e.code==='ArrowUp'){e.preventDefault();v.volume=Math.min(1,v.volume+0.1);}else if(e.code==='ArrowDown'){e.preventDefault();v.volume=Math.max(0,v.volume-0.1);}else if(e.code==='KeyF'){if(v.requestFullscreen)v.requestFullscreen();else if(v.webkitEnterFullscreen)v.webkitEnterFullscreen();}}catch(e){}};
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',all,{once:true});else all();
  if(window.MutationObserver){var mo=new MutationObserver(all);mo.observe(document.documentElement||document,{childList:true,subtree:true});}
  document.addEventListener('keydown',key,true);
}catch(e){}})();"""

    private fun scriptFor(id: String): String? = when (id) {
        NOVEL_CLEAN -> NOVEL_JS
        SEARCH_CLEAN -> SEARCH_CLEAN_JS
        READ_CLEAN -> READ_CLEAN_JS
        MOBILE_CLEAN -> MOBILE_CLEAN_JS
        VIDEO_ENHANCE -> VIDEO_ENHANCE_JS
        else -> null
    }

    fun prepare(webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        synchronized(views) { views[webView] = register(webView) }
    }

    private fun register(webView: WebView): List<ScriptHandler> =
        all.mapNotNull { p -> scriptFor(p.id)?.takeIf { enabled(p.id) } }
            .mapNotNull { js -> runCatching { WebViewCompat.addDocumentStartJavaScript(webView, js, setOf("*")) }.getOrNull() }

    /** Re-registers the page scripts on every tracked WebView (after a built-in plugin is switched). */
    fun refresh() {
        val work = {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) synchronized(views) {
                for (v in views.keys.toList()) {
                    views[v]?.forEach { runCatching { it.remove() } }
                    views[v] = register(v)
                }
            }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) work()
        else android.os.Handler(android.os.Looper.getMainLooper()).post(work)
    }
}
