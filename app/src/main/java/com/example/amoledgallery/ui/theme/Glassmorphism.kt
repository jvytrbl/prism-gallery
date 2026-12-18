package com.example.amoledgallery.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Glassmorphism: the fifth style. It is built on top of iOS Liquid Glass (same structure: dialogs, sheets,
 * gestures, settings pages), so every screen works in it without touching the ~230 places that ask which
 * design language is active. It brings its own palettes and shape tokens, a frosted blur instead of iOS's
 * refraction, a colour glow behind the screens, and its own versions of the main surfaces (header, tab bar,
 * grid tiles, album cards, menu). Kept in its own files so updates of the four upstream styles merge cleanly.
 */

/** The styles offered in the style pickers: the four design languages plus Glassmorphism. */
enum class AppStyle(val language: DesignLanguage, val glass: Boolean, val displayName: String) {
    SAMSUNG_ONEUI(DesignLanguage.SAMSUNG_ONEUI, false, DesignLanguage.SAMSUNG_ONEUI.displayName),
    GOOGLE_EXPRESSIVE(DesignLanguage.GOOGLE_EXPRESSIVE, false, DesignLanguage.GOOGLE_EXPRESSIVE.displayName),
    IOS_LIQUID_GLASS(DesignLanguage.IOS_LIQUID_GLASS, false, DesignLanguage.IOS_LIQUID_GLASS.displayName),
    XIAOMI_HYPEROS(DesignLanguage.XIAOMI_HYPEROS, false, DesignLanguage.XIAOMI_HYPEROS.displayName),
    GLASSMORPHISM(DesignLanguage.IOS_LIQUID_GLASS, true, "Glassmorphism");

    companion object {
        fun of(language: DesignLanguage, glass: Boolean): AppStyle =
            if (glass && language == DesignLanguage.IOS_LIQUID_GLASS) GLASSMORPHISM
            else entries.first { it.language == language && !it.glass }

        /** The style in use right now. */
        val current: AppStyle get() = of(ThemeState.designLanguage, ThemeState.glassmorphism)
    }
}

/** Short description of a style for the pickers, in the app's language. */
fun AppStyle.description(languageDescription: (DesignLanguage) -> String): String =
    if (this == AppStyle.GLASSMORPHISM) {
        if (com.example.amoledgallery.ui.i18n.LanguageState.language == com.example.amoledgallery.ui.i18n.AppLanguage.GERMAN) "Milchglas-Flächen schweben über deinen Fotos, mit farbigem Schimmer, abgerundeten Kacheln und schwebender Pillen-Leiste"
        else "Frosted-glass panels float over your photos, with a colour glow, rounded tiles and a floating pill bar"
    } else {
        languageDescription(language)
    }

/** Switches to [style], keeping light or dark mode, like picking a design language did before. */
fun ThemeState.applyStyle(style: AppStyle, light: Boolean, context: Context) {
    setGlassmorphism(style.glass, context)
    val preset = presetsFor(style.language, light).firstOrNull() ?: presetsFor(style.language).first()
    apply(style.language, preset, context = context)
}

// Palettes: "Mono" (white on dark, near-black on light) plus lilac, aqua and pink, each in dark and light. The
// light accents are deeper shades so text in the accent colour stays readable on the pale background.
private val GlassmorphismDark = AppColorPalette(
    id = "glassm_mono", label = "Glassmorphism Mono",
    background = Color(0xFF06060A), onBackground = Color(0xFFF5F5F8),
    textMuted = Color(0xFFA6A6B2), surface = Color(0xFF15151C),
    surfaceVariant = Color(0xFF23232D), accent = Color(0xFFF5F5F8),
    cardBorder = Color(0x29FFFFFF), overlayScrim = Color(0x80000000)
)
private val GlassmorphismLight = AppColorPalette(
    id = "glassm_light_mono", label = "Glassmorphism Hell Mono",
    background = Color(0xFFE9ECF4), onBackground = Color(0xFF12131A),
    textMuted = Color(0xFF575A68), surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFDDE1EC), accent = Color(0xFF12131A),
    cardBorder = Color(0xD9FFFFFF), overlayScrim = Color(0x4D12131A)
)

private fun AppColorPalette.glassVariant(id: String, label: String, accent: Color) =
    copy(id = id, label = label, accent = accent)

internal val glassmorphismPresets: List<AppColorPalette> = listOf(
    GlassmorphismDark,
    GlassmorphismDark.glassVariant("glassm_lilac", "Glassmorphism Lila", Color(0xFFB9A6FF)),
    GlassmorphismDark.glassVariant("glassm_aqua", "Glassmorphism Aqua", Color(0xFF5EE6D8)),
    GlassmorphismDark.glassVariant("glassm_pink", "Glassmorphism Rosa", Color(0xFFFF8FB8)),
    GlassmorphismLight,
    GlassmorphismLight.glassVariant("glassm_light_lilac", "Glassmorphism Hell Lila", Color(0xFF6A4FE0)),
    GlassmorphismLight.glassVariant("glassm_light_aqua", "Glassmorphism Hell Aqua", Color(0xFF0B7469)),
    GlassmorphismLight.glassVariant("glassm_light_pink", "Glassmorphism Hell Rosa", Color(0xFFC02A63))
)

/** Soft corners, gaps between rounded photo tiles and a floating pill bar. */
internal val glassmorphismShapes = AppShapeTokens(
    cardCornerRadius = 26.dp,
    dialogCornerRadius = 30.dp,
    pillCornerRadius = 28.dp,
    iconButtonSize = 44.dp,
    useBlur = true,
    motionStyle = MotionStyle.GLASS_EASE,
    gridSpacing = 5.dp,
    gridItemCornerRadius = 14.dp,
    gridHorizontalPadding = 10.dp,
    headerTitleSize = 30.sp,
    bottomBarHeight = 86.dp
)

/** Shape tokens of [language], or Glassmorphism's when it is active on top of it. */
fun shapeTokensFor(language: DesignLanguage, glass: Boolean): AppShapeTokens =
    if (glass && language == DesignLanguage.IOS_LIQUID_GLASS) glassmorphismShapes else shapeTokensFor(language)
