package com.ferris.browser

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.ferris.browser.core.RrfCore
import com.ferris.browser.ui.AboutPanel
import com.ferris.browser.ui.BookmarksPanel
import com.ferris.browser.ui.BottomBar
import com.ferris.browser.ui.ConfirmPrompt
import com.ferris.browser.ui.DownloadPrompt
import com.ferris.browser.ui.DownloadsPanel
import com.ferris.browser.ui.ExtensionsPanel
import com.ferris.browser.ui.HistoryPanel
import com.ferris.browser.ui.LinkMenu
import com.ferris.browser.ui.MenuPanel
import com.ferris.browser.ui.Pal
import com.ferris.browser.ui.SettingsPanel
import com.ferris.browser.ui.StartPage
import com.ferris.browser.ui.SuggestionList
import com.ferris.browser.ui.TabStrip
import com.ferris.browser.ui.TabsPanel
import com.ferris.browser.ui.ThemesPanel
import com.ferris.browser.ui.Toolbar
import kotlinx.coroutines.delay

/**
 * RRF Browser.
 *
 * A tab strip, an omnibox, a page, and four buttons. Everything with a right answer
 * — what the address bar means, whether a request is a tracker, which content
 * scripts may run, what a theme looks like, how history ranks — is answered by the
 * Blood core in `core/`.
 */
class MainActivity : ComponentActivity() {

    private lateinit var state: BrowserState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // An Activity context matters here: WebView delegates file choosers, JS
        // dialogs and intents to the context it was built with.
        state = BrowserState(this)
        openFromIntent(intent)

        onBackPressedDispatcher.addCallback(this) {
            when {
                state.download != null -> state.download = null
                state.confirm != null -> state.confirm = null
                state.linkMenu != null -> state.linkMenu = null
                state.extensionPopup != null -> state.extensionPopup = null
                state.panel != null -> state.panel = null
                state.suggestions.isNotEmpty() -> state.suggestions = emptyList()
                state.active?.webView?.canGoBack() == true -> state.active?.webView?.goBack()
                state.tabs.size > 1 -> state.active?.let { state.close(it.id) }
                else -> finish()
            }
        }

        setContent { Root(state) }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openFromIntent(intent)
    }

    /** Another app asked us to open a link. */
    private fun openFromIntent(intent: android.content.Intent?) {
        val data = intent?.data?.toString() ?: return
        val action = intent.action ?: return
        if (action != android.content.Intent.ACTION_VIEW && action != android.content.Intent.ACTION_WEB_SEARCH) {
            return
        }
        val query = if (data.startsWith("http")) data else intent.getStringExtra(android.app.SearchManager.QUERY)
        if (query.isNullOrBlank()) return
        state.newTab(query)
    }

    override fun onPause() {
        super.onPause()
        state.persistSession()
        state.active?.webView?.onPause()
    }

    override fun onResume() {
        super.onResume()
        state.active?.webView?.onResume()
    }
}

@Composable
private fun Root(state: BrowserState) {
    val palette = Pal.current
    val tab = state.active
    val info = tab?.let { RrfCore.urlInfo(it.url) }

    Column(Modifier.fillMaxSize().background(palette.bg)) {
        TabStrip(
            tabs = state.tabs,
            activeId = state.active?.id ?: 0L,
            onSelect = { state.select(it) },
            onClose = { state.close(it) },
            onNew = { state.newTab("") },
        )
        Toolbar(
            text = state.omnibox,
            onChange = {
                state.omnibox = it
                state.updateSuggestions(it)
            },
            onSubmit = { state.navigate(state.omnibox, state.storage.get("search_template")) },
            secure = info?.cleartext == false && !info.local,
            siteName = tab?.url?.let { RrfCore.display(it) } ?: "",
            progress = tab?.progress ?: 0,
            bookmarked = state.isBookmarked(tab?.url ?: ""),
            onToggleBookmark = { state.toggleBookmark() },
            onMenu = { state.panel = BrowserState.Panel.MENU },
        )
        SuggestionList(state.suggestions) { url ->
            state.omnibox = ""
            state.suggestions = emptyList()
            state.load(url)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (tab == null || tab.url.isBlank()) {
                StartPage(state) { url -> state.load(url) }
            } else {
                key(tab.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { state.webViewFor(tab) },
                        update = { },
                    )
                }
            }
            ToastOverlay(state.toast) { state.toast = null }
        }
        BottomBar(
            canBack = state.active?.canGoBack == true,
            canForward = state.active?.canGoForward == true,
            onBack = { state.active?.webView?.let { if (it.canGoBack()) it.goBack() } },
            onForward = { state.active?.webView?.let { if (it.canGoForward()) it.goForward() } },
            onReload = { state.active?.webView?.reload() },
            onHome = { state.goHome() },
            onTabs = { state.panel = BrowserState.Panel.TABS },
            tabCount = state.tabs.size,
            blocked = state.active?.blocked ?: 0,
        )
    }

    when (state.panel) {
        BrowserState.Panel.MENU -> MenuPanel(state) { state.panel = null }
        BrowserState.Panel.TABS -> TabsPanel(state) { state.panel = null }
        BrowserState.Panel.HISTORY -> HistoryPanel(state) { state.panel = null }
        BrowserState.Panel.BOOKMARKS -> BookmarksPanel(state) { state.panel = null }
        BrowserState.Panel.DOWNLOADS -> DownloadsPanel(state) { state.panel = null }
        BrowserState.Panel.EXTENSIONS -> ExtensionsPanel(state) { state.panel = null }
        BrowserState.Panel.THEMES -> ThemesPanel(state) { state.panel = null }
        BrowserState.Panel.SETTINGS -> SettingsPanel(state) { state.panel = null }
        BrowserState.Panel.ABOUT -> AboutPanel(state) { state.panel = null }
        null -> Unit
    }

    DownloadPrompt(state)
    ConfirmPrompt(state)
    LinkMenu(state) { state.linkMenu = null }
    ExtensionPopup(state)
}

@Composable
private fun ToastOverlay(text: String?, onDone: () -> Unit) {
    if (text == null) return
    LaunchedEffect(text) {
        delay(1900)
        onDone()
    }
    val palette = Pal.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .padding(bottom = 24.dp)
                .background(palette.surface, RoundedCornerShape(10.dp))
                .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Text(text, color = palette.text, fontSize = 11.5.sp)
        }
    }
}

/**
 * An extension popup, rendered in its own WebView at the size the manifest expects.
 * Popups are real pages: JS on, viewport respected, storage available.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExtensionPopup(state: BrowserState) {
    val popup = state.extensionPopup ?: return
    val palette = Pal.current
    val entry = state.extensions.catalogue().firstOrNull { it.id == popup.first }
    Dialog(onDismissRequest = { state.extensionPopup = null }) {
        Column(
            Modifier
                .width(330.dp)
                .height(460.dp)
                .background(palette.bg, RoundedCornerShape(palette.radius))
                .border(1.dp, palette.hairline, RoundedCornerShape(palette.radius)),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    entry?.name ?: popup.first,
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "CLOSE",
                    color = palette.accent,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { state.extensionPopup = null },
                )
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        with(settings) {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = false
                            setSupportZoom(false)
                            builtInZoomControls = false
                            textZoom = state.storage.get("font_scale").toIntOrNull() ?: 100
                        }
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        loadUrl(popup.second)
                    }
                },
            )
        }
    }
}
