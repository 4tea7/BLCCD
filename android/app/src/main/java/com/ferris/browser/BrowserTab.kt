package com.ferris.browser

import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One tab. The WebView is created lazily by the page factory and reused when the
 * tab is switched back to, so history and scroll position survive tab changes.
 */
class BrowserTab(
    val id: Long,
    url: String = "",
    group: String = "",
    private: Boolean = false,
) {
    var url by mutableStateOf(url)
    var title by mutableStateOf("")
    var progress by mutableStateOf(0)
    var loading by mutableStateOf(false)
    var blocked by mutableStateOf(0)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var group by mutableStateOf(group)
    var pinned by mutableStateOf(false)
    var isPrivate by mutableStateOf(private)
    /** Reader mode is showing, and this is the page it was opened from. */
    var reader by mutableStateOf(false)
    var readerFrom by mutableStateOf("")
    var webView: WebView? = null
}
