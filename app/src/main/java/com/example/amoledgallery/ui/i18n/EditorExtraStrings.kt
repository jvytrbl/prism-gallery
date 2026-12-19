package com.example.amoledgallery.ui.i18n

/**
 * Texts of the straighten dial and the collage maker. Kept apart from [AppStrings] so that updates of the main
 * strings file from upstream merge without conflicts; switches language together with [strings].
 */
interface EditorExtraStrings {
    val straighten: String
    val collage: String
    val layout: String
    val spacing: String
    val corners: String
    val background: String
    val collageHint: String
    val collageSaved: String
    fun collageFailed(reason: String?): String
}

val editorExtraStrings: EditorExtraStrings
    get() = if (LanguageState.language == AppLanguage.ENGLISH) EnglishEditorExtraStrings else GermanEditorExtraStrings

object EnglishEditorExtraStrings : EditorExtraStrings {
    override val straighten = "Straighten"
    override val collage = "Collage"
    override val layout = "Layout"
    override val spacing = "Spacing"
    override val corners = "Corners"
    override val background = "Background"
    override val collageHint = "Drag or pinch a photo to place it. Hold one and drop it on another to swap."
    override val collageSaved = "Collage saved"
    override fun collageFailed(reason: String?) = "Collage could not be saved" + (reason?.let { ": $it" } ?: "")
}

object GermanEditorExtraStrings : EditorExtraStrings {
    override val straighten = "Begradigen"
    override val collage = "Collage"
    override val layout = "Aufteilung"
    override val spacing = "Abstand"
    override val corners = "Ecken"
    override val background = "Hintergrund"
    override val collageHint = "Foto ziehen oder zoomen, um es zu platzieren. Halten und auf ein anderes ziehen, um zu tauschen."
    override val collageSaved = "Collage gesichert"
    override fun collageFailed(reason: String?) = "Collage konnte nicht gesichert werden" + (reason?.let { ": $it" } ?: "")
}
