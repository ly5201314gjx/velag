package com.example.liquidsurf.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Global lock for tabs in the tab switcher (标签组锁定).
 *
 * One password protects every locked tab. Locked cards show a mosaic in the switcher; opening or
 * closing one asks for the password. After one successful entry the whole app session stays unlocked
 * (一次进入 app 只需输入一次密码) until the process ends, without ever storing the password itself —
 * only a salted PBKDF2 hash is kept. Locked tabs are remembered by their stable trail id so the lock
 * survives restarts and the tombstone restore.
 */
object TabLock {
    private const val PREFS = "sr_tab_lock"
    private const val KEY_SALT = "salt"
    private const val KEY_HASH = "hash"
    private const val KEY_LOCKED = "locked"
    private const val ITERATIONS = 120_000

    private var prefs: SharedPreferences? = null

    /** Stable trail ids of the locked tabs. Observable so the switcher redraws at once. */
    var locked: Set<String> by mutableStateOf(emptySet())
        private set

    /** Whether a global password has been set. */
    var hasPassword: Boolean by mutableStateOf(false)
        private set

    /** Entered once in this app session: every locked tab opens and closes without asking again. Not persisted. */
    var unlocked: Boolean by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        hasPassword = p.contains(KEY_HASH) && p.contains(KEY_SALT)
        locked = p.getStringSet(KEY_LOCKED, emptySet())?.toSet() ?: emptySet()
    }

    fun remember(context: Context) {
        if (prefs == null) init(context)
    }

    /** Whether a tab is locked (uses the tab's stable trail id). */
    fun isLocked(trailId: String?): Boolean = trailId != null && trailId in locked

    /** Whether a card should hide its picture: locked and the session has not been unlocked. */
    fun hidden(trailId: String?): Boolean = isLocked(trailId) && !unlocked

    /** Sets (or replaces) the global password. The new lock shows as a mosaic until the password is entered once. */
    fun setPassword(context: Context, password: String) {
        remember(context)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(password, salt)
        prefs?.edit()?.putString(KEY_SALT, b64(salt))?.putString(KEY_HASH, b64(hash))?.apply()
        hasPassword = true
        unlocked = false
    }

    /** Checks a password. A correct password unlocks the session for every locked tab. */
    fun unlock(context: Context, password: String): Boolean {
        remember(context)
        val p = prefs ?: return false
        val salt = p.getString(KEY_SALT, null)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() } ?: return false
        val expected = p.getString(KEY_HASH, null)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() } ?: return false
        val actual = derive(password, salt)
        val ok = MessageDigest.isEqual(expected, actual)
        if (ok) unlocked = true
        return ok
    }

    fun lock(context: Context, trailIds: Collection<String>) {
        remember(context)
        val next = locked + trailIds.filter { it.isNotBlank() }
        if (next == locked) return
        locked = next
        prefs?.edit()?.putStringSet(KEY_LOCKED, next)?.apply()
    }

    fun unlockTab(context: Context, trailId: String) {
        remember(context)
        if (trailId !in locked) return
        val next = locked - trailId
        locked = next
        prefs?.edit()?.putStringSet(KEY_LOCKED, next)?.apply()
    }

    /** Called when the locked tabs are closed for good, so the password can be set again later. */
    fun clearAll(context: Context) {
        remember(context)
        locked = emptySet()
        prefs?.edit()?.remove(KEY_LOCKED)?.apply()
    }

    /** For tests: forget the session state without touching stored data. */
    internal fun resetSessionForTest() {
        unlocked = false
    }

    internal fun clearForTest() {
        prefs?.edit()?.clear()?.apply()
        prefs = null
        locked = emptySet()
        hasPassword = false
        unlocked = false
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
}
