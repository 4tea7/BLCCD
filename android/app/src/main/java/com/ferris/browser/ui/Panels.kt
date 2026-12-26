package com.ferris.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ferris.browser.BrowserState
import com.ferris.browser.core.RrfCore

/**
 * Every overlay in the browser. One sheet container, one row vocabulary: the
 * panels stay boring so the engine work is what people notice.
 */

@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    val palette = Pal.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(palette.bg, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .border(1.dp, palette.hairline, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .clickable(enabled = false) {}
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title.uppercase(),
                    color = palette.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "DONE",
                    color = palette.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onClose() },
                )
            }
            Spacer(Modifier.height(8.dp))
            content()
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun RowItem(title: String, subtitle: String, trailing: String = "›", onClick: () -> Unit) {
    val palette = Pal.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = 13.sp)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = palette.muted,
                    fontSize = 10.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(trailing, color = palette.accent, fontSize = 13.sp)
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = Pal.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = 13.sp)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = palette.muted, fontSize = 10.5.sp)
            }
        }
        Switch(checked = checked, onCheckedChange = { onChange(it) })
    }
}

@Composable
fun Badge(text: String, color: Color) {
    Box(
        Modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

// --- menu ------------------------------------------------------------------

@Composable
fun MenuPanel(state: BrowserState, onClose: () -> Unit) {
    Sheet("Menu", onClose) {
        val tab = state.active
        if (tab != null && tab.reader) {
            RowItem("Exit reader", "back to ${RrfCore.display(tab.readerFrom)}") {
                state.toggleReader()
                onClose()
            }
        } else {
            RowItem("Reader mode", "the article, without the page around it") {
                state.toggleReader()
                onClose()
            }
        }
        RowItem("Tabs", "${state.tabs.size} open, single tap to switch") { state.panel = BrowserState.Panel.TABS }
        RowItem("Bookmarks", "saved pages and HTML export") { state.panel = BrowserState.Panel.BOOKMARKS }
        RowItem("History", "ranked by Blood") { state.panel = BrowserState.Panel.HISTORY }
        RowItem("Extensions", "content scripts, popups, permissions") { state.panel = BrowserState.Panel.EXTENSIONS }
        RowItem("Themes", "Aero, Graffiti, Win98, PS2, Wii…") { state.panel = BrowserState.Panel.THEMES }
        RowItem("Downloads", "file names chosen by the core") { state.panel = BrowserState.Panel.DOWNLOADS }
        RowItem("Settings", "search, blocking, privacy, text") { state.panel = BrowserState.Panel.SETTINGS }
        RowItem("About", "core version and rule counts") { state.panel = BrowserState.Panel.ABOUT }
        RowItem("Homepage", state.storage.get("homepage")) {
            state.load(state.storage.get("homepage"))
        }
        RowItem("Share this page", state.active?.url ?: "") { state.share(state.active?.url ?: "") }
    }
}

// --- tabs ------------------------------------------------------------------

@Composable
fun TabsPanel(state: BrowserState, onClose: () -> Unit) {
    Sheet("Tabs", onClose) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(state.tabs) { tab ->
                val palette = Pal.current
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { state.select(tab.id); onClose() }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            tab.title.ifBlank { if (tab.url.isBlank()) "New tab" else RrfCore.display(tab.url) },
                            color = if (tab.id == state.active?.id) palette.accent else palette.text,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            tab.group.ifBlank { RrfCore.display(tab.url) },
                            color = palette.muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "close",
                        color = palette.muted,
                        fontSize = 10.sp,
                        modifier = Modifier.clickable { state.close(tab.id) },
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        RowItem("New tab", "opens at the start page") { state.newTab(""); onClose() }
        RowItem("Duplicate this tab", "same URL, same group") { state.duplicateActive(); onClose() }
    }
}

// --- history & bookmarks ---------------------------------------------------

@Composable
fun HistoryPanel(state: BrowserState, onClose: () -> Unit) {
    val entries = state.storage.history().split("\n").filter { it.isNotBlank() }.takeLast(200).reversed()
    Sheet("History", onClose) {
        if (entries.isEmpty()) {
            EmptyNote("Nothing recorded yet.")
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(entries) { line ->
                    val f = line.split("\t")
                    val url = f.getOrElse(0) { "" }
                    val title = f.getOrElse(1) { url }
                    RowItem(title, RrfCore.display(url), "→") {
                        state.load(url)
                        onClose()
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        RowItem("Clear history", "cannot be undone") {
            state.storage.clearHistory()
            onClose()
        }
    }
}

@Composable
fun BookmarksPanel(state: BrowserState, onClose: () -> Unit) {
    val entries = state.storage.bookmarks().split("\n").filter { it.isNotBlank() }
    Sheet("Bookmarks", onClose) {
        if (entries.isEmpty()) {
            EmptyNote("Tap the star in the address bar to save a page.")
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                items(entries) { line ->
                    val f = line.split("\t")
                    val url = f.getOrElse(0) { "" }
                    val title = f.getOrElse(1) { url }
                    RowItem(title, RrfCore.display(url), "→") {
                        state.load(url)
                        onClose()
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        RowItem("Export as HTML", "netscape format, importable anywhere") {
            val html = state.storage.bookmarksHtml()
            if (html.isNotBlank()) {
                state.share("data:text/html;charset=utf-8," + android.net.Uri.encode(html))
            }
        }
    }
}

// --- downloads -------------------------------------------------------------

@Composable
fun DownloadsPanel(state: BrowserState, onClose: () -> Unit) {
    Sheet("Downloads", onClose) {
        EmptyNote(
            "Files land in Downloads. Blood picks the file name, and anything that " +
                "can install software asks before it starts.",
        )
        RowItem("Open the Downloads app", "") {
            val intent = android.content.Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
            runCatching { state.context.startActivity(intent) }
            onClose()
        }
        RowItem("Show a recent file", "test the prompt") {
            state.requestDownload("https://example.com/files/rrf-sample.zip", "")
            onClose()
        }
    }
}

@Composable
fun EmptyNote(text: String) {
    val palette = Pal.current
    Text(text, color = palette.muted, fontSize = 11.5.sp, modifier = Modifier.padding(vertical = 10.dp))
}

// --- extensions ------------------------------------------------------------

@Composable
fun ExtensionsPanel(state: BrowserState, onClose: () -> Unit) {
    val palette = Pal.current
    val catalogue = state.extensions.catalogue()
    Sheet("Extensions", onClose) {
        ToggleRow(
            "Extensions enabled",
            "content scripts run only where a manifest allows",
            state.storage.extensionsEnabled,
        ) { on ->
            state.storage.extensionsEnabled = on
            state.active?.webView?.reload()
        }
        Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
            items(catalogue) { entry ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.name, color = palette.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Badge(
                            text = entry.risk.uppercase(),
                            color = when (entry.risk) {
                                "high" -> palette.danger
                                "medium" -> palette.warn
                                else -> palette.accent
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        val installed = state.extensions.isInstalled(entry.id)
                        Text(
                            if (installed) "remove" else "install",
                            color = palette.accent,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable {
                                if (installed) state.extensions.uninstall(entry.id)
                                else state.extensions.install(entry.id)
                                state.active?.webView?.reload()
                            },
                        )
                    }
                    Text(
                        entry.description.ifBlank { entry.id },
                        color = palette.muted,
                        fontSize = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "v${entry.version} · ${entry.permissions.joinToString(", ").ifBlank { "no API permissions" }}",
                        color = palette.muted,
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.extensions.isInstalled(entry.id) && entry.popup.isNotBlank()) {
                        Text(
                            "open popup",
                            color = palette.accent,
                            fontSize = 10.5.sp,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clickable {
                                    val url = state.extensions.popupFor(entry.id)
                                    if (url != null) state.extensionPopup = entry.id to url
                                },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        EmptyNote(
            "Extensions are manifest v3 bundles shipped with the APK. A store link is " +
                "validated by the core (id, CRX URL) before it would ever be fetched.",
        )
    }
}

// --- themes ----------------------------------------------------------------

@Composable
fun ThemesPanel(state: BrowserState, onClose: () -> Unit) {
    val palette = Pal.current
    val themes = RrfCore.themes()
    val seeds = listOf("2F8FD8" to "Aero blue", "F24D3D" to "Graffiti red", "37E27A" to "Terminal green", "FFB000" to "Solar amber")
    Sheet("Themes", onClose) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(themes) { spec ->
                val preview = paletteOf(spec)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { state.applyTheme(spec.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.width(52.dp)) {
                        Swatch(preview.bg)
                        Swatch(preview.accent)
                        Swatch(preview.text)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(spec.name, color = palette.text, fontSize = 13.sp)
                        Text(
                            if (spec.dark) "dark · glass ${if (spec.glass) "on" else "off"}" else "light · glass ${if (spec.glass) "on" else "off"}",
                            color = palette.muted,
                            fontSize = 10.sp,
                        )
                    }
                    if (palette.id == spec.id) Badge("ACTIVE", palette.accent)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("DERIVED", color = palette.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            seeds.forEach { (seed, label) ->
                Column(
                    Modifier.clickable { state.applyTheme(palette.id, seed) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Swatch(hex(seed))
                    Text(label, color = palette.muted, fontSize = 8.5.sp)
                }
            }
        }
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(
        Modifier
            .size(16.dp)
            .background(color, RoundedCornerShape(3.dp))
            .border(1.dp, Pal.current.hairline, RoundedCornerShape(3.dp)),
    )
}

// --- settings --------------------------------------------------------------

@Composable
fun SettingsPanel(state: BrowserState, onClose: () -> Unit) {
    val palette = Pal.current
    val settings = state.settings
    val engines = RrfCore.engines()
    Sheet("Settings", onClose) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
            item {
                Text("SEARCH", color = palette.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                engines.forEach { (name, template) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { state.setSetting("search_template", template) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(name, color = palette.text, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                        if (RrfCore.setting(settings, "search_template") == template) {
                            Badge("ACTIVE", palette.accent)
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("PRIVACY", color = palette.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                ToggleRow(
                    "Block trackers and ads",
                    "${state.blocker.listStats.networks} filter rules · ${RrfCore.trackerRuleCount()} built-in hosts",
                    state.storage.isOn("blocking"),
                ) { state.setSetting("blocking", if (it) "on" else "off") }
                ToggleRow("HTTPS first", "upgrade plain-http navigation", state.storage.isOn("https_first")) {
                    state.setSetting("https_first", if (it) "on" else "off")
                }
                ToggleRow("Third-party cookies", "off by default", state.storage.isOn("third_party_cookies")) {
                    state.setSetting("third_party_cookies", if (it) "on" else "off")
                }
                ToggleRow("Do not track header", "", state.storage.isOn("do_not_track")) {
                    state.setSetting("do_not_track", if (it) "on" else "off")
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("PAGES", color = palette.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                ToggleRow("JavaScript", "", state.storage.isOn("javascript")) {
                    state.setSetting("javascript", if (it) "on" else "off")
                }
                ToggleRow("Load images", "", state.storage.isOn("images")) {
                    state.setSetting("images", if (it) "on" else "off")
                }
                ToggleRow("Desktop user agent", "ask for the desktop site", state.storage.isOn("desktop_ua")) {
                    state.setSetting("desktop_ua", if (it) "on" else "off")
                }
                RowItem(
                    "Text size",
                    "${RrfCore.setting(settings, "font_scale")}%  ·  tap to cycle",
                    "↻",
                ) {
                    val next = when (RrfCore.setting(settings, "font_scale")) {
                        "100" -> "115"
                        "115" -> "130"
                        "130" -> "85"
                        else -> "100"
                    }
                    state.setSetting("font_scale", next)
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("TABS", color = palette.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                ToggleRow("Restore tabs on launch", "", state.storage.isOn("restore_tabs")) {
                    state.setSetting("restore_tabs", if (it) "on" else "off")
                }
                ToggleRow("Ask before downloads", "", state.storage.isOn("downloads_ask")) {
                    state.setSetting("downloads_ask", if (it) "on" else "off")
                }
                ToggleRow(
                    "Reader mode for long articles",
                    "400 words or more open as a reader page; type :reader to force it",
                    state.storage.isOn("reader_mode"),
                ) { state.setSetting("reader_mode", if (it) "on" else "off") }
            }
            val allowlist = state.storage.allowlist()
            if (allowlist.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text("ALLOWED SITES", color = palette.muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    allowlist.forEach { host ->
                        RowItem(host, "trackers are not blocked here", "remove") {
                            state.disallowSite(host)
                        }
                    }
                }
            }
        }
    }
}

// --- about -----------------------------------------------------------------

@Composable
fun AboutPanel(state: BrowserState, onClose: () -> Unit) {
    val palette = Pal.current
    Sheet("About", onClose) {
        Text("RRF Browser ${RrfCore.version()}", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "RetroRustFrisbee Browser, rebuilt with its core in Blood.",
            color = palette.muted,
            fontSize = 11.5.sp,
        )
        Spacer(Modifier.height(10.dp))
        KeyValue("Core", if (RrfCore.available) "Blood ${RrfCore.version()} (native)" else "Kotlin fallback (${RrfCore.loadError ?: "no library"})")
        KeyValue("Renderer", "Android System WebView")
        KeyValue("Filter rules", "${state.blocker.listStats.networks} network · ${state.blocker.listStats.cosmetics} cosmetic")
        KeyValue("Built-in trackers", "${RrfCore.trackerRuleCount()}")
        KeyValue("Themes", "${RrfCore.themes().size}")
        KeyValue("Reader", if (state.active?.reader == true) "on" else "off · :reader")
        KeyValue("Extensions", "${state.extensions.installed().size} installed")
        if (!RrfCore.available) {
            Spacer(Modifier.height(8.dp))
            Text(
                "lib rrf_core.so did not load: ${RrfCore.loadError ?: "unknown"}. " +
                    "The browser is running the Kotlin mirror of the core.",
                color = palette.warn,
                fontSize = 10.5.sp,
            )
        }
    }
}

@Composable
private fun KeyValue(key: String, value: String) {
    val palette = Pal.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(key, color = palette.muted, fontSize = 11.sp, modifier = Modifier.width(120.dp))
        Text(value, color = palette.text, fontSize = 11.sp)
    }
}

// --- overlays --------------------------------------------------------------

@Composable
fun DownloadPrompt(state: BrowserState) {
    val pending = state.download ?: return
    val palette = Pal.current
    Sheet("Download", { state.download = null }) {
        Text(pending.fileName, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            pending.reason.ifBlank { "This file will be saved to Downloads." },
            color = if (pending.risk == "safe") palette.muted else palette.warn,
            fontSize = 11.5.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            RrfCore.display(pending.url),
            color = palette.muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        RowItem("Download", "save to Downloads", "↓") { state.confirmDownload(pending) }
        RowItem("Cancel", "", "×") { state.download = null }
    }
}

@Composable
fun ConfirmPrompt(state: BrowserState) {
    val confirm = state.confirm ?: return
    val palette = Pal.current
    Sheet(confirm.title, { state.confirm = null }) {
        Text(confirm.message, color = palette.warn, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        RowItem(confirm.proceedLabel, "you can come back from this", "→") {
            state.confirm = null
            confirm.onProceed()
        }
        RowItem("Cancel", "", "×") { state.confirm = null }
    }
}

@Composable
fun LinkMenu(state: BrowserState, onClose: () -> Unit) {
    val url = state.linkMenu ?: return
    Sheet("Link", onClose) {
        Text(
            RrfCore.display(url),
            color = Pal.current.text,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        RowItem("Open in this tab", state.active?.title ?: "", "→") {
            state.load(url)
            state.linkMenu = null
        }
        RowItem("Open in a new tab", "same group", "+") {
            state.newTab(url, state.active?.group ?: RrfCore.groupFor(url))
            state.linkMenu = null
        }
        RowItem("Open in this group", "group: ${state.active?.group?.ifBlank { RrfCore.groupFor(url) } ?: ""}", "¤") {
            state.openInGroup(url)
            state.linkMenu = null
        }
        RowItem("Copy link", "", "⧉") {
            state.copy(url, "Link copied")
            state.linkMenu = null
        }
        RowItem("Share link", "", "↗") {
            state.share(url)
            state.linkMenu = null
        }
    }
}
