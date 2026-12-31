package com.example.liquidsurf.data

/** A button that can sit in the toolbar's bottom row (Tabs and Menu always stay; Reload lives in the address bar). */
enum class BarAction(val id: String, val label: String) {
    BACK("back", "Back"),
    FORWARD("forward", "Forward"),
    HOME("home", "Home"),
    NEW_TAB("newtab", "New Tab"),
    BOOKMARK("bookmark", "Bookmark"),
    SHARE("share", "Share"),
    READER("reader", "Reader"),
    FIND("find", "Find"),
    TRANSLATE("translate", "Translate"),
    DESKTOP("desktop", "Desktop"),
    DOWNLOADS("downloads", "Downloads"),
    HISTORY("history", "History"),
    PRIVATE("private", "Private"),
    READ_ALOUD("readaloud", "Read Aloud"),
    SITE_PANEL("site", "Site Panel"),
    ;
    companion object { fun of(id: String): BarAction? = entries.firstOrNull { it.id == id } }
}

/** An action for the menu's top row (four of them). */
enum class QuickAction(val id: String, val label: String) {
    NEW_TAB("newtab", "New Tab"),
    PRIVATE("private", "Private"),
    SHARE("share", "Share"),
    BOOKMARKS("bookmarks", "Bookmarks"),
    DOWNLOADS("downloads", "Downloads"),
    FIND("find", "Find"),
    READER("reader", "Reader"),
    TRANSLATE("translate", "Translate"),
    DESKTOP("desktop", "Desktop"),
    HISTORY("history", "History"),
    READ_ALOUD("readaloud", "Read Aloud"),
    ;
    companion object { fun of(id: String): QuickAction? = entries.firstOrNull { it.id == id } }
}

/** A row in the ••• menu card. Rows can be held and dragged up or down; the order is saved. */
enum class MenuBlock(val id: String) {
    BOOKMARK("bookmark"), READING("reading"), SHELF("shelf"), FIND("find"), READER("reader"), TRANSLATE("translate"),
    LISTEN("listen"), STOP_LISTEN("stoplisten"), DESKTOP("desktop"), SNIFFER("sniffer"), KERNEL("kernel"),
    SITE_SETTINGS("site"), COPY_LINK("copy"), WATCH("watch"), LOCK("lock"), ADD_HOME("addhome"), PRINT("print"),
    FORWARD("forward"), LIBRARY("library"), DOWNLOADS("downloads"), RECENT("recent"), EXTENSIONS("extensions"),
    SETTINGS("settings"), RELOAD("reload"),
    ;
    companion object { fun of(id: String): MenuBlock? = entries.firstOrNull { it.id == id } }
}

/** What holding Back or Forward does. */
enum class HoldHistory(val label: String) { HISTORY("History"), NONE("Nothing") }
/** What holding the Tabs button does. */
enum class HoldTabs(val label: String) { NEW_TAB("New Tab"), NEW_PRIVATE("New Private Tab"), NONE("Nothing") }
/** What holding the address bar does. */
enum class HoldAddress(val label: String) { MENU("Copy, Paste and Go"), COPY("Copy Link"), NONE("Nothing") }

/**
 * The customisable toolbar: which buttons sit in the bottom row's four slots, what the menu's top row holds.
 * Stored as plain comma lists so other devices (and older versions) can read them; anything unknown is ignored.
 */
object ToolbarConfig {
    const val SLOTS = 4
    const val QUICK = 4

    /** Today's bottom row: Back, Forward, Home, Share (then Menu, which always stays). */
    val DEFAULT_SLOTS = listOf(BarAction.BACK, BarAction.FORWARD, BarAction.HOME, BarAction.SHARE)
    val DEFAULT_QUICK = listOf(QuickAction.NEW_TAB, QuickAction.PRIVATE, QuickAction.BOOKMARKS, QuickAction.SHARE)
    val DEFAULT_MENU = listOf(
        MenuBlock.BOOKMARK, MenuBlock.READING, MenuBlock.SHELF, MenuBlock.FIND, MenuBlock.READER, MenuBlock.TRANSLATE,
        MenuBlock.LISTEN, MenuBlock.STOP_LISTEN, MenuBlock.DESKTOP, MenuBlock.SNIFFER, MenuBlock.KERNEL,
        MenuBlock.SITE_SETTINGS, MenuBlock.COPY_LINK, MenuBlock.WATCH, MenuBlock.LOCK, MenuBlock.ADD_HOME,
        MenuBlock.PRINT, MenuBlock.FORWARD, MenuBlock.LIBRARY, MenuBlock.DOWNLOADS, MenuBlock.RECENT,
        MenuBlock.EXTENSIONS, MenuBlock.SETTINGS, MenuBlock.RELOAD,
    )

    /** The old "Middle Button" setting (0 Home, 1 New Tab, 2 Bookmark, 3 Reload) as the button for the middle slot. */
    fun middleFromLegacy(middle: Int): BarAction = when (middle) {
        1 -> BarAction.NEW_TAB
        2 -> BarAction.BOOKMARK
        else -> BarAction.HOME           // Reload (3) is always in the address bar now
    }

    /**
     * The slots from a stored list [stored]; with nothing stored yet, today's row with the old middle button
     * ([legacyMiddle]) in the middle. Always exactly [SLOTS] buttons, no duplicates (a damaged list is repaired
     * from the defaults).
     */
    fun slots(stored: String?, legacyMiddle: Int = 0): List<BarAction> {
        if (stored.isNullOrBlank()) return DEFAULT_SLOTS.toMutableList().also { it[2] = middleFromLegacy(legacyMiddle) }
        val read = stored.split(',').mapNotNull { BarAction.of(it.trim()) }.distinct().take(SLOTS).toMutableList()
        for (d in DEFAULT_SLOTS + BarAction.entries) if (read.size < SLOTS && d !in read) read.add(d)
        return read
    }

    fun encodeSlots(slots: List<BarAction>): String = slots.joinToString(",") { it.id }

    /**
     * [action] dropped on slot [index]: it goes there; if it was already in another slot the two swap, so the row
     * never holds a button twice.
     */
    fun place(slots: List<BarAction>, index: Int, action: BarAction): List<BarAction> {
        if (index !in slots.indices) return slots
        val out = slots.toMutableList()
        val was = out.indexOf(action)
        if (was == index) return slots
        if (was >= 0) out[was] = out[index]
        out[index] = action
        return out
    }

    fun quick(stored: String?): List<QuickAction> {
        if (stored.isNullOrBlank()) return DEFAULT_QUICK
        val read = stored.split(',').mapNotNull { QuickAction.of(it.trim()) }.distinct().take(QUICK).toMutableList()
        for (d in DEFAULT_QUICK + QuickAction.entries) if (read.size < QUICK && d !in read) read.add(d)
        return read
    }

    fun encodeQuick(q: List<QuickAction>): String = q.joinToString(",") { it.id }

    /** [action] put in quick-row place [index] (swapping if it was elsewhere in the row). */
    fun placeQuick(q: List<QuickAction>, index: Int, action: QuickAction): List<QuickAction> {
        if (index !in q.indices) return q
        val out = q.toMutableList()
        val was = out.indexOf(action)
        if (was == index) return q
        if (was >= 0) out[was] = out[index]
        out[index] = action
        return out
    }

    /** Drag-reorder the quick row: move the action at [from] to [to], shifting the ones in between along. */
    fun moveQuick(q: List<QuickAction>, from: Int, to: Int): List<QuickAction> {
        if (from !in q.indices || to !in q.indices || from == to) return q
        val out = q.toMutableList()
        val item = out.removeAt(from)
        out.add(to, item)
        return out
    }

    /** The saved menu block order, repaired from the defaults for anything missing or unknown. */
    fun menu(stored: String?): List<MenuBlock> {
        if (stored.isNullOrBlank()) return DEFAULT_MENU
        val read = stored.split(',').mapNotNull { MenuBlock.of(it.trim()) }.distinct().toMutableList()
        for (d in DEFAULT_MENU) if (d !in read) read.add(d)
        return read
    }

    fun encodeMenu(order: List<MenuBlock>): String = order.joinToString(",") { it.id }

    /**
     * Drag-reorder the visible rows: [visible] is the on-screen subset of [order], and [from]/[to] are
     * indices in it. Hidden rows keep their slots; only the visible rows change places.
     */
    fun moveMenu(order: List<MenuBlock>, visible: List<MenuBlock>, from: Int, to: Int): List<MenuBlock> {
        if (from !in visible.indices || to !in visible.indices || from == to) return order
        val newVisible = visible.toMutableList().also { out -> out.add(to, out.removeAt(from)) }
        val slots = order.indices.filter { order[it] in newVisible }
        if (slots.size != newVisible.size) return order
        val out = order.toMutableList()
        slots.forEachIndexed { i, slot -> out[slot] = newVisible[i] }
        return out
    }
}
