package com.example.amoledgallery.ui.collage

import kotlin.math.max
import kotlin.math.min

/** A cell of a layout, in 0..1 of the collage (before spacing is taken off). */
data class Cell(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** A pixel rectangle. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
}

/** Where a photo sits in its cell: zoom (1 = just covering the cell) and pan (-1..1 in each direction, 0 = centred). */
data class Placement(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f) {
    companion object {
        const val MAX_ZOOM = 4f
    }
}

/** Collage proportions. */
enum class CollageAspect(val width: Int, val height: Int, val label: String) {
    SQUARE(1, 1, "1:1"), PORTRAIT(4, 5, "4:5"), STORY(9, 16, "9:16");

    val ratio: Float get() = width.toFloat() / height
}

/** The layouts offered for 2 to 6 photos, and the maths shared by the preview and the saved image. */
object CollageLayout {

    private fun cols(n: Int) = List(n) { i -> Cell(i / n.toFloat(), 0f, (i + 1) / n.toFloat(), 1f) }
    private fun rows(n: Int) = List(n) { i -> Cell(0f, i / n.toFloat(), 1f, (i + 1) / n.toFloat()) }
    private fun grid(c: Int, r: Int) = List(c * r) { i ->
        val x = i % c; val y = i / c
        Cell(x / c.toFloat(), y / r.toFloat(), (x + 1) / c.toFloat(), (y + 1) / r.toFloat())
    }
    /** One big cell on the left, the rest stacked on the right. */
    private fun bigLeft(n: Int, split: Float = 0.6f) = listOf(Cell(0f, 0f, split, 1f)) +
        List(n - 1) { i -> Cell(split, i / (n - 1f), 1f, (i + 1) / (n - 1f)) }
    /** One big cell on top, the rest side by side below. */
    private fun bigTop(n: Int, split: Float = 0.6f) = listOf(Cell(0f, 0f, 1f, split)) +
        List(n - 1) { i -> Cell(i / (n - 1f), split, (i + 1) / (n - 1f), 1f) }
    /** [top] cells side by side above [bottom] cells. */
    private fun twoRows(top: Int, bottom: Int) =
        List(top) { i -> Cell(i / top.toFloat(), 0f, (i + 1) / top.toFloat(), 0.5f) } +
            List(bottom) { i -> Cell(i / bottom.toFloat(), 0.5f, (i + 1) / bottom.toFloat(), 1f) }

    fun layoutsFor(count: Int): List<List<Cell>> = when (count) {
        2 -> listOf(cols(2), rows(2), bigLeft(2, 0.62f))
        3 -> listOf(bigLeft(3), bigTop(3), cols(3), rows(3))
        4 -> listOf(grid(2, 2), bigLeft(4), bigTop(4), rows(4))
        5 -> listOf(twoRows(2, 3), twoRows(3, 2), bigLeft(5, 0.5f), bigTop(5))
        6 -> listOf(grid(2, 3), grid(3, 2), twoRows(3, 3), bigTop(6, 0.55f))
        else -> emptyList()
    }

    /**
     * A cell in pixels on a [width]×[height] collage, with a gap of [gap] pixels between cells and around the edge
     * (half a gap on each side of an inner border, a whole one on the outside, so all gaps look the same).
     */
    fun cellBox(cell: Cell, width: Float, height: Float, gap: Float): Box {
        fun edge(v: Float, size: Float, start: Boolean): Float {
            val outer = if (start) v <= 0.001f else v >= 0.999f
            val inset = if (outer) gap else gap / 2f
            return v * size + if (start) inset else -inset
        }
        val left = edge(cell.left, width, true)
        val top = edge(cell.top, height, true)
        val right = max(left + 1f, edge(cell.right, width, false))
        val bottom = max(top + 1f, edge(cell.bottom, height, false))
        return Box(left, top, right, bottom)
    }

    /**
     * The part of a [imageWidth]×[imageHeight] photo shown in [box], as fractions of the photo (left, top, right,
     * bottom). The photo is scaled to cover the box, times the zoom; the pan moves the visible part across what
     * overflows. Fractions don't depend on the photo's resolution, so a small preview and the full-size save agree.
     */
    fun visiblePart(imageWidth: Float, imageHeight: Float, box: Box, placement: Placement): Box {
        val scale = max(box.width / imageWidth, box.height / imageHeight) * placement.zoom.coerceIn(1f, Placement.MAX_ZOOM)
        val shownW = box.width / scale
        val shownH = box.height / scale
        val spareW = imageWidth - shownW
        val spareH = imageHeight - shownH
        val left = spareW * (1f + placement.panX.coerceIn(-1f, 1f)) / 2f
        val top = spareH * (1f + placement.panY.coerceIn(-1f, 1f)) / 2f
        return Box(left / imageWidth, top / imageHeight, (left + shownW) / imageWidth, (top + shownH) / imageHeight)
    }

    /** A pan by [dx], [dy] pixels on screen, turned into the placement's -1..1 pan. */
    fun pan(placement: Placement, dx: Float, dy: Float, imageWidth: Float, imageHeight: Float, box: Box): Placement {
        val scale = max(box.width / imageWidth, box.height / imageHeight) * placement.zoom
        val overflowX = imageWidth * scale - box.width
        val overflowY = imageHeight * scale - box.height
        // Dragging the photo right shows more of its left side.
        val panX = if (overflowX > 0.5f) placement.panX - 2f * dx / overflowX else 0f
        val panY = if (overflowY > 0.5f) placement.panY - 2f * dy / overflowY else 0f
        return placement.copy(panX = panX.coerceIn(-1f, 1f), panY = panY.coerceIn(-1f, 1f))
    }

    /** Pixel size of the saved collage: [longSide] on the longer side. */
    fun outputSize(aspect: CollageAspect, longSide: Int = 2400): Pair<Int, Int> =
        if (aspect.ratio >= 1f) longSide to (longSide / aspect.ratio).toInt() else (longSide * aspect.ratio).toInt() to longSide

    /** Gap in pixels for a spacing of 0..1 on a collage whose shorter side is [shortSide]. */
    fun gapPx(spacing: Float, shortSide: Float) = spacing.coerceIn(0f, 1f) * shortSide * 0.04f

    /** Corner radius in pixels for a roundness of 0..1, relative to the smallest cell. */
    fun radiusPx(roundness: Float, smallestCellSide: Float) = roundness.coerceIn(0f, 1f) * smallestCellSide * 0.25f

    fun smallestSide(boxes: List<Box>) = boxes.minOfOrNull { min(it.width, it.height) } ?: 0f
}
