package com.example.amoledgallery.data.cleanup

import android.net.Uri
import com.example.amoledgallery.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CleanupRulesTest {

    private fun photo(id: Long, takenSeconds: Long, path: String = "DCIM/Camera/", size: Long = 1_000, video: Boolean = false, mime: String = "image/jpeg") =
        MediaItem(
            id = id, uri = Uri.EMPTY, isVideo = video, dateAdded = takenSeconds, dateTaken = takenSeconds,
            relativePath = path, size = size, mimeType = if (video) "video/mp4" else mime,
        )

    /** A 9×8 picture whose brightness ramps along x, with a little noise from [seed]. */
    private fun ramp(seed: Int, noise: Int = 0, reversed: Boolean = false): IntArray {
        val random = Random(seed)
        return IntArray(72) { i ->
            val x = i % 9
            val base = if (reversed) x * 25 else 200 - x * 25
            val v = (base + (if (noise > 0) random.nextInt(-noise, noise + 1) else 0)).coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }

    @Test
    fun sameSceneGivesNearlyTheSameHash_otherSceneDoesNot() {
        val a = PhotoFingerprint.dHash(ramp(1))
        val b = PhotoFingerprint.dHash(ramp(2, noise = 3))
        val c = PhotoFingerprint.dHash(ramp(3, reversed = true))
        assertTrue(PhotoFingerprint.distance(a, b) <= PhotoFingerprint.SIMILAR_MAX_DISTANCE)
        assertTrue(PhotoFingerprint.distance(a, c) > 32)
    }

    @Test
    fun sharpEdgesScoreHigh_blurredScoresLow() {
        val size = 64
        val sharp = IntArray(size * size) { i ->
            val v = if (((i % size) / 4 + (i / size) / 4) % 2 == 0) 255 else 0
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        // A heavy box blur of the same checkerboard.
        val grey = IntArray(sharp.size) { sharp[it] and 0xFF }
        val blurred = IntArray(sharp.size) { i ->
            val x = i % size; val y = i / size
            var sum = 0; var n = 0
            for (dy in -6..6) for (dx in -6..6) {
                val xx = (x + dx).coerceIn(0, size - 1); val yy = (y + dy).coerceIn(0, size - 1)
                sum += grey[yy * size + xx]; n++
            }
            val v = sum / n
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val sharpScore = PhotoFingerprint.sharpness(sharp, size, size)
        val blurScore = PhotoFingerprint.sharpness(blurred, size, size)
        assertTrue("sharp $sharpScore", sharpScore > PhotoFingerprint.BLURRY_BELOW)
        assertTrue("blurred $blurScore", blurScore < PhotoFingerprint.BLURRY_BELOW)
    }

    @Test
    fun sharpSubjectOnSoftBackgroundIsNotBlurry() {
        val size = 64
        // Flat grey everywhere except one corner tile with fine stripes.
        val pixels = IntArray(size * size) { i ->
            val x = i % size; val y = i / size
            val v = if (x < 16 && y < 16) (if (x % 2 == 0) 255 else 0) else 128
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        assertTrue(PhotoFingerprint.sharpness(pixels, size, size) > PhotoFingerprint.BLURRY_BELOW)
    }

    @Test
    fun burstsGroupTogether_sharpestFirst_farApartStaySeparate() {
        val same = PhotoFingerprint.dHash(ramp(1))
        val other = PhotoFingerprint.dHash(ramp(9, reversed = true))
        val photos = listOf(
            photo(1, 1_000) to PhotoFingerprint(same, 80.0),
            photo(2, 1_002) to PhotoFingerprint(same xor 0b111, 300.0),
            photo(3, 1_004) to PhotoFingerprint(same, 120.0),
            photo(4, 1_005) to PhotoFingerprint(other, 500.0),      // different scene, same moment
            photo(5, 1_000 + 3_600) to PhotoFingerprint(same, 90.0), // same scene an hour later
        )
        val groups = CleanupRules.groupSimilar(photos)
        assertEquals(1, groups.size)
        assertEquals(listOf(2L, 3L, 1L), groups[0].items.map { it.id })
    }

    @Test
    fun suggestedSelectionTicksAllButTheFirstOfEachSet_andNothingInFlatSections() {
        val grouped = CleanupSection(
            CleanupCategory.SIMILAR,
            groups = listOf(CleanupGroup(listOf(photo(1, 0), photo(2, 0), photo(3, 0)))),
        )
        assertEquals(setOf(2L, 3L), grouped.suggestedSelection())
        val flat = CleanupSection(CleanupCategory.BLURRY, items = listOf(photo(4, 0)))
        assertTrue(flat.suggestedSelection().isEmpty())
    }

    @Test
    fun withoutDropsSetsLeftWithOneFile() {
        val section = CleanupSection(
            CleanupCategory.EXACT_COPIES,
            groups = listOf(
                CleanupGroup(listOf(photo(1, 0), photo(2, 0))),
                CleanupGroup(listOf(photo(3, 0), photo(4, 0), photo(5, 0))),
            ),
        )
        val left = section.without(setOf(2L, 5L))
        assertEquals(listOf(listOf(3L, 4L)), left.groups.map { g -> g.items.map { it.id } })
    }

    @Test
    fun oldScreenshotsAndBigVideos() {
        val day = 24L * 60 * 60
        val now = 100 * day
        val media = listOf(
            photo(1, now - 40 * day, path = "Pictures/Screenshots/"),
            photo(2, now - 5 * day, path = "Pictures/Screenshots/"),
            photo(3, now - 40 * day, path = "DCIM/Camera/"),
            photo(4, now, video = true, size = 300_000_000),
            photo(5, now, video = true, size = 10_000_000),
            photo(6, now, video = true, size = 80_000_000),
        )
        assertEquals(listOf(1L), CleanupRules.oldScreenshots(media, now * 1000).map { it.id })
        assertEquals(listOf(4L, 6L), CleanupRules.bigVideos(media).map { it.id })
    }

    @Test
    fun gifsAndVideosAreNotStillPhotos() {
        assertTrue(CleanupRules.isStillPhoto(photo(1, 0)))
        assertTrue(!CleanupRules.isStillPhoto(photo(2, 0, mime = "image/gif")))
        assertTrue(!CleanupRules.isStillPhoto(photo(3, 0, video = true)))
    }
}
