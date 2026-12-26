package com.ferris.browser

import com.ferris.browser.core.RrfCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the Kotlin mirror of the core.
 *
 * The Blood suite (`blood test --engine vm`, 78 tests) is authoritative; these run
 * on the host JVM so a build fails loudly if the fallback path drifts from the
 * behaviour a device would see when the .so is missing.
 */
class RrfCoreFallbackTest {

    private val fallback = RrfCore.Fallback

    @Test
    fun addressesAreNormalisedLikeTheCore() {
        assertEquals("https://example.com/", fallback.normalise("example.com"))
        assertEquals("http://localhost:8080/", fallback.normalise("localhost:8080"))
        assertEquals("http://192.168.1.5/", fallback.normalise("192.168.1.5"))
        assertEquals("https://example.com/a", fallback.normalise("https://example.com/a"))
        assertEquals("about:blank", fallback.normalise("about:blank"))
    }

    @Test
    fun classificationMatchesTheOmniboxRules() {
        assertEquals(RrfCore.Kind.EMPTY, fallback.classify("").kind)
        assertEquals(RrfCore.Kind.COMMAND, fallback.classify(":themes").kind)
        assertEquals("themes", fallback.classify(":themes").target)
        assertEquals(RrfCore.Kind.URL, fallback.classify("example.com").kind)
        assertEquals(RrfCore.Kind.SEARCH, fallback.classify("how do i quote css").kind)
    }

    @Test
    fun searchesAndAddressesResolve() {
        assertEquals("https://example.com/", fallback.resolve("example.com", "https://duckduckgo.com/?q=%s"))
        assertEquals(
            "https://duckduckgo.com/?q=two+words",
            fallback.resolve("two words", "https://duckduckgo.com/?q=%s"),
        )
    }

    @Test
    fun displayDropsSchemeAndWww() {
        assertEquals("example.com", fallback.display("https://www.example.com/"))
        assertEquals("example.com/a", fallback.display("http://example.com/a"))
    }

    @Test
    fun trackersAreBlockedButNavigationNeverIs() {
        val decision = fallback.decide(
            "https://www.google-analytics.com/collect",
            "script",
            "https://news.example/",
            emptyList(),
        )
        assertTrue(decision.blocked)
        assertEquals("tracker", decision.reason)

        val navigation = fallback.decide(
            "https://www.google-analytics.com/",
            "document",
            "https://www.google-analytics.com/",
            emptyList(),
        )
        assertFalse(navigation.blocked)

        val allowed = fallback.decide(
            "https://www.google-analytics.com/collect",
            "script",
            "https://news.example/",
            listOf("news.example"),
        )
        assertFalse(allowed.blocked)
    }

    @Test
    fun dangerousDownloadsAreNamedAndFlagged() {
        val apk = fallback.safety("https://example.com/files/app.apk")
        assertEquals("dangerous", apk.risk)
        assertEquals("app.apk", apk.fileName)
        val zip = fallback.safety("https://example.com/files/tool.zip")
        assertEquals("warn", zip.risk)
        val plain = fallback.safety("https://example.com/page")
        assertEquals("safe", plain.risk)
    }

    @Test
    fun themesExposeAFullPalette() {
        val themes = fallback.themes()
        assertTrue(themes.size >= 6)
        val aero = themes.first { it.id == "aero" }
        assertEquals(6, aero.accent.length)
        assertEquals(6, aero.background.length)
        assertTrue(themes.any { it.dark })
        assertTrue(themes.any { !it.dark })
    }

    @Test
    fun theReaderWireIsParsedLikeTheCoreWritesIt() {
        val tabChar = 9.toChar()
        val backslash = 92.toChar()
        val newline = 10.toChar()
        val escapedNewline = "x" + backslash + "ny"
        val wire = listOf(
            "rrf.reader.v1",
            "title" + tabChar + "Frisbee physics & you",
            "words" + tabChar + "89",
            "minutes" + tabChar + "1",
            "nodes" + tabChar + "47",
            "blocks" + tabChar + "3",
            "p" + tabChar + "A flying disc is a wing.",
            "h2" + tabChar + "Why it curves",
            "pre" + tabChar + escapedNewline,
        ).joinToString(newline.toString())
        val article = RrfCore.parseReaderWire(wire)
        assertEquals("Frisbee physics & you", article.title)
        assertEquals(89, article.words)
        assertEquals(1, article.minutes)
        assertEquals(3, article.blocks.size)
        assertEquals("h2", article.blocks[1].kind)
        // A newline inside a block is escaped on the wire and restored here.
        assertEquals("x" + newline + "y", article.blocks[2].text)
        assertTrue(article.readable)
    }

    @Test
    fun theFallbackReaderStripsChrome() {
        val html = "<html><head><title>t</title><style>b{}</style></head><body>" +
            "<script>var x = 1;</script><nav><a href='/'>Home</a></nav>" +
            "<p>First honest paragraph of the page.</p><p>Second one.</p></body></html>"
        val article = fallback.readerArticle(html)
        val text = article.blocks.joinToString(" ") { it.text }
        assertTrue(text.contains("First honest paragraph"))
        assertTrue(text.contains("Second one"))
        assertFalse(text.contains("var x"))
        assertFalse(text.contains("Home"))
        assertTrue(article.words > 5)
        assertTrue(fallback.readerHtml(html).contains("rrf-reader"))
    }

    @Test
    fun groupsAreRegistrableDomains() {
        assertEquals("ycombinator.com", fallback.groupFor("https://news.ycombinator.com/item"))
        assertEquals("New tab", fallback.groupFor("about:blank"))
    }
}
