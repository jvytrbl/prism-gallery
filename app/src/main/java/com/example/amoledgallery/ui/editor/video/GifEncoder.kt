package com.example.amoledgallery.ui.editor.video

import java.io.OutputStream

/**
 * A small animated-GIF writer: each frame gets its own 256-colour palette (median cut over a 15-bit colour
 * histogram) and is compressed with GIF's LZW. Pure Kotlin on ARGB pixel arrays, so it needs no library and can
 * be tested without a phone. Frames must all have the size given to [start].
 */
class GifEncoder(private val out: OutputStream) {

    private var width = 0
    private var height = 0
    private var started = false
    /** Carried rounding of the frame delays, so 15 fps averages out exactly (7, 7, 6, … hundredths). */
    private var delayRemainder = 0.0

    fun start(width: Int, height: Int) {
        require(width in 1..65535 && height in 1..65535)
        this.width = width
        this.height = height
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        out.write(0x70) // no global colour table, 8 bits of colour resolution
        out.write(0)    // background colour index
        out.write(0)    // pixel aspect ratio
        // NETSCAPE2.0 application extension: loop for ever.
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))
        started = true
    }

    /** Adds a frame shown for [delayMs] milliseconds. */
    fun addFrame(argb: IntArray, delayMs: Double) {
        check(started) { "start() first" }
        require(argb.size == width * height) { "frame size differs" }
        val palette = GifQuantizer.palette(argb)
        val indices = GifQuantizer.map(argb, palette)

        // Graphic control extension: delay in hundredths of a second, no transparency, no disposal.
        val exact = delayMs / 10.0 + delayRemainder
        val delay = exact.toInt().coerceIn(2, 65535)
        delayRemainder = exact - delay
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x00))
        writeShort(delay)
        out.write(byteArrayOf(0x00, 0x00))

        // Image descriptor with a local colour table of 256 entries.
        out.write(0x2C)
        writeShort(0); writeShort(0)
        writeShort(width); writeShort(height)
        out.write(0x87)
        val table = ByteArray(256 * 3)
        for (i in palette.indices) {
            table[i * 3] = (palette[i] shr 16).toByte()
            table[i * 3 + 1] = (palette[i] shr 8).toByte()
            table[i * 3 + 2] = palette[i].toByte()
        }
        out.write(table)
        Lzw.write(out, indices, minCodeSize = 8)
    }

    fun finish() {
        if (started) out.write(0x3B)
        out.flush()
    }

    private fun writeShort(value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }
}

/** Chooses up to 256 colours for a frame and maps every pixel to the nearest of them. */
object GifQuantizer {

    private fun key15(argb: Int): Int = ((argb shr 9) and 0x7C00) or ((argb shr 6) and 0x03E0) or ((argb shr 3) and 0x001F)

    /** Up to 256 RGB colours (0xRRGGBB), found by median cut over the frame's 15-bit histogram. */
    fun palette(argb: IntArray): IntArray {
        val histogram = IntArray(32768)
        for (p in argb) histogram[key15(p)]++
        val colours = (0 until 32768).filter { histogram[it] > 0 }.toIntArray()
        if (colours.size <= 256) return IntArray(colours.size) { expand(colours[it]) }

        // Boxes of colours; always split the box with the most pixels along its widest channel.
        val boxes = ArrayList<IntArray>()
        boxes += colours
        while (boxes.size < 256) {
            var best = -1
            var bestWeight = -1L
            for (i in boxes.indices) {
                if (boxes[i].size < 2) continue
                val weight = boxes[i].sumOf { histogram[it].toLong() }
                if (weight > bestWeight) { bestWeight = weight; best = i }
            }
            if (best < 0) break
            val box = boxes.removeAt(best)
            val channel = widestChannel(box)
            val sorted = box.sortedBy { channelOf(it, channel) }
            // Split where half of the box's pixels lie on each side.
            var running = 0L
            var cut = 1
            for (i in sorted.indices) {
                running += histogram[sorted[i]]
                if (running * 2 >= bestWeight) { cut = (i + 1).coerceIn(1, sorted.size - 1); break }
            }
            boxes += sorted.subList(0, cut).toIntArray()
            boxes += sorted.subList(cut, sorted.size).toIntArray()
        }
        // Each box's colour is the pixel-weighted mean of its colours.
        return IntArray(boxes.size) { i ->
            var r = 0L; var g = 0L; var b = 0L; var n = 0L
            for (c in boxes[i]) {
                val w = histogram[c].toLong()
                r += ((c shr 10) and 31) * w; g += ((c shr 5) and 31) * w; b += (c and 31) * w; n += w
            }
            val rr = ((r * 255) / (31 * n)).toInt(); val gg = ((g * 255) / (31 * n)).toInt(); val bb = ((b * 255) / (31 * n)).toInt()
            (rr shl 16) or (gg shl 8) or bb
        }
    }

    /** Palette index of every pixel (nearest colour, remembered per 15-bit colour). */
    fun map(argb: IntArray, palette: IntArray): ByteArray {
        val cache = IntArray(32768) { -1 }
        val result = ByteArray(argb.size)
        for (i in argb.indices) {
            val key = key15(argb[i])
            var index = cache[key]
            if (index < 0) {
                index = nearest(expand(key), palette)
                cache[key] = index
            }
            result[i] = index.toByte()
        }
        return result
    }

    private fun nearest(rgb: Int, palette: IntArray): Int {
        val r = (rgb shr 16) and 0xFF; val g = (rgb shr 8) and 0xFF; val b = rgb and 0xFF
        var best = 0
        var bestDistance = Int.MAX_VALUE
        for (i in palette.indices) {
            val p = palette[i]
            val dr = r - ((p shr 16) and 0xFF); val dg = g - ((p shr 8) and 0xFF); val db = b - (p and 0xFF)
            // Weighted towards green, as the eye is.
            val d = 2 * dr * dr + 4 * dg * dg + 3 * db * db
            if (d < bestDistance) { bestDistance = d; best = i }
        }
        return best
    }

    private fun expand(key: Int): Int {
        val r = (key shr 10) and 31; val g = (key shr 5) and 31; val b = key and 31
        return ((r shl 3 or (r shr 2)) shl 16) or ((g shl 3 or (g shr 2)) shl 8) or (b shl 3 or (b shr 2))
    }

    private fun channelOf(key: Int, channel: Int) = when (channel) { 0 -> (key shr 10) and 31; 1 -> (key shr 5) and 31; else -> key and 31 }

    private fun widestChannel(box: IntArray): Int {
        var best = 0
        var bestRange = -1
        for (channel in 0..2) {
            var lo = 31; var hi = 0
            for (c in box) { val v = channelOf(c, channel); if (v < lo) lo = v; if (v > hi) hi = v }
            if (hi - lo > bestRange) { bestRange = hi - lo; best = channel }
        }
        return best
    }
}

/** GIF's variable-length LZW, written as data sub-blocks of at most 255 bytes. */
internal object Lzw {
    private const val MAX_BITS = 12
    private const val TABLE_SIZE = 5003 // a prime a little above 4096, for open-addressing hashing

    fun write(out: OutputStream, pixels: ByteArray, minCodeSize: Int) {
        out.write(minCodeSize)
        val clear = 1 shl minCodeSize
        val end = clear + 1
        val keys = IntArray(TABLE_SIZE) { -1 }
        val codes = IntArray(TABLE_SIZE)
        var nextCode = end + 1
        var codeSize = minCodeSize + 1

        val block = ByteArray(255)
        var blockLength = 0
        var bitBuffer = 0
        var bitCount = 0
        fun flushBlock() {
            if (blockLength > 0) { out.write(blockLength); out.write(block, 0, blockLength); blockLength = 0 }
        }
        fun emit(code: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                block[blockLength++] = bitBuffer.toByte()
                if (blockLength == 255) flushBlock()
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }

        emit(clear)
        if (pixels.isEmpty()) {
            emit(end)
        } else {
            var prefix = pixels[0].toInt() and 0xFF
            for (i in 1 until pixels.size) {
                val c = pixels[i].toInt() and 0xFF
                val key = (prefix shl 8) or c
                var h = ((c shl 4) xor prefix) % TABLE_SIZE
                if (h < 0) h += TABLE_SIZE
                val step = if (h == 0) 1 else TABLE_SIZE - h
                var found = -1
                while (keys[h] != -1) {
                    if (keys[h] == key) { found = codes[h]; break }
                    h -= step
                    if (h < 0) h += TABLE_SIZE
                }
                if (found >= 0) {
                    prefix = found
                    continue
                }
                emit(prefix)
                if (nextCode < (1 shl MAX_BITS)) {
                    keys[h] = key
                    codes[h] = nextCode
                    // A new code that no longer fits grows the code width, as the decoder will.
                    if (nextCode == (1 shl codeSize) && codeSize < MAX_BITS) codeSize++
                    nextCode++
                } else {
                    // Table full: start again.
                    emit(clear)
                    keys.fill(-1)
                    nextCode = end + 1
                    codeSize = minCodeSize + 1
                }
                prefix = c
            }
            emit(prefix)
            emit(end)
        }
        if (bitCount > 0) {
            block[blockLength++] = bitBuffer.toByte()
            if (blockLength == 255) flushBlock()
        }
        flushBlock()
        out.write(0) // block terminator
    }
}
