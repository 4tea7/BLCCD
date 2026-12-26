package com.ferris.browser.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.ferris.browser.BrowserTab
import com.ferris.browser.Storage
import com.ferris.browser.core.RrfCore
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * Creates the WebViews and wires them to the core.
 *
 * Everything a page can do to this browser passes through here: request blocking,
 * cosmetic filtering, content scripts, downloads, and the long-press link menu.
 */
class PageFactory(
    private val context: Context,
    private val storage: Storage,
    private val blocker: RequestBlocker,
    private val extensions: Extensions,
    private val onBlocked: (BrowserTab) -> Unit,
    private val onDownload: (BrowserTab, String, String) -> Unit,
    private val onLinkLongPress: (BrowserTab, String) -> Unit,
    private val onNewWindow: (BrowserTab, String) -> Unit,
    private val onStateChanged: () -> Unit,
    private val onPageReady: (BrowserTab) -> Unit = {},
) {

    private val desktopUa =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Safari/537.36"

    @SuppressLint("SetJavaScriptEnabled")
    fun create(tab: BrowserTab): WebView {
        tab.webView?.let { return it }
        val view = WebView(context)
        applySettings(view)
        view.setBackgroundColor(Color.TRANSPARENT)
        view.isVerticalScrollBarEnabled = true

        view.webViewClient = object : WebViewClient() {
            override fun onPageStarted(v: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                tab.url = url ?: tab.url
                tab.loading = true
                tab.progress = 0
                onStateChanged()
            }

            override fun onPageFinished(v: WebView, url: String?) {
                val pageUrl = url ?: tab.url
                tab.url = pageUrl
                tab.loading = false
                tab.progress = 100
                tab.title = v.title ?: RrfCore.display(pageUrl)
                tab.canGoBack = v.canGoBack()
                tab.canGoForward = v.canGoForward()
                if (!tab.isPrivate) storage.visit(pageUrl, tab.title)
                applyCosmetic(v, pageUrl)
                applyContentScripts(v, pageUrl)
                onStateChanged()
                if (!tab.reader) onPageReady(tab)
            }

            override fun doUpdateVisitedHistory(v: WebView, url: String?, isReload: Boolean) {
                tab.url = url ?: tab.url
                tab.canGoBack = v.canGoBack()
                tab.canGoForward = v.canGoForward()
                onStateChanged()
            }

            override fun shouldOverrideUrlLoading(
                v: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val target = request.url
                val scheme = target.scheme ?: return false
                return when (scheme) {
                    "http", "https", "about", "data", "file" -> false
                    // Everything else belongs to another app: let it have the URL.
                    else -> {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, target))
                        }
                        true
                    }
                }
            }

            override fun shouldInterceptRequest(
                v: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                if (tab.isPrivate && false) return null
                val url = request.url.toString()
                val kind = blocker.kindFor(url, request.isForMainFrame)
                if (!blocker.shouldBlock(url, kind, tab.url)) return null
                onBlocked(tab)
                return blockedResponse()
            }
        }

        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, newProgress: Int) {
                tab.progress = newProgress
                tab.loading = newProgress < 100
            }

            override fun onReceivedTitle(v: WebView, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }

            /** `target=_blank` and window.open open a tab, like every other browser. */
            override fun onCreateWindow(
                v: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message,
            ): Boolean {
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val popup = WebView(context)
                applySettings(popup)
                popup.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        inner: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        onNewWindow(tab, request.url.toString())
                        return true
                    }
                }
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }
        }

        view.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            onDownload(tab, url, userAgent)
        }

        // Long-press on a link is how "open in new tab / group / copy" starts.
        view.setOnLongClickListener { v ->
            val hit = (v as WebView).hitTestResult ?: return@setOnLongClickListener false
            val extra = hit.extra ?: return@setOnLongClickListener false
            when (hit.type) {
                WebView.HitTestResult.SRC_ANCHOR_TYPE,
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    if (extra.startsWith("http")) {
                        onLinkLongPress(tab, extra)
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        tab.webView = view
        return view
    }

    /** A Do Not Track header when the setting asks for one. */
    fun headers(): Map<String, String> =
        if (storage.isOn("do_not_track")) mapOf("DNT" to "1") else emptyMap()

    fun applySettings(view: WebView) {
        with(view.settings) {
            javaScriptEnabled = storage.isOn("javascript")
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = storage.isOn("images")
            blockNetworkImage = !storage.isOn("images")
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            textZoom = storage.get("font_scale").toIntOrNull() ?: 100
            userAgentString = if (storage.isOn("desktop_ua")) desktopUa else null
            @Suppress("DEPRECATION")
            safeBrowsingEnabled = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(
            view,
            storage.isOn("third_party_cookies"),
        )
    }

    /** Re-apply settings to every open tab after a settings change. */
    fun refreshAll(tabs: List<BrowserTab>) {
        tabs.forEach { tab -> tab.webView?.let { applySettings(it) } }
    }

    private fun applyCosmetic(view: WebView, url: String) {
        if (!storage.isOn("blocking")) return
        val css = blocker.cosmeticCss(url)
        if (css.isBlank()) return
        val quoted = JSONObject.quote(css)
        view.evaluateJavascript(
            "(function(){try{var s=document.createElement('style');s.id='rrf-cosmetic';" +
                "s.textContent=$quoted;(document.head||document.documentElement).appendChild(s);}catch(e){}})()",
            null,
        )
    }

    private fun applyContentScripts(view: WebView, url: String) {
        if (!storage.extensionsEnabled) return
        val injections = extensions.injectionsFor(url)
        if (injections.isEmpty()) return
        view.evaluateJavascript(extensions.shim(), null)
        for (injection in injections) {
            for (file in extensions.assetsFor(injection.id, injection.css)) {
                val css = extensions.readAsset(extensions.assetPath(injection.id, file))
                if (css.isBlank()) continue
                val quoted = JSONObject.quote(css)
                view.evaluateJavascript(
                    "(function(){try{var s=document.createElement('style');s.textContent=$quoted;" +
                        "(document.head||document.documentElement).appendChild(s);}catch(e){}})()",
                    null,
                )
            }
            for (file in extensions.assetsFor(injection.id, injection.js)) {
                val js = extensions.readAsset(extensions.assetPath(injection.id, file))
                if (js.isBlank()) continue
                val extensionId = JSONObject.quote(injection.id)
                view.evaluateJavascript(
                    "(function(){var __rrfExt=$extensionId;try{$js}catch(e){}})()",
                    null,
                )
            }
        }
    }

    /** A 204 with no body: the cheapest honest "this request never happened". */
    private fun blockedResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        mapOf("Access-Control-Allow-Origin" to "*"),
        ByteArrayInputStream(ByteArray(0)),
    )

    companion object {
        /** Used by the start page and by `about:` pages. */
        fun isInternal(url: String): Boolean =
            url.startsWith("about:") || url.startsWith("rrf:")
    }
}
