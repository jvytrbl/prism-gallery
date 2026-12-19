package com.example.amoledgallery.data.cleanup

import kotlin.math.max

/**
 * What the clean-up remembers about a photo: a 64-bit picture of its rough layout ([dHash], for "looks alike")
 * and how sharp its sharpest part is ([sharpness], for "blurry"). Pure maths on pixel arrays, so it can be tested
 * without a phone.
 */
data class PhotoFingerprint(val dHash: Long, val sharpness: Double) {

    companion object {
        /** Side length of the small square the sharpness is measured on. */
        const val SHARPNESS_SIZE = 256

        /** Photos whose layouts differ in at most this many of the 64 bits count as alike. */
        const val SIMILAR_MAX_DISTANCE = 10

        /**
         * Below this, even the sharpest part of the photo has hardly any fine edges: it is called blurry.
         * Measured on the [SHARPNESS_SIZE] downscale; a slightly soft but usable photo scores well above it.
         */
        const val BLURRY_BELOW = 60.0

        /** Grey level 0..255 of an ARGB pixel (Rec. 601 weights, integer maths). */
        fun luma(argb: Int): Int {
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            return (r * 299 + g * 587 + b * 114) / 1000
        }

        /**
         * Difference hash of a 9×8 picture (row by row, ARGB): each bit says whether a pixel is brighter
         * than its right-hand neighbour. Two photos of the same scene give nearly the same 64 bits, even
         * when exposure, size or compression differ.
         */
        fun dHash(pixels9x8: IntArray): Long {
            require(pixels9x8.size == 9 * 8) { "dHash needs a 9×8 picture" }
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val left = luma(pixels9x8[y * 9 + x])
                    val right = luma(pixels9x8[y * 9 + x + 1])
                    if (left > right) hash = hash or (1L shl bit)
                    bit++
                }
            }
            return hash
        }

        /** How many of the 64 bits differ: 0 = same layout, 32 ≈ unrelated photos. */
        fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

        /**
         * Sharpness of the sharpest part of a picture: the picture is split into 4×4 tiles, and the highest
         * variance of the Laplacian (how strongly brightness bends from pixel to pixel) among them is returned.
         * Taking the best tile keeps a sharp subject in front of a soft background from being called blurry.
         */
        fun sharpness(pixels: IntArray, width: Int, height: Int): Double {
            require(pixels.size == width * height) { "pixel count does not match the size" }
            if (width < 3 || height < 3) return 0.0
            val grey = IntArray(pixels.size) { luma(pixels[it]) }
            val tiles = 4
            var best = 0.0
            for (ty in 0 until tiles) {
                for (tx in 0 until tiles) {
                    val x0 = max(1, tx * width / tiles)
                    val x1 = minOf(width - 1, (tx + 1) * width / tiles)
                    val y0 = max(1, ty * height / tiles)
                    val y1 = minOf(height - 1, (ty + 1) * height / tiles)
                    var n = 0
                    var sum = 0.0
                    var sumSq = 0.0
                    for (y in y0 until y1) {
                        val row = y * width
                        for (x in x0 until x1) {
                            val i = row + x
                            val lap = (grey[i - 1] + grey[i + 1] + grey[i - width] + grey[i + width] - 4 * grey[i]).toDouble()
                            sum += lap
                            sumSq += lap * lap
                            n++
                        }
                    }
                    if (n > 0) {
                        val mean = sum / n
                        best = max(best, sumSq / n - mean * mean)
                    }
                }
            }
            return best
        }
    }
}
