package com.example.amoledgallery.ui.editor.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/**
 * Writes GIFs and reads them back with the JDK's own GIF decoder (javax.imageio), an independent implementation.
 * Android's unit-test classpath doesn't expose javax.imageio at compile time, so it is called by reflection.
 */
class GifEncoderTest {

    private class Decoded(private val image: Any) {
        fun getRGB(x: Int, y: Int): Int =
            Class.forName("java.awt.image.BufferedImage").getMethod("getRGB", Int::class.java, Int::class.java).invoke(image, x, y) as Int
    }

    // Methods are looked up on the public API types: the JDK's reader classes themselves aren't exported.
    private val readerType: Class<*> get() = Class.forName("javax.imageio.ImageReader")

    private fun reader(gif: ByteArray): Any {
        val imageIO = Class.forName("javax.imageio.ImageIO")
        val readers = imageIO.getMethod("getImageReadersByFormatName", String::class.java).invoke(null, "gif") as Iterator<*>
        val reader = readers.next()!!
        val stream = imageIO.getMethod("createImageInputStream", Any::class.java).invoke(null, ByteArrayInputStream(gif))
        readerType.getMethod("setInput", Any::class.java).invoke(reader, stream)
        return reader
    }

    private fun frameCount(reader: Any) =
        readerType.getMethod("getNumImages", Boolean::class.java).invoke(reader, true) as Int

    private fun decodeFrames(gif: ByteArray): List<Decoded> {
        val reader = reader(gif)
        val read = readerType.getMethod("read", Int::class.java)
        return (0 until frameCount(reader)).map { Decoded(read.invoke(reader, it)!!) }
    }

    /** The delay of each frame in hundredths of a second, from the GIF's graphic control extensions. */
    private fun delays(gif: ByteArray): List<Int> {
        val reader = reader(gif)
        return (0 until frameCount(reader)).map { i ->
            val metadata = readerType.getMethod("getImageMetadata", Int::class.java).invoke(reader, i)!!
            val root = Class.forName("javax.imageio.metadata.IIOMetadata").getMethod("getAsTree", String::class.java).invoke(metadata, "javax_imageio_gif_image_1.0") as org.w3c.dom.Element
            (root.getElementsByTagName("GraphicControlExtension").item(0) as org.w3c.dom.Element).getAttribute("delayTime").toInt()
        }
    }

    private fun encode(width: Int, height: Int, frames: List<IntArray>, delayMs: Double = 1000.0 / 15): ByteArray {
        val bytes = ByteArrayOutputStream()
        GifEncoder(bytes).apply {
            start(width, height)
            frames.forEach { addFrame(it, delayMs) }
            finish()
        }
        return bytes.toByteArray()
    }


    @Test
    fun fewColoursComeBackExactly() {
        val w = 40; val h = 30
        val colours = intArrayOf(0xFF0000, 0x00FF00, 0x0000FF, 0xFFFFFF, 0x000000, 0x808080)
        val frame = IntArray(w * h) { i -> (0xFF shl 24) or colours[(i / 7 + i % w / 5) % colours.size] }
        val image = decodeFrames(encode(w, h, listOf(frame))).single()
        for (i in frame.indices) {
            assertEquals("pixel $i", frame[i] and 0xF8F8F8, image.getRGB(i % w, i / w) and 0xF8F8F8)
        }
    }

    @Test
    fun noisyFramesForceTableResetsAndStillDecode() {
        // Random pixels fill the 4096-code table many times, exercising the clear code and every code width.
        val w = 320; val h = 240
        val random = Random(7)
        val frames = List(3) { IntArray(w * h) { (0xFF shl 24) or random.nextInt(0x1000000) } }
        val decoded = decodeFrames(encode(w, h, frames))
        assertEquals(3, decoded.size)
        // Each pixel lands close to its original colour (256-colour palette over random colours).
        var error = 0L
        for (i in 0 until w * h step 97) {
            val a = frames[1][i]; val b = decoded[1].getRGB(i % w, i / w)
            error += Math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
        }
        assertTrue("mean green error ${error / (w * h / 97)}", error / (w * h / 97) < 40)
    }

    @Test
    fun smoothGradientStaysClose() {
        val w = 256; val h = 64
        val frame = IntArray(w * h) { i -> val x = i % w; (0xFF shl 24) or (x shl 16) or ((255 - x) shl 8) or (x / 2) }
        val image = decodeFrames(encode(w, h, listOf(frame))).single()
        for (x in 0 until w step 5) {
            val got = image.getRGB(x, 10)
            assertTrue("x=$x", Math.abs(((got shr 16) and 0xFF) - x) <= 12)
        }
    }

    @Test
    fun delaysAverageToFifteenFramesPerSecond() {
        val w = 8; val h = 8
        val frames = List(15) { f -> IntArray(w * h) { (0xFF shl 24) or (f * 16 shl 8) } }
        val all = delays(encode(w, h, frames))
        assertEquals(15, all.size)
        assertEquals(100, all.sum()) // 15 frames take one second
    }
}
