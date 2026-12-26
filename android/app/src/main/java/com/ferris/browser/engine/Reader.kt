package com.ferris.browser.engine

import android.annotation.SuppressLint
import com.ferris.browser.BrowserState
import com.ferris.browser.BrowserTab
import com.ferris.browser.core.RrfCore
import com.ferris.browser.ui.Pal
import com.ferris.browser.ui.Palette

/**
 * Reader mode.
 *
 * The page is already in the WebView, so the host hands the finished DOM back to the
 * core and gets an article out of it: which nodes are chrome, which node is the
 * article, which blocks survive. This file does the three things a host has to do —
 * ask the WebView for its markup, style the result with the active theme, and keep the
 * way back.
 */
object Reader {

    /** Articles shorter than this are not worth leaving the page for. */
    private const val AUTO_MIN_WORDS = 400

    fun open(state: BrowserState, tab: BrowserTab? = state.active, auto: Boolean = false) {
        val target = tab ?: return
        val view = target.webView ?: return
        if (view.url.isNullOrBlank() || target.reader) return
        view.evaluateJavascript(MARKUP_SCRIPT) { raw ->
            val html = unquote(raw)
            if (html.isNullOrBlank()) {
                if (!auto) state.toast = "Nothing to read here"
                return@evaluateJavascript
            }
            val articleHtml = RrfCore.readerHtml(html)
            if (articleHtml.isBlank()) {
                if (!auto) state.toast = "No article found"
                return@evaluateJavascript
            }
            if (auto) {
                val article = RrfCore.readerBlocks(html)
                if (!article.readable || article.words < AUTO_MIN_WORDS) return@evaluateJavascript
            }
            val base = view.url ?: target.url
            target.readerFrom = base
            target.reader = true
            view.loadDataWithBaseURL(base, document(Pal.current, articleHtml, base), "text/html", "utf-8", null)
            if (!auto) state.toast = "Reader mode"
        }
    }

    /** Back to the page the reader came from. */
    fun exit(state: BrowserState, tab: BrowserTab? = state.active) {
        val target = tab ?: return
        if (!target.reader) return
        target.reader = false
        val view = target.webView ?: return
        if (view.canGoBack()) view.goBack() else view.loadUrl(target.readerFrom)
    }

    fun toggle(state: BrowserState) {
        val tab = state.active ?: return
        if (tab.reader) exit(state, tab) else open(state, tab)
    }

    private const val MARKUP_SCRIPT =
        "(function(){try{return document.documentElement.outerHTML||''}catch(e){return ''}})()"

    /** `evaluateJavascript` answers with a JSON string literal. */
    @SuppressLint("SetJavaScriptEnabled")
    internal fun unquote(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim()
        if (trimmed == "null" || trimmed.length < 2) return null
        if (!trimmed.startsWith("\"")) return trimmed
        val out = StringBuilder(trimmed.length)
        var i = 1
        while (i < trimmed.length - 1) {
            val c = trimmed[i]
            if (c != '\\') {
                out.append(c)
                i++
                continue
            }
            val next = trimmed.getOrNull(i + 1) ?: break
            when (next) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> out.append('\r')
                'b' -> out.append('\b')
                'f' -> out.append('\u000C')
                '"' -> out.append('"')
                '\\' -> out.append('\\')
                '/' -> out.append('/')
                'u' -> {
                    val hex = trimmed.substring(i + 2, minOf(i + 6, trimmed.length))
                    val code = hex.toIntOrNull(16) ?: 0
                    out.append(code.toChar())
                    i += 4
                }
                else -> out.append(next)
            }
            i += 2
        }
        return out.toString()
    }

    /** The article, wrapped in the active theme. */
    internal fun document(palette: Palette, articleHtml: String, baseUrl: String): String {
        val background = hexOf(palette.bg)
        val text = hexOf(palette.text)
        val muted = hexOf(palette.muted)
        val accent = hexOf(palette.accent)
        val surface = hexOf(palette.surface)
        val hairline = hexOf(palette.hairline)
        val family = if (palette.dark) "'Iowan Old Style', Georgia, serif" else "Georgia, 'Times New Roman', serif"
        return """
<!doctype html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Reader</title>
<style>
  :root { color-scheme: ${if (palette.dark) "dark" else "light"}; }
  html, body { margin: 0; padding: 0; background: $background; color: $text; }
  body { font-family: $family; -webkit-text-size-adjust: 100%; }
  .rrf-reader { max-width: 34em; margin: 0 auto; padding: 22px 20px 64px; }
  .rrf-reader h1 { font-size: 1.6em; line-height: 1.22; margin: 0.2em 0 0.4em; letter-spacing: -0.01em; }
  .rrf-reader h2 { font-size: 1.22em; line-height: 1.3; margin: 1.7em 0 0.5em; }
  .rrf-reader h3, .rrf-reader h4, .rrf-reader h5, .rrf-reader h6 { font-size: 1.05em; margin: 1.4em 0 0.4em; }
  .rrf-reader p, .rrf-reader li, .rrf-reader blockquote { font-size: 1.02em; line-height: 1.62; margin: 0 0 1.05em; }
  .rrf-reader p.rrf-meta { font-family: -apple-system, "Segoe UI", Roboto, sans-serif; font-size: 0.72em;
    letter-spacing: 0.06em; text-transform: uppercase; color: $muted; margin-bottom: 2em; }
  .rrf-reader ul { margin: 0 0 1.1em; padding-left: 1.3em; }
  .rrf-reader li { margin-bottom: 0.4em; }
  .rrf-reader blockquote { margin: 1.5em 0; padding: 0.1em 0 0.1em 1em; border-left: 3px solid $accent; color: $muted; }
  .rrf-reader blockquote p { margin: 0; }
  .rrf-reader pre { font-family: ui-monospace, "SF Mono", Menlo, monospace; font-size: 0.84em;
    line-height: 1.5; background: $surface; border: 1px solid $hairline; border-radius: 8px;
    padding: 12px 14px; overflow-x: auto; margin: 0 0 1.2em; white-space: pre-wrap; }
  .rrf-reader figcaption { font-size: 0.86em; color: $muted; margin: -0.6em 0 1.2em; }
  .rrf-reader img { max-width: 100%; height: auto; border-radius: 6px; }
  .rrf-reader a { color: $accent; }
  .rrf-reader::selection { background: $accent; color: $background; }
  footer { max-width: 34em; margin: 0 auto; padding: 0 20px 40px; color: $muted;
    font-family: -apple-system, "Segoe UI", Roboto, sans-serif; font-size: 0.72em; }
</style></head>
<body>
$articleHtml
<footer>Reader view · ${displayHost(baseUrl)}</footer>
</body></html>
"""
    }

    private fun displayHost(url: String): String = RrfCore.display(url).substringBefore('/')

    private fun hexOf(color: androidx.compose.ui.graphics.Color): String {
        val r = (color.red * 255f).toInt().coerceIn(0, 255)
        val g = (color.green * 255f).toInt().coerceIn(0, 255)
        val b = (color.blue * 255f).toInt().coerceIn(0, 255)
        return String.format("#%02X%02X%02X", r, g, b)
    }
}
