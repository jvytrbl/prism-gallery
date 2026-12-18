// Auto-enhance sampling (three frames at 10/50/90 %, 64 px wide) adapted from LivePaper's analyseForAuto
// (EditorActivity.kt, Apache-2.0, https://github.com/jvytrbl/video-live-wallpaper).

package com.example.amoledgallery.ui.editor.color

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.amoledgallery.ui.editor.NormalizedRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Runs Adjust and Enhance for photos and for the editor preview (photos and the video still frame).
 *
 * Everything that touches OpenGL runs on one dedicated thread, which owns the EGL context. If OpenGL can't be
 * set up, the CPU copy of the grade ([ColorGrade.applyInPlace]) is used instead; Enhance needs the GPU and is
 * skipped in that case ([gpuAvailable] tells the UI).
 */
object ColorEditPipeline {
    private const val TAG = "ColorEditPipeline"

    /** Longest side of the CPU-fallback preview, so slider drags stay responsive without a GPU. */
    private const val CPU_PREVIEW_SIDE = 720

    /** Width of the frames auto-enhance analyses (as in LivePaper). */
    private const val ANALYSIS_WIDTH = 64

    /** One thread for the app's lifetime (idle threads cost nothing); it owns the EGL context. */
    private val glThread: ExecutorCoroutineDispatcher by lazy {
        Executors.newSingleThreadExecutor { Thread(it, "color-edit-gl") }.asCoroutineDispatcher()
    }
    private var renderer: ColorEditRenderer? = null
    private var glFailed = false

    /** False once OpenGL setup failed on this device; then only the grade is applied (on the CPU). */
    val gpuAvailable: Boolean get() = !glFailed

    /** Must be called on the GL thread. */
    private fun renderer(): ColorEditRenderer? {
        if (renderer == null && !glFailed) {
            renderer = ColorEditRenderer.create()
            glFailed = renderer == null
        }
        return renderer
    }

    /**
     * The edited preview of [source] (the rotated/mirrored preview bitmap). The crop isn't applied - the editor
     * keeps showing the crop frame - but the vignette is centred on it, as in the saved result.
     *
     * @param referenceLongestSide the longest side of the picture the export processes (the photo at its saved
     *   size, or the video's resolution), so Enhance looks as strong here as in the saved file.
     * @param maxSide longest side to render at (smaller on low graphics quality).
     */
    suspend fun preview(
        source: Bitmap,
        edit: ColorEdit,
        crop: NormalizedRect,
        referenceLongestSide: Int,
        maxSide: Int
    ): Bitmap = withContext(glThread) {
        val gl = renderer()
        if (gl == null) return@withContext cpuPreview(source, edit, crop)
        val (outW, outH) = fitInside(source.width, source.height, minOf(maxSide, gl.maxTextureSize))
        val scale = referenceLongestSide.toFloat() / max(outW, outH)
        val referenceW = (outW * scale).roundToInt()
        val referenceH = (outH * scale).roundToInt()
        try {
            gl.render(source, edit, NormalizedRect.Full, crop, outW, outH, Enhance.texelFor(outW, outH, referenceW, referenceH))
        } catch (e: Exception) {
            Log.w(TAG, "GPU preview failed, using the CPU", e)
            cpuPreview(source, edit, crop)
        }
    }

    /**
     * Applies [edit] to an export: enhance on the whole [transformed] picture, then the crop
     * ([x], [y], [width], [height] in pixels), then the grade on the cropped result.
     */
    suspend fun export(transformed: Bitmap, edit: ColorEdit, x: Int, y: Int, width: Int, height: Int): Bitmap =
        withContext(glThread) {
            val gl = renderer()
            val fits = gl != null && transformed.width <= gl.maxTextureSize && transformed.height <= gl.maxTextureSize
            if (gl != null && fits) {
                try {
                    val w = transformed.width.toFloat(); val h = transformed.height.toFloat()
                    // The crop on whole pixels, so every output pixel samples exactly one source pixel centre.
                    val rect = NormalizedRect(x / w, y / h, (x + width) / w, (y + height) / h)
                    val texel = Enhance.texelFor(transformed.width, transformed.height, transformed.width, transformed.height)
                    return@withContext gl.render(transformed, edit, rect, rect, width, height, texel).also { gl.forgetSource() }
                } catch (e: Exception) {
                    Log.w(TAG, "GPU export failed, using the CPU", e)
                    gl.forgetSource()
                }
            }
            val cropped = Bitmap.createBitmap(transformed, x, y, width, height)
            val mutable = if (cropped.isMutable && cropped !== transformed) cropped else cropped.copy(Bitmap.Config.ARGB_8888, true)
            edit.grade.applyInPlace(mutable)
            mutable
        }

    private fun cpuPreview(source: Bitmap, edit: ColorEdit, crop: NormalizedRect): Bitmap {
        val (w, h) = fitInside(source.width, source.height, CPU_PREVIEW_SIDE)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val out = if (small !== source && small.isMutable) small else small.copy(Bitmap.Config.ARGB_8888, true)
        // Grade with the vignette centred on the crop, like the GPU preview.
        val grade = edit.grade
        val row = IntArray(w)
        val c = FloatArray(3)
        val cw = (crop.right - crop.left).coerceAtLeast(1e-4f); val ch = (crop.bottom - crop.top).coerceAtLeast(1e-4f)
        for (yy in 0 until h) {
            out.getPixels(row, 0, w, 0, yy, w, 1)
            for (xx in 0 until w) {
                val p = row[xx]
                c[0] = ((p shr 16) and 0xff) / 255f; c[1] = ((p shr 8) and 0xff) / 255f; c[2] = (p and 0xff) / 255f
                grade.apply(c, ((xx + 0.5f) / w - crop.left) / cw, ((yy + 0.5f) / h - crop.top) / ch)
                row[xx] = (p and 0xff000000.toInt()) or ((c[0] * 255f + 0.5f).toInt() shl 16) or
                    ((c[1] * 255f + 0.5f).toInt() shl 8) or (c[2] * 255f + 0.5f).toInt()
            }
            out.setPixels(row, 0, w, 0, yy, w, 1)
        }
        return out
    }

    /** Frees the EGL context and its textures (the editor was closed). The next edit sets them up again. */
    fun release() {
        glThread.executor.execute {
            renderer?.release()
            renderer = null
        }
    }

    // --- Auto-enhance --------------------------------------------------------------------------------

    /** Auto-enhance for a photo: analyses a 64 px wide copy of the preview. */
    suspend fun autoGradeForImage(preview: Bitmap): ColorGrade = withContext(Dispatchers.Default) {
        Enhance.autoGrade(samplePixels(preview))
    }

    /** Auto-enhance for a video: analyses three frames, at 10 %, 50 % and 90 % of its length. */
    suspend fun autoGradeForVideo(context: Context, uri: Uri): ColorGrade = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
            val pixels = ArrayList<IntArray>()
            for (fraction in VIDEO_SAMPLE_POINTS) {
                val frame = retriever.getScaledFrameAtTime(
                    (durationUs * fraction).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 256, 256
                ) ?: continue
                pixels += samplePixels(frame)
                frame.recycle()
            }
            val all = IntArray(pixels.sumOf { it.size })
            var offset = 0
            for (p in pixels) { p.copyInto(all, offset); offset += p.size }
            Enhance.autoGrade(all)
        } catch (e: Exception) {
            Log.w(TAG, "auto-enhance analysis failed", e)
            ColorGrade()
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Where auto-enhance samples a video (fractions of its length), as in LivePaper. */
    val VIDEO_SAMPLE_POINTS = listOf(0.1, 0.5, 0.9)

    private fun samplePixels(frame: Bitmap): IntArray {
        val height = (ANALYSIS_WIDTH.toLong() * frame.height / frame.width).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(frame, ANALYSIS_WIDTH, height, true)
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        if (small !== frame) small.recycle()
        return px
    }

    // --- Sizes and video metadata ----------------------------------------------------------------------

    /** Longest side of a photo as it will be saved (the editor saves at most [maxExportSide] px). */
    suspend fun photoExportLongestSide(context: Context, uri: Uri, maxExportSide: Int): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            val longest = max(options.outWidth, options.outHeight)
            if (longest > 0) minOf(longest, maxExportSide) else null
        }.getOrNull()
    }

    /** Longest side of a video's frames (what [EnhanceEffect] processes). */
    suspend fun videoLongestSide(context: Context, uri: Uri): Int? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            max(w, h).takeIf { it > 0 }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** True for HDR videos (PQ / HLG transfer), which get tone-mapped to SDR when a color edit is saved. */
    suspend fun isHdrVideo(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).any { i ->
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                mime.startsWith("video/") && isHdrTransfer(
                    if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) format.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else null,
                    mime
                )
            }
        } catch (e: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    /** PQ (HDR10/HDR10+) or HLG transfer, or a Dolby Vision stream. */
    internal fun isHdrTransfer(transfer: Int?, mime: String): Boolean =
        transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG ||
            mime == MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION

    /** [width]×[height] scaled down (never up) so the longest side is at most [maxSide]. */
    internal fun fitInside(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val longest = max(width, height)
        if (longest <= maxSide) return width to height
        val scale = maxSide.toFloat() / longest
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }
}
