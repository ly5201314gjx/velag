package com.example.liquidsurf.hostile

import android.content.Context
import android.net.Uri
import com.example.liquidsurf.data.FormVault
import com.example.liquidsurf.data.SavedField
import com.example.liquidsurf.web.BrowserTab
import com.example.liquidsurf.web.HybridKernel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** 2.2: the form-fill vault (all fillable fields) and the Lg hybrid kernel profile. */
@RunWith(RobolectricTestRunner::class)
class VaultAndKernelTest {
    private lateinit var context: Context

    @Before fun setUp() {
        FakeAndroidKeyStore.install()
        context = RuntimeEnvironment.getApplication()
        reset()
    }

    @After fun tearDown() { reset(); HybridKernel.forgetForTests() }

    private fun reset() {
        FormVault.forgetForTests()
        File(context.filesDir, "forms.sealed").delete()
        File(context.filesDir, "forms.sealed.tmp").delete()
        context.getSharedPreferences("sr_kernel", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** Windows cannot rename over an existing file; move the temp file in place as Android would. */
    private fun settle() {
        val tmp = File(context.filesDir, "forms.sealed.tmp")
        if (tmp.exists()) java.nio.file.Files.move(tmp.toPath(), File(context.filesDir, "forms.sealed").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    private fun restart() {
        settle()
        FormVault.forgetForTests()
        FormVault.ensure(context)
    }

    private fun field(k: String, label: String, v: String, ty: String = "text") = SavedField(k, label, ty, v)

    @Test fun formsSaveUpdateAndSurviveRestart() {
        val f = listOf(field("name", "姓名", "张三"), field("phone", "电话", "13800000000"), field("q1", "最喜欢的城市", "杭州"))
        val saved = FormVault.save(context, "forms.example", "https://forms.example/survey", "满意度问卷", f)!!
        assertEquals("forms.example", saved.host)
        assertEquals(1, FormVault.forms.size)
        assertEquals(3, FormVault.forms.single().fields.size)
        restart()
        assertEquals(1, FormVault.forms.size)
        assertEquals("张三", FormVault.forms.single().fields.first { it.key == "name" }.value)

        // The same site and the same field keys update in place.
        FormVault.save(context, "www.forms.example", "https://forms.example/survey2", "第二份问卷", listOf(field("name", "姓名", "李四"), field("phone", "电话", "13900000000"), field("q1", "最喜欢的城市", "上海")))
        assertEquals(1, FormVault.forms.size)
        assertEquals("李四", FormVault.forms.single().fields.first { it.key == "name" }.value)
    }

    @Test fun matchingPicksTheFormWithMostOverlappingKeys() {
        FormVault.save(context, "shop.example", "https://shop.example/a", "地址", listOf(field("name", "姓名", "张三"), field("addr", "地址", "一号路")))
        FormVault.save(context, "shop.example", "https://shop.example/b", "问卷", listOf(field("q1", "问题一", "是"), field("q2", "问题二", "否"), field("q3", "问题三", "很好")))
        val found = FormVault.find(context, "shop.example", listOf("q1", "q2", "q3"))!!
        assertEquals("问卷", found.title)
        assertEquals(3, found.fields.size)
        assertNull(FormVault.find(context, "shop.example", listOf("unrelated")))

        // Typing exactly the saved answers marks the form used instead of offering a save.
        val exact = FormVault.exact(context, "shop.example", found.fields)
        assertNotNull(exact)
        assertNull(FormVault.exact(context, "shop.example", found.fields.map { it.copy(value = "changed") }))
    }

    @Test fun emptyAndUnsafeFormsAreIgnoredAndLookupIsBySite() {
        assertNull(FormVault.save(context, "x.example", "https://x.example/", "t", emptyList()))
        assertNull(FormVault.save(context, "x.example", "https://x.example/", "t", listOf(field(" ", "空", "值"), field("k", "空值", "  "))))
        FormVault.save(context, "bank.example", "https://bank.example/", "t", listOf(field("a", "A", "b")))
        assertTrue(FormVault.forHost(context, "other.example").isEmpty())
        assertNotNull(FormVault.forHost(context, "bank.example").single())
    }

    @Test fun vaultBridgeCapturesOffersAndFillsForms() {
        val tab = BrowserTab(1, context)
        val answers = ArrayList<String>()
        fun page(origin: String, json: String) = tab.passwords.onMessage(json, Uri.parse(origin), true) { answers += it }
        tab.load("https://forms.example/q")
        page("https://forms.example", """{"t":"fields","f":[{"k":"name","l":"姓名","ty":"text"},{"k":"q1","l":"问题一","ty":"text"}],"title":"问卷"}""")
        assertNull(tab.formFillOffer)                                     // nothing saved yet

        page("https://forms.example", """{"t":"formfill","f":[{"k":"name","l":"姓名","ty":"text","v":"张三"},{"k":"q1","l":"问题一","ty":"text","v":"很好"}],"title":"问卷"}""")
        val offer = tab.formSave!!
        assertEquals("forms.example", offer.host); assertEquals(2, offer.fields.size); assertFalse(offer.update)
        tab.saveFormOffer(offer)
        assertNull(tab.formSave)
        assertEquals(2, FormVault.forms.single().fields.size)

        // Next page with the same form: the "use it?" prompt appears.
        tab.load("https://forms.example/thanks")
        page("https://forms.example", """{"t":"fields","f":[{"k":"name","l":"姓名","ty":"text"},{"k":"q1","l":"问题一","ty":"text"}],"title":"问卷"}""")
        val fill = tab.formFillOffer!!
        assertEquals(FormVault.forms.single().id, fill.form.id)
        tab.useFormFill(fill)
        assertNull(tab.formFillOffer)
        assertTrue(answers.last().contains("\"t\":\"fillform\""))
        assertTrue(answers.last().contains("张三"))
        assertTrue(FormVault.forms.single().used > 0)
    }

    @Test fun answeringNoDoesNotBlockTheNextPromptAndNonFormMessagesAreSafe() {
        val tab = BrowserTab(2, context)
        tab.load("https://forms.example/")
        val body = """{"t":"formfill","f":[{"k":"q1","l":"问题一","ty":"text","v":"是"}],"title":"问卷"}"""
        tab.passwords.onMessage(body, Uri.parse("https://forms.example"), true) { }
        val first = tab.formSave!!
        tab.dismissFormOffer(first)
        assertNull(tab.formSave)
        // The same answers again don't nag in the same page.
        tab.passwords.onMessage(body, Uri.parse("https://forms.example"), true) { }
        assertNull(tab.formSave)
        // Different answers (or a new page) offer again.
        tab.passwords.onMessage("""{"t":"formfill","f":[{"k":"q1","l":"问题一","ty":"text","v":"否"}],"title":"问卷"}""", Uri.parse("https://forms.example"), true) { }
        assertNotNull(tab.formSave)
        // A password form prompt takes priority and a frame or other site is ignored.
        tab.passwords.onMessage(body, Uri.parse("https://evil.example"), true) { }
        assertNotNull(tab.formSave)
        // Huge values are capped, and answers without values are ignored.
        tab.formSave = null
        tab.passwords.onMessage("""{"t":"formfill","f":[{"k":"k","l":"L","v":"${"x".repeat(10_000)}"}]}""", Uri.parse("https://forms.example"), true) { }
        assertEquals(4000, tab.formSave!!.fields.single().value.length)
    }

    @Test fun kernelProfilesAndFallback() {
        HybridKernel.forgetForTests()
        HybridKernel.init(context)
        assertEquals(HybridKernel.Mode.AUTO, HybridKernel.resolve(context, "example.com"))
        assertTrue(HybridKernel.userAgent(HybridKernel.Mode.AUTO, false, "Mozilla/5.0 Chrome/131 Mobile").contains("Chrome"))
        assertEquals(HybridKernel.WEBKIT_MOBILE_UA, HybridKernel.userAgent(HybridKernel.Mode.WEBKIT, false, "x"))
        assertEquals(HybridKernel.WEBKIT_DESKTOP_UA, HybridKernel.userAgent(HybridKernel.Mode.WEBKIT, true, "x"))
        assertTrue(HybridKernel.compatScript(HybridKernel.Mode.AUTO)!!.contains("sr-webcore"))
        assertNull(HybridKernel.compatScript(HybridKernel.Mode.CHROMIUM))

        // Per-site override, remembered across starts; www/m subdomains share the choice.
        HybridKernel.setSite(context, "www.shop.example", HybridKernel.Mode.WEBKIT)
        HybridKernel.forgetForTests()
        assertEquals(HybridKernel.Mode.WEBKIT, HybridKernel.resolve(context, "m.shop.example"))
        assertEquals(HybridKernel.Mode.AUTO, HybridKernel.resolve(context, "other.example"))
        HybridKernel.setSite(context, "shop.example", HybridKernel.Mode.AUTO)
        assertEquals(HybridKernel.Mode.AUTO, HybridKernel.resolve(context, "shop.example"))
        HybridKernel.setGlobal(context, HybridKernel.Mode.CHROMIUM)
        assertEquals(HybridKernel.Mode.CHROMIUM, HybridKernel.resolve(context, "fresh.example"))
        assertEquals(HybridKernel.Mode.AUTO, HybridKernel.next(HybridKernel.Mode.WEBKIT))

        // A site rule is applied to a tab as it loads; cycling the kernel saves the site choice.
        val tab = BrowserTab(3, context)
        tab.load("https://kernel.example/")
        assertEquals(HybridKernel.Mode.CHROMIUM, tab.kernelMode)
        tab.cycleKernel()
        assertEquals(HybridKernel.Mode.WEBKIT, tab.kernelMode)
        assertEquals(HybridKernel.Mode.WEBKIT, HybridKernel.resolve(context, "kernel.example"))
        tab.destroy()
    }
}