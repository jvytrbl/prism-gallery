package com.example.amoledgallery.ui.collage

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.example.amoledgallery.PerformanceProfile
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.design.LocalGraphicsQuality
import com.example.amoledgallery.ui.editor.StraightenDial
import com.example.amoledgallery.ui.theme.AppTheme
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.glassmorphismPresets
import com.example.amoledgallery.ui.theme.presetsFor
import com.example.amoledgallery.ui.theme.shapeTokensFor
import org.junit.Rule
import org.junit.Test

/** The collage maker with stand-in photos, and the straighten dial. */
class CollageScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.1)

    private fun photo(seed: Int, w: Int, h: Int): Bitmap {
        val hues = intArrayOf(0xFF6F8FD8.toInt(), 0xFFE7A15A.toInt(), 0xFF5DB38C.toInt(), 0xFFC76B9A.toInt(), 0xFF8C7BD6.toInt(), 0xFF4FB3C9.toInt())
        val a = hues[seed % hues.size]; val b = hues[(seed * 3 + 2) % hues.size]
        val px = IntArray(w * h) { p ->
            val x = p % w; val y = p / w
            val t = (x + y) / (w + h).toFloat()
            // A sun disc, so cropping and panning are visible.
            val sun = (x - w * 0.62f) * (x - w * 0.62f) + (y - h * 0.38f) * (y - h * 0.38f) < (minOf(w, h) * 0.16f) * (minOf(w, h) * 0.16f)
            if (sun) 0xFFFFF4D6.toInt() else {
                fun ch(shift: Int) = ((((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t)).toInt()
                (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun shoot(name: String, language: DesignLanguage, glass: Boolean, count: Int) {
        val theme = AppTheme(language, if (glass) glassmorphismPresets.first() else presetsFor(language).first(), shapeTokensFor(language, glass), glass)
        val items = List(count) { MediaItem(id = it + 1L, uri = Uri.parse("test://p/$it"), isVideo = false, dateAdded = 0) }
        val photos = List(count) { photo(it, if (it % 2 == 0) 320 else 240, if (it % 2 == 0) 240 else 320) }
        paparazzi.snapshot(name = name) {
            CompositionLocalProvider(LocalAppTheme provides theme, LocalGraphicsQuality provides PerformanceProfile.HIGH, LocalInspectionMode provides true) {
                MaterialTheme(colorScheme = darkColorScheme(primary = theme.palette.accent)) {
                    CollageScreen(items = items, onClose = {}, previewPhotos = photos)
                }
            }
        }
    }

    @Test fun glassCollageFour() = shoot("collage_glass_4", DesignLanguage.IOS_LIQUID_GLASS, glass = true, count = 4)
    @Test fun oneUiCollageThree() = shoot("collage_oneui_3", DesignLanguage.SAMSUNG_ONEUI, glass = false, count = 3)

    @Test fun straightenDial() {
        val theme = AppTheme(DesignLanguage.SAMSUNG_ONEUI, presetsFor(DesignLanguage.SAMSUNG_ONEUI).first(), shapeTokensFor(DesignLanguage.SAMSUNG_ONEUI, false), false)
        paparazzi.snapshot(name = "straighten_dial") {
            CompositionLocalProvider(LocalAppTheme provides theme, LocalInspectionMode provides true) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    Column {
                        StraightenDial(degrees = 0f, enabled = true, onChange = {}, onActiveChange = {}, modifier = Modifier.padding(16.dp))
                        StraightenDial(degrees = 12.5f, enabled = true, onChange = {}, onActiveChange = {}, modifier = Modifier.padding(16.dp))
                        StraightenDial(degrees = -44f, enabled = true, onChange = {}, onActiveChange = {}, modifier = Modifier.padding(16.dp))
                    }
                }
            }
        }
    }
}
