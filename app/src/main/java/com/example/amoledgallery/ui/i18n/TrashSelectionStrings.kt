package com.example.amoledgallery.ui.i18n

/**
 * Texts for picking several items in Recently deleted. Kept apart from [AppStrings] so that updates of the main
 * strings file from upstream merge without conflicts; switches language together with [strings].
 */
interface TrashSelectionStrings {
    val holdToSelect: String
    fun restoreCount(count: Int): String
    fun deleteCount(count: Int): String
    val deleteSelectedTitle: String
    fun deleteSelectedMessage(count: Int): String
}

val trashSelectionStrings: TrashSelectionStrings
    get() = if (LanguageState.language == AppLanguage.ENGLISH) EnglishTrashSelectionStrings else GermanTrashSelectionStrings

object EnglishTrashSelectionStrings : TrashSelectionStrings {
    override val holdToSelect = "Hold an item, or tap Select, to pick several."
    override fun restoreCount(count: Int) = "Restore $count"
    override fun deleteCount(count: Int) = "Delete $count"
    override val deleteSelectedTitle = "Delete permanently?"
    override fun deleteSelectedMessage(count: Int) =
        if (count == 1) "The selected item will be deleted permanently." else "The $count selected items will be deleted permanently."
}

object GermanTrashSelectionStrings : TrashSelectionStrings {
    override val holdToSelect = "Ein Element halten oder „Auswählen“ tippen, um mehrere zu wählen."
    override fun restoreCount(count: Int) = "$count wiederherstellen"
    override fun deleteCount(count: Int) = "$count löschen"
    override val deleteSelectedTitle = "Endgültig löschen?"
    override fun deleteSelectedMessage(count: Int) =
        if (count == 1) "Das ausgewählte Element wird endgültig gelöscht." else "Die $count ausgewählten Elemente werden endgültig gelöscht."
}
