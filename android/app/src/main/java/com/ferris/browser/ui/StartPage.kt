package com.ferris.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ferris.browser.BrowserState
import com.ferris.browser.core.RrfCore

/**
 * The start page: brand, the sites you actually visit, and the six places in the
 * browser worth going. Top sites are ranked by Blood from the history file.
 */
@Composable
fun StartPage(state: BrowserState, onOpen: (String) -> Unit) {
    val palette = Pal.current
    val topSites = RrfCore.topSites(state.storage.history(), 8)
    Column(
        Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(46.dp))
        Box(
            Modifier
                .size(56.dp)
                .background(palette.accent.copy(alpha = 0.16f), RoundedCornerShape(palette.radius))
                .border(1.dp, palette.accent, RoundedCornerShape(palette.radius)),
            contentAlignment = Alignment.Center,
        ) {
            Text("RRF", color = palette.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text("RRF Browser", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            "RetroRustFrisbee · core in Blood",
            color = palette.muted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))

        if (topSites.isNotEmpty()) {
            SectionLabel("FREQUENT")
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                topSites.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { host ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .background(palette.surface, RoundedCornerShape(palette.radius))
                                    .border(1.dp, palette.hairline, RoundedCornerShape(palette.radius))
                                    .clickable { onOpen("https://$host") }
                                    .padding(horizontal = 12.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    host,
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        SectionLabel("GO TO")
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickTile("Tabs", "${state.tabs.size}") { state.panel = BrowserState.Panel.TABS }
            QuickTile("Bookmarks", "${state.storage.bookmarks().lines().count { it.isNotBlank() }}") {
                state.panel = BrowserState.Panel.BOOKMARKS
            }
            QuickTile("History", "") { state.panel = BrowserState.Panel.HISTORY }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickTile("Extensions", "${state.extensions.installed().size}") {
                state.panel = BrowserState.Panel.EXTENSIONS
            }
            QuickTile("Themes", palette.name) { state.panel = BrowserState.Panel.THEMES }
            QuickTile("Settings", "") { state.panel = BrowserState.Panel.SETTINGS }
        }

        Spacer(Modifier.height(26.dp))
        Text(
            "${state.blocker.listStats.networks} filter rules · " +
                "${RrfCore.trackerRuleCount()} tracker hosts · " +
                if (RrfCore.available) "core ${RrfCore.version()}" else "core fallback",
            color = palette.muted,
            fontSize = 9.5.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = Pal.current.muted,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RowScope.QuickTile(title: String, subtitle: String, onClick: () -> Unit) {
    val palette = Pal.current
    Box(
        Modifier
            .weight(1f)
            .background(palette.surface, RoundedCornerShape(palette.radius))
            .border(1.dp, palette.hairline, RoundedCornerShape(palette.radius))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Column {
            Text(title, color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = palette.muted,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
