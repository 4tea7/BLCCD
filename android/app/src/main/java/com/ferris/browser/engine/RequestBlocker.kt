package com.ferris.browser.engine

import android.content.Context
import com.ferris.browser.Storage
import com.ferris.browser.core.RrfCore

/**
 * The request gate.
 *
 * Filter rules live in Blood (`core/filter.blood`), but compiling a list costs a
 * parse, so verdicts are cached per (host, kind, document site) and the cache is
 * dropped whenever the list or the allowlist changes. A page with 60 subrequests on
 * 12 hosts therefore parses twice, not 60 times.
 */
class RequestBlocker(private val context: Context, private val storage: Storage) {

    @Volatile
    private var filterList: String = ""

    @Volatile
    var listStats: RrfCore.FilterStats = RrfCore.FilterStats(0, 0, 0)
        private set

    @Volatile
    var blockedCount: Int = 0
        private set

    private val cache = HashMap<String, RrfCore.Decision>()

    init {
        reload()
    }

    fun reload() {
        filterList = try {
            context.assets.open("filters/easylist-mini.txt").bufferedReader().use { it.readText() }
        } catch (t: Throwable) {
            ""
        }
        listStats = RrfCore.compileFilter(filterList)
        cache.clear()
    }

    /** True when the request should be cancelled. */
    fun shouldBlock(url: String, kind: String, documentUrl: String): Boolean {
        if (!storage.isOn("blocking")) return false
        if (url.startsWith("data:") || url.startsWith("blob:") || url.startsWith("about:")) return false
        val info = RrfCore.urlInfo(url)
        val host = info?.host ?: return false
        if (host.isEmpty()) return false
        val site = RrfCore.urlInfo(documentUrl)?.registrable ?: ""
        val key = "$host|$kind|$site"
        cache[key]?.let {
            if (it.blocked) blockedCount += 1
            return it.blocked
        }
        val decision = RrfCore.netDecide(url, kind, documentUrl, storage.allowlist(), filterList)
        cache[key] = decision
        if (decision.blocked) blockedCount += 1
        return decision.blocked
    }

    fun cosmeticCss(documentUrl: String): String = RrfCore.cosmeticCss(documentUrl, filterList)

    fun allowlistChanged() {
        cache.clear()
    }

    /** Map a web request onto the resource kinds the filter engine understands. */
    fun kindFor(url: String, mainFrame: Boolean): String {
        if (mainFrame) return "document"
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".js") || path.endsWith(".mjs") -> "script"
            path.endsWith(".css") -> "stylesheet"
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") ||
                path.endsWith(".ico") -> "image"
            path.endsWith(".woff") || path.endsWith(".woff2") || path.endsWith(".ttf") -> "font"
            path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mp3") -> "media"
            else -> "xhr"
        }
    }
}
