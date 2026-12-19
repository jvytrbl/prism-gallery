package com.example.amoledgallery.ui.screens

import android.net.Uri
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.theme.DesignLanguage
import org.junit.Test

/** The locked folder's "Add" picker with a few photos ticked. */
class LockedPickerGlassShot : GlassScreenshotBase() {
    private val media = List(24) { i -> MediaItem(id = i + 1L, uri = Uri.parse("test://photo/${i + 1}"), isVideo = i % 7 == 3, durationMs = 42_000, dateAdded = 1_765_000_000L - i * 4000) }

    @Test fun glassPicker() = shoot("locked_glass_picker", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false)) {
        LockedFolderScreen(
            unlocked = true, entries = emptyList(), moving = null,
            onBack = {}, onUnlocked = {}, onLock = {}, loadThumbnail = { null }, openFile = { null },
            onMoveBack = {}, onDelete = {}, preview = true,
            pickable = media, onAdd = {}, initiallyPicking = true,
        )
    }
}
