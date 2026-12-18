package com.example.amoledgallery.ui.editor.color

import com.example.amoledgallery.ui.editor.NormalizedRect
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.roundToInt

/**
 * Writes every shader the app compiles, plus sample pictures and CPU-graded reference results, to
 * app/build/shader-check. tools/shader-check/check.sh then compiles the shaders with glslangValidator (GLSL ES
 * 1.00) and renders them on a GPU (WebGL 1, the same shading language) to compare them with the references.
 */
class ShaderExportTest {
    private val out = File(System.getProperty("shaderCheckDir") ?: "build/shader-check")

    @Test
    fun exportShadersAndReferences() {
        out.mkdirs()
        write("editor.vert", ColorEditRenderer.VERTEX_SHADER)
        write("editor.frag", ColorEditRenderer.FRAGMENT_SHADER)
        write("grade_effect.vert", ColorGradeShaders.VERTEX)
        write("grade_effect.frag", ColorGradeShaders.FRAGMENT)
        write("enhance_effect.vert", EnhanceShaders.VERTEX)
        write("enhance_effect.frag", EnhanceShaders.FRAGMENT)

        val samples = mapOf("scene" to scene(), "noisy" to noisy(), "banded" to banded())
        samples.forEach { (name, image) -> image.write(File(out, "$name.rgba")) }

        val crop = NormalizedRect(0.1f, 0.2f, 0.8f, 0.9f)
        val cases = listOf(
            "identity" to ColorGrade(),
            "exposure_up" to ColorGrade(exposure = 0.6f),
            "exposure_down" to ColorGrade(exposure = -0.8f),
            "contrast_brightness" to ColorGrade(contrast = 0.5f, brightness = -0.3f),
            "shadows_highlights" to ColorGrade(shadows = 0.8f, highlights = -0.7f),
            "bw" to ColorGrade(saturation = -1f, contrast = 0.1f),
            "warm_tint" to ColorGrade(warmth = 0.9f, tint = -0.6f, saturation = 0.4f),
            "vignette_fade" to ColorGrade(vignette = 1f, fade = 0.7f),
            "everything" to ColorGrade(0.3f, 0.1f, 0.4f, -0.5f, 0.5f, 0.6f, -0.4f, 0.3f, 0.6f, 0.2f),
        )
        val json = StringBuilder("{\n  \"crop\": [${crop.left}, ${crop.top}, ${crop.right}, ${crop.bottom}],\n  \"cases\": [\n")
        cases.forEachIndexed { i, (name, grade) ->
            val reference = gradeOnCpu(samples.getValue("scene"), grade, crop)
            reference.write(File(out, "ref_$name.rgba"))
            json.append("    {\"name\": \"$name\", \"uniforms\": [${grade.uniformValues().joinToString()}]}")
            json.append(if (i < cases.lastIndex) ",\n" else "\n")
        }
        json.append("  ],\n  \"uniformNames\": [${ColorGrade.UNIFORM_NAMES.joinToString { "\"$it\"" }}],\n")
        json.append("  \"samples\": {${samples.entries.joinToString { (n, img) -> "\"$n\": [${img.width}, ${img.height}]" }}}\n}\n")
        write("cases.json", json.toString())
        assertTrue(File(out, "editor.frag").length() > 0)
    }

    private fun write(name: String, text: String) = File(out, name).writeText(text.trimIndent() + "\n")

    /** The CPU mirror of grade(), with the vignette centred on [crop] like the editor preview. */
    private fun gradeOnCpu(src: Image, grade: ColorGrade, crop: NormalizedRect): Image {
        val w = src.width; val h = src.height
        val dst = Image(w, h)
        val c = FloatArray(3)
        for (y in 0 until h) for (x in 0 until w) {
            val p = src[x, y]
            c[0] = ((p shr 16) and 0xff) / 255f; c[1] = ((p shr 8) and 0xff) / 255f; c[2] = (p and 0xff) / 255f
            val px = ((x + 0.5f) / w - crop.left) / (crop.right - crop.left)
            val py = ((y + 0.5f) / h - crop.top) / (crop.bottom - crop.top)
            grade.apply(c, px, py)
            dst.set(x, y, (0xff shl 24) or ((c[0] * 255f + 0.5f).toInt() shl 16) or ((c[1] * 255f + 0.5f).toInt() shl 8) or (c[2] * 255f + 0.5f).toInt())
        }
        return dst
    }

    private fun rgb(r: Float, g: Float, b: Float): Int =
        (0xff shl 24) or (clamp(r) shl 16) or (clamp(g) shl 8) or clamp(b)

    private fun clamp(v: Float) = (v * 255f).roundToInt().coerceIn(0, 255)

    /** Sky gradient, skin/foliage/colour patches, hard edges and dark shadows. */
    private fun scene(): Image {
        val w = 320; val h = 240
        val img = Image(w, h)
        for (y in 0 until h) for (x in 0 until w) {
            val fy = y / (h - 1f); val fx = x / (w - 1f)
            var color = rgb(0.35f + 0.3f * fy, 0.55f + 0.25f * fy, 0.9f - 0.1f * fy) // sky
            if (fy > 0.6f) color = rgb(0.2f + 0.2f * fx, 0.35f, 0.12f) // grass
            val patch = (x / 40)
            if (y in 30..90 && x in 20..300) {
                color = when (patch % 6) {
                    0 -> rgb(0.85f, 0.65f, 0.55f); 1 -> rgb(0.9f, 0.1f, 0.1f); 2 -> rgb(0.1f, 0.6f, 0.2f)
                    3 -> rgb(0.1f, 0.2f, 0.85f); 4 -> rgb(0.97f, 0.97f, 0.97f); else -> rgb(0.03f, 0.03f, 0.03f)
                }
            }
            if (y in 110..140 && x in 40..280) color = rgb(fx, fx, fx) // grey ramp
            img.set(x, y, color)
        }
        return img
    }

    /** Flat mid-grey with sensor-like noise, and a sharp bar for edge checks. */
    private fun noisy(): Image {
        val w = 256; val h = 192
        val img = Image(w, h)
        val random = Random(42)
        for (y in 0 until h) for (x in 0 until w) {
            val base = if (x in 120..135) 0.85f else 0.45f
            val n = (random.nextGaussian() * 0.04).toFloat()
            img.set(x, y, rgb(base + n, base + n * 0.8f, base + n * 1.1f))
        }
        return img
    }

    /** A dark-blue sky gradient quantised to visible steps, as in a strongly compressed video. */
    private fun banded(): Image {
        val w = 256; val h = 192
        val img = Image(w, h)
        for (y in 0 until h) for (x in 0 until w) {
            val t = x / (w - 1f)
            val step = (t * 14f).toInt() / 14f
            img.set(x, y, rgb(0.05f + 0.15f * step, 0.12f + 0.2f * step, 0.3f + 0.3f * step))
        }
        return img
    }

    /** An ARGB picture, written as raw RGBA bytes (the checker reads it into a WebGL texture). */
    class Image(val width: Int, val height: Int) {
        private val px = IntArray(width * height)
        operator fun get(x: Int, y: Int) = px[y * width + x]
        fun set(x: Int, y: Int, argb: Int) { px[y * width + x] = argb }
        fun write(file: File) {
            val bytes = ByteArray(px.size * 4)
            px.forEachIndexed { i, p ->
                bytes[i * 4] = (p shr 16).toByte(); bytes[i * 4 + 1] = (p shr 8).toByte()
                bytes[i * 4 + 2] = p.toByte(); bytes[i * 4 + 3] = (p ushr 24).toByte()
            }
            file.writeBytes(bytes)
        }
    }
}
