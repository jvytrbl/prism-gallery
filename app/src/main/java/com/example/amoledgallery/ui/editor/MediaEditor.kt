@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.example.amoledgallery.ui.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.effect.Crop
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.amoledgallery.model.MediaItem
import com.example.amoledgallery.ui.editor.color.ColorEdit
import com.example.amoledgallery.ui.editor.color.ColorEditPipeline
import com.example.amoledgallery.ui.editor.color.ColorGradeEffect
import com.example.amoledgallery.ui.editor.color.EnhanceEffect
import com.example.amoledgallery.ui.editor.video.VideoTrim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.roundToInt
import androidx.media3.common.MediaItem as ExoMediaItem

/** Crop rectangle in 0..1 coordinates of the rotated/flipped frame (y grows downwards). */
data class NormalizedRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val isFull: Boolean
        get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f

    /** The same region after the frame is rotated 90° clockwise. */
    fun rotateClockwise() = NormalizedRect(1f - bottom, left, 1f - top, right)

    /** The same region after the frame is mirrored left-right. */
    fun flipHorizontal() = NormalizedRect(1f - right, top, 1f - left, bottom)

    /** The same region after the frame is mirrored top-bottom. */
    fun flipVertical() = NormalizedRect(left, 1f - bottom, right, 1f - top)

    companion object {
        val Full = NormalizedRect(0f, 0f, 1f, 1f)
    }
}

/**
 * An edit: mirror first ([flipHorizontal]/[flipVertical] on the source frame), then rotate clockwise by
 * [rotation] degrees, then straighten by [straighten] degrees (clockwise, -45..45, zoomed in so no empty corner
 * shows and the frame keeps its size), then crop to [crop] (expressed in the resulting frame).
 */
data class EditSpec(
    val rotation: Int,
    val flipHorizontal: Boolean,
    val flipVertical: Boolean,
    val crop: NormalizedRect,
    val straighten: Float = 0f
)

/** Straightening: how much a frame is zoomed in when tilted, so the tilted picture still covers all of it. */
object Straighten {
    const val MAX_DEGREES = 45f

    /**
     * The smallest zoom at which a [width]×[height] picture turned by [degrees] still covers a [width]×[height]
     * frame: the frame, turned the other way, has to fit inside the zoomed picture in both directions.
     */
    fun coverScale(width: Float, height: Float, degrees: Float): Float {
        if (width <= 0f || height <= 0f || degrees == 0f) return 1f
        val radians = Math.toRadians(abs(degrees).toDouble())
        val c = cos(radians).toFloat()
        val s = sin(radians).toFloat()
        return max(c + height / width * s, c + width / height * s)
    }
}

/** Loading previews and exporting edited copies of images and videos. */
object MediaEditor {

    /** Largest side of a saved image; keeps full-resolution decodes of 50 MP photos within memory. */
    const val MAX_EXPORT_SIDE = 4096

    suspend fun loadPreview(context: Context, item: MediaItem, maxSize: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (item.isVideo) loadVideoFrame(context, item.uri, maxSize) else decodeImage(context, item.uri, maxSize)
        }.getOrNull()
    }

    /** Turns [source] by [degrees] clockwise about its centre, zoomed to cover the same frame (see [Straighten]). */
    fun straighten(source: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return source
        val w = source.width.toFloat()
        val h = source.height.toFloat()
        val scale = Straighten.coverScale(w, h, degrees)
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val matrix = Matrix().apply {
            postRotate(degrees, w / 2f, h / 2f)
            postScale(scale, scale, w / 2f, h / 2f)
        }
        android.graphics.Canvas(result).drawBitmap(source, matrix, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return result
    }

    /** Applies mirroring and then a clockwise rotation (the preview and export share this order). */
    fun transform(source: Bitmap, rotation: Int, flipHorizontal: Boolean, flipVertical: Boolean): Bitmap {
        if (rotation % 360 == 0 && !flipHorizontal && !flipVertical) return source
        val matrix = Matrix().apply {
            postScale(if (flipHorizontal) -1f else 1f, if (flipVertical) -1f else 1f, source.width / 2f, source.height / 2f)
            postRotate(rotation.toFloat())
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun decodeImage(context: Context, uri: Uri, maxSize: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        // ImageDecoder already applies the EXIF orientation.
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSize) {
                val scale = maxSize.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
    }

    private fun loadVideoFrame(context: Context, uri: Uri, maxSize: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val videoWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val videoHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val frame = retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxSize, maxSize)
                ?: return null
            // Some retrievers return frames without the container rotation applied; detect that by
            // comparing the frame's orientation with the displayed orientation and rotate if needed.
            if (rotation % 180 != 0 && videoWidth > 0 && videoHeight > 0) {
                val displayedLandscape = videoHeight >= videoWidth
                val frameLandscape = frame.width >= frame.height
                if (displayedLandscape != frameLandscape) return transform(frame, rotation, false, false)
            }
            return frame
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Saves an edited copy of an image next to the original and returns its uri. A [color] edit runs Enhance on
     * the rotated picture, then the crop, then the grade (see [ColorEditPipeline.export]).
     */
    suspend fun saveImage(context: Context, item: MediaItem, spec: EditSpec, color: ColorEdit = ColorEdit.None): Uri = withContext(Dispatchers.IO) {
        val decoded = decodeImage(context, item.uri, MAX_EXPORT_SIDE)
        val transformed = straighten(transform(decoded, spec.rotation, spec.flipHorizontal, spec.flipVertical), spec.straighten)
        val crop = spec.crop
        val x = (crop.left * transformed.width).roundToInt().coerceIn(0, transformed.width - 1)
        val y = (crop.top * transformed.height).roundToInt().coerceIn(0, transformed.height - 1)
        val width = ((crop.right - crop.left) * transformed.width).roundToInt().coerceIn(1, transformed.width - x)
        val height = ((crop.bottom - crop.top) * transformed.height).roundToInt().coerceIn(1, transformed.height - y)
        val result = when {
            !color.isIdentity -> ColorEditPipeline.export(transformed, color, x, y, width, height)
            crop.isFull -> transformed
            else -> Bitmap.createBitmap(transformed, x, y, width, height)
        }

        val mime = item.mimeType.lowercase()
        val (format, extension, outMime) = when {
            mime.contains("png") -> Triple(Bitmap.CompressFormat.PNG, "png", "image/png")
            mime.contains("webp") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                Triple(Bitmap.CompressFormat.WEBP_LOSSY, "webp", "image/webp")
            else -> Triple(Bitmap.CompressFormat.JPEG, "jpg", "image/jpeg")
        }

        val volume = volumeNameOf(context, item)
        val collection = MediaStore.Images.Media.getContentUri(volume)
        val uri = insertPending(
            context, collection, editedName(item, extension), outMime, item.relativePath,
            allowedDirectories = listOf(Environment.DIRECTORY_DCIM, Environment.DIRECTORY_PICTURES),
            fallbackDirectory = Environment.DIRECTORY_PICTURES
        )
        try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                if (!result.compress(format, 95, stream)) error("compress failed")
            } ?: error("no output stream")
            publish(context, uri)
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
        uri
    }

    /**
     * Exports an edited copy of a video with Media3 Transformer (rotation/mirroring and crop as GPU
     * effects), then stores it next to the original. [onProgress] reports 0..1.
     *
     * A [color] edit adds Enhance first (on the source resolution, before rotate and crop) and the grade last
     * (so the vignette fits the final frame). HDR videos are then tone-mapped to SDR, because the look is
     * defined on SDR colors; without a color edit HDR stays untouched. Audio, frame rate and resolution are
     * kept either way (Transformer only re-encodes the video track). A [trim] keeps only its part of the video
     * and can drop the sound.
     */
    suspend fun saveVideo(
        context: Context,
        item: MediaItem,
        spec: EditSpec,
        color: ColorEdit = ColorEdit.None,
        trim: VideoTrim? = null,
        onProgress: (Float) -> Unit
    ): Uri {
        val output = File(context.cacheDir, "edit_${System.currentTimeMillis()}.mp4")
        val toneMapHdr = !color.isIdentity && ColorEditPipeline.isHdrVideo(context, item.uri)
        try {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { continuation ->
                    val effects = mutableListOf<Effect>()
                    if (!color.enhance.isIdentity) effects += EnhanceEffect(color.enhance)
                    if (spec.rotation % 360 != 0 || spec.flipHorizontal || spec.flipVertical) {
                        effects += ScaleAndRotateTransformation.Builder()
                            .setScale(if (spec.flipHorizontal) -1f else 1f, if (spec.flipVertical) -1f else 1f)
                            // Media3 rotates counter-clockwise; the editor rotates clockwise.
                            .setRotationDegrees(((360 - spec.rotation % 360) % 360).toFloat())
                            .build()
                    }
                    if (spec.straighten != 0f) effects += straightenEffect(context, item, spec)
                    if (!spec.crop.isFull) {
                        val c = spec.crop
                        // Normalized device coordinates: x and y in -1..1, y pointing up.
                        effects += Crop(2f * c.left - 1f, 2f * c.right - 1f, 1f - 2f * c.bottom, 1f - 2f * c.top)
                    }
                    if (!color.grade.isIdentity) effects += ColorGradeEffect(color.grade)
                    val source = ExoMediaItem.Builder().setUri(item.uri).apply {
                        if (trim != null && trim.trims) {
                            setClippingConfiguration(
                                ExoMediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(trim.startMs)
                                    .setEndPositionMs(trim.endMs)
                                    .build()
                            )
                        }
                    }.build()
                    val edited = EditedMediaItem.Builder(source)
                        .setEffects(Effects(emptyList(), effects))
                        .setRemoveAudio(trim?.mute == true)
                        .build()

                    val handler = Handler(Looper.getMainLooper())
                    val transformer = Transformer.Builder(context)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (continuation.isActive) continuation.resume(Unit)
                            }

                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                if (continuation.isActive) continuation.resumeWithException(exportException)
                            }
                        })
                        .build()
                    if (color.isIdentity) {
                        transformer.start(edited, output.absolutePath)
                    } else {
                        val composition = Composition.Builder(EditedMediaItemSequence(edited))
                            .apply { if (toneMapHdr) setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL) }
                            .build()
                        transformer.start(composition, output.absolutePath)
                    }

                    val holder = ProgressHolder()
                    val poll = object : Runnable {
                        override fun run() {
                            if (!continuation.isActive) return
                            if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress(holder.progress / 100f)
                            }
                            handler.postDelayed(this, 150)
                        }
                    }
                    handler.post(poll)
                    continuation.invokeOnCancellation {
                        handler.removeCallbacks(poll)
                        transformer.cancel()
                    }
                }
            }
            onProgress(1f)

            return withContext(Dispatchers.IO) {
                val volume = volumeNameOf(context, item)
                val collection = MediaStore.Video.Media.getContentUri(volume)
                val uri = insertPending(
                    context, collection, editedName(item, "mp4"), "video/mp4", item.relativePath,
                    allowedDirectories = listOf(Environment.DIRECTORY_DCIM, Environment.DIRECTORY_MOVIES, Environment.DIRECTORY_PICTURES),
                    fallbackDirectory = Environment.DIRECTORY_MOVIES
                )
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        output.inputStream().use { it.copyTo(out) }
                    } ?: error("no output stream")
                    publish(context, uri)
                } catch (e: Exception) {
                    context.contentResolver.delete(uri, null, null)
                    throw e
                }
                uri
            }
        } finally {
            output.delete()
        }
    }

    /**
     * The tilt of [EditSpec.straighten] as a GPU effect that keeps the frame size. It works in normalized device
     * coordinates (-1..1 on both axes, y up), so x is stretched to square units by the frame's aspect ratio before
     * turning and squeezed back after; turning by a negative angle there is clockwise on screen.
     */
    private fun straightenEffect(context: Context, item: MediaItem, spec: EditSpec): Effect {
        val (w, h) = displayedSize(context, item.uri)
        val turned = spec.rotation % 180 != 0
        val aspect = if (w > 0 && h > 0) (if (turned) h.toFloat() / w else w.toFloat() / h) else 1f
        val scale = Straighten.coverScale(aspect, 1f, spec.straighten)
        val matrix = Matrix().apply {
            postScale(aspect, 1f)
            postRotate(-spec.straighten)
            postScale(scale / aspect, scale)
        }
        return androidx.media3.effect.MatrixTransformation { matrix }
    }

    /** Width and height of a video as it is shown (container rotation applied). */
    private fun displayedSize(context: Context, uri: Uri): Pair<Int, Int> = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation % 180 != 0) h to w else w to h
        }
    }.getOrDefault(0 to 0)

    /**
     * The storage volume the original lives on, so the copy lands next to it. Gallery uris use the
     * merged "external" volume, which inserts into internal storage - SD card originals then got their
     * copy in a same-named album on internal storage.
     */
    internal fun volumeNameOf(context: Context, item: MediaItem): String {
        val fromRow = runCatching {
            context.contentResolver.query(item.uri, arrayOf(MediaStore.MediaColumns.VOLUME_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return fromRow?.takeIf { it.isNotBlank() && it != MediaStore.VOLUME_EXTERNAL }
            ?: MediaStore.VOLUME_EXTERNAL_PRIMARY
    }

    internal fun editedName(item: MediaItem, extension: String): String {
        val base = item.displayName.substringBeforeLast('.').ifBlank { "media" }
        return "${base}_edited_${System.currentTimeMillis() / 1000}.$extension"
    }

    internal fun insertPending(
        context: Context,
        collection: Uri,
        displayName: String,
        mimeType: String,
        relativePath: String,
        allowedDirectories: List<String>,
        fallbackDirectory: String
    ): Uri {
        // MediaStore only accepts certain top-level folders per media type (images: DCIM/Pictures,
        // videos: DCIM/Movies/Pictures). Originals elsewhere - the storage root, Download, app
        // folders - get their copy in the default folder instead.
        val cleanPath = relativePath.trim('/')
        val topDirectory = cleanPath.substringBefore('/')
        val targetPath = if (cleanPath.isNotEmpty() && allowedDirectories.any { it.equals(topDirectory, ignoreCase = true) }) {
            "$cleanPath/"
        } else {
            "$fallbackDirectory/"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, targetPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return context.contentResolver.insert(collection, values) ?: error("MediaStore insert failed")
    }

    internal fun publish(context: Context, uri: Uri) {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        context.contentResolver.update(uri, values, null, null)
    }
}
