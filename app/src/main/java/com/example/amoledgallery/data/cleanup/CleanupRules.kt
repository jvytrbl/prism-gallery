package com.example.amoledgallery.data.cleanup

import com.example.amoledgallery.model.MediaItem

/** The decisions of the clean-up that need no file access, kept apart so they can be tested on their own. */
object CleanupRules {

    const val OLD_SCREENSHOT_DAYS = 30
    /** Bursts and retakes: photos further apart than this are never put in one set. */
    const val SIMILAR_WINDOW_MS = 5 * 60 * 1000L
    const val BIG_VIDEO_BYTES = 50L * 1000 * 1000
    const val BIG_VIDEO_LIMIT = 50

    /** A photo the "alike" and "blurry" checks look at: not a video, not an animated GIF. */
    fun isStillPhoto(item: MediaItem): Boolean =
        !item.isVideo && !item.isTrashed && !item.mimeType.equals("image/gif", ignoreCase = true)

    /** Saved in a screenshots folder, wherever the phone keeps it (Pictures/Screenshots, DCIM/Screenshots …). */
    fun isScreenshot(item: MediaItem): Boolean =
        !item.isVideo && item.relativePath.contains("screenshot", ignoreCase = true)

    fun oldScreenshots(media: List<MediaItem>, nowMs: Long): List<MediaItem> {
        val cutoffSeconds = (nowMs - OLD_SCREENSHOT_DAYS * 24L * 60 * 60 * 1000) / 1000
        return media.filter { isScreenshot(it) && it.date in 1 until cutoffSeconds }.sortedBy { it.date }
    }

    fun bigVideos(media: List<MediaItem>): List<MediaItem> =
        media.filter { it.isVideo && it.size >= BIG_VIDEO_BYTES }
            .sortedByDescending { it.size }
            .take(BIG_VIDEO_LIMIT)

    /**
     * Puts photos taken close together whose layouts match into sets. Each photo is compared with the ones
     * taken up to [windowMs] before it; matches join one set, so a burst that slowly drifts still ends up together.
     * In each set the sharpest photo comes first (the one suggested to keep), then by time.
     */
    fun groupSimilar(
        photos: List<Pair<MediaItem, PhotoFingerprint>>,
        windowMs: Long = SIMILAR_WINDOW_MS,
        maxDistance: Int = PhotoFingerprint.SIMILAR_MAX_DISTANCE,
    ): List<CleanupGroup> {
        val sorted = photos.sortedBy { takenMs(it.first) }
        val parent = IntArray(sorted.size) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) { parent[x] = parent[parent[x]]; x = parent[x] }
            return x
        }
        for (i in sorted.indices) {
            val time = takenMs(sorted[i].first)
            var j = i - 1
            while (j >= 0 && time - takenMs(sorted[j].first) <= windowMs) {
                if (PhotoFingerprint.distance(sorted[i].second.dHash, sorted[j].second.dHash) <= maxDistance) {
                    parent[find(i)] = find(j)
                }
                j--
            }
        }
        return sorted.indices.groupBy { find(it) }.values
            .filter { it.size > 1 }
            .map { members ->
                CleanupGroup(
                    members.map { sorted[it] }
                        .sortedWith(compareByDescending<Pair<MediaItem, PhotoFingerprint>> { it.second.sharpness }
                            .thenBy { takenMs(it.first) })
                        .map { it.first }
                )
            }
            .sortedByDescending { group -> group.items.maxOf { it.date } }
    }

    fun blurry(photos: List<Pair<MediaItem, PhotoFingerprint>>): List<MediaItem> =
        photos.filter { it.second.sharpness < PhotoFingerprint.BLURRY_BELOW && !isScreenshot(it.first) }
            .sortedBy { it.second.sharpness }
            .map { it.first }

    private fun takenMs(item: MediaItem): Long = item.date * 1000
}
