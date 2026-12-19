package com.example.amoledgallery.ui.i18n

/**
 * Texts of the editor's Trim tab (trim, mute, GIF). Kept apart from [AppStrings] so that updates of the main
 * strings file from upstream merge without conflicts; switches language together with [strings].
 */
interface VideoEditStrings {
    val tabTrim: String
    val sound: String
    val muted: String
    val saveGif: String
    fun selection(start: String, end: String, length: String): String
    val gifNote: String
    val gifLongNote: String
    val makingGif: String
    val gifSaved: String
    fun gifFailed(reason: String?): String
}

val videoEditStrings: VideoEditStrings
    get() = if (LanguageState.language == AppLanguage.ENGLISH) EnglishVideoEditStrings else GermanVideoEditStrings

object EnglishVideoEditStrings : VideoEditStrings {
    override val tabTrim = "Trim"
    override val sound = "Sound on"
    override val muted = "Muted"
    override val saveGif = "Save as GIF"
    override fun selection(start: String, end: String, length: String) = "$start – $end · $length"
    override val gifNote = "GIF: up to 10 s, 480 px, 15 fps, with crop and rotation (no filters or sound)."
    override val gifLongNote = "The selection is longer than 10 s: the GIF takes its first 10 s."
    override val makingGif = "Making GIF …"
    override val gifSaved = "GIF saved"
    override fun gifFailed(reason: String?) = "GIF could not be saved" + (reason?.let { ": $it" } ?: "")
}

object GermanVideoEditStrings : VideoEditStrings {
    override val tabTrim = "Kürzen"
    override val sound = "Ton an"
    override val muted = "Stumm"
    override val saveGif = "Als GIF sichern"
    override fun selection(start: String, end: String, length: String) = "$start – $end · $length"
    override val gifNote = "GIF: bis 10 s, 480 px, 15 fps, mit Zuschnitt und Drehung (ohne Filter und Ton)."
    override val gifLongNote = "Die Auswahl ist länger als 10 s: das GIF nimmt ihre ersten 10 s."
    override val makingGif = "GIF wird erstellt …"
    override val gifSaved = "GIF gesichert"
    override fun gifFailed(reason: String?) = "GIF konnte nicht gesichert werden" + (reason?.let { ": $it" } ?: "")
}
