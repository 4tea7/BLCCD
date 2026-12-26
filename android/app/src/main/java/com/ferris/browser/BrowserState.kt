package com.ferris.browser

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ferris.browser.core.RrfCore
import com.ferris.browser.engine.Downloads
import com.ferris.browser.engine.Extensions
import com.ferris.browser.engine.PageFactory
import com.ferris.browser.engine.Reader
import com.ferris.browser.engine.RequestBlocker
import com.ferris.browser.ui.Pal

/**
 * Everything the UI can see and change, in one place.
 *
 * The state object is deliberately the only mutable thing in the app: panels read
 * it, the WebViews report into it, and every decision that has a right answer goes
 * back out to Blood.
 */
class BrowserState(val context: Context) {

    enum class Panel { MENU, TABS, HISTORY, BOOKMARKS, DOWNLOADS, EXTENSIONS, THEMES, SETTINGS, ABOUT }

    data class PendingDownload(
        val url: String,
        val userAgent: String,
        val fileName: String,
        val risk: String,
        val reason: String,
    )

    data class Confirm(
        val title: String,
        val message: String,
        val proceedLabel: String,
        val onProceed: () -> Unit,
    )

    val storage = Storage(context)
    val blocker = RequestBlocker(context, storage)
    val extensions = Extensions(context, storage)

    var settings by mutableStateOf(storage.settings)
        private set

    val tabs = mutableStateListOf<BrowserTab>()
    var activeId by mutableStateOf(0L)
        private set
    private var nextId = 1L

    var omnibox by mutableStateOf("")
    var suggestions by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var panel by mutableStateOf<Panel?>(null)
    var download by mutableStateOf<PendingDownload?>(null)
    var confirm by mutableStateOf<Confirm?>(null)
    var linkMenu by mutableStateOf<String?>(null)
    var extensionPopup by mutableStateOf<Pair<String, String>?>(null)
    var toast by mutableStateOf<String?>(null)

    private val pages = PageFactory(
        context = context,
        storage = storage,
        blocker = blocker,
        extensions = extensions,
        onBlocked = { tab -> tab.blocked += 1 },
        onDownload = { _, url, agent -> requestDownload(url, agent) },
        onLinkLongPress = { tab, url ->
            select(tab.id)
            linkMenu = url
        },
        onNewWindow = { tab, url -> newTab(url, tab.group) },
        onStateChanged = {},
        onPageReady = { tab -> maybeAutoReader(tab) },
    )

    val active: BrowserTab? get() = tabs.firstOrNull { it.id == activeId } ?: tabs.firstOrNull()

    init {
        Pal.applyById(storage.get("theme"), storage.themeOverride)
        restoreSession()
        if (tabs.isEmpty()) newTab("")
        if (RrfCore.available) storage.pruneHistory()
    }

    // --- tabs ---------------------------------------------------------------
    fun newTab(url: String = "", group: String = ""): BrowserTab {
        // max_tabs is a Blood setting: past it, the least recently active tab goes.
        val cap = RrfCore.setting(settings, "max_tabs").toIntOrNull() ?: 12
        while (tabs.size >= cap && cap > 1) {
            val victim = tabs.firstOrNull { it.id != activeId }
            if (victim == null) break
            victim.webView?.destroy()
            tabs.remove(victim)
        }
        val tab = BrowserTab(nextId++, url = url, group = group)
        tabs.add(tab)
        activeId = tab.id
        if (url.isNotBlank()) tab.webView?.loadUrl(url)
        persistSession()
        return tab
    }

    fun select(id: Long) {
        if (tabs.none { it.id == id }) return
        activeId = id
        omnibox = ""
        suggestions = emptyList()
        persistSession()
    }

    fun close(id: Long) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val victim = tabs[index]
        val activeIndex = tabs.indexOfFirst { it.id == activeId }
        victim.webView?.destroy()
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            newTab("")
        } else {
            val next = RrfCore.afterClose(tabs.size + 1, index, activeIndex)
            activeId = tabs[next.coerceIn(0, tabs.size - 1)].id
        }
        if (panel == Panel.TABS && tabs.size == 1) panel = null
        persistSession()
    }

    fun cycleTab(step: Int) {
        if (tabs.size < 2) return
        val index = tabs.indexOfFirst { it.id == activeId }
        val next = RrfCore.nextTab(tabs.size, index, step)
        if (next >= 0) select(tabs[next].id)
    }

    fun duplicateActive() {
        val tab = active ?: return
        newTab(tab.url, tab.group)
    }

    /** Move focus to the tab of the same group, or open one. */
    fun openInGroup(url: String) {
        val tab = active
        val group = tab?.group?.ifBlank { RrfCore.groupFor(url) } ?: RrfCore.groupFor(url)
        val sibling = tabs.firstOrNull { it.group == group && it.id != (tab?.id ?: -1L) }
        if (sibling != null) {
            select(sibling.id)
            sibling.webView?.loadUrl(url)
        } else {
            val created = newTab(url, group)
            created.webView?.loadUrl(url)
        }
    }

    // --- navigation ---------------------------------------------------------
    fun load(url: String, tab: BrowserTab? = active) {
        val target = tab ?: return
        target.reader = false
        val normal = RrfCore.normalise(url)
        if (normal.isBlank()) return
        val info = RrfCore.urlInfo(normal)
        val safety = RrfCore.safety(normal)
        if (safety.dangerous && !normal.startsWith("http://127.0.0.1")) {
            confirm = Confirm(
                title = "Open anyway?",
                message = safety.reason.ifBlank { "This link looks unusual." },
                proceedLabel = "Open",
                onProceed = { reallyLoad(target, normal, info) },
            )
            return
        }
        if (info?.cleartext == true && storage.isOn("https_first")) {
            val upgraded = normal.replaceFirst("http://", "https://")
            reallyLoad(target, upgraded, RrfCore.urlInfo(upgraded))
            return
        }
        reallyLoad(target, normal, info)
    }

    private fun reallyLoad(tab: BrowserTab, url: String, info: RrfCore.UrlInfo?) {
        tab.group = info?.registrable ?: tab.group
        tab.url = url
        tab.title = ""
        tab.blocked = 0
        if (PageFactory.isInternal(url)) {
            tab.webView?.loadUrl("about:blank")
        } else {
            val view = tab.webView ?: pages.create(tab)
            view.loadUrl(url, pages.headers())
        }
        omnibox = ""
        suggestions = emptyList()
        persistSession()
    }

    /** The omnibox submit: URL, search, or `:` command. */
    fun navigate(input: String, template: String) {
        val classified = RrfCore.classify(input)
        when (classified.kind) {
            RrfCore.Kind.EMPTY -> Unit
            RrfCore.Kind.COMMAND -> {
                runCommand(classified.target)
                omnibox = ""
            }
            else -> {
                val url = RrfCore.resolve(input, template)
                if (url.isNotBlank()) load(url)
            }
        }
        suggestions = emptyList()
    }

    fun updateSuggestions(query: String) {
        if (query.length < 2) {
            suggestions = emptyList()
            return
        }
        suggestions = RrfCore.suggest(
            history = storage.history(),
            query = query,
            now = System.currentTimeMillis() / 1000,
            limit = 5,
        )
    }

    fun runCommand(name: String) {
        val trimmed = name.trim()
        when {
            trimmed == "menu" -> panel = Panel.MENU
            trimmed == "tabs" -> panel = Panel.TABS
            trimmed == "themes" || trimmed == "theme" -> panel = Panel.THEMES
            trimmed == "settings" -> panel = Panel.SETTINGS
            trimmed == "extensions" || trimmed == "ext" -> panel = Panel.EXTENSIONS
            trimmed == "history" || trimmed == "h" -> panel = Panel.HISTORY
            trimmed == "bookmarks" || trimmed == "b" -> panel = Panel.BOOKMARKS
            trimmed == "downloads" || trimmed == "d" -> panel = Panel.DOWNLOADS
            trimmed == "about" -> panel = Panel.ABOUT
            trimmed == "home" -> goHome()
            trimmed == "reload" || trimmed == "r" -> active?.webView?.reload()
            trimmed == "close" || trimmed == "x" -> active?.let { close(it.id) }
            trimmed == "duplicate" -> duplicateActive()
            trimmed == "newtab" || trimmed == "t" -> newTab("")
            trimmed == "next" -> cycleTab(1)
            trimmed == "prev" -> cycleTab(-1)
            trimmed == "reader" -> toggleReader()
            trimmed == "page" -> Reader.exit(this)
            trimmed == "bookmark" -> toggleBookmark()
            trimmed == "share" -> share(active?.url ?: "")
            trimmed == "cleardata" -> {
                storage.clearHistory()
                toast = "History cleared"
            }
            trimmed.startsWith("search ") -> load(
                RrfCore.resolve(trimmed.removePrefix("search "), storage.get("search_template")),
            )
            trimmed.startsWith("goto ") -> load(trimmed.removePrefix("goto "))
            else -> toast = "Unknown command: $trimmed"
        }
    }

    /** `reader_mode=on` means: a long article opens in reader view on its own. */
    private fun maybeAutoReader(tab: BrowserTab) {
        if (!storage.isOn("reader_mode")) return
        if (tab.url.isBlank() || !tab.url.startsWith("http")) return
        if (tab.id != activeId) return
        Reader.open(this, tab, auto = true)
    }

    fun toggleReader() = Reader.toggle(this)

    fun goHome() {
        val tab = active ?: return
        tab.url = ""
        tab.title = ""
        tab.blocked = 0
        tab.webView?.loadUrl("about:blank")
        omnibox = ""
        suggestions = emptyList()
    }

    fun share(url: String) {
        if (url.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share")) }
    }

    fun copy(text: String, what: String = "Copied") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("RRF Browser", text))
        toast = what
    }

    fun toggleBookmark() {
        val tab = active ?: return
        if (tab.url.isBlank()) return
        val added = storage.toggleBookmark(tab.url, tab.title)
        toast = if (added) "Bookmarked" else "Bookmark removed"
    }

    fun isBookmarked(url: String): Boolean = url.isNotBlank() && storage.isBookmarked(url)

    // --- downloads ----------------------------------------------------------
    fun requestDownload(url: String, userAgent: String) {
        val described = Downloads.describe(url)
        val pending = PendingDownload(url, userAgent, described.first, described.second, described.third)
        val risky = pending.risk != "safe"
        if (risky || storage.isOn("downloads_ask")) {
            download = pending
        } else {
            Downloads.enqueue(context, url, userAgent, pending.fileName, "")
        }
    }

    fun confirmDownload(pending: PendingDownload) {
        Downloads.enqueue(context, pending.url, pending.userAgent, pending.fileName, "")
        download = null
        toast = "Downloading ${pending.fileName}"
    }

    // --- settings & theme ---------------------------------------------------
    fun setSetting(key: String, value: String) {
        settings = storage.put(key, value)
        if (key == "theme") Pal.applyById(value, storage.themeOverride)
        if (key == "blocking") {
            blocker.reload()
            blocker.allowlistChanged()
        }
        if (key == "font_scale" || key == "javascript" || key == "images" || key == "desktop_ua") {
            pages.refreshAll(tabs)
        }
        if (key == "https_first" && storage.isOn("https_first")) {
            tabs.forEach { tab ->
                if (tab.url.startsWith("http://")) {
                    val upgraded = tab.url.replaceFirst("http://", "https://")
                    tab.webView?.loadUrl(upgraded)
                }
            }
        }
    }

    fun applyTheme(id: String, seed: String = "") {
        Pal.applyById(id, seed)
        if (seed.isNotBlank()) storage.themeOverride = seed else setSetting("theme", id)
    }

    fun allowSite(host: String) {
        settings = storage.allow(host)
        blocker.allowlistChanged()
        active?.webView?.reload()
        toast = "Allowed on $host"
    }

    fun disallowSite(host: String) {
        settings = storage.disallow(host)
        blocker.allowlistChanged()
        active?.webView?.reload()
        toast = "Blocking again on $host"
    }

    // --- session ------------------------------------------------------------
    fun persistSession() {
        if (!storage.isOn("restore_tabs")) return
        val rows = tabs.joinToString("\n") { tab ->
            val activeFlag = if (tab.id == activeId) "1" else "0"
            val pinned = if (tab.pinned) "1" else "0"
            "${tab.id}\t$activeFlag\t$pinned\t${tab.url}\t${tab.title}"
        }
        storage.session = RrfCore.sessionEncode(rows)
    }

    private fun restoreSession() {
        val decoded = RrfCore.sessionDecode(storage.session)
        if (decoded.isBlank()) return
        var activeUrl: String? = null
        for (line in decoded.split("\n")) {
            val f = line.split("\t")
            if (f.size < 4) continue
            val url = f[3]
            if (url.isBlank()) continue
            val title = f.getOrElse(4) { "" }
            val tab = BrowserTab(nextId++, url = url, group = RrfCore.groupFor(url))
            tab.title = title
            tab.pinned = f[2] == "1"
            tabs.add(tab)
            if (f[1] == "1") activeUrl = url
        }
        if (tabs.isNotEmpty()) {
            activeId = tabs.firstOrNull { it.url == activeUrl }?.id ?: tabs.first().id
        }
    }

    /**
     * The WebView for a tab, created on first sight.
     *
     * A restored session and a deep link both arrive with a URL but no view, so the
     * first draw is also the first load.
     */
    fun webViewFor(tab: BrowserTab): android.webkit.WebView {
        tab.webView?.let { return it }
        val view = pages.create(tab)
        if (tab.url.isNotBlank() && !PageFactory.isInternal(tab.url)) {
            view.loadUrl(tab.url, pages.headers())
        }
        return view
    }
}
