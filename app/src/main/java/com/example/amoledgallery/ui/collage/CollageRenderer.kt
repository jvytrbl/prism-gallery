package com.example.amoledgallery.ui.collage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.example.amoledgallery.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Everything that decides how a collage looks. */
data class CollageDesign(
    val items: List<MediaItem>,
    val layout: List<Cell>,
    val placements: List<Placement>,
    val aspect: CollageAspect,
    /** 0..1 */
    val spacing: Float,
    /** 0..1 */
    val roundness: Float,
    /** 0xAARRGGBB */
    val background: Int,
)

/** Loads the photos and draws or saves the collage. */
object CollageRenderer {

    /** A photo decoded upright, at most [maxSide] on its longer side. */
    suspend fun load(context: Context, uri: Uri, maxSide: Int): Bitmap? = withContext(Dispatchers.IO) { decode(context, uri, maxSide) }

    /** [load] without switching threads, for code already on a background thread. */
    private fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap? =
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > maxSide) {
                    val scale = maxSide.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        }.getOrNull()

    /**
     * Draws the collage onto a [width]×[height] bitmap. [photos] are in the order of [CollageDesign.items]; any size
     * works, as placements are kept as fractions of each photo.
     */
    fun render(design: CollageDesign, photos: List<Bitmap?>, width: Int, height: Int): Bitmap =
        renderEach(design, width, height) { i, _ -> photos.getOrNull(i) }

    /**
     * Draws the collage, asking [photoFor] for each cell's photo (given the cell's size in pixels). [release] is
     * called once a photo is drawn, so a save can hold just one full photo at a time.
     */
    private inline fun renderEach(
        design: CollageDesign,
        width: Int,
        height: Int,
        release: (Bitmap) -> Unit = {},
        photoFor: (Int, Box) -> Bitmap?,
    ): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(design.background)
        val w = width.toFloat(); val h = height.toFloat()
        val gap = CollageLayout.gapPx(design.spacing, minOf(w, h))
        val boxes = design.layout.map { CollageLayout.cellBox(it, w, h, gap) }
        val radius = CollageLayout.radiusPx(design.roundness, CollageLayout.smallestSide(boxes))
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        boxes.forEachIndexed { i, box ->
            val photo = photoFor(i, box) ?: return@forEachIndexed
            val part = CollageLayout.visiblePart(photo.width.toFloat(), photo.height.toFloat(), box, design.placements.getOrElse(i) { Placement() })
            val src = Rect(
                (part.left * photo.width).roundToInt(), (part.top * photo.height).roundToInt(),
                (part.right * photo.width).roundToInt(), (part.bottom * photo.height).roundToInt()
            )
            val dst = RectF(box.left, box.top, box.right, box.bottom)
            canvas.save()
            if (radius > 0.5f) canvas.clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
            canvas.drawBitmap(photo, src, dst, paint)
            canvas.restore()
            release(photo)
        }
        return out
    }

    /** Renders the collage at full size and saves it as a new JPEG in Pictures/Collages; returns its uri. */
    suspend fun save(context: Context, design: CollageDesign): Uri = withContext(Dispatchers.IO) {
        val (width, height) = CollageLayout.outputSize(design.aspect)
        // One photo at a time, each decoded only as big as its cell shows it (zoom included), so six large photos
        // never sit in memory together.
        val image = renderEach(design, width, height, release = { it.recycle() }) { i, box ->
            val zoom = design.placements.getOrElse(i) { Placement() }.zoom
            val needed = (max(box.width, box.height) * zoom * 1.25f).roundToInt().coerceIn(256, 3000)
            design.items.getOrNull(i)?.let { item -> decode(context, item.uri, needed) }
        }

        val name = "Collage_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date()) + ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Collages/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("MediaStore insert failed")
        try {
            resolver.openOutputStream(uri)?.use { if (!image.compress(Bitmap.CompressFormat.JPEG, 95, it)) error("compress failed") }
                ?: error("no output stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        } finally {
            image.recycle()
        }
        uri
    }
}
