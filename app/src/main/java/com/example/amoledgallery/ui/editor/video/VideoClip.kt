package com.example.amoledgallery.ui.editor.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.editor.EditSpec
import com.example.amoledgallery.ui.editor.MediaEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The part of a video to keep, and whether its sound goes. Times in milliseconds. */
data class VideoTrim(val startMs: Long, val endMs: Long, val durationMs: Long, val mute: Boolean = false) {
    val lengthMs: Long get() = endMs - startMs
    val trims: Boolean get() = durationMs > 0 && (startMs > 0 || endMs < durationMs)
    val isIdentity: Boolean get() = !trims && !mute

    companion object {
        const val MIN_LENGTH_MS = 500L
        fun whole(durationMs: Long) = VideoTrim(0, durationMs, durationMs)
    }
}

/** GIF limits: at most this long, this big on the longer side, at this frame rate. */
object GifLimits {
    const val MAX_MS = 10_000L
    const val MAX_SIDE = 480
    const val FPS = 15
}

/** Frames, the filmstrip and the GIF export of the Trim tab. */
object VideoClip {

    /** Length of the video in ms, from its container; falls back to [fallbackMs]. */
    suspend fun durationOf(context: Context, uri: Uri, fallbackMs: Long): Long = withContext(Dispatchers.IO) {
        runCatching {
            MediaMetadataRetriever().use { r ->
                r.setDataSource(context, uri)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            }
        }.getOrNull()?.takeIf { it > 0 } ?: fallbackMs
    }

    /** One upright frame at [timeMs], at most [maxSize] on its longer side. */
    suspend fun frameAt(context: Context, uri: Uri, timeMs: Long, maxSize: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            MediaMetadataRetriever().use { r ->
                r.setDataSource(context, uri)
                upright(r, timeMs, maxSize, MediaMetadataRetriever.OPTION_CLOSEST)
            }
        }.getOrNull()
    }

    /** [count] small frames spread evenly over the video, for the strip under the trim handles. */
    suspend fun filmstrip(context: Context, uri: Uri, durationMs: Long, count: Int = 8, height: Int = 160): List<Bitmap> =
        withContext(Dispatchers.IO) {
            runCatching {
                MediaMetadataRetriever().use { r ->
                    r.setDataSource(context, uri)
                    (0 until count).mapNotNull { i ->
                        coroutineContext.ensureActive()
                        val t = (durationMs * (i + 0.5) / count).toLong()
                        upright(r, t, height * 2, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                }
            }.getOrDefault(emptyList())
        }

    /**
     * Saves the start of [trim] (at most [GifLimits.MAX_MS]) as an animated GIF next to the original and returns
     * its uri. Each frame gets the rotation, mirroring and crop of [spec]; colour edits and sound are not part of
     * a GIF. [onProgress] reports 0..1.
     */
    suspend fun saveGif(context: Context, item: MediaItem, spec: EditSpec, trim: VideoTrim, onProgress: (Float) -> Unit): Uri =
        withContext(Dispatchers.IO) {
            val lengthMs = min(trim.lengthMs, GifLimits.MAX_MS).coerceAtLeast(1)
            val frameCount = max(1, (lengthMs * GifLimits.FPS / 1000).toInt())
            val output = File(context.cacheDir, "gif_${System.currentTimeMillis()}.gif")
            try {
                MediaMetadataRetriever().use { r ->
                    r.setDataSource(context, item.uri)
                    output.outputStream().buffered().use { stream ->
                        val encoder = GifEncoder(stream)
                        var size: Pair<Int, Int>? = null
                        for (i in 0 until frameCount) {
                            coroutineContext.ensureActive()
                            val t = trim.startMs + i * 1000L / GifLimits.FPS
                            // Twice the GIF size before cropping, so a tight crop stays sharp.
                            val frame = upright(r, t, GifLimits.MAX_SIDE * 2, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                            val edited = applySpec(frame, spec)
                            val (w, h) = size ?: gifSize(edited.width, edited.height).also {
                                size = it
                                encoder.start(it.first, it.second)
                            }
                            val scaled = if (edited.width == w && edited.height == h) edited else Bitmap.createScaledBitmap(edited, w, h, true)
                            val pixels = IntArray(w * h).also { scaled.getPixels(it, 0, w, 0, 0, w, h) }
                            encoder.addFrame(pixels, 1000.0 / GifLimits.FPS)
                            if (scaled !== edited) scaled.recycle()
                            if (edited !== frame) edited.recycle()
                            frame.recycle()
                            onProgress((i + 1f) / frameCount * 0.95f)
                        }
                        if (size == null) error("no frames")
                        encoder.finish()
                    }
                }
                val uri = MediaEditor.insertPending(
                    context, MediaStore.Images.Media.getContentUri(MediaEditor.volumeNameOf(context, item)),
                    MediaEditor.editedName(item, "gif"), "image/gif", item.relativePath,
                    allowedDirectories = listOf(Environment.DIRECTORY_DCIM, Environment.DIRECTORY_PICTURES),
                    fallbackDirectory = Environment.DIRECTORY_PICTURES
                )
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out -> output.inputStream().use { it.copyTo(out) } }
                        ?: error("no output stream")
                    MediaEditor.publish(context, uri)
                } catch (e: Exception) {
                    context.contentResolver.delete(uri, null, null)
                    throw e
                }
                onProgress(1f)
                uri
            } finally {
                output.delete()
            }
        }

    /** Output size: the edited frame scaled down to fit [GifLimits.MAX_SIDE], even numbers, never upscaled. */
    internal fun gifSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = min(1f, GifLimits.MAX_SIDE.toFloat() / max(width, height))
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    private fun applySpec(frame: Bitmap, spec: EditSpec): Bitmap {
        val turned = MediaEditor.straighten(MediaEditor.transform(frame, spec.rotation, spec.flipHorizontal, spec.flipVertical), spec.straighten)
        val c = spec.crop
        if (c.isFull) return turned
        val x = (c.left * turned.width).roundToInt().coerceIn(0, turned.width - 1)
        val y = (c.top * turned.height).roundToInt().coerceIn(0, turned.height - 1)
        val w = ((c.right - c.left) * turned.width).roundToInt().coerceIn(1, turned.width - x)
        val h = ((c.bottom - c.top) * turned.height).roundToInt().coerceIn(1, turned.height - y)
        val cropped = Bitmap.createBitmap(turned, x, y, w, h)
        if (turned !== frame && cropped !== turned) turned.recycle()
        return cropped
    }

    /**
     * A frame with the container rotation applied. Some retrievers return frames without it; that is detected by
     * comparing the frame's orientation with the displayed one (the same check as the editor's preview).
     */
    private fun upright(r: MediaMetadataRetriever, timeMs: Long, maxSize: Int, option: Int): Bitmap? {
        val rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val videoWidth = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val videoHeight = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val frame = r.getScaledFrameAtTime(timeMs * 1000, option, maxSize, maxSize) ?: return null
        if (rotation % 180 != 0 && videoWidth > 0 && videoHeight > 0) {
            val displayedLandscape = videoHeight >= videoWidth
            val frameLandscape = frame.width >= frame.height
            if (displayedLandscape != frameLandscape) return MediaEditor.transform(frame, rotation, false, false)
        }
        return frame
    }
}
