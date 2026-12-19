package com.example.amoledgallery.ui.collage

import com.example.amoledgallery.ui.editor.Straighten
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CollageLayoutTest {

    @Test
    fun everyCountFromTwoToSixHasLayoutsWithThatManyCellsCoveringTheCanvas() {
        for (n in 2..6) {
            val layouts = CollageLayout.layoutsFor(n)
            assertTrue("layouts for $n", layouts.size >= 3)
            layouts.forEach { cells ->
                assertEquals(n, cells.size)
                val area = cells.sumOf { ((it.right - it.left) * (it.bottom - it.top)).toDouble() }
                assertEquals("cells of a $n-layout fill the canvas once", 1.0, area, 1e-4)
            }
        }
    }

    @Test
    fun gapsAreEqualBetweenCellsAndAtTheEdges() {
        val cells = CollageLayout.layoutsFor(2).first() // side by side
        val a = CollageLayout.cellBox(cells[0], 1000f, 500f, 20f)
        val b = CollageLayout.cellBox(cells[1], 1000f, 500f, 20f)
        assertEquals(20f, a.left, 0.01f)
        assertEquals(20f, b.left - a.right, 0.01f)
        assertEquals(20f, 1000f - b.right, 0.01f)
        assertEquals(20f, a.top, 0.01f)
    }

    @Test
    fun visiblePartIsCentredAtRestAndReachesTheEdgesWhenPanned() {
        val box = Box(0f, 0f, 100f, 100f)
        // A 200×100 photo in a square cell: the middle half is shown.
        val centre = CollageLayout.visiblePart(200f, 100f, box, Placement())
        assertEquals(0.25f, centre.left, 1e-4f); assertEquals(0.75f, centre.right, 1e-4f)
        assertEquals(0f, centre.top, 1e-4f); assertEquals(1f, centre.bottom, 1e-4f)
        val left = CollageLayout.visiblePart(200f, 100f, box, Placement(panX = -1f))
        assertEquals(0f, left.left, 1e-4f)
        val right = CollageLayout.visiblePart(200f, 100f, box, Placement(panX = 1f))
        assertEquals(1f, right.right, 1e-4f)
        // Zoom 2: a quarter of the width and half the height.
        val zoomed = CollageLayout.visiblePart(200f, 100f, box, Placement(zoom = 2f))
        assertEquals(0.25f, zoomed.right - zoomed.left, 1e-4f)
        assertEquals(0.5f, zoomed.bottom - zoomed.top, 1e-4f)
    }

    @Test
    fun panFollowsTheFingerAndStopsAtTheEdge() {
        val box = Box(0f, 0f, 100f, 100f)
        // Photo shown at 100×50 → 200×100 on screen: 100 px of overflow sideways, none up and down.
        val moved = CollageLayout.pan(Placement(), dx = 25f, dy = 40f, imageWidth = 200f, imageHeight = 100f, box = box)
        assertEquals(-0.5f, moved.panX, 1e-4f) // dragged right: more of the left side
        assertEquals(0f, moved.panY, 1e-4f)
        val far = CollageLayout.pan(Placement(), dx = 500f, dy = 0f, imageWidth = 200f, imageHeight = 100f, box = box)
        assertEquals(-1f, far.panX, 1e-4f)
    }

    @Test
    fun outputSizeKeepsTheProportions() {
        assertEquals(2400 to 2400, CollageLayout.outputSize(CollageAspect.SQUARE))
        assertEquals(1920 to 2400, CollageLayout.outputSize(CollageAspect.PORTRAIT))
        assertEquals(1350 to 2400, CollageLayout.outputSize(CollageAspect.STORY))
    }

    @Test
    fun straightenZoomJustCoversTheFrame() {
        assertEquals(1f, Straighten.coverScale(400f, 300f, 0f), 0f)
        for (degrees in listOf(5f, -12f, 30f, 45f)) {
            val w = 400f; val h = 300f
            val s = Straighten.coverScale(w, h, degrees)
            // Each corner of the frame, turned back by the tilt, lies inside the zoomed picture.
            val r = Math.toRadians(degrees.toDouble())
            for ((x, y) in listOf(w / 2 to h / 2, -w / 2 to h / 2, w / 2 to -h / 2, -w / 2 to -h / 2)) {
                val px = x * cos(r) + y * sin(r)
                val py = -x * sin(r) + y * cos(r)
                assertTrue("$degrees°: x $px", kotlin.math.abs(px) <= s * w / 2 + 0.01)
                assertTrue("$degrees°: y $py", kotlin.math.abs(py) <= s * h / 2 + 0.01)
            }
            // …and no less zoom would do.
            val less = s * 0.99f
            val tooTight = listOf(w / 2 to h / 2, -w / 2 to h / 2).any { (x, y) ->
                kotlin.math.abs(x * cos(r) + y * sin(r)) > less * w / 2 || kotlin.math.abs(-x * sin(r) + y * cos(r)) > less * h / 2
            }
            assertTrue("$degrees° zoom is minimal", tooTight)
        }
    }
}
