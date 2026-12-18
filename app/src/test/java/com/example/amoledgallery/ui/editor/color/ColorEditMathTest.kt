package com.example.amoledgallery.ui.editor.color

import android.media.MediaFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorEditMathTest {

    // --- Slider mapping: exactly LivePaper's "slider value ÷ 100" -------------------------------------

    @Test
    fun sliderValueIsDividedByHundred() {
        assertEquals(0.25f, ColorEdit.fromSlider(25), 0f)
        assertEquals(-1f, ColorEdit.fromSlider(-100), 0f)
        assertEquals(1f, ColorEdit.fromSlider(100), 0f)
        assertEquals(0f, ColorEdit.fromSlider(0), 0f)
        for (v in -100..100) assertEquals(v, ColorEdit.toSlider(ColorEdit.fromSlider(v)))
    }

    @Test
    fun vignetteAndFadeCannotGoNegative() {
        assertEquals(0f, ColorGrade().with(ColorGrade.Adjustment.VIGNETTE, ColorEdit.fromSlider(-40)).vignette, 0f)
        assertEquals(0f, ColorGrade().with(ColorGrade.Adjustment.FADE, -0.3f).fade, 0f)
        assertEquals(-1f, ColorGrade().with(ColorGrade.Adjustment.EXPOSURE, -3f).exposure, 0f)
        assertEquals(0f, ColorGrade.Adjustment.VIGNETTE.min, 0f)
        assertEquals(0f, ColorGrade.Adjustment.FADE.min, 0f)
        ColorGrade.Adjustment.values().filter { it != ColorGrade.Adjustment.VIGNETTE && it != ColorGrade.Adjustment.FADE }
            .forEach { assertEquals(it.name, -1f, it.min, 0f) }
    }

    @Test
    fun everyAdjustmentRoundTripsThroughWithAndGet() {
        var g = ColorGrade()
        ColorGrade.Adjustment.values().forEachIndexed { i, a -> g = g.with(a, (i + 1) / 20f) }
        ColorGrade.Adjustment.values().forEachIndexed { i, a -> assertEquals(a.name, (i + 1) / 20f, g.get(a), 1e-6f) }
        // uniformValues() follows UNIFORM_NAMES, which follows the Adjustment order.
        assertArrayEquals(ColorGrade.Adjustment.values().map { g.get(it) }.toFloatArray(), g.uniformValues(), 0f)
        assertEquals(ColorGrade.Adjustment.values().size, ColorGrade.UNIFORM_NAMES.size)
    }

    // --- Auto-enhance is added on top of the sliders -------------------------------------------------

    @Test
    fun autoIsAddedToTheSlidersOnlyWhenOn() {
        val sliders = ColorGrade(exposure = 0.3f, warmth = -0.9f)
        val auto = ColorGrade(exposure = 0.2f, warmth = -0.3f, contrast = 0.1f)
        val on = ColorEdit(adjust = sliders, auto = auto).grade
        assertEquals(0.5f, on.exposure, 1e-6f)
        assertEquals(-1f, on.warmth, 1e-6f) // clamped, like LivePaper's plus()
        assertEquals(0.1f, on.contrast, 1e-6f)
        assertEquals(sliders, ColorEdit(adjust = sliders, auto = null).grade)
    }

    @Test
    fun identityMeansNoChangeAtAll() {
        assertTrue(ColorEdit.None.isIdentity)
        assertTrue(ColorEdit(auto = ColorGrade()).isIdentity)
        assertFalse(ColorEdit(adjust = ColorGrade(fade = 0.01f)).isIdentity)
        assertFalse(ColorEdit(enhance = Enhance(deband = 1f)).isIdentity)
        assertFalse(ColorEdit(auto = ColorGrade(contrast = 0.2f)).isIdentity)
    }

    // --- Enhance texel scaling ------------------------------------------------------------------------

    @Test
    fun texelIsOnePixelWhenRenderingAtExportSize() {
        assertArrayEquals(floatArrayOf(1f / 4000f, 1f / 3000f), Enhance.texelFor(4000, 3000, 4000, 3000), 1e-9f)
        assertArrayEquals(floatArrayOf(1f / 1920f, 1f / 1080f), Enhance.texelFor(1920, 1080, 1920, 1080), 1e-9f)
    }

    @Test
    fun previewTexelIsScaledByThePreviewToExportRatio() {
        // A 1600 px preview of a 4000 px photo: one preview pixel is 1/1600, scaled by 1600/4000.
        val texel = Enhance.texelFor(1600, 1200, 4000, 3000)
        assertEquals((1f / 1600f) * (1600f / 4000f), texel[0], 1e-9f)
        assertEquals((1f / 1200f) * (1200f / 3000f), texel[1], 1e-9f)
        // ...which is one *saved* pixel, so the kernel covers the same part of the picture in both.
        assertEquals(1f / 4000f, texel[0], 1e-9f)
        // In preview pixels the step is the ratio (0.4 px): the effect is as subtle as in the full-size file.
        assertEquals(0.4f, texel[0] * 1600f, 1e-6f)
        // De-banding looks 14 texels away: 14 saved pixels, 5.6 preview pixels.
        assertEquals(5.6f, 14f * texel[0] * 1600f, 1e-4f)
    }

    @Test
    fun texelIsSafeForDegenerateSizes() {
        val t = Enhance.texelFor(0, 0, 0, 0)
        assertTrue(t.all { it.isFinite() && it > 0f })
    }

    // --- Preview sizing and HDR detection --------------------------------------------------------------

    @Test
    fun fitInsideNeverUpscalesAndKeepsTheAspect() {
        assertEquals(800 to 600, ColorEditPipeline.fitInside(800, 600, 1600))
        assertEquals(1600 to 1200, ColorEditPipeline.fitInside(4000, 3000, 1600))
        assertEquals(1080 to 1920, ColorEditPipeline.fitInside(2160, 3840, 1920))
        assertEquals(1 to 1, ColorEditPipeline.fitInside(1, 1, 1))
    }

    @Test
    fun hdrIsPqHlgOrDolbyVision() {
        assertTrue(ColorEditPipeline.isHdrTransfer(MediaFormat.COLOR_TRANSFER_ST2084, "video/hevc"))
        assertTrue(ColorEditPipeline.isHdrTransfer(MediaFormat.COLOR_TRANSFER_HLG, "video/hevc"))
        assertTrue(ColorEditPipeline.isHdrTransfer(null, MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION))
        assertFalse(ColorEditPipeline.isHdrTransfer(MediaFormat.COLOR_TRANSFER_SDR_VIDEO, "video/avc"))
        assertFalse(ColorEditPipeline.isHdrTransfer(null, "video/avc"))
    }

    @Test
    fun videoAutoEnhanceSamplesTenFiftyNinetyPercent() {
        assertEquals(listOf(0.1, 0.5, 0.9), ColorEditPipeline.VIDEO_SAMPLE_POINTS)
    }

    @Test
    fun formatShowsSignsForCentredSliders() {
        assertEquals("+25", formatSliderValue(25, signed = true))
        assertEquals("\u221240", formatSliderValue(-40, signed = true))
        assertEquals("0", formatSliderValue(0, signed = true))
        assertEquals("25", formatSliderValue(25, signed = false))
    }
}
