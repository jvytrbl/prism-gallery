package com.example.amoledgallery.ui.editor.color

/**
 * The Filters, Adjust and Enhance part of an edit.
 *
 * @param preset the chosen filter, applied at [intensity] (0..1) under the sliders, as in LivePaper's
 *   `recomputeGrade`: `preset.grade.scaled(intensity) + offsets (+ autoGrade)`.
 * @param adjust the user's slider values (slider value ÷ 100, exactly as in LivePaper).
 * @param enhance sharpen / denoise / fix banding.
 * @param auto the auto-enhance correction when the switch is on, added to [adjust] (LivePaper's
 *   `recomputeGrade`: `offsets + autoGrade`, each value kept in range).
 */
data class ColorEdit(
    val adjust: ColorGrade = ColorGrade(),
    val enhance: Enhance = Enhance(),
    val auto: ColorGrade? = null,
    val preset: ColorGrade.Preset = ColorGrade.Preset.NONE,
    val intensity: Float = 1f
) {
    /** The look that is actually applied. */
    val grade: ColorGrade get() {
        var g = preset.grade.scaled(intensity.coerceIn(0f, 1f)) + adjust
        auto?.let { g += it }
        return g
    }

    /** True when saving must behave exactly like the editor did before Adjust and Enhance existed. */
    val isIdentity: Boolean get() = grade.isIdentity && enhance.isIdentity

    companion object {
        val None = ColorEdit()

        /** A slider position (−100..100 or 0..100) as the value stored in [ColorGrade] / [Enhance]. */
        fun fromSlider(value: Int): Float = value / 100f

        /** A stored value as the slider position shown next to the slider. */
        fun toSlider(value: Float): Int = Math.round(value * 100f)
    }
}
