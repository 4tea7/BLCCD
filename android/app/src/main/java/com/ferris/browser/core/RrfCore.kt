package com.ferris.browser.core

/**
 * The Blood core, behind JNI.
 *
 * One native entry point — `dispatch(verb, in, out)` — plus `versionText`. Every
 * capability the browser needs is a verb on that table, so the Kotlin side never
 * has to match a symbol name to a feature: adding one to `core/lib.blood` cannot
 * break the app, it can only add a client.
 *
 * Calling convention (see `core/lib.blood`): strings cross as UTF-8 byte arrays
 * written into a caller-owned buffer. A negative result means "did not fit" or
 * "malformed"; 0 means the native side trapped. Every wrapper below treats those
 * as "unavailable" and falls back to a Kotlin answer, so a build without the .so
 * degrades instead of crashing.
 */
object RrfCore {

    private const val OUT_CAPACITY = 64 * 1024

    private val buffer = ThreadLocal.withInitial { ByteArray(OUT_CAPACITY) }

    @Volatile
    var available: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    private external fun dispatch(verb: Int, input: ByteArray, out: ByteArray): Int
    private external fun versionText(out: ByteArray): Int

    init {
        try {
            System.loadLibrary("rrf_core")
            available = true
        } catch (t: Throwable) {
            available = false
            loadError = t.message ?: t.javaClass.simpleName
        }
    }

    // --- verbs: keep in step with core/lib.blood -----------------------------
    private const val V_URL_WIRE = 1
    private const val V_URL_NORMALISE = 2
    private const val V_URL_RESOLVE = 3
    private const val V_OMNIBOX_CLASSIFY = 4
    private const val V_OMNIBOX_DISPLAY = 5
    private const val V_SEARCH_ENGINES = 6
    private const val V_FILTER_COMPILE = 7
    private const val V_FILTER_DECIDE = 8
    private const val V_NET_DECIDE = 9
    private const val V_NET_COSMETIC = 10
    private const val V_NET_RULE_COUNT = 11
    private const val V_SAFETY_WIRE = 12
    private const val V_SAFETY_NAME = 13
    private const val V_EXT_VALIDATE = 14
    private const val V_EXT_SUMMARY = 15
    private const val V_EXT_MATCH = 16
    private const val V_EXT_INJECT = 17
    private const val V_STORE_INSTALL = 18
    private const val V_STORE_ID = 19
    private const val V_THEME_LIST = 20
    private const val V_THEME_DERIVE = 21
    private const val V_THEME_DOMINANT = 22
    private const val V_SETTINGS_DEFAULT = 23
    private const val V_SETTINGS_PARSE = 24
    private const val V_SETTINGS_GET = 25
    private const val V_HISTORY_SUGGEST = 26
    private const val V_HISTORY_RECORD = 27
    private const val V_HISTORY_TOP = 28
    private const val V_HISTORY_PRUNE = 29
    private const val V_BOOKMARKS_HTML = 30
    private const val V_TABS_NEXT = 31
    private const val V_TABS_AFTER_CLOSE = 32
    private const val V_TABS_GROUP = 33
    private const val V_SESSION_ENCODE = 34
    private const val V_SESSION_DECODE = 35
    private const val V_READER_HTML = 36
    private const val V_READER_BLOCKS = 37
    private const val V_READER_DEBUG = 38

    /** Raw call: null when the core is unavailable or refused the request. */
    private fun raw(verb: Int, input: String): String? {
        if (!available) return null
        return try {
            val out = buffer.get() ?: ByteArray(OUT_CAPACITY).also { buffer.set(it) }
            val written = dispatch(verb, input.toByteArray(Charsets.UTF_8), out)
            if (written <= 0) null else String(out, 0, written, Charsets.UTF_8)
        } catch (t: Throwable) {
            null
        }
    }

    fun version(): String {
        if (available) {
            try {
                val out = ByteArray(64)
                val n = versionText(out)
                if (n > 0) return String(out, 0, n, Charsets.UTF_8)
            } catch (_: Throwable) {
            }
        }
        return "3.0.0"
    }

    // --- urls ---------------------------------------------------------------
    data class UrlInfo(
        val scheme: String,
        val host: String,
        val port: String,
        val path: String,
        val query: String,
        val fragment: String,
        val origin: String,
        val registrable: String,
        val favicon: String,
        val flags: List<String>,
    ) {
        val cleartext: Boolean get() = flags.contains("cleartext")
        val hasUserInfo: Boolean get() = flags.contains("userinfo")
        val local: Boolean get() = flags.contains("local")
    }

    fun urlInfo(url: String): UrlInfo? {
        val wire = raw(V_URL_WIRE, url) ?: return Fallback.urlInfo(url)
        val parts = wire.split("\n")
        if (parts.size < 10) return Fallback.urlInfo(url)
        return UrlInfo(
            scheme = parts[0],
            host = parts[1],
            port = parts[2],
            path = parts[3],
            query = parts[4],
            fragment = parts[5],
            origin = parts[6],
            registrable = parts[7],
            favicon = parts[8],
            flags = parts[9].split(",").filter { it.isNotBlank() },
        )
    }

    fun normalise(url: String): String = raw(V_URL_NORMALISE, url) ?: Fallback.normalise(url)

    fun resolve(input: String, template: String): String =
        raw(V_URL_RESOLVE, "$input\n$template") ?: Fallback.resolve(input, template)

    // --- omnibox ------------------------------------------------------------
    enum class Kind { URL, SEARCH, COMMAND, EMPTY }

    data class Classified(val kind: Kind, val target: String)

    fun classify(input: String): Classified {
        val wire = raw(V_OMNIBOX_CLASSIFY, input) ?: return Fallback.classify(input)
        val split = wire.indexOf('\n')
        val kindText = if (split >= 0) wire.substring(0, split) else wire
        val target = if (split >= 0) wire.substring(split + 1) else ""
        val kind = when (kindText) {
            "url" -> Kind.URL
            "search" -> Kind.SEARCH
            "command" -> Kind.COMMAND
            else -> Kind.EMPTY
        }
        return Classified(kind, target)
    }

    fun display(input: String): String = raw(V_OMNIBOX_DISPLAY, input) ?: Fallback.display(input)

    fun engines(): List<Pair<String, String>> {
        val wire = raw(V_SEARCH_ENGINES, "") ?: return Fallback.engines()
        return wire.split("\n").filter { it.isNotBlank() }.mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab < 0) null else line.substring(0, tab) to line.substring(tab + 1)
        }
    }

    // --- blocking -----------------------------------------------------------
    data class FilterStats(val networks: Int, val cosmetics: Int, val total: Int)

    fun compileFilter(list: String): FilterStats {
        val wire = raw(V_FILTER_COMPILE, list) ?: return FilterStats(0, 0, 0)
        val parts = wire.split("\t")
        fun at(i: Int) = parts.getOrNull(i)?.toIntOrNull() ?: 0
        return FilterStats(at(0), at(1), at(2))
    }

    /** "block" | "allow" | "none" — filter lists only, no built-in list. */
    fun filterDecide(url: String, kind: String, document: String, list: String): String =
        raw(V_FILTER_DECIDE, "$url\n$kind\n$document\n$list") ?: "none"

    data class Decision(val blocked: Boolean, val reason: String)

    fun netDecide(
        url: String,
        kind: String,
        document: String,
        allowlist: List<String>,
        list: String,
    ): Decision {
        val wire = raw(V_NET_DECIDE, "$url\n$kind\n$document\n${allowlist.joinToString("|")}\n$list")
            ?: return Fallback.decide(url, kind, document, allowlist)
        val lines = wire.split("\n")
        val blocked = lines.getOrNull(0) == "block"
        return Decision(blocked, lines.getOrNull(1) ?: "")
    }

    fun cosmeticCss(url: String, list: String): String =
        raw(V_NET_COSMETIC, "$url\n$list") ?: Fallback.cosmeticCss

    fun trackerRuleCount(): Int = raw(V_NET_RULE_COUNT, "")?.toIntOrNull() ?: 0

    // --- safety -------------------------------------------------------------
    data class Safety(val risk: String, val reason: String, val fileName: String) {
        val dangerous: Boolean get() = risk == "dangerous"
        val warn: Boolean get() = risk == "warn"
    }

    fun safety(url: String): Safety {
        val wire = raw(V_SAFETY_WIRE, url) ?: return Fallback.safety(url)
        val lines = wire.split("\n")
        return Safety(
            risk = lines.getOrNull(0) ?: "safe",
            reason = lines.getOrNull(1) ?: "",
            fileName = lines.getOrNull(2) ?: "download",
        )
    }

    fun downloadName(url: String): String = raw(V_SAFETY_NAME, url) ?: "download"

    // --- extensions ---------------------------------------------------------
    data class ExtValidation(val ok: Boolean, val detail: String)

    fun validateManifest(manifest: String): ExtValidation {
        val wire = raw(V_EXT_VALIDATE, manifest) ?: return ExtValidation(true, "medium")
        val lines = wire.split("\n")
        return ExtValidation(lines.getOrNull(0) == "ok", lines.getOrNull(1) ?: "")
    }

    /** `ok\tid\tname\tversion\trisk\tbroad|scoped\tpopup` or `error\t...`. */
    fun summary(manifest: String): String = raw(V_EXT_SUMMARY, manifest) ?: "error\t?\tExtension\t?\tcore unavailable"

    fun matchPattern(pattern: String, url: String): Boolean =
        raw(V_EXT_MATCH, "$pattern\n$url")?.trim() == "1"

    data class Injection(val id: String, val js: String, val css: String, val runAt: String)

    fun injections(url: String, manifests: String): List<Injection> {
        val wire = raw(V_EXT_INJECT, "$url\n$manifests") ?: return emptyList()
        return wire.split("\n").filter { it.isNotBlank() }.mapNotNull { line ->
            val f = line.split("\t")
            if (f.size < 4) null else Injection(f[0], f[1], f[2], f[3])
        }
    }

    data class StoreInstall(val id: String, val crxUrl: String, val detailUrl: String)

    fun storeInstall(link: String, prodversion: String): StoreInstall? {
        val wire = raw(V_STORE_INSTALL, "$link\n$prodversion") ?: return null
        val lines = wire.split("\n")
        if (lines.getOrNull(0) == "error" || lines.size < 3) return null
        return StoreInstall(lines[0], lines[1], lines[2])
    }

    fun storeId(link: String): String = raw(V_STORE_ID, link) ?: ""

    // --- themes -------------------------------------------------------------
    data class ThemeSpec(
        val id: String,
        val name: String,
        val accent: String,
        val background: String,
        val backgroundAlt: String,
        val surface: String,
        val text: String,
        val muted: String,
        val dark: Boolean,
        val glass: Boolean,
        val radius: Int,
    )

    fun themes(): List<ThemeSpec> {
        val wire = raw(V_THEME_LIST, "") ?: return Fallback.themes()
        val themes = wire.split("\n").filter { it.isNotBlank() }.mapNotNull { line ->
            val f = line.split("\t")
            if (f.size < 11) null else ThemeSpec(
                id = f[0],
                name = f[1],
                accent = f[2],
                background = f[3],
                backgroundAlt = f[4],
                surface = f[5],
                text = f[6],
                muted = f[7],
                dark = f[8] == "1",
                glass = f[9] == "1",
                radius = f[10].toIntOrNull() ?: 12,
            )
        }
        return themes.ifEmpty { Fallback.themes() }
    }

    /** `accent=…\nbackground=…` pairs for a palette derived from a seed colour. */
    fun derive(seed: String, dark: Boolean): Map<String, String> {
        val wire = raw(V_THEME_DERIVE, "$seed\n${if (dark) 1 else 0}") ?: return emptyMap()
        return wire.split("\n").filter { it.contains("=") }.associate { line ->
            val eq = line.indexOf('=')
            line.substring(0, eq) to line.substring(eq + 1)
        }
    }

    fun dominant(samples: String): String = raw(V_THEME_DOMINANT, samples) ?: "2F8FD8"

    // --- settings -----------------------------------------------------------
    fun defaultSettings(): String = raw(V_SETTINGS_DEFAULT, "") ?: Fallback.defaultSettings()

    fun parseSettings(lines: String): String = raw(V_SETTINGS_PARSE, lines) ?: lines

    fun setting(settings: String, key: String): String =
        raw(V_SETTINGS_GET, "$key\n$settings") ?: Fallback.setting(settings, key, "")

    // --- history ------------------------------------------------------------
    /** Pairs of (url, title), best first. */
    fun suggest(history: String, query: String, now: Long, limit: Int): List<Pair<String, String>> {
        val wire = raw(V_HISTORY_SUGGEST, "$query\n$now\n$limit\n$history") ?: return emptyList()
        return wire.split("\n").filter { it.isNotBlank() }.mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab < 0) line to line else line.substring(0, tab) to line.substring(tab + 1)
        }
    }

    fun recordLine(url: String, title: String, visitedAt: Long, visits: Int): String =
        raw(V_HISTORY_RECORD, "$url\n$title\n$visitedAt\n$visits") ?: "$url\t$title\t$visitedAt\t$visits"

    fun topSites(history: String, limit: Int): List<String> =
        raw(V_HISTORY_TOP, "$limit\n$history")?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()

    fun pruneHistory(history: String, cutoff: Long, keep: Int): String =
        raw(V_HISTORY_PRUNE, "$cutoff\n$keep\n$history") ?: history

    fun bookmarksHtml(bookmarks: String): String = raw(V_BOOKMARKS_HTML, bookmarks) ?: ""

    // --- tabs ---------------------------------------------------------------
    fun nextTab(count: Int, active: Int, step: Int): Int =
        raw(V_TABS_NEXT, "$count\n$active\n$step")?.trim()?.toIntOrNull() ?: (active + step).coerceIn(0, (count - 1).coerceAtLeast(0))

    fun afterClose(count: Int, closed: Int, active: Int): Int =
        raw(V_TABS_AFTER_CLOSE, "$count\n$closed\n$active")?.trim()?.toIntOrNull()
            ?: (active - if (closed < active) 1 else 0).coerceAtLeast(0)

    fun groupFor(url: String): String = raw(V_TABS_GROUP, url) ?: Fallback.groupFor(url)

    fun sessionEncode(rows: String): String = raw(V_SESSION_ENCODE, rows) ?: rows

    fun sessionDecode(text: String): String = raw(V_SESSION_DECODE, text) ?: ""

    // --- reader mode --------------------------------------------------------
    /// One readable block: `kind` is a heading tag, `p`, `li`, `quote`, `pre` or
    /// `caption`; `text` is plain text.
    data class ReaderBlock(val kind: String, val text: String)

    data class ReaderArticle(
        val title: String,
        val blocks: List<ReaderBlock>,
        val words: Int,
        val minutes: Int,
        val nodes: Int,
    ) {
        val readable: Boolean get() = blocks.isNotEmpty() && words > 0
    }

    /** Semantic HTML for a page's article: no styles, no scripts. */
    fun readerHtml(html: String): String = raw(V_READER_HTML, html) ?: Fallback.readerHtml(html)

    /** The same article as blocks, so the host can render it its own way. */
    fun readerBlocks(html: String): ReaderArticle {
        val wire = raw(V_READER_BLOCKS, html) ?: return Fallback.readerArticle(html)
        return parseReaderWire(wire)
    }

    /** The parse tree with the scorer's numbers: a diagnostic, not a feature. */
    fun readerDebug(html: String): String = raw(V_READER_DEBUG, html) ?: ""

    fun parseReaderWire(wire: String): ReaderArticle {
        var title = ""
        var words = 0
        var minutes = 0
        var nodes = 0
        val blocks = mutableListOf<ReaderBlock>()
        var headerDone = false
        for (line in wire.split("\n")) {
            if (!headerDone) {
                when {
                    line.startsWith("title\t") -> title = unescapeBlocks(line.substringAfter('\t'))
                    line.startsWith("words\t") -> words = line.substringAfter('\t').toIntOrNull() ?: 0
                    line.startsWith("minutes\t") -> minutes = line.substringAfter('\t').toIntOrNull() ?: 0
                    line.startsWith("nodes\t") -> nodes = line.substringAfter('\t').toIntOrNull() ?: 0
                    line.startsWith("blocks\t") -> headerDone = true
                }
                continue
            }
            val tab = line.indexOf('\t')
            if (tab < 0) continue
            val kind = line.substring(0, tab)
            val text = unescapeBlocks(line.substring(tab + 1))
            if (kind.isNotBlank() && text.isNotBlank()) blocks.add(ReaderBlock(kind, text))
        }
        return ReaderArticle(title, blocks, words, minutes, nodes)
    }

    private fun unescapeBlocks(text: String): String {
        if (!text.contains("\\n")) return text
        return text.replace("\\n", "\n")
    }

    /**
     * Minimal Kotlin mirrors, used only when the native library is missing. They
     * cover the paths a launch needs (address resolution, theme, settings) and
     * deliberately do less than the core: no filter lists, no ranking.
     */
    object Fallback {

        fun normalise(url: String): String {
            val text = url.trim()
            if (text.isEmpty()) return ""
            if (text.contains("://") || text.startsWith("about:") || text.startsWith("data:") ||
                text.startsWith("mailto:") || text.startsWith("file:")
            ) {
                return text
            }
            val host = text.substringBefore('/').substringBefore('?').substringBefore('#')
                .substringBefore(':')
            val local = host == "localhost" || host.startsWith("127.") ||
                host.startsWith("192.168.") || host.startsWith("10.") || host.endsWith(".local")
            val scheme = if (local) "http" else "https"
            val withScheme = "$scheme://$text"
            return if (withScheme.indexOf('/', scheme.length + 3) >= 0) withScheme else "$withScheme/"
        }

        fun urlInfo(url: String): UrlInfo {
            val normal = normalise(url)
            val scheme = normal.substringBefore("://", "")
            val rest = if (normal.contains("://")) normal.substringAfter("://") else ""
            val hostPort = rest.substringBefore('/').substringBefore('?')
            val host = hostPort.substringBefore(':')
            val path = if (rest.contains('/')) "/" + rest.substringAfter('/').substringBefore('?') else "/"
            return UrlInfo(
                scheme = scheme,
                host = host,
                port = hostPort.substringAfter(':', ""),
                path = path,
                query = normal.substringAfter('?', ""),
                fragment = normal.substringAfter('#', ""),
                origin = "$scheme://$host",
                registrable = host,
                favicon = "$scheme://$host/favicon.ico",
                flags = emptyList(),
            )
        }

        fun resolve(input: String, template: String): String {
            val text = input.trim()
            if (text.isEmpty()) return ""
            val looksLikeUrl = !text.contains(' ') && (text.contains('.') || text.startsWith("http"))
            if (looksLikeUrl) return normalise(text)
            val tpl = if (template.contains("%s")) template else "https://duckduckgo.com/?q=%s"
            return tpl.replace("%s", text.replace(" ", "+"))
        }

        fun classify(input: String): Classified {
            val text = input.trim()
            if (text.isEmpty()) return Classified(Kind.EMPTY, "")
            if (text.startsWith(":")) return Classified(Kind.COMMAND, text.drop(1).trim().lowercase())
            val looksLikeUrl = !text.contains(' ') && (text.contains('.') || text.contains("://"))
            return if (looksLikeUrl) Classified(Kind.URL, normalise(text))
            else Classified(Kind.SEARCH, text)
        }

        fun display(input: String): String {
            var text = input.trim()
            text = text.removePrefix("https://").removePrefix("http://").removePrefix("www.")
            return text.trimEnd('/')
        }

        fun engines(): List<Pair<String, String>> = listOf(
            "DuckDuckGo" to "https://duckduckgo.com/?q=%s",
            "Google" to "https://www.google.com/search?q=%s",
        )

        private val trackers = listOf(
            "doubleclick.net", "google-analytics.com", "googletagmanager.com",
            "googlesyndication.com", "adnxs.com", "criteo.com", "taboola.com",
            "outbrain.com", "scorecardresearch.com", "hotjar.com", "mixpanel.com",
            "segment.io", "amplitude.com", "connect.facebook.net", "bat.bing.com",
        )

        fun decide(url: String, kind: String, document: String, allowlist: List<String>): Decision {
            if (kind == "document") return Decision(false, "navigation")
            val host = urlInfo(url).host.lowercase()
            val docHost = urlInfo(document).host.lowercase()
            if (allowlist.any { it.isNotBlank() && (docHost == it || docHost.endsWith(".$it")) }) {
                return Decision(false, "allowlist")
            }
            val hit = trackers.any { host == it || host.endsWith(".$it") }
            return if (hit) Decision(true, "tracker") else Decision(false, "")
        }

        const val cosmeticCss =
            ".ad-slot,.ad-container,.advert,.adsbygoogle,ins.adsbygoogle{display:none!important}"

        fun safety(url: String): Safety {
            val name = url.substringBefore('?').substringAfterLast('/').ifBlank { "download" }
            val ext = name.substringAfterLast('.', "").lowercase()
            val dangerous = setOf("apk", "exe", "msi", "bat", "jar", "dmg", "sh", "crx")
            val risky = setOf("zip", "rar", "7z", "iso", "bin")
            return when (ext) {
                in dangerous -> Safety("dangerous", "this link downloads a .$ext file", name)
                in risky -> Safety("warn", "this link downloads a .$ext archive", name)
                else -> Safety("safe", "", name)
            }
        }

        fun themes(): List<ThemeSpec> = listOf(
            ThemeSpec("aero", "Aero Glass", "2F8FD8", "DDEBF7", "B7D3EC", "F4FAFF", "0F2438", "5B7186", false, true, 14),
            ThemeSpec("aero_dark", "Aero Dark", "5FB8F0", "131A22", "0B1118", "1B242E", "E8F1F8", "8FA3B5", true, true, 14),
            ThemeSpec("graffiti", "Graffiti", "F24D3D", "1C1B1F", "2A1E24", "26242B", "F5F1EA", "A79E96", true, false, 4),
            ThemeSpec("windows_98", "Windows 98", "0A246A", "C0C0C0", "A8A8A8", "D4D0C8", "000000", "404040", false, false, 0),
            ThemeSpec("ps2", "PS2", "00C8FF", "04070E", "00030A", "0B1220", "DCE8F5", "6E86A0", true, false, 2),
            ThemeSpec("wii", "Wii", "00A0E9", "FFFFFF", "E8F2FA", "F7FAFD", "1B2733", "6B7A88", false, true, 18),
        )

        fun defaultSettings(): String = """
            search_template=https://duckduckgo.com/?q=%s
            homepage=https://duckduckgo.com
            theme=aero
            blocking=on
            https_first=on
            desktop_ua=off
            javascript=on
            images=on
            restore_tabs=on
            downloads_ask=on
            max_tabs=12
            font_scale=100
        """.trimIndent()

        fun setting(settings: String, key: String, fallback: String): String =
            settings.lineSequence().firstOrNull { it.startsWith("$key=") }
                ?.substringAfter('=') ?: fallback

        /** Last resort reader: strip tags, keep the text. */
        fun readerArticle(html: String): ReaderArticle {
            val text = readerText(html)
            if (text.isEmpty()) return ReaderArticle("", emptyList(), 0, 0, 0)
            val blocks = text.split("\n\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { ReaderBlock(if (it.startsWith("#")) "h2" else "p", it.removePrefix("#").trim()) }
            val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
            return ReaderArticle(blocks.firstOrNull()?.text ?: "", blocks, words, (words + 219) / 220, blocks.size)
        }

        fun readerHtml(html: String): String {
            val article = readerArticle(html)
            if (article.blocks.isEmpty()) return ""
            val out = StringBuilder()
            out.append("<article class=\"rrf-reader\">\n")
            if (article.title.isNotBlank()) out.append("<h1>").append(escape(article.title)).append("</h1>\n")
            out.append("<p class=\"rrf-meta\">").append(article.words).append(" words</p>\n")
            article.blocks.forEach { block ->
                val tag = if (block.kind.startsWith("h")) block.kind else "p"
                out.append("<").append(tag).append(">").append(escape(block.text))
                    .append("</").append(tag).append(">\n")
            }
            out.append("</article>\n")
            return out.toString()
        }

        /// Drop a whole element, contents included. Crude, and honest about it: the
        /// native core does the real pruning.
        private fun stripElement(html: String, tag: String): String {
            val lower = html.lowercase()
            val out = StringBuilder(html.length)
            var i = 0
            while (i < html.length) {
                val start = lower.indexOf("<$tag", i)
                if (start < 0) {
                    out.append(html, i, html.length)
                    break
                }
                val boundary = lower.getOrNull(start + tag.length + 1)
                val isTag = boundary == null || boundary == '>' || boundary == '/' ||
                    boundary == ' ' || boundary == '\t' || boundary == '\n' || boundary == '\r'
                if (!isTag) {
                    out.append(html, i, start + 1)
                    i = start + 1
                    continue
                }
                out.append(html, i, start)
                val close = lower.indexOf("</$tag", start)
                if (close < 0) {
                    i = html.length
                    break
                }
                val end = lower.indexOf('>', close)
                i = if (end < 0) html.length else end + 1
            }
            return out.toString()
        }

        private fun readerText(source: String): String {
            var html = source
            for (tag in listOf("script", "style", "noscript", "template", "head", "nav", "aside", "footer", "form")) {
                html = stripElement(html, tag)
            }
            val out = StringBuilder()
            var i = 0
            var skipping = false
            while (i < html.length) {
                val open = html.indexOf('<', i)
                if (open < 0) {
                    if (!skipping) out.append(html.substring(i))
                    break
                }
                if (!skipping) out.append(html.substring(i, open))
                val close = html.indexOf('>', open)
                if (close < 0) break
                val tag = html.substring(open + 1, close).trim().lowercase()
                skipping = when {
                    tag.startsWith("script") || tag.startsWith("style") || tag.startsWith("noscript") -> true
                    tag.startsWith("/") -> false
                    tag.startsWith("p") || tag.startsWith("br") || tag.startsWith("/p") ||
                        tag.startsWith("h1") || tag.startsWith("h2") || tag.startsWith("h3") ||
                        tag.startsWith("li") || tag.startsWith("div") -> {
                        if (!skipping) out.append("\n\n")
                        false
                    }
                    else -> skipping
                }
                i = close + 1
            }
            return out.toString().split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                .joinToString("\n\n")
        }

        private fun escape(text: String): String = text
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        fun groupFor(url: String): String {
            val host = urlInfo(url).host
            if (host.isEmpty()) return "New tab"
            val labels = host.split('.')
            return if (labels.size <= 2) host else labels.takeLast(2).joinToString(".")
        }
    }
}
