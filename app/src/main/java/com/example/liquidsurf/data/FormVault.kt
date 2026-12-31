package com.example.liquidsurf.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** One answer in a saved form: what the field is called, what kind it is, and what was typed. */
data class SavedField(val key: String, val label: String, val type: String, val value: String)

/**
 * A filled-in form kept for next time: account details, addresses, a survey's answers, a registration form…
 * [host] is the site (without www.), [fields] the keyed answers.
 */
data class SavedForm(
    val id: String,
    val host: String,
    val url: String,
    val title: String,
    val fields: List<SavedField>,
    val saved: Long = System.currentTimeMillis(),
    val used: Long = 0L,
)

/**
 * Everything people type into pages other than passwords. Kept in the same password manager screen as logins,
 * sealed with an Android Keystore key that never leaves the device — opening the manager needs no password.
 */
object FormVault {
    private const val ALIAS = "liquidsurf-forms"
    private const val FILE = "forms.sealed"
    private const val MAX_FORMS = 600
    private const val MAX_FIELDS = 80
    private const val MAX_VALUE = 4000

    /** What the screens and the prompts read; changes when anything is saved or deleted. */
    val forms = mutableStateListOf<SavedForm>()
    private var loaded = false

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)

    @Synchronized
    fun ensure(context: Context) {
        if (loaded) return
        loaded = true
        val f = file(context)
        if (!f.exists()) return
        runCatching {
            val raw = f.readBytes()
            if (raw.size <= 12) return
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
            val array = JSONArray(String(cipher.doFinal(raw, 12, raw.size - 12)))
            forms.clear()
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val fa = o.optJSONArray("fields") ?: continue
                val fields = ArrayList<SavedField>()
                for (j in 0 until fa.length()) {
                    val fo = fa.optJSONObject(j) ?: continue
                    val value = fo.optString("v")
                    if (value.isNotEmpty()) fields += SavedField(fo.optString("k"), fo.optString("l"), fo.optString("t"), value)
                }
                if (fields.isEmpty()) continue
                forms += SavedForm(o.optString("id").ifEmpty { UUID.randomUUID().toString() }, o.getString("host"), o.optString("url"),
                    o.optString("title"), fields, o.optLong("saved"), o.optLong("used"))
            }
        }
    }

    @Synchronized
    private fun write(context: Context) {
        // Never overwrite a file that was not read first (the in-memory list could be empty).
        if (!loaded) return
        val array = JSONArray()
        forms.take(MAX_FORMS).forEach { f ->
            val fa = JSONArray()
            f.fields.forEach { fa.put(JSONObject().put("k", it.key).put("l", it.label).put("t", it.type).put("v", it.value)) }
            array.put(JSONObject().put("id", f.id).put("host", f.host).put("url", f.url).put("title", f.title).put("saved", f.saved).put("used", f.used).put("fields", fa))
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(array.toString().toByteArray())
        val f = file(context)
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeBytes(sealed)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    private fun siteKey(host: String): String =
        (com.example.liquidsurf.web.normalizeHost(host.trim().lowercase()) ?: host.trim().lowercase()).removePrefix("www.")

    private fun clean(fields: List<SavedField>): List<SavedField> {
        val seen = HashSet<String>()
        val out = ArrayList<SavedField>()
        for (f in fields) {
            if (out.size >= MAX_FIELDS) break
            val key = f.key.trim().take(120)
            val value = f.value.take(MAX_VALUE)
            if (key.isEmpty() || value.isBlank() || !seen.add(key)) continue
            out += SavedField(key, f.label.trim().take(80), f.type.trim().take(24), value)
        }
        return out
    }

    private fun signature(fields: List<SavedField>): String = fields.map { it.key }.sorted().joinToString("\u0001")

    /** Saved forms for a site, the one used last first. */
    fun forHost(context: Context, host: String?): List<SavedForm> {
        ensure(context)
        val h = host?.let(::siteKey)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        return forms.filter { it.host == h }.sortedWith(compareByDescending<SavedForm> { it.used }.thenByDescending { it.saved })
    }

    /**
     * The best saved form for the fields a page is asking about: the one sharing the most field keys, then the one
     * used last. Null when nothing overlaps.
     */
    fun find(context: Context, host: String?, keys: List<String>): SavedForm? {
        ensure(context)
        val candidates = forHost(context, host)
        if (candidates.isEmpty() || keys.isEmpty()) return null
        val wanted = keys.toSet()
        return candidates.maxWithOrNull(
            compareBy<SavedForm> { f -> f.fields.count { it.key in wanted } }.thenBy { it.used }.thenBy { it.saved },
        )?.takeIf { f -> f.fields.any { it.key in wanted } }
    }

    /** The saved form whose keys and answers are exactly [fields], if there is one. */
    fun exact(context: Context, host: String?, fields: List<SavedField>): SavedForm? {
        ensure(context)
        val h = host?.let(::siteKey) ?: return null
        val clean = clean(fields)
        if (clean.isEmpty()) return null
        return forms.firstOrNull { it.host == h && signature(it.fields) == signature(clean) && sameValues(it.fields, clean) }
    }

    /** True when both field lists hold the same answers for the same keys (labels may differ). */
    fun sameValues(a: List<SavedField>, b: List<SavedField>): Boolean {
        if (a.size != b.size) return false
        val other = b.associate { it.key to it.value }
        return a.all { other[it.key] == it.value }
    }

    /**
     * Saves or updates a form. A form with the same site and the same field keys (or the record [updateId]) is
     * updated in place. Returns what was stored, or null when there was nothing worth keeping.
     */
    @Synchronized
    fun save(context: Context, host: String, url: String, title: String, fields: List<SavedField>, updateId: String? = null): SavedForm? {
        ensure(context)
        val clean = clean(fields)
        if (clean.isEmpty()) return null
        val h = siteKey(host)
        if (h.isEmpty()) return null
        val at = updateId?.let { id -> forms.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
            ?: forms.indexOfFirst { it.host == h && signature(it.fields) == signature(clean) }
        val next = if (at >= 0) {
            val old = forms[at]
            old.copy(url = url.ifBlank { old.url }, title = title.ifBlank { old.title }, fields = clean, saved = System.currentTimeMillis()).also { forms[at] = it }
        } else {
            SavedForm(UUID.randomUUID().toString(), h, url, title, clean).also { forms.add(0, it) }
        }
        while (forms.size > MAX_FORMS) forms.removeAt(forms.lastIndex)
        write(context)
        return next
    }

    fun used(context: Context, id: String) {
        ensure(context)
        val at = forms.indexOfFirst { it.id == id }
        if (at >= 0) { forms[at] = forms[at].copy(used = System.currentTimeMillis()); write(context) }
    }

    @Synchronized
    fun delete(context: Context, id: String) {
        ensure(context)
        if (forms.removeAll { it.id == id }) write(context)
    }

    @Synchronized
    fun deleteAll(context: Context) {
        ensure(context)
        if (forms.isNotEmpty()) { forms.clear(); write(context) }
    }

    /** Tests only: the in-memory list is dropped and the file is read again. */
    fun forgetForTests() {
        loaded = false
        forms.clear()
    }
}
