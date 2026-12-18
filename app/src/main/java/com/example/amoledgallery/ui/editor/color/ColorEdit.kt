package com.example.amoledgallery.ui.editor.color

/**
 * The Adjust and Enhance part of an edit.
 *
 * @param adjust the user's slider values (slider value ÷ 100, exactly as in LivePaper).
 * @param enhance sharpen / denoise / fix banding.
 * @param auto the auto-enhance correction when the switch is on, added to [adjust] (LivePaper's
 *   `recomputeGrade`: `offsets + autoGrade`, each value kept in range).
 */
data class ColorEdit(
    val adjust: ColorGrade = ColorGrade(),
    val enhance: Enhance = Enhance(),
    val auto: ColorGrade? = null
) {
    /** The look that is actually applied. */
    val grade: ColorGrade get() = auto?.let { adjust + it } ?: adjust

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
