package com.example.amoledgallery.ui.screens

import android.net.Uri
import androidx.compose.runtime.Composable
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.theme.DesignLanguage
import org.junit.Test

/** Recently deleted while picking several items, in two styles. One Coil grid per class. */
abstract class TrashSelectionScreenshotBase : GlassScreenshotBase() {
    private val trashed = List(14) { i ->
        MediaItem(id = 100L + i, uri = Uri.parse("test://photo/${i + 3}"), isVideo = i == 4, dateAdded = 1_765_000_000L - i * 9_000, isTrashed = true)
    }

    @Composable
    protected fun TrashPicking() {
        TrashScreen(
            trashedItems = trashed, onBack = {}, onItemClick = { _, _ -> }, onRestoreAll = {}, onEmptyTrash = {},
            initialSelection = setOf(101L, 102L, 105L),
        )
    }
}

class TrashSelectionGlassShot : TrashSelectionScreenshotBase() {
    @Test fun glassTrashSelecting() = shoot("trash_glass_selecting", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false)) { TrashPicking() }
}

class TrashSelectionOneUiShot : TrashSelectionScreenshotBase() {
    @Test fun oneUiTrashSelecting() = shoot("trash_oneui_selecting", theme(DesignLanguage.SAMSUNG_ONEUI, glass = false, light = false)) { TrashPicking() }
}
