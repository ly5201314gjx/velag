package com.example.liquidsurf.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** A shelf folder (起点 / 番茄 style "分组"): one level, shown as a tab above the shelf. */
data class ShelfFolder(val id: String, val name: String, val createdAt: Long = 0L)

/**
 * A book / article / novel on the reading shelf: where it came from, its title and author, optional cover,
 * an optional folder, how far it was read, whether it is pinned to the top and when it was last opened.
 */
data class ShelfBook(
    val id: String,
    val url: String,
    val title: String,
    val author: String = "",
    val cover: String = "",
    val kind: String = "web",          // "web" page, "novel" chapter, "article"
    val folderId: String? = null,
    val progress: Float = 0f,          // 0..1 how far the reader had got
    val addedAt: Long = 0L,
    val lastReadAt: Long = 0L,
    val pinned: Boolean = false,
    val source: String = "",
)

/**
 * The reading shelf (阅读书架): books added from Reader mode / the menu / a novel page, with folders, pinning,
 * multi-select delete, move between folders, search and progress. Stored in the app's SharedPreferences so it
 * survives restarts and backups; independent from the old reading list.
 */
class Bookshelf(context: Context, private val prefs: SharedPreferences) {
    val books = mutableStateListOf<ShelfBook>()
    val folders = mutableStateListOf<ShelfFolder>()
    var loaded by mutableStateOf(false)
        private set

    init { load() }

    private fun load() {
        runCatching {
            books.clear()
            val arr = JSONArray(prefs.getString("shelf_books", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.isBlank()) continue
                books += ShelfBook(
                    id = o.optString("id").ifBlank { url.hashCode().toString() },
                    url = url, title = o.optString("title", url), author = o.optString("author"),
                    cover = o.optString("cover"), kind = o.optString("kind", "web"),
                    folderId = o.optString("folder").takeIf { it.isNotBlank() },
                    progress = o.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
                    addedAt = o.optLong("added"), lastReadAt = o.optLong("read"),
                    pinned = o.optBoolean("pinned"), source = o.optString("source"),
                )
            }
            folders.clear()
            val fa = JSONArray(prefs.getString("shelf_folders", "[]"))
            for (i in 0 until fa.length()) {
                val o = fa.optJSONObject(i) ?: continue
                val id = o.optString("id"); val name = o.optString("name")
                if (id.isNotBlank() && name.isNotBlank()) folders += ShelfFolder(id, name, o.optLong("created"))
            }
        }
        loaded = true
    }

    private fun save() {
        val arr = JSONArray()
        books.forEach { b ->
            arr.put(JSONObject().put("id", b.id).put("url", b.url).put("title", b.title).put("author", b.author)
                .put("cover", b.cover).put("kind", b.kind).put("folder", b.folderId ?: "")
                .put("progress", b.progress.toDouble()).put("added", b.addedAt).put("read", b.lastReadAt)
                .put("pinned", b.pinned).put("source", b.source))
        }
        val fa = JSONArray()
        folders.forEach { f -> fa.put(JSONObject().put("id", f.id).put("name", f.name).put("created", f.createdAt)) }
        prefs.edit().putString("shelf_books", arr.toString()).putString("shelf_folders", fa.toString()).apply()
    }

    /** Adds a page (or refreshes its title if already there). Returns the book. */
    fun add(url: String, title: String, author: String = "", kind: String = "web", folderId: String? = null, source: String = ""): ShelfBook {
        val clean = url.trim()
        val existing = books.firstOrNull { it.url == clean }
        if (existing != null) {
            val up = existing.copy(title = title.ifBlank { existing.title }, author = author.ifBlank { existing.author }, kind = kind.ifBlank { existing.kind })
            replace(up); return up
        }
        val now = System.currentTimeMillis()
        val b = ShelfBook(id = "b" + now.toString(36) + (books.size + 1), url = clean, title = title.ifBlank { clean }, author = author, kind = kind,
            folderId = folderId, addedAt = now, lastReadAt = now, source = source.ifBlank { runCatching { java.net.URI(clean).host?.removePrefix("www.") }.getOrNull().orEmpty() })
        books.add(0, b); save(); return b
    }

    fun remove(ids: Set<String>) { books.removeAll { it.id in ids }; save() }
    fun togglePin(id: String) { val b = books.firstOrNull { it.id == id } ?: return; replace(b.copy(pinned = !b.pinned)) }
    fun setProgress(id: String, p: Float) { val b = books.firstOrNull { it.id == id } ?: return; replace(b.copy(progress = p.coerceIn(0f, 1f), lastReadAt = System.currentTimeMillis())) }
    fun touch(id: String) { val b = books.firstOrNull { it.id == id } ?: return; replace(b.copy(lastReadAt = System.currentTimeMillis())) }
    fun rename(id: String, title: String) { val b = books.firstOrNull { it.id == id } ?: return; if (title.isNotBlank()) replace(b.copy(title = title.trim())) }
    fun updateCover(id: String, cover: String) { val b = books.firstOrNull { it.id == id } ?: return; if (cover.isNotBlank() && cover != b.cover) replace(b.copy(cover = cover)) }

    private fun replace(b: ShelfBook) {
        val i = books.indexOfFirst { it.id == b.id }
        if (i >= 0) books[i] = b else books.add(0, b)
        save()
    }

    /** Moves books to a folder (null = "全部"). */
    fun move(ids: Set<String>, folderId: String?) {
        val out = books.map { if (it.id in ids) it.copy(folderId = folderId) else it }
        books.clear(); books.addAll(out); save()
    }

    /** Creates a folder; returns null when the name is blank or already used. */
    fun addFolder(name: String): ShelfFolder? {
        val n = name.trim().take(24)
        if (n.isEmpty() || folders.any { it.name.equals(n, ignoreCase = true) }) return null
        val f = ShelfFolder("f" + System.currentTimeMillis().toString(36), n, System.currentTimeMillis())
        folders.add(f); save(); return f
    }

    /** Deletes a folder; books inside it go back to the top level ("全部"), never deleted. */
    fun removeFolder(id: String) {
        folders.removeAll { it.id == id }
        val out = books.map { if (it.folderId == id) it.copy(folderId = null) else it }
        books.clear(); books.addAll(out); save()
    }

    fun renameFolder(id: String, name: String) {
        val n = name.trim().take(24); if (n.isEmpty()) return
        val i = folders.indexOfFirst { it.id == id }; if (i >= 0) { folders[i] = folders[i].copy(name = n); save() }
    }

    /** Books on the shelf in display order: pinned first, then most recently read; [folderId] filters. */
    fun ordered(folderId: String? = null, query: String = ""): List<ShelfBook> {
        val q = query.trim()
        return books.filter { (folderId == null || it.folderId == folderId) && (q.isEmpty() || it.title.contains(q, true) || it.author.contains(q, true) || it.url.contains(q, true)) }
            .sortedWith(compareByDescending<ShelfBook> { it.pinned }.thenByDescending { it.lastReadAt }.thenByDescending { it.addedAt })
    }

    fun countIn(folderId: String?): Int = if (folderId == null) books.size else books.count { it.folderId == folderId }
    fun contains(url: String): Boolean = books.any { it.url == url }
}
