// Adapted from LivePaper (Apache-2.0), https://github.com/jvytrbl/video-live-wallpaper
// Copyright 2026 codeg0blin. Original: ColorGradeTest in CropMathTest.kt. The filter presets were not ported,
// so the B&W and Noir tests use the same values written out.

package com.example.amoledgallery.ui.editor.color

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorGradeTest {
    @Test
    fun identityLeavesColorsAlone() {
        val c = floatArrayOf(0.2f, 0.5f, 0.8f)
        ColorGrade().apply(c, 0.5f, 0.5f)
        assertArrayEquals(floatArrayOf(0.2f, 0.5f, 0.8f), c, 1e-4f)
    }

    @Test
    fun bwRemovesColor() {
        // LivePaper's "B&W" preset.
        val c = floatArrayOf(0.9f, 0.2f, 0.1f)
        ColorGrade(saturation = -1f, contrast = 0.1f).apply(c, 0.5f, 0.5f)
        assertEquals(c[0], c[1], 1e-4f)
        assertEquals(c[1], c[2], 1e-4f)
    }

    @Test
    fun intensityScalesAndPlusClamps() {
        // LivePaper's "Noir" preset at half intensity.
        val noir = ColorGrade(saturation = -1f, exposure = -0.25f, contrast = 0.3f, shadows = -0.2f, highlights = 0.2f, vignette = 0.45f)
        val half = noir.scaled(0.5f)
        assertEquals(-0.5f, half.saturation, 1e-4f)
        val sum = ColorGrade(saturation = -0.8f) + ColorGrade(saturation = -0.8f)
        assertEquals(-1f, sum.saturation, 1e-4f)
        val vig = ColorGrade(vignette = 0.2f) + ColorGrade(vignette = -0.5f)
        assertEquals(0f, vig.vignette, 1e-4f)
    }
}
