package com.example.amoledgallery.ui.i18n

import com.example.amoledgallery.ui.editor.color.ColorGrade

/**
 * Texts of the editor's Filters, Adjust and Enhance tools. Kept apart from [AppStrings] so that updates of the main
 * strings file from upstream merge without conflicts; switches language together with [strings].
 */
interface EditorColorStrings {
    val tabCrop: String
    val tabFilters: String
    val tabAdjust: String
    val tabEnhance: String
    fun filter(p: ColorGrade.Preset): String
    val intensity: String
    fun adjustment(a: ColorGrade.Adjustment): String
    val resetAll: String
    val autoEnhance: String
    val autoEnhanceHint: String
    val analyzing: String
    val fixBanding: String
    val fixBandingHint: String
    val sharpen: String
    val denoise: String
    val holdToCompare: String
    val original: String
    val hdrToSdrNote: String
    val enhanceNeedsGpu: String
}

val colorStrings: EditorColorStrings
    get() = if (LanguageState.language == AppLanguage.ENGLISH) EnglishEditorColorStrings else GermanEditorColorStrings

object EnglishEditorColorStrings : EditorColorStrings {
    override val tabCrop = "Crop"
    override val tabFilters = "Filters"
    override val tabAdjust = "Adjust"
    override val tabEnhance = "Enhance"
    override fun adjustment(a: ColorGrade.Adjustment) = when (a) {
        ColorGrade.Adjustment.EXPOSURE -> "Exposure"
        ColorGrade.Adjustment.BRIGHTNESS -> "Brightness"
        ColorGrade.Adjustment.CONTRAST -> "Contrast"
        ColorGrade.Adjustment.SHADOWS -> "Shadows"
        ColorGrade.Adjustment.HIGHLIGHTS -> "Highlights"
        ColorGrade.Adjustment.SATURATION -> "Saturation"
        ColorGrade.Adjustment.WARMTH -> "Warmth"
        ColorGrade.Adjustment.TINT -> "Tint"
        ColorGrade.Adjustment.VIGNETTE -> "Vignette"
        ColorGrade.Adjustment.FADE -> "Fade"
    }
    override fun filter(p: ColorGrade.Preset) = when (p) {
        ColorGrade.Preset.NONE -> "Original"
        ColorGrade.Preset.BW -> "B&W"
        ColorGrade.Preset.NOIR -> "Noir"
        ColorGrade.Preset.WARM -> "Warm"
        ColorGrade.Preset.COOL -> "Cool"
        ColorGrade.Preset.VINTAGE -> "Vintage"
        ColorGrade.Preset.FADE -> "Fade"
    }
    override val intensity = "Intensity"
    override val resetAll = "Reset all"
    override val autoEnhance = "Auto-enhance"
    override val autoEnhanceHint = "Balances exposure, contrast and color"
    override val analyzing = "Analyzing…"
    override val fixBanding = "Fix banding"
    override val fixBandingHint = "Smooths visible steps in skies and gradients"
    override val sharpen = "Sharpen"
    override val denoise = "Denoise"
    override val holdToCompare = "Press and hold the picture to see the original"
    override val original = "Original"
    override val hdrToSdrNote = "HDR video: with color edits, the copy is saved in SDR."
    override val enhanceNeedsGpu = "Sharpen, Denoise and Fix banding need the GPU, which isn't available. Adjust still works."
}

object GermanEditorColorStrings : EditorColorStrings {
    override val tabCrop = "Zuschneiden"
    override val tabFilters = "Filter"
    override val tabAdjust = "Anpassen"
    override val tabEnhance = "Verbessern"
    override fun adjustment(a: ColorGrade.Adjustment) = when (a) {
        ColorGrade.Adjustment.EXPOSURE -> "Belichtung"
        ColorGrade.Adjustment.BRIGHTNESS -> "Helligkeit"
        ColorGrade.Adjustment.CONTRAST -> "Kontrast"
        ColorGrade.Adjustment.SHADOWS -> "Schatten"
        ColorGrade.Adjustment.HIGHLIGHTS -> "Lichter"
        ColorGrade.Adjustment.SATURATION -> "Sättigung"
        ColorGrade.Adjustment.WARMTH -> "Wärme"
        ColorGrade.Adjustment.TINT -> "Farbton"
        ColorGrade.Adjustment.VIGNETTE -> "Vignette"
        ColorGrade.Adjustment.FADE -> "Verblassen"
    }
    override fun filter(p: ColorGrade.Preset) = when (p) {
        ColorGrade.Preset.NONE -> "Original"
        ColorGrade.Preset.BW -> "S/W"
        ColorGrade.Preset.NOIR -> "Noir"
        ColorGrade.Preset.WARM -> "Warm"
        ColorGrade.Preset.COOL -> "Kühl"
        ColorGrade.Preset.VINTAGE -> "Vintage"
        ColorGrade.Preset.FADE -> "Verblasst"
    }
    override val intensity = "Stärke"
    override val resetAll = "Alles zurücksetzen"
    override val autoEnhance = "Automatisch verbessern"
    override val autoEnhanceHint = "Gleicht Belichtung, Kontrast und Farben aus"
    override val analyzing = "Wird analysiert …"
    override val fixBanding = "Streifen glätten"
    override val fixBandingHint = "Glättet sichtbare Stufen in Himmel und Farbverläufen"
    override val sharpen = "Schärfen"
    override val denoise = "Entrauschen"
    override val holdToCompare = "Bild gedrückt halten, um das Original zu sehen"
    override val original = "Original"
    override val hdrToSdrNote = "HDR-Video: Mit Farbänderungen wird die Kopie in SDR gespeichert."
    override val enhanceNeedsGpu = "Schärfen, Entrauschen und Streifen glätten brauchen die GPU, die nicht verfügbar ist. Anpassen funktioniert weiterhin."
}
