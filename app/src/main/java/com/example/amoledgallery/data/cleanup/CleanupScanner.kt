package com.example.amoledgallery.data.cleanup

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import com.example.amoledgallery.data.DuplicateFinder
import com.example.amoledgallery.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Looks through the library for what can go: exact copies (via [DuplicateFinder]), similar shots and blurry
 * photos (from a small thumbnail of each photo), old screenshots and the biggest videos.
 *
 * The thumbnails come from Android's own thumbnail cache, so no full photo is decoded. What was learned about a
 * photo is remembered in the cache directory, keyed by id, size and modification time, so the next scan only
 * looks at new or changed photos.
 */
class CleanupScanner(private val context: Context) {

    private val duplicateFinder = DuplicateFinder(context)
    private val cacheFile: File get() = File(context.cacheDir, "cleanup_fingerprints.txt")

    suspend fun scan(media: List<MediaItem>, onProgress: (CleanupProgress) -> Unit): List<CleanupSection> {
        val live = media.filterNot { it.isTrashed }

        val exact = duplicateFinder.find(live) { p ->
            onProgress(CleanupProgress(CleanupProgress.Phase.COMPARING_FILES, p.checked, p.total))
        }
        // An extra copy looks exactly like its original; only the kept one takes part in the photo checks.
        val extraCopies = exact.flatMap { g -> g.items.drop(1) }.mapTo(HashSet()) { it.id }

        val photos = live.filter { CleanupRules.isStillPhoto(it) && it.id !in extraCopies }
        val prints = fingerprints(photos, onProgress)

        return listOf(
            CleanupSection(CleanupCategory.EXACT_COPIES, groups = exact.map { CleanupGroup(it.items) }),
            CleanupSection(CleanupCategory.SIMILAR, groups = CleanupRules.groupSimilar(prints)),
            CleanupSection(CleanupCategory.BLURRY, items = CleanupRules.blurry(prints)),
            CleanupSection(CleanupCategory.OLD_SCREENSHOTS, items = CleanupRules.oldScreenshots(live, System.currentTimeMillis())),
            CleanupSection(CleanupCategory.BIG_VIDEOS, items = CleanupRules.bigVideos(live)),
        )
    }

    private suspend fun fingerprints(
        photos: List<MediaItem>,
        onProgress: (CleanupProgress) -> Unit,
    ): List<Pair<MediaItem, PhotoFingerprint>> = withContext(Dispatchers.IO) {
        val cache = readCache()
        val fresh = HashMap<String, PhotoFingerprint>()
        val lock = Mutex()
        val done = AtomicInteger(0)
        val total = photos.size
        onProgress(CleanupProgress(CleanupProgress.Phase.LOOKING_AT_PHOTOS, 0, total))

        // A few at a time: thumbnail loading waits on storage, the maths on the CPU.
        val results = coroutineScope {
            photos.chunked(maxOf(1, (photos.size + PARALLEL - 1) / PARALLEL)).map { chunk ->
                async {
                    chunk.mapNotNull { item ->
                        coroutineContext.ensureActive()
                        val key = keyOf(item)
                        val print = cache[key] ?: measure(item)?.also { lock.withLock { fresh[key] = it } }
                        onProgress(CleanupProgress(CleanupProgress.Phase.LOOKING_AT_PHOTOS, done.incrementAndGet(), total))
                        print?.let { item to it }
                    }
                }
            }.awaitAll().flatten()
        }

        // Only what is still around, so the file does not grow for ever.
        val keep = photos.mapTo(HashSet()) { keyOf(it) }
        if (fresh.isNotEmpty() || cache.keys.any { it !in keep }) {
            writeCache(cache.filterKeys { it in keep } + fresh)
        }
        results
    }

    /** Loads a small thumbnail and measures it; null when the photo cannot be read. */
    private fun measure(item: MediaItem): PhotoFingerprint? = runCatching {
        val size = PhotoFingerprint.SHARPNESS_SIZE
        val thumb = context.contentResolver.loadThumbnail(item.uri, Size(size, size), null)
        try {
            val scale = size.toFloat() / maxOf(thumb.width, thumb.height)
            val w = (thumb.width * scale).toInt().coerceAtLeast(3)
            val h = (thumb.height * scale).toInt().coerceAtLeast(3)
            val square = if (thumb.width == w && thumb.height == h) thumb else Bitmap.createScaledBitmap(thumb, w, h, true)
            val pixels = IntArray(w * h).also { square.getPixels(it, 0, w, 0, 0, w, h) }
            val tiny = Bitmap.createScaledBitmap(thumb, 9, 8, true)
            val tinyPixels = IntArray(9 * 8).also { tiny.getPixels(it, 0, 9, 0, 0, 9, 8) }
            if (square !== thumb) square.recycle()
            if (tiny !== thumb) tiny.recycle()
            PhotoFingerprint(PhotoFingerprint.dHash(tinyPixels), PhotoFingerprint.sharpness(pixels, w, h))
        } finally {
            thumb.recycle()
        }
    }.getOrNull()

    private fun keyOf(item: MediaItem) = "${item.id}:${item.size}:${item.dateModified}"

    private fun readCache(): Map<String, PhotoFingerprint> {
        val map = HashMap<String, PhotoFingerprint>()
        runCatching {
            if (!cacheFile.exists()) return map
            cacheFile.forEachLine { line ->
                val parts = line.split('\t')
                if (parts.size == 3) {
                    val hash = parts[1].toULongOrNull(16)?.toLong()
                    val sharpness = parts[2].toDoubleOrNull()
                    if (hash != null && sharpness != null) map[parts[0]] = PhotoFingerprint(hash, sharpness)
                }
            }
        }
        return map
    }

    private fun writeCache(map: Map<String, PhotoFingerprint>) {
        runCatching {
            val tmp = File(cacheFile.path + ".tmp")
            tmp.bufferedWriter().use { out ->
                map.forEach { (key, p) ->
                    out.write(key); out.write("\t")
                    out.write(p.dHash.toULong().toString(16)); out.write("\t")
                    out.write(p.sharpness.toString()); out.newLine()
                }
            }
            tmp.renameTo(cacheFile)
        }
    }

    private companion object {
        const val PARALLEL = 4
    }
}
