package com.example.amoledgallery.ui.editor.color

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.example.amoledgallery.PerformanceProfile
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.design.LocalGraphicsQuality
import com.example.amoledgallery.ui.editor.EditorToolbar
import com.example.amoledgallery.ui.i18n.AppLanguage
import com.example.amoledgallery.ui.i18n.LanguageState
import com.example.amoledgallery.ui.theme.AppTheme
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.presetsFor
import com.example.amoledgallery.ui.theme.shapeTokensFor
import org.junit.Rule
import org.junit.Test

/**
 * Screenshots of the editor's bottom area (Crop / Filters / Adjust / Enhance) in all five design styles, to look for
 * layout problems. Record with `./gradlew recordPaparazziDebug`; the images land in app/src/test/snapshots.
 */
class EditorScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.1)

    private val photo: Bitmap by lazy {
        val w = 400; val h = 300
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val sky = y < h * 0.62
            val r = if (sky) 90 + y / 3 else 60 + x / 6
            val g = if (sky) 150 + y / 4 else 95
            val b = if (sky) 230 - y / 5 else 40
            (0xff shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
        }
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Eight frames of a "video" for the trim strip: the photo, shifted along. */
    private val filmstrip: List<Bitmap> by lazy {
        List(8) { f -> Bitmap.createBitmap(photo, f * 20, 0, 200, 150) }
    }

    /** LanguageState.apply() persists to SharedPreferences, which layoutlib can't; set the state directly. */
    @Suppress("UNCHECKED_CAST")
    private fun setLanguage(language: AppLanguage) {
        val field = LanguageState::class.java.getDeclaredField("language\$delegate").apply { isAccessible = true }
        (field.get(LanguageState) as androidx.compose.runtime.MutableState<AppLanguage>).value = language
    }

    private val item = MediaItem(id = 1, uri = android.net.Uri.EMPTY, isVideo = true, dateAdded = 0)

    private fun shoot(language: DesignLanguage, tab: EditorTab, german: Boolean = false, glass: Boolean = false) {
        val state = ColorEditState().apply {
            this.tab = tab
            adjust = ColorGrade(exposure = 0.25f, contrast = -0.4f, vignette = 0.3f)
            selected = ColorGrade.Adjustment.CONTRAST
            enhance = Enhance(sharpen = 0.35f, deband = 1f)
            autoOn = true
            autoGrade = ColorGrade(contrast = 0.1f)
            hdrVideo = true
            preset = ColorGrade.Preset.VINTAGE
            intensity = 0.6f
        }
        setLanguage(if (german) AppLanguage.GERMAN else AppLanguage.ENGLISH)
        com.example.amoledgallery.ui.theme.ThemeState.glassmorphism = glass
        val theme = AppTheme(language, presetsFor(language).first(), shapeTokensFor(language, glass), glass)
        val name = if (glass) "glassmorphism" else language.name.lowercase()
        paparazzi.snapshot(name = "${name}_${tab.name.lowercase()}${if (german) "_de" else ""}") {
            CompositionLocalProvider(LocalAppTheme provides theme, LocalGraphicsQuality provides PerformanceProfile.HIGH, LocalInspectionMode provides true) {
                MaterialTheme(colorScheme = darkColorScheme(primary = theme.palette.accent)) {
                    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                        Row(modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(language.displayName, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            Image(photo.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        }
                        // The Trim tab only exists for videos that offer it; the other shots keep the four tabs.
                        val trimTools: (@androidx.compose.runtime.Composable () -> Unit)? = if (tab == EditorTab.TRIM) {
                            {
                                com.example.amoledgallery.ui.editor.video.TrimPanel(
                                    trim = com.example.amoledgallery.ui.editor.video.VideoTrim(3_200, 15_900, 24_000, mute = true),
                                    filmstrip = filmstrip, enabled = true, onTrimChange = {}, onScrub = {}, onSaveGif = {}
                                )
                            }
                        } else null
                        EditorBottomArea(state, item, photo, photo, enabled = true, trimTools = trimTools) {
                            EditorToolbar(enabled = true, onRotate = {}, onMirrorHorizontally = {}, onMirrorVertically = {}, onReset = {})
                        }
                    }
                }
            }
        }
    }

    @Test fun oneUiFilters() = shoot(DesignLanguage.SAMSUNG_ONEUI, EditorTab.FILTERS)
    @Test fun iosFilters() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.FILTERS)
    @Test fun hyperOsFilters() = shoot(DesignLanguage.XIAOMI_HYPEROS, EditorTab.FILTERS)
    @Test fun googleFilters() = shoot(DesignLanguage.GOOGLE_EXPRESSIVE, EditorTab.FILTERS)
    @Test fun oneUiFiltersGerman() = shoot(DesignLanguage.SAMSUNG_ONEUI, EditorTab.FILTERS, german = true)

    @Test fun glassFilters() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.FILTERS, glass = true)
    @Test fun glassAdjust() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.ADJUST, glass = true)

    @Test fun glassTrim() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.TRIM, glass = true)
    @Test fun oneUiTrim() = shoot(DesignLanguage.SAMSUNG_ONEUI, EditorTab.TRIM)
    @Test fun googleTrim() = shoot(DesignLanguage.GOOGLE_EXPRESSIVE, EditorTab.TRIM)
    @Test fun hyperOsTrimGerman() = shoot(DesignLanguage.XIAOMI_HYPEROS, EditorTab.TRIM, german = true)

    @Test fun oneUiCrop() = shoot(DesignLanguage.SAMSUNG_ONEUI, EditorTab.CROP)
    @Test fun oneUiAdjust() = shoot(DesignLanguage.SAMSUNG_ONEUI, EditorTab.ADJUST)
    @Test fun oneUiEnhance() = shoot(DesignLanguage.SAMSUNG_ONEUI, EditorTab.ENHANCE)
    @Test fun oneUiEnhanceGerman() = shoot(DesignLanguage.SAMSUNG_ONEUI, EditorTab.ENHANCE, german = true)

    @Test fun iosCrop() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.CROP)
    @Test fun iosAdjust() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.ADJUST)
    @Test fun iosEnhance() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.ENHANCE)
    @Test fun iosAdjustGerman() = shoot(DesignLanguage.IOS_LIQUID_GLASS, EditorTab.ADJUST, german = true)

    @Test fun hyperOsCrop() = shoot(DesignLanguage.XIAOMI_HYPEROS, EditorTab.CROP)
    @Test fun hyperOsAdjust() = shoot(DesignLanguage.XIAOMI_HYPEROS, EditorTab.ADJUST)
    @Test fun hyperOsEnhance() = shoot(DesignLanguage.XIAOMI_HYPEROS, EditorTab.ENHANCE)
    @Test fun hyperOsEnhanceGerman() = shoot(DesignLanguage.XIAOMI_HYPEROS, EditorTab.ENHANCE, german = true)

    @Test fun googleCrop() = shoot(DesignLanguage.GOOGLE_EXPRESSIVE, EditorTab.CROP)
    @Test fun googleAdjust() = shoot(DesignLanguage.GOOGLE_EXPRESSIVE, EditorTab.ADJUST)
    @Test fun googleEnhance() = shoot(DesignLanguage.GOOGLE_EXPRESSIVE, EditorTab.ENHANCE)
    @Test fun googleAdjustGerman() = shoot(DesignLanguage.GOOGLE_EXPRESSIVE, EditorTab.ADJUST, german = true)
}
