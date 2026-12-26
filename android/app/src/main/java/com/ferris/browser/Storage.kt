package com.ferris.browser

import android.content.Context
import com.ferris.browser.core.RrfCore
import java.io.File

/**
 * Everything that survives a restart.
 *
 * Settings are a single validated wire string that Blood owns the schema for;
 * history and bookmarks are tab-separated files the core ranks and exports.
 * Nothing is stored that the browser does not show the user in a panel.
 */
class Storage(context: Context) {

    private val prefs = context.getSharedPreferences("rrf", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "rrf").apply { mkdirs() }
    private val historyFile = File(dir, "history.tsv")
    private val bookmarksFile = File(dir, "bookmarks.tsv")

    // --- settings -----------------------------------------------------------
    /** The canonical settings wire; defaults come from the Blood schema. */
    var settings: String
        get() = prefs.getString(KEY_SETTINGS, null) ?: RrfCore.defaultSettings()
        set(value) = prefs.edit().putString(KEY_SETTINGS, RrfCore.parseSettings(value)).apply()

    fun get(key: String): String = RrfCore.setting(settings, key)

    fun isOn(key: String): Boolean = get(key) == "on"

    /** Apply one override and return the new wire (validated and clamped). */
    fun put(key: String, value: String): String {
        val lines = settings.lineSequence().filter { !it.startsWith("$key=") }.toMutableList()
        lines.add("$key=$value")
        val parsed = RrfCore.parseSettings(lines.joinToString("\n"))
        settings = parsed
        return parsed
    }

    fun allowlist(): List<String> =
        get("block_allowlist").split("|").map { it.trim() }.filter { it.isNotEmpty() }

    fun allow(site: String): String {
        val current = allowlist().toMutableList()
        if (site.isNotBlank() && !current.contains(site)) current.add(site)
        return put("block_allowlist", current.joinToString("|"))
    }

    fun disallow(site: String): String =
        put("block_allowlist", allowlist().filterNot { it == site }.joinToString("|"))

    // --- theme --------------------------------------------------------------
    var themeOverride: String
        get() = prefs.getString(KEY_THEME_SEED, "") ?: ""
        set(value) = prefs.edit().putString(KEY_THEME_SEED, value).apply()

    // --- history ------------------------------------------------------------
    fun history(): String = if (historyFile.exists()) historyFile.readText() else ""

    /** Record a visit, folding repeat visits into one line. */
    fun visit(url: String, title: String, private: Boolean = false) {
        if (private || url.isBlank() || url.startsWith("about:")) return
        val now = System.currentTimeMillis() / 1000
        val lines = history().split("\n").filter { it.isNotBlank() }.toMutableList()
        val index = lines.indexOfFirst { it.substringBefore('\t') == url }
        val visits = if (index >= 0) {
            (lines[index].split("\t").getOrNull(3)?.toIntOrNull() ?: 1) + 1
        } else {
            1
        }
        val line = RrfCore.recordLine(url, title, now, visits)
        if (index >= 0) lines[index] = line else lines.add(0, line)
        if (lines.size > 4000) {
            val keep = lines.take(4000)
            historyFile.writeText(RrfCore.pruneHistory(keep.joinToString("\n"), 0, 4000))
        } else {
            historyFile.writeText(lines.joinToString("\n"))
        }
    }

    fun clearHistory() {
        historyFile.delete()
    }

    fun pruneHistory() {
        val cutoff = System.currentTimeMillis() / 1000 - 90L * 24 * 3600
        historyFile.writeText(RrfCore.pruneHistory(history(), cutoff, 4000))
    }

    // --- bookmarks ----------------------------------------------------------
    fun bookmarks(): String = if (bookmarksFile.exists()) bookmarksFile.readText() else ""

    fun isBookmarked(url: String): Boolean =
        bookmarks().split("\n").any { it.substringBefore('\t') == url }

    fun toggleBookmark(url: String, title: String): Boolean {
        if (url.isBlank() || url.startsWith("about:")) return false
        val lines = bookmarks().split("\n").filter { it.isNotBlank() }.toMutableList()
        val index = lines.indexOfFirst { it.substringBefore('\t') == url }
        return if (index >= 0) {
            lines.removeAt(index)
            bookmarksFile.writeText(lines.joinToString("\n"))
            false
        } else {
            lines.add(0, RrfCore.recordLine(url, title, System.currentTimeMillis() / 1000, 1))
            bookmarksFile.writeText(lines.joinToString("\n"))
            true
        }
    }

    fun removeBookmark(url: String) {
        val lines = bookmarks().split("\n").filter { it.isNotBlank() && it.substringBefore('\t') != url }
        bookmarksFile.writeText(lines.joinToString("\n"))
    }

    fun bookmarksHtml(): String = RrfCore.bookmarksHtml(bookmarks())

    // --- session ------------------------------------------------------------
    var session: String
        get() = prefs.getString(KEY_SESSION, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SESSION, value).apply()

    // --- extensions ---------------------------------------------------------
    /** Installed extension ids, `|`-separated. */
    var installed: String
        get() = prefs.getString(KEY_EXTENSIONS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EXTENSIONS, value).apply()

    fun installedIds(): List<String> = installed.split("|").filter { it.isNotBlank() }

    fun install(id: String) {
        val ids = installedIds().toMutableList()
        if (!ids.contains(id)) ids.add(id)
        installed = ids.joinToString("|")
    }

    fun uninstall(id: String) {
        installed = installedIds().filterNot { it == id }.joinToString("|")
    }

    var extensionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_EXT_ON, true)
        set(value) = prefs.edit().putBoolean(KEY_EXT_ON, value).apply()

    private companion object {
        const val KEY_SETTINGS = "settings"
        const val KEY_SESSION = "session"
        const val KEY_EXTENSIONS = "extensions"
        const val KEY_EXT_ON = "extensions_enabled"
        const val KEY_THEME_SEED = "theme_seed"
    }
}
