package com.ferris.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ferris.browser.BrowserTab
import com.ferris.browser.core.RrfCore

/**
 * Browser chrome: the tab strip, the omnibox, and the bottom action row.
 *
 * RRF's rule is that a tab is switched with a single tap, so the strip is a row of
 * always-visible chips rather than a hidden drawer.
 */

@Composable
fun TabStrip(
    tabs: List<BrowserTab>,
    activeId: Long,
    onSelect: (Long) -> Unit,
    onClose: (Long) -> Unit,
    onNew: () -> Unit,
) {
    val palette = Pal.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.bgAlt)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            TabChip(tab, tab.id == activeId, { onSelect(tab.id) }, { onClose(tab.id) })
            Spacer(Modifier.width(6.dp))
        }
        Box(
            Modifier
                .size(30.dp)
                .background(palette.accent.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                .clickable { onNew() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, "New tab", tint = palette.accent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun TabChip(tab: BrowserTab, active: Boolean, onSelect: () -> Unit, onClose: () -> Unit) {
    val palette = Pal.current
    val shape = RoundedCornerShape(palette.radius)
    Row(
        Modifier
            .background(if (active) palette.tabActive else palette.tabIdle, shape)
            .border(1.dp, if (active) palette.accent else palette.hairline, shape)
            .clickable { onSelect() }
            .padding(start = 9.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = tabLetter(tab),
            color = if (active) palette.accent else palette.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = tab.title.ifBlank {
                if (tab.url.isBlank()) "New tab" else RrfCore.display(tab.url)
            },
            color = if (active) palette.text else palette.muted,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(112.dp),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.Close,
            "Close tab",
            tint = palette.muted,
            modifier = Modifier
                .size(13.dp)
                .clickable { onClose() },
        )
    }
}

private fun tabLetter(tab: BrowserTab): String {
    val host = RrfCore.urlInfo(tab.url)?.host ?: ""
    if (host.isEmpty()) return "•"
    return host.first().uppercaseChar().toString()
}

@Composable
fun RowScope.Omnibox(
    text: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    secure: Boolean,
    siteName: String,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit,
) {
    val palette = Pal.current
    val shape = RoundedCornerShape(palette.radius)
    Row(
        Modifier
            .weight(1f)
            .background(palette.surface, shape)
            .border(1.dp, palette.hairline, shape)
            .padding(start = 10.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (secure) Icons.Filled.Lock else Icons.Filled.Search,
            contentDescription = if (secure) "Secure" else "Search",
            tint = if (secure) palette.accent else palette.muted,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text(
                    text = siteName.ifEmpty { "Search or type a URL" },
                    color = palette.muted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = text,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.text, fontSize = 12.5.sp),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Icon(
            imageVector = if (bookmarked) Icons.Filled.Star else Icons.Filled.StarBorder,
            contentDescription = "Bookmark",
            tint = if (bookmarked) palette.warn else palette.muted,
            modifier = Modifier
                .size(16.dp)
                .clickable { onToggleBookmark() },
        )
    }
}

@Composable
fun Toolbar(
    text: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    secure: Boolean,
    siteName: String,
    progress: Int,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onMenu: () -> Unit,
) {
    val palette = Pal.current
    Column(Modifier.fillMaxWidth().background(palette.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Omnibox(text, onChange, onSubmit, secure, siteName, bookmarked, onToggleBookmark)
            IconButton(Icons.Filled.MoreVert, "Menu", onMenu)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (progress in 1..99) palette.accent else Color.Transparent),
        )
    }
}

@Composable
fun BottomBar(
    canBack: Boolean,
    canForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onTabs: () -> Unit,
    tabCount: Int,
    blocked: Int,
) {
    val palette = Pal.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(Icons.Filled.ArrowBack, "Back", onBack, canBack)
        IconButton(Icons.Filled.ArrowForward, "Forward", onForward, canForward)
        IconButton(Icons.Filled.Refresh, "Reload", onReload)
        IconButton(Icons.Filled.Home, "Home", onHome)
        Box(contentAlignment = Alignment.TopEnd) {
            IconButton(Icons.Filled.Menu, "Tabs", onTabs)
            TabBadge(tabCount)
        }
        if (blocked > 0) {
            Box(
                Modifier
                    .background(palette.warn.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            ) {
                Text(
                    "⛔ $blocked",
                    color = palette.warn,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun TabBadge(count: Int) {
    val palette = Pal.current
    Box(
        Modifier
            .background(palette.accent, RoundedCornerShape(6.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text("$count", color = palette.onAccent, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun IconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val palette = Pal.current
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (enabled) palette.text else palette.muted.copy(alpha = 0.35f),
        modifier = Modifier
            .size(22.dp)
            .clickable(enabled = enabled) { onClick() },
    )
}

@Composable
fun SuggestionList(
    suggestions: List<Pair<String, String>>,
    onPick: (String) -> Unit,
) {
    if (suggestions.isEmpty()) return
    val palette = Pal.current
    Column(Modifier.fillMaxWidth().background(palette.surface)) {
        suggestions.forEach { (url, title) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(url) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = palette.text,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        RrfCore.display(url),
                        color = palette.muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
