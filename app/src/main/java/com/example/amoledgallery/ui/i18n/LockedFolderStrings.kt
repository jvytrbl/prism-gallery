package com.example.amoledgallery.ui.i18n

/**
 * Texts of the locked folder. Kept apart from [AppStrings] so that updates of the main strings file from upstream
 * merge without conflicts; switches language together with [strings].
 */
interface LockedFolderStrings {
    val lockedFolder: String
    val subtitle: String
    val unlock: String
    val lock: String
    val promptTitle: String
    val promptSubtitle: String
    val needsScreenLock: String
    val warningTitle: String
    val warningMessage: String
    val understood: String
    val emptyTitle: String
    val emptyMessage: String
    val moveIn: String
    val moving: String
    fun moved(count: Int): String
    val nothingMoved: String
    val moveBack: String
    val movedBack: String
    val delete: String
    val deleteTitle: String
    val deleteMessage: String
    val opening: String
    fun failed(reason: String?): String
    fun items(count: Int): String
    val moveAlbumIn: String
    val add: String
    val pickTitle: String
    fun moveCount(count: Int): String
    val emptyAlbum: String
    fun moveBackCount(count: Int): String
    fun deleteCount(count: Int): String
    fun deleteManyMessage(count: Int): String
    val movingBack: String
    fun movedBackCount(count: Int): String
    val holdToSelect: String
}

val lockedStrings: LockedFolderStrings
    get() = if (LanguageState.language == AppLanguage.ENGLISH) EnglishLockedFolderStrings else GermanLockedFolderStrings

object EnglishLockedFolderStrings : LockedFolderStrings {
    override val lockedFolder = "Locked folder"
    override val subtitle = "Private, encrypted photos and videos"
    override val unlock = "Unlock"
    override val lock = "Lock"
    override val promptTitle = "Unlock Locked folder"
    override val promptSubtitle = "Use your fingerprint or screen lock"
    override val needsScreenLock = "Set up a screen lock (PIN, pattern or password) in Android's settings to use the Locked folder."
    override val warningTitle = "Before you use the Locked folder"
    override val warningMessage = "Photos and videos you move here are encrypted and kept only inside this app, on this phone. " +
        "They are not backed up.\n\nIf you uninstall Prism Gallery or clear its storage, everything in the Locked folder is deleted for good.\n\n" +
        "Screenshots are blocked while it's open."
    override val understood = "I understand"
    override val emptyTitle = "Nothing locked yet"
    override val emptyMessage = "Tap Add to pick photos and videos, or use “Move to Locked folder” in a photo's or album's menu."
    override val moveIn = "Move to Locked folder"
    override val moving = "Moving to Locked folder …"
    override fun moved(count: Int) = if (count == 1) "Moved 1 item to the Locked folder" else "Moved $count items to the Locked folder"
    override val nothingMoved = "Nothing was moved"
    override val moveBack = "Unlock & move back"
    override val movedBack = "Moved back to the gallery"
    override val delete = "Delete"
    override val deleteTitle = "Delete for good?"
    override val deleteMessage = "This item is removed from the Locked folder and can't be brought back."
    override val opening = "Opening …"
    override fun failed(reason: String?) = "Locked folder: something went wrong" + (reason?.let { " ($it)" } ?: "")
    override fun items(count: Int) = if (count == 1) "1 item" else "$count items"
    override val moveAlbumIn = "Move album to Locked folder"
    override val add = "Add"
    override val pickTitle = "Add to Locked folder"
    override fun moveCount(count: Int) = if (count == 1) "Move 1 item" else "Move $count items"
    override val emptyAlbum = "This album has no photos or videos"
    override fun moveBackCount(count: Int) = "Move back $count"
    override fun deleteCount(count: Int) = "Delete $count"
    override fun deleteManyMessage(count: Int) =
        if (count == 1) "The selected item is removed from the Locked folder and can't be brought back."
        else "The $count selected items are removed from the Locked folder and can't be brought back."
    override val movingBack = "Moving back to the gallery …"
    override fun movedBackCount(count: Int) = if (count == 1) "Moved 1 item back to the gallery" else "Moved $count items back to the gallery"
    override val holdToSelect = "Hold an item, or tap Select, to pick several."
}

object GermanLockedFolderStrings : LockedFolderStrings {
    override val lockedFolder = "Gesperrter Ordner"
    override val subtitle = "Private, verschlüsselte Fotos und Videos"
    override val unlock = "Entsperren"
    override val lock = "Sperren"
    override val promptTitle = "Gesperrten Ordner entsperren"
    override val promptSubtitle = "Mit Fingerabdruck oder Displaysperre"
    override val needsScreenLock = "Richte in den Android-Einstellungen eine Displaysperre (PIN, Muster oder Passwort) ein, um den gesperrten Ordner zu nutzen."
    override val warningTitle = "Bevor du den gesperrten Ordner nutzt"
    override val warningMessage = "Fotos und Videos, die du hierher verschiebst, werden verschlüsselt und nur in dieser App auf diesem Telefon aufbewahrt. " +
        "Sie werden nicht gesichert.\n\nWenn du Prism Gallery deinstallierst oder ihren Speicher löschst, ist alles im gesperrten Ordner für immer weg.\n\n" +
        "Screenshots sind gesperrt, solange er offen ist."
    override val understood = "Verstanden"
    override val emptyTitle = "Noch nichts gesperrt"
    override val emptyMessage = "Tippe auf Hinzufügen, um Fotos und Videos zu wählen, oder nutze „In gesperrten Ordner“ im Menü eines Fotos oder Albums."
    override val moveIn = "In gesperrten Ordner"
    override val moving = "Wird in den gesperrten Ordner verschoben …"
    override fun moved(count: Int) = if (count == 1) "1 Element in den gesperrten Ordner verschoben" else "$count Elemente in den gesperrten Ordner verschoben"
    override val nothingMoved = "Nichts wurde verschoben"
    override val moveBack = "Entsperren & zurück"
    override val movedBack = "Zurück in die Galerie verschoben"
    override val delete = "Löschen"
    override val deleteTitle = "Endgültig löschen?"
    override val deleteMessage = "Dieses Element wird aus dem gesperrten Ordner entfernt und lässt sich nicht zurückholen."
    override val opening = "Wird geöffnet …"
    override fun failed(reason: String?) = "Gesperrter Ordner: etwas ist schiefgegangen" + (reason?.let { " ($it)" } ?: "")
    override fun items(count: Int) = if (count == 1) "1 Element" else "$count Elemente"
    override val moveAlbumIn = "Album in gesperrten Ordner"
    override val add = "Hinzufügen"
    override val pickTitle = "Zum gesperrten Ordner hinzufügen"
    override fun moveCount(count: Int) = if (count == 1) "1 Element verschieben" else "$count Elemente verschieben"
    override val emptyAlbum = "Dieses Album enthält keine Fotos oder Videos"
    override fun moveBackCount(count: Int) = "$count zurück"
    override fun deleteCount(count: Int) = "$count löschen"
    override fun deleteManyMessage(count: Int) =
        if (count == 1) "Das ausgewählte Element wird aus dem gesperrten Ordner entfernt und lässt sich nicht zurückholen."
        else "Die $count ausgewählten Elemente werden aus dem gesperrten Ordner entfernt und lassen sich nicht zurückholen."
    override val movingBack = "Wird zurück in die Galerie verschoben …"
    override fun movedBackCount(count: Int) = if (count == 1) "1 Element zurück in die Galerie verschoben" else "$count Elemente zurück in die Galerie verschoben"
    override val holdToSelect = "Ein Element halten oder „Auswählen“ tippen, um mehrere zu wählen."
}
