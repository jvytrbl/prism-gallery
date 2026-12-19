package com.example.amoledgallery.ui.i18n

import com.example.amoledgallery.data.cleanup.CleanupCategory
import com.example.amoledgallery.data.cleanup.CleanupProgress

/**
 * Texts of the clean-up screen. Kept apart from [AppStrings] so that updates of the main strings file from
 * upstream merge without conflicts; switches language together with [strings].
 */
interface CleanupStrings {
    val cleanUp: String
    val cleanUpSubtitle: String
    fun title(category: CleanupCategory): String
    fun explanation(category: CleanupCategory): String
    fun phase(phase: CleanupProgress.Phase): String
    fun progress(checked: Int, total: Int): String
    fun found(count: Int, size: String): String
    val nothingFound: String
    val allClean: String
    val allCleanMessage: String
    fun setOf(count: Int): String
    val keep: String
    val selectAll: String
    val selectNone: String
    fun moveToTrash(count: Int): String
    fun frees(count: Int, size: String): String
    val confirmTitle: String
    val confirmButton: String
    fun confirmMessage(count: Int, size: String): String
    fun confirmMessageWholeSets(count: Int, sets: Int): String
    val holdToPreview: String
}

val cleanupStrings: CleanupStrings
    get() = if (LanguageState.language == AppLanguage.ENGLISH) EnglishCleanupStrings else GermanCleanupStrings

object EnglishCleanupStrings : CleanupStrings {
    override val cleanUp = "Clean up"
    override val cleanUpSubtitle = "Copies, similar and blurry shots, old screenshots, big videos"
    override fun title(category: CleanupCategory) = when (category) {
        CleanupCategory.EXACT_COPIES -> "Exact copies"
        CleanupCategory.SIMILAR -> "Similar shots"
        CleanupCategory.BLURRY -> "Blurry photos"
        CleanupCategory.OLD_SCREENSHOTS -> "Old screenshots"
        CleanupCategory.BIG_VIDEOS -> "Biggest videos"
    }
    override fun explanation(category: CleanupCategory) = when (category) {
        CleanupCategory.EXACT_COPIES -> "Files that are byte for byte the same. The newest copy is kept."
        CleanupCategory.SIMILAR -> "Bursts and retakes of the same moment. The sharpest shot is kept."
        CleanupCategory.BLURRY -> "Photos without a sharp part. Hold one to look at it larger."
        CleanupCategory.OLD_SCREENSHOTS -> "Screenshots older than 30 days."
        CleanupCategory.BIG_VIDEOS -> "Videos of 50 MB and more, biggest first."
    }
    override fun phase(phase: CleanupProgress.Phase) = when (phase) {
        CleanupProgress.Phase.COMPARING_FILES -> "Comparing files …"
        CleanupProgress.Phase.LOOKING_AT_PHOTOS -> "Looking at photos …"
    }
    override fun progress(checked: Int, total: Int) = "$checked of $total"
    override fun found(count: Int, size: String) = "${if (count == 1) "1 item" else "$count items"} · $size"
    override val nothingFound = "Nothing found"
    override val allClean = "All clean"
    override val allCleanMessage = "Nothing here looks like it could go."
    override fun setOf(count: Int) = "$count alike"
    override val keep = "Kept"
    override val selectAll = "Select all"
    override val selectNone = "Select none"
    override fun moveToTrash(count: Int) = if (count == 1) "Move 1 to trash" else "Move $count to trash"
    override fun frees(count: Int, size: String) = "$count selected · frees $size"
    override val confirmTitle = "Move to trash?"
    override val confirmButton = "Move to trash"
    override fun confirmMessage(count: Int, size: String) =
        "${if (count == 1) "1 item goes" else "$count items go"} to Recently deleted and free $size once the trash is emptied. You can restore them from there."
    override fun confirmMessageWholeSets(count: Int, sets: Int) =
        "${if (count == 1) "1 item goes" else "$count items go"} to Recently deleted. Careful: in ${if (sets == 1) "1 set" else "$sets sets"} every photo is ticked, so none of those is kept."
    override val holdToPreview = "Tap to tick · hold to look closer"
}

object GermanCleanupStrings : CleanupStrings {
    override val cleanUp = "Aufräumen"
    override val cleanUpSubtitle = "Kopien, ähnliche und unscharfe Fotos, alte Screenshots, große Videos"
    override fun title(category: CleanupCategory) = when (category) {
        CleanupCategory.EXACT_COPIES -> "Exakte Kopien"
        CleanupCategory.SIMILAR -> "Ähnliche Fotos"
        CleanupCategory.BLURRY -> "Unscharfe Fotos"
        CleanupCategory.OLD_SCREENSHOTS -> "Alte Screenshots"
        CleanupCategory.BIG_VIDEOS -> "Größte Videos"
    }
    override fun explanation(category: CleanupCategory) = when (category) {
        CleanupCategory.EXACT_COPIES -> "Dateien, die Byte für Byte gleich sind. Die neueste Kopie bleibt."
        CleanupCategory.SIMILAR -> "Serien und Wiederholungen desselben Moments. Das schärfste Foto bleibt."
        CleanupCategory.BLURRY -> "Fotos ohne scharfe Stelle. Gedrückt halten, um eins größer zu sehen."
        CleanupCategory.OLD_SCREENSHOTS -> "Screenshots, die älter als 30 Tage sind."
        CleanupCategory.BIG_VIDEOS -> "Videos ab 50 MB, die größten zuerst."
    }
    override fun phase(phase: CleanupProgress.Phase) = when (phase) {
        CleanupProgress.Phase.COMPARING_FILES -> "Dateien werden verglichen …"
        CleanupProgress.Phase.LOOKING_AT_PHOTOS -> "Fotos werden angesehen …"
    }
    override fun progress(checked: Int, total: Int) = "$checked von $total"
    override fun found(count: Int, size: String) = "${if (count == 1) "1 Datei" else "$count Dateien"} · $size"
    override val nothingFound = "Nichts gefunden"
    override val allClean = "Alles aufgeräumt"
    override val allCleanMessage = "Hier sieht nichts so aus, als könnte es weg."
    override fun setOf(count: Int) = "$count ähnliche"
    override val keep = "Bleibt"
    override val selectAll = "Alle auswählen"
    override val selectNone = "Keine auswählen"
    override fun moveToTrash(count: Int) = "$count in den Papierkorb"
    override fun frees(count: Int, size: String) = "$count ausgewählt · gibt $size frei"
    override val confirmTitle = "In den Papierkorb?"
    override val confirmButton = "In den Papierkorb"
    override fun confirmMessage(count: Int, size: String) =
        "${if (count == 1) "1 Datei kommt" else "$count Dateien kommen"} in den Papierkorb und geben $size frei, sobald er geleert wird. Von dort lassen sie sich wiederherstellen."
    override fun confirmMessageWholeSets(count: Int, sets: Int) =
        "${if (count == 1) "1 Datei kommt" else "$count Dateien kommen"} in den Papierkorb. Achtung: In ${if (sets == 1) "1 Gruppe" else "$sets Gruppen"} ist jedes Foto ausgewählt, davon bleibt also keins."
    override val holdToPreview = "Tippen zum Auswählen · halten zum Ansehen"
}
