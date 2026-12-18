package com.example.amoledgallery.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import coil3.asImage
import com.example.amoledgallery.PerformanceProfile
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.components.BottomNavigationBar
import com.example.amoledgallery.ui.design.LocalGraphicsQuality
import com.example.amoledgallery.ui.design.screenBackground
import com.example.amoledgallery.ui.i18n.AppLanguage
import com.example.amoledgallery.ui.i18n.LanguageState
import com.example.amoledgallery.ui.theme.AppTheme
import com.example.amoledgallery.ui.theme.DesignLanguage
import com.example.amoledgallery.ui.theme.LocalAppTheme
import com.example.amoledgallery.ui.theme.ThemeState
import com.example.amoledgallery.ui.theme.glassmorphismPresets
import com.example.amoledgallery.ui.theme.presetsFor
import com.example.amoledgallery.ui.theme.shapeTokensFor
import com.example.amoledgallery.ui.viewmodel.GalleryTab
import org.junit.Rule
import org.junit.Test

/**
 * Screenshots of the main screens in the Glassmorphism style (and the other styles for comparison), with coloured
 * stand-in photos. Record with `./gradlew recordPaparazziDebug`; the images land in app/src/test/snapshots.
 *
 * Each photo-grid shot is its own class: the build runs every test class in a fresh JVM (forkEvery = 1), and
 * only the first Coil-loaded grid in a JVM gets its photos drawn under layoutlib.
 */
abstract class GlassScreenshotBase {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.1)

    private val now = 1_765_000_000L
    private val items = List(36) { i ->
        MediaItem(
            id = i + 1L,
            uri = Uri.parse("test://photo/${i + 1}"),
            isVideo = i % 7 == 3,
            durationMs = if (i % 7 == 3) 42_000L else 0L,
            dateAdded = now - i * 40_000L,
            dateTaken = now - i * 40_000L
        )
    }

    /** A soft two-colour gradient per photo, so the grid reads like a photo library. */
    private fun photo(seed: Int): Bitmap {
        val hues = intArrayOf(0xFF6F8FD8.toInt(), 0xFFE7A15A.toInt(), 0xFF5DB38C.toInt(), 0xFFC76B9A.toInt(), 0xFF8C7BD6.toInt(), 0xFF4FB3C9.toInt(), 0xFFD9C46A.toInt())
        val a = hues[seed % hues.size]
        val b = hues[(seed * 3 + 2) % hues.size]
        val w = 96
        val px = IntArray(w * w) { p ->
            val t = ((p % w) + (p / w)) / (2f * w)
            fun ch(shift: Int) = ((((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t)).toInt()
            (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        return Bitmap.createBitmap(px, w, w, Bitmap.Config.ARGB_8888)
    }

    /** Every image request is answered at once with a coloured stand-in photo, keyed by the media id. */
    @OptIn(coil3.annotation.DelicateCoilApi::class)
    private fun installImageLoader() {
        val loader = coil3.ImageLoader.Builder(paparazzi.context)
            .coroutineContext(kotlinx.coroutines.Dispatchers.Unconfined)
            .components {
                add(object : coil3.intercept.Interceptor {
                    override suspend fun intercept(chain: coil3.intercept.Interceptor.Chain): coil3.request.ImageResult {
                        val seed = when (val data = chain.request.data) {
                            is com.example.amoledgallery.data.MediaThumbnail -> data.id.toInt().takeIf { it != 0 } ?: data.uri.lastPathSegment?.toIntOrNull() ?: 0
                            is Uri -> data.lastPathSegment?.toIntOrNull() ?: 0
                            else -> 0
                        }
                        return coil3.request.SuccessResult(photo(seed).asImage(), chain.request, coil3.decode.DataSource.MEMORY)
                    }
                })
            }
            .build()
        coil3.SingletonImageLoader.setUnsafe(loader)
    }

    /** The grid asks ThumbnailManager for its tile size; give it a cache folder layoutlib doesn't have. */
    private fun installThumbnailManager() {
        val cache = java.io.File(System.getProperty("java.io.tmpdir"), "glass-shot-cache").apply { mkdirs() }
        val context = object : android.content.ContextWrapper(paparazzi.context) {
            override fun getCacheDir() = cache
            override fun getApplicationContext() = this
        }
        val type = com.example.amoledgallery.data.ThumbnailManager::class.java
        val manager = type.getDeclaredConstructor(android.content.Context::class.java).apply { isAccessible = true }.newInstance(context)
        val holder = type.declaredFields.firstOrNull { it.name == "instance" }?.let { type to it }
            ?: type.declaredClasses.first { it.simpleName == "Companion" }.let { companion -> companion to companion.getDeclaredField("instance") }
        holder.second.apply { isAccessible = true }.set(null, manager)
    }

    @Suppress("UNCHECKED_CAST")
    private fun setState(name: String, value: Any) {
        val field = ThemeState::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }
        (field.get(ThemeState) as androidx.compose.runtime.MutableState<Any>).value = value
    }

    @Suppress("UNCHECKED_CAST")
    private fun setLanguage(language: AppLanguage) {
        val field = LanguageState::class.java.getDeclaredField("language\$delegate").apply { isAccessible = true }
        (field.get(LanguageState) as androidx.compose.runtime.MutableState<AppLanguage>).value = language
    }

    protected fun theme(language: DesignLanguage, glass: Boolean, light: Boolean, accent: Int = 0): AppTheme {
        ThemeState.glassmorphism = glass
        val palette = if (glass) {
            glassmorphismPresets.filter { it.isLightPreset() == light }[accent]
        } else {
            presetsFor(language).first()
        }
        // The Appearance page reads the chosen style straight from ThemeState.
        setState("designLanguage", language)
        setState("palette", palette)
        return AppTheme(language, palette, shapeTokensFor(language, glass), glass)
    }

    private fun com.example.amoledgallery.ui.theme.AppColorPalette.isLightPreset() = id.contains("light")

    protected fun shoot(name: String, theme: AppTheme, quality: PerformanceProfile = PerformanceProfile.HIGH, content: @Composable () -> Unit) {
        setLanguage(AppLanguage.ENGLISH)
        // The app sets this in onCreate; layoutlib has no Application, so set the static field directly.
        com.example.amoledgallery.AmoledGalleryApp::class.java.getDeclaredField("performanceProfile")
            .apply { isAccessible = true }.set(null, quality)
        installThumbnailManager()
        installImageLoader()
        // A real view snapshotted a moment later, so Coil's preview images (loaded in a coroutine once the tiles
        // are laid out) are drawn.
        val view = androidx.compose.ui.platform.ComposeView(paparazzi.context)
        view.setContent {
            CompositionLocalProvider(
                LocalAppTheme provides theme,
                LocalGraphicsQuality provides quality,
                // Not inspection mode: Coil would then draw each tile's placeholder instead of the photo.
                LocalInspectionMode provides false
            ) {
                val scheme = if (theme.palette.id.contains("light")) lightColorScheme(primary = theme.palette.accent) else darkColorScheme(primary = theme.palette.accent)
                MaterialTheme(colorScheme = scheme) {
                    Box(modifier = Modifier.fillMaxSize().screenBackground()) { content() }
                }
            }
        }
        paparazzi.snapshot(view, name = name, offsetMillis = 1_000L)
    }

    @Composable
    protected fun PicturesWithBar() {
        Box(modifier = Modifier.fillMaxSize()) {
            GalleryScreen(items = items, isLoading = false, columnCount = 3, onZoomIn = {}, onZoomOut = {}, onItemClick = { _, _ -> }, onFilterSelected = {}, isFavorite = { it % 5 == 0L })
            BottomNavigationBar(currentTab = GalleryTab.BILDER, onTabSelected = {}, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    private val albumNames = listOf("Camera", "Screenshots", "WhatsApp Images", "Downloads", "Instagram", "Travel 2025", "Pixel Studio", "Edited")

    @Composable
    protected fun AlbumsWithBar() {
        val albums = albumNames.mapIndexed { i, name ->
            com.example.amoledgallery.model.AlbumItem(bucketId = "b$i", name = name, count = 240 - i * 27, coverUri = Uri.parse("test://cover/${i * 4 + 2}"))
        }
        Box(modifier = Modifier.fillMaxSize()) {
            AlbumsScreen(albums = albums, rootAlbums = albums, isSdCardAvailable = false, onAlbumClick = {}, onCreateAlbum = { _, _ -> }, allMedia = items)
            BottomNavigationBar(currentTab = GalleryTab.ALBEN, onTabSelected = {}, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    @Composable
    protected fun Viewer(index: Int) {
        MediaDetailScreen(mediaList = items, initialIndex = index, onBack = {}, onTrashItem = {}, onRenameItem = { _, _ -> }, isFavorite = { it % 5 == 0L })
    }

    @Composable
    protected fun MenuWithBar() {
        Box(modifier = Modifier.fillMaxSize()) {
            MenuScreen(
                favoriteCount = 12, trashedCount = 3,
                internalFreeBytes = 61_000_000_000L, internalTotalBytes = 128_000_000_000L,
                sdCardFreeBytes = null, sdCardTotalBytes = null,
                appVersionName = "1.1-plus.4",
                onOpenFavorites = {}, onOpenTrash = {}
            )
            BottomNavigationBar(currentTab = GalleryTab.MENU, onTabSelected = {}, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }


    @Composable
    protected fun SettingsPage(section: SettingsSection) {
        IosSettingsPage(
            section = section, onBack = {},
            internalFreeBytes = 61_000_000_000L, internalTotalBytes = 128_000_000_000L,
            sdCardFreeBytes = null, sdCardTotalBytes = null, appVersionName = "1.1-plus.4", trashedCount = 3,
            graphicsQuality = PerformanceProfile.HIGH, onSetGraphicsQuality = {},
            loadStorageStats = { null }, onEmptyTrash = {}, onOpenLibrary = {}
        )
    }
}

class GlassPicturesShot : GlassScreenshotBase() {
    @Test fun glassPictures() = shoot("glass_pictures", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false)) { PicturesWithBar() }
}

class GlassPicturesLightShot : GlassScreenshotBase() {
    @Test fun glassPicturesLight() = shoot("glass_pictures_light", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = true, accent = 1)) { PicturesWithBar() }
}

class GlassPicturesLowQualityShot : GlassScreenshotBase() {
    @Test fun glassPicturesLowQuality() = shoot("glass_pictures_low", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false, accent = 2), PerformanceProfile.LOW) { PicturesWithBar() }
}

class IosPicturesShot : GlassScreenshotBase() {
    @Test fun iosPictures() = shoot("ios_pictures", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = false, light = false)) { PicturesWithBar() }
}

class OneUiPicturesShot : GlassScreenshotBase() {
    @Test fun oneUiPictures() = shoot("oneui_pictures", theme(DesignLanguage.SAMSUNG_ONEUI, glass = false, light = false)) { PicturesWithBar() }
}

class GooglePicturesShot : GlassScreenshotBase() {
    @Test fun googlePictures() = shoot("google_pictures", theme(DesignLanguage.GOOGLE_EXPRESSIVE, glass = false, light = false)) { PicturesWithBar() }
}

class HyperOsPicturesShot : GlassScreenshotBase() {
    @Test fun hyperOsPictures() = shoot("hyperos_pictures", theme(DesignLanguage.XIAOMI_HYPEROS, glass = false, light = false)) { PicturesWithBar() }
}

class GlassAlbumsShot : GlassScreenshotBase() {
    @Test fun glassAlbums() = shoot("glass_albums", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false)) { AlbumsWithBar() }
}

class IosAlbumsShot : GlassScreenshotBase() {
    @Test fun iosAlbums() = shoot("ios_albums", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = false, light = false)) { AlbumsWithBar() }
}

class GlassViewerShot : GlassScreenshotBase() {
    @Test fun glassViewer() = shoot("glass_viewer", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false)) { Viewer(4) }
}

class GlassViewerLightShot : GlassScreenshotBase() {
    @Test fun glassViewerLight() = shoot("glass_viewer_light", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = true, accent = 1)) { Viewer(5) }
}

class IosViewerShot : GlassScreenshotBase() {
    @Test fun iosViewer() = shoot("ios_viewer", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = false, light = false)) { Viewer(4) }
}

class GlassPagesShot : GlassScreenshotBase() {
    @Test fun glassMenu() = shoot("glass_menu", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false, accent = 1)) { MenuWithBar() }
    @Test fun glassMenuLight() = shoot("glass_menu_light", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = true, accent = 3)) { MenuWithBar() }
    @Test fun glassSettings() = shoot("glass_settings", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false, accent = 1)) { SettingsPage(SettingsSection.SETTINGS) }
    @Test fun glassAppearance() = shoot("glass_appearance", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false, accent = 2)) { SettingsPage(SettingsSection.DESIGN) }
    @Test fun iosSettings() = shoot("ios_settings", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = false, light = false)) { SettingsPage(SettingsSection.SETTINGS) }
}

/** The Glassmorphism launcher icon as launchers mask it (circle, squircle) and as a themed (monochrome) icon. */
class GlassIconShot {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6)

    @Test fun glassIcon() {
        paparazzi.snapshot(name = "glass_icon") {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF3A3F4A)),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(androidx.compose.foundation.shape.CircleShape, androidx.compose.foundation.shape.RoundedCornerShape(30)).forEach { shape ->
                    Box(modifier = Modifier.size(150.dp).clip(shape)) {
                        androidx.compose.foundation.Image(painterResource(com.example.amoledgallery.R.drawable.ic_launcher_bg_glass), null, modifier = Modifier.requiredSize(225.dp))
                        androidx.compose.foundation.Image(painterResource(com.example.amoledgallery.R.drawable.ic_launcher_fg_glass), null, modifier = Modifier.requiredSize(225.dp))
                    }
                }
                Box(modifier = Modifier.size(150.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color(0xFFD7E3FF))) {
                    androidx.compose.foundation.Image(
                        painterResource(com.example.amoledgallery.R.drawable.ic_launcher_mono_glass), null,
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(androidx.compose.ui.graphics.Color(0xFF1B2D50)),
                        modifier = Modifier.requiredSize(225.dp)
                    )
                }
            }
        }
    }
}
