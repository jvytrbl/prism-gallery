package com.example.amoledgallery.ui.screens

import android.net.Uri
import androidx.compose.runtime.Composable
import com.example.amoledgallery.data.cleanup.CleanupCategory
import com.example.amoledgallery.data.cleanup.CleanupGroup
import com.example.amoledgallery.data.cleanup.CleanupProgress
import com.example.amoledgallery.data.cleanup.CleanupSection
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.theme.DesignLanguage
import org.junit.Test

/** The clean-up screen: overview, a grouped section and a flat one, in several styles. One Coil grid per class. */
abstract class CleanupScreenshotBase : GlassScreenshotBase() {

    private fun item(id: Long, size: Long, video: Boolean = false, path: String = "DCIM/Camera/") = MediaItem(
        id = id, uri = Uri.parse("test://photo/$id"), isVideo = video, dateAdded = 1_765_000_000L - id * 600,
        relativePath = path, size = size, durationMs = if (video) 95_000L else 0L,
    )

    protected val sections = listOf(
        CleanupSection(
            CleanupCategory.EXACT_COPIES,
            groups = listOf(CleanupGroup(listOf(item(1, 4_200_000), item(2, 4_200_000))), CleanupGroup(listOf(item(3, 2_900_000), item(4, 2_900_000), item(5, 2_900_000)))),
        ),
        CleanupSection(
            CleanupCategory.SIMILAR,
            groups = listOf(
                CleanupGroup(listOf(item(6, 3_100_000), item(7, 3_000_000), item(8, 3_050_000), item(9, 2_980_000))),
                CleanupGroup(listOf(item(10, 2_400_000), item(11, 2_500_000))),
            ),
        ),
        CleanupSection(CleanupCategory.BLURRY, items = (12L..17L).map { item(it, 1_800_000) }),
        CleanupSection(CleanupCategory.OLD_SCREENSHOTS, items = (18L..20L).map { item(it, 600_000, path = "Pictures/Screenshots/") }),
        CleanupSection(CleanupCategory.BIG_VIDEOS, items = listOf(item(21, 812_000_000, video = true), item(22, 240_000_000, video = true))),
    )

    protected val selection = sections.associate { it.category to it.suggestedSelection() } +
        (CleanupCategory.BLURRY to setOf(12L, 14L, 15L))

    @Composable
    protected fun Cleanup(open: CleanupCategory? = null, progress: CleanupProgress? = null) {
        CleanupScreen(
            sections = if (progress != null) emptyList() else sections,
            selection = selection,
            progress = progress,
            scanned = progress == null,
            onBack = {}, onToggle = { _, _ -> }, onSetSelection = { _, _ -> }, onRescan = {}, onTrash = {},
            initialSection = open,
        )
    }
}

class CleanupGlassOverviewShot : CleanupScreenshotBase() {
    @Test fun glassOverview() = shoot("cleanup_glass_overview", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false)) { Cleanup() }
}

class CleanupGlassScanningShot : CleanupScreenshotBase() {
    @Test fun glassScanning() = shoot("cleanup_glass_scanning", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = false)) {
        Cleanup(progress = CleanupProgress(CleanupProgress.Phase.LOOKING_AT_PHOTOS, 1_240, 3_918))
    }
}

class CleanupOneUiOverviewShot : CleanupScreenshotBase() {
    @Test fun oneUiOverview() = shoot("cleanup_oneui_overview", theme(DesignLanguage.SAMSUNG_ONEUI, glass = false, light = false)) { Cleanup() }
}

class CleanupGlassSimilarShot : CleanupScreenshotBase() {
    @Test fun glassSimilar() = shoot("cleanup_glass_similar", theme(DesignLanguage.IOS_LIQUID_GLASS, glass = true, light = true, accent = 1)) { Cleanup(CleanupCategory.SIMILAR) }
}

class CleanupGoogleBlurryShot : CleanupScreenshotBase() {
    @Test fun googleBlurry() = shoot("cleanup_google_blurry", theme(DesignLanguage.GOOGLE_EXPRESSIVE, glass = false, light = false)) { Cleanup(CleanupCategory.BLURRY) }
}

class CleanupHyperOsVideosShot : CleanupScreenshotBase() {
    @Test fun hyperOsVideos() = shoot("cleanup_hyperos_videos", theme(DesignLanguage.XIAOMI_HYPEROS, glass = false, light = false)) { Cleanup(CleanupCategory.BIG_VIDEOS) }
}
