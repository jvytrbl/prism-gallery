package com.example.amoledgallery.ui.editor.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterMathTest {
    private val eps = 1e-6f

    @Test
    fun presetsAreLivePapersValues() {
        assertEquals(7, ColorGrade.Preset.values().size)
        assertEquals(ColorGrade(), ColorGrade.Preset.NONE.grade)
        assertEquals(ColorGrade(saturation = -1f, contrast = 0.1f), ColorGrade.Preset.BW.grade)
        assertEquals(
            ColorGrade(saturation = -1f, exposure = -0.25f, contrast = 0.3f, shadows = -0.2f, highlights = 0.2f, vignette = 0.45f),
            ColorGrade.Preset.NOIR.grade
        )
        assertEquals(ColorGrade(warmth = 0.6f, saturation = 0.1f), ColorGrade.Preset.WARM.grade)
        assertEquals(ColorGrade(warmth = -0.6f, saturation = -0.05f), ColorGrade.Preset.COOL.grade)
        assertEquals(
            ColorGrade(fade = 0.45f, warmth = 0.35f, saturation = -0.3f, contrast = -0.1f, vignette = 0.3f),
            ColorGrade.Preset.VINTAGE.grade
        )
        assertEquals(ColorGrade(fade = 0.6f, saturation = -0.15f, contrast = -0.15f), ColorGrade.Preset.FADE.grade)
    }

    @Test
    fun gradeIsPresetTimesIntensityPlusSlidersPlusAuto() {
        val edit = ColorEdit(
            adjust = ColorGrade(contrast = 0.2f, warmth = -0.1f),
            auto = ColorGrade(exposure = 0.1f),
            preset = ColorGrade.Preset.VINTAGE,
            intensity = 0.5f
        )
        val g = edit.grade
        assertEquals(0.2f - 0.05f, g.contrast, eps)
        assertEquals(0.175f - 0.1f, g.warmth, eps)
        assertEquals(-0.15f, g.saturation, eps)
        assertEquals(0.225f, g.fade, eps)
        assertEquals(0.15f, g.vignette, eps)
        assertEquals(0.1f, g.exposure, eps)
    }

    @Test
    fun theSumStaysInRange() {
        // Noir's saturation -1 plus the user's -0.5 stops at -1; fade can't go below 0.
        val edit = ColorEdit(adjust = ColorGrade(saturation = -0.5f), preset = ColorGrade.Preset.NOIR)
        assertEquals(-1f, edit.grade.saturation, eps)
        val over = ColorEdit(preset = ColorGrade.Preset.FADE, intensity = 3f)
        assertEquals(0.6f, over.grade.fade, eps)
    }

    @Test
    fun originalOrZeroIntensityChangesNothing() {
        assertTrue(ColorEdit(preset = ColorGrade.Preset.NONE).isIdentity)
        for (p in ColorGrade.Preset.values()) {
            assertTrue("$p at 0 %", ColorEdit(preset = p, intensity = 0f).isIdentity)
        }
        val sliders = ColorGrade(exposure = 0.3f)
        assertEquals(sliders, ColorEdit(adjust = sliders, preset = ColorGrade.Preset.NONE).grade)
    }

    @Test
    fun anyRealFilterIsAnEdit() {
        for (p in ColorGrade.Preset.values().filter { it != ColorGrade.Preset.NONE }) {
            assertFalse("$p", ColorEdit(preset = p).isIdentity)
        }
    }

    @Test
    fun pickingAFilterStartsAtFullStrengthAndResetAllKeepsIt() {
        val state = ColorEditState()
        state.choosePreset(ColorGrade.Preset.NOIR)
        state.intensity = 0.3f
        state.adjust = ColorGrade(contrast = 0.4f)
        state.choosePreset(ColorGrade.Preset.WARM)
        assertEquals(1f, state.intensity, eps)
        state.resetAll()
        assertEquals(ColorGrade(), state.adjust)
        assertEquals(ColorGrade.Preset.WARM, state.preset)
        assertEquals(ColorGrade.Preset.WARM, state.edit.preset)
        assertEquals(ColorGrade.Preset.WARM.grade, state.edit.grade)
    }
}
