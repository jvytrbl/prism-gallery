package com.example.amoledgallery.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.example.amoledgallery.PerformanceProfile
import com.example.amoledgallery.data.vault.LockedEntry
import com.example.amoledgallery.ui.design.LocalGraphicsQuality
import com.example.amoledgallery.ui.design.screenBackground
import com.example.amoledgallery.ui.theme.AppTheme
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.ThemeState
import com.example.amoledgallery.ui.theme.glassmorphismPresets
import com.example.amoledgallery.ui.theme.presetsFor
import com.example.amoledgallery.ui.theme.shapeTokensFor
import org.junit.Rule
import org.junit.Test

/** The locked folder, locked and unlocked, with stand-in thumbnails. */
class LockedFolderScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.1)

    private val entries = List(8) { i ->
        LockedEntry("e$i", "IMG_$i.jpg", if (i == 2) "video/mp4" else "image/jpeg", 2_000_000, 1_765_000_000_000L - i * 86_400_000L, "DCIM/Camera/", isVideo = i == 2, durationMs = 83_000)
    }

    private fun thumb(seed: Int): Bitmap {
        val hues = intArrayOf(0xFF6F8FD8.toInt(), 0xFFE7A15A.toInt(), 0xFF5DB38C.toInt(), 0xFFC76B9A.toInt(), 0xFF8C7BD6.toInt())
        val a = hues[seed % hues.size]; val b = hues[(seed + 2) % hues.size]
        val w = 96
        val px = IntArray(w * w) { p ->
            val t = ((p % w) + (p / w)) / (2f * w)
            fun ch(shift: Int) = ((((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t)).toInt()
            (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        return Bitmap.createBitmap(px, w, w, Bitmap.Config.ARGB_8888)
    }

    private fun shoot(name: String, language: DesignLanguage, glass: Boolean, unlocked: Boolean, selection: Set<String>? = null) {
        ThemeState.glassmorphism = glass
        val theme = AppTheme(language, if (glass) glassmorphismPresets.first() else presetsFor(language).first(), shapeTokensFor(language, glass), glass)
        paparazzi.snapshot(name = name) {
            CompositionLocalProvider(LocalAppTheme provides theme, LocalGraphicsQuality provides PerformanceProfile.HIGH, LocalInspectionMode provides true) {
                MaterialTheme(colorScheme = darkColorScheme(primary = theme.palette.accent)) {
                    Box(modifier = Modifier.fillMaxSize().screenBackground()) {
                        LockedFolderScreen(
                            unlocked = unlocked, entries = if (unlocked) entries else emptyList(), moving = null,
                            onBack = {}, onUnlocked = {}, onLock = {},
                            loadThumbnail = { thumb(it.id.drop(1).toInt()) }, openFile = { null },
                            onMoveBack = {}, onDelete = {}, preview = true,
                            initialSelection = selection,
                        )
                    }
                }
            }
        }
    }

    @Test fun glassLocked() = shoot("locked_glass_locked", DesignLanguage.IOS_LIQUID_GLASS, glass = true, unlocked = false)
    @Test fun glassUnlocked() = shoot("locked_glass_unlocked", DesignLanguage.IOS_LIQUID_GLASS, glass = true, unlocked = true)
    @Test fun glassSelecting() = shoot("locked_glass_selecting", DesignLanguage.IOS_LIQUID_GLASS, glass = true, unlocked = true, selection = setOf("e1", "e2", "e5"))
    @Test fun oneUiUnlocked() = shoot("locked_oneui_unlocked", DesignLanguage.SAMSUNG_ONEUI, glass = false, unlocked = true)
}
