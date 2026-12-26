package com.ferris.browser.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ferris.browser.core.RrfCore

/**
 * Themes.
 *
 * A palette is whatever Blood says it is: `core/themes.blood` ships the catalogue
 * and derives new palettes from a seed colour, and this file only turns the answer
 * into Compose colours. Swapping a theme therefore never touches layout code.
 */
data class Palette(
    val id: String,
    val name: String,
    val accent: Color,
    val bg: Color,
    val bgAlt: Color,
    val surface: Color,
    val text: Color,
    val muted: Color,
    val radius: Dp,
    val dark: Boolean,
    val glass: Boolean,
    val hairline: Color,
    val danger: Color = Color(0xFFE0564A),
    val warn: Color = Color(0xFFE0A33E),
) {
    val onAccent: Color get() = if (luma(accent) > 0.6f) Color(0xFF10151A) else Color(0xFFFFFFFF)
    val tabActive: Color get() = if (dark) surface else Color.White.copy(alpha = 0.92f)
    val tabIdle: Color get() = if (dark) surface.copy(alpha = 0.55f) else surface.copy(alpha = 0.55f)
}

private fun luma(c: Color): Float = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue

fun hex(value: String, fallback: Long = 0xFF2F8FD8): Color {
    val cleaned = value.trim().removePrefix("#")
    if (cleaned.length != 6) return Color(fallback)
    return try {
        Color(0xFF000000L or cleaned.toLong(16))
    } catch (t: NumberFormatException) {
        Color(fallback)
    }
}

private fun mix(a: Color, b: Color, weight: Float): Color = Color(
    red = a.red + (b.red - a.red) * weight,
    green = a.green + (b.green - a.green) * weight,
    blue = a.blue + (b.blue - a.blue) * weight,
    alpha = 1f,
)

/** Turn a catalogue entry (or a derived seed palette) into Compose colours. */
fun paletteOf(spec: RrfCore.ThemeSpec, seed: String = ""): Palette {
    var accent = hex(spec.accent)
    var bg = hex(spec.background)
    var bgAlt = hex(spec.backgroundAlt)
    var surface = hex(spec.surface)
    var text = hex(spec.text)
    var muted = hex(spec.muted)
    var dark = spec.dark

    if (seed.isNotBlank()) {
        val derived = RrfCore.derive(seed, spec.dark)
        if (derived.isNotEmpty()) {
            accent = hex(derived["accent"] ?: spec.accent)
            bg = hex(derived["background"] ?: spec.background)
            bgAlt = hex(derived["background_alt"] ?: spec.backgroundAlt)
            surface = hex(derived["surface"] ?: spec.surface)
            text = hex(derived["text"] ?: spec.text)
            muted = hex(derived["muted"] ?: spec.muted)
            dark = derived["dark"] == "1"
        }
    }

    val hairline = mix(bg, text, 0.16f)
    return Palette(
        id = spec.id,
        name = spec.name,
        accent = accent,
        bg = bg,
        bgAlt = bgAlt,
        surface = surface,
        text = text,
        muted = muted,
        radius = spec.radius.dp,
        dark = dark,
        glass = spec.glass,
        hairline = hairline,
    )
}

/** The live palette. One value, read by every composable. */
object Pal {
    var current by mutableStateOf(paletteOf(RrfCore.themes().first()))
        private set

    fun apply(spec: RrfCore.ThemeSpec, seed: String = "") {
        current = paletteOf(spec, seed)
    }

    fun applyById(id: String, seed: String = "") {
        val spec = RrfCore.themes().firstOrNull { it.id == id } ?: RrfCore.themes().first()
        current = paletteOf(spec, seed)
    }
}
