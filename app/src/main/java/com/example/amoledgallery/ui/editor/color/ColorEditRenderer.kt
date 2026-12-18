// Uses the shader functions adapted from LivePaper (Apache-2.0); the one-pass enhance() → grade() order follows
// LivePaper's EDITOR_FRAGMENT_SHADER_SRC (VideoFrameRenderer.kt).

package com.example.amoledgallery.ui.editor.color

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import com.example.amoledgallery.ui.editor.NormalizedRect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

/**
 * Offscreen OpenGL ES 2.0 renderer for photos and the editor's preview: uploads a bitmap, runs [Enhance.GLSL]
 * on the source picture and then [ColorGrade.GLSL] in one pass, and reads the result back into a new bitmap.
 *
 * Not thread-safe: the EGL context is bound to the thread that created it, so every call (including
 * [release]) must come from that thread. [ColorEditPipeline] takes care of that.
 */
internal class ColorEditRenderer private constructor(
    private val display: EGLDisplay,
    private val context: EGLContext,
    private val surface: EGLSurface,
    private val program: Int,
    val maxTextureSize: Int
) {
    private val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
    private val uTex = GLES20.glGetUniformLocation(program, "uTex")
    private val uSrc = GLES20.glGetUniformLocation(program, "uSrc")
    private val uPos = GLES20.glGetUniformLocation(program, "uPos")
    private val uTexel = GLES20.glGetUniformLocation(program, "uTexel")
    private val uSharpen = GLES20.glGetUniformLocation(program, "uSharpen")
    private val uDenoise = GLES20.glGetUniformLocation(program, "uDenoise")
    private val uDeband = GLES20.glGetUniformLocation(program, "uDeband")
    private val gradeUniforms = ColorGrade.UNIFORM_NAMES.map { GLES20.glGetUniformLocation(program, it) }

    private val quad: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0)
    }

    /** The texture of the last uploaded bitmap, reused while the same bitmap is rendered again (slider drags). */
    private var sourceTexture = 0
    private var uploaded: Bitmap? = null
    private var uploadedGeneration = -1

    /** Color space of the uploaded pixels; the output is labelled with it (Display P3 photos stay P3). */
    private var uploadedColorSpace: ColorSpace? = null

    /**
     * Renders [source] with [edit] into a new [outWidth]×[outHeight] ARGB_8888 bitmap.
     *
     * @param src the part of [source] to draw, in 0..1 (the crop when exporting, the whole picture for previews).
     * @param pos the region whose corners are the output frame's 0..1 for the grade's position-dependent parts
     *   (the vignette): the crop, so the vignette fits the final picture in the preview, too.
     * @param texel the enhance kernel's step, see [Enhance.texelFor].
     */
    fun render(
        source: Bitmap,
        edit: ColorEdit,
        src: NormalizedRect,
        pos: NormalizedRect,
        outWidth: Int,
        outHeight: Int,
        texel: FloatArray
    ): Bitmap {
        require(outWidth in 1..maxTextureSize && outHeight in 1..maxTextureSize) { "output too large for this GPU" }
        require(source.width <= maxTextureSize && source.height <= maxTextureSize) { "source too large for this GPU" }
        upload(source)

        val target = IntArray(1)
        GLES20.glGenTextures(1, target, 0)
        val framebuffer = IntArray(1)
        GLES20.glGenFramebuffers(1, framebuffer, 0)
        try {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, target[0])
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, outWidth, outHeight, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            setTextureParameters(GLES20.GL_NEAREST)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffer[0])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, target[0], 0)
            check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) { "framebuffer incomplete" }

            GLES20.glViewport(0, 0, outWidth, outHeight)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sourceTexture)
            GLES20.glUniform1i(uTex, 0)
            GLES20.glUniform4f(uSrc, src.left, src.top, src.right - src.left, src.bottom - src.top)
            GLES20.glUniform4f(uPos, pos.left, pos.top, (pos.right - pos.left).coerceAtLeast(1e-4f), (pos.bottom - pos.top).coerceAtLeast(1e-4f))
            GLES20.glUniform2f(uTexel, texel[0], texel[1])
            GLES20.glUniform1f(uSharpen, edit.enhance.sharpen)
            GLES20.glUniform1f(uDenoise, edit.enhance.denoise)
            GLES20.glUniform1f(uDeband, edit.enhance.deband)
            val values = edit.grade.uniformValues()
            gradeUniforms.forEachIndexed { i, location -> GLES20.glUniform1f(location, values[i]) }
            GLES20.glEnableVertexAttribArray(aPosition)
            GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, quad)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(aPosition)
            checkGl("draw")
            return readBack(outWidth, outHeight, uploadedColorSpace)
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glDeleteFramebuffers(1, framebuffer, 0)
            GLES20.glDeleteTextures(1, target, 0)
        }
    }

    /**
     * Reads the framebuffer in bands of rows, so a 4096 px photo needs only a small extra buffer. Row 0 of the
     * framebuffer is the top of the picture (texture coordinate 0 is the bitmap's first row, and the shader
     * keeps that orientation), so no flip is needed.
     */
    private fun readBack(width: Int, height: Int, colorSpace: ColorSpace?): Bitmap {
        // The shader works on the encoded values, so the result is in the source's color space.
        val space = colorSpace?.takeIf { it.model == ColorSpace.Model.RGB } ?: ColorSpace.get(ColorSpace.Named.SRGB)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, true, space)
        val band = (BAND_PIXELS / width).coerceIn(1, height)
        val buffer = ByteBuffer.allocateDirect(width * band * 4).order(ByteOrder.LITTLE_ENDIAN)
        val ints: IntBuffer = buffer.asIntBuffer()
        val row = IntArray(width * band)
        var y = 0
        while (y < height) {
            val rows = minOf(band, height - y)
            buffer.position(0)
            GLES20.glReadPixels(0, y, width, rows, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
            ints.position(0)
            ints.get(row, 0, width * rows)
            // RGBA bytes read as little-endian ints are 0xAABBGGRR; Bitmap wants 0xAARRGGBB (unpremultiplied).
            for (i in 0 until width * rows) {
                val p = row[i]
                row[i] = (p and 0xff00ff00.toInt()) or ((p and 0xff) shl 16) or ((p shr 16) and 0xff)
            }
            out.setPixels(row, 0, width, 0, y, width, rows)
            y += rows
        }
        checkGl("read")
        return out
    }

    private fun upload(source: Bitmap) {
        if (uploaded === source && uploadedGeneration == source.generationId && sourceTexture != 0) return
        if (sourceTexture == 0) {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            sourceTexture = ids[0]
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sourceTexture)
        setTextureParameters(GLES20.GL_LINEAR)
        val bitmap = if (source.config == Bitmap.Config.ARGB_8888) source else source.copy(Bitmap.Config.ARGB_8888, false)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        uploadedColorSpace = bitmap.colorSpace
        if (bitmap !== source) bitmap.recycle()
        checkGl("upload")
        uploaded = source
        uploadedGeneration = source.generationId
    }

    /** Forgets the cached source texture (when the editor closes or a different picture is shown). */
    fun forgetSource() {
        if (sourceTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(sourceTexture), 0)
        sourceTexture = 0
        uploaded = null
    }

    private fun setTextureParameters(filter: Int) {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    fun release() {
        runCatching { forgetSource() }
        runCatching { GLES20.glDeleteProgram(program) }
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surface)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglTerminate(display)
    }

    companion object {
        private const val TAG = "ColorEditRenderer"

        /** Pixels read back per glReadPixels call (1 M pixels = 4 MB). */
        private const val BAND_PIXELS = 1 shl 20

        const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            varying vec2 vUv;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vUv = aPosition * 0.5 + 0.5;
            }
        """

        /**
         * `uSrc`: the drawn part of the texture (x, y, width, height in 0..1); `uPos`: the region that is the
         * grade's 0..1 frame. Bitmaps are premultiplied; colors are unpremultiplied before enhancing and
         * grading, and written unpremultiplied (Bitmap.setPixels premultiplies them again).
         */
        const val FRAGMENT_SHADER = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uTex;
            uniform vec4 uSrc;
            uniform vec4 uPos;
            varying vec2 vUv;
            vec3 unpremultiply(vec4 s) { return s.a > 0.0 ? s.rgb / s.a : vec3(0.0); }
            #define SAMPLE(p) unpremultiply(texture2D(uTex, p))
        """ + Enhance.GLSL + ColorGrade.GLSL + """
            void main() {
                vec2 uv = uSrc.xy + vUv * uSrc.zw;
                vec3 c = enhance(uv);
                vec2 pos = (uv - uPos.xy) / uPos.zw;
                gl_FragColor = vec4(grade(c, pos), texture2D(uTex, uv).a);
            }
        """

        /** Sets up EGL and compiles the program; null (and logged) when this device can't. */
        fun create(): ColorEditRenderer? {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
            var context: EGLContext = EGL14.EGL_NO_CONTEXT
            var surface: EGLSurface = EGL14.EGL_NO_SURFACE
            try {
                val configs = arrayOfNulls<EGLConfig>(1)
                val count = IntArray(1)
                val attributes = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE
                )
                check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) { "no EGL config" }
                val config = configs[0]!!
                context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
                check(context != EGL14.EGL_NO_CONTEXT) { "no EGL context" }
                surface = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
                check(surface != EGL14.EGL_NO_SURFACE) { "no pbuffer" }
                check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }

                val program = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
                val maxSize = IntArray(1)
                GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxSize, 0)
                val maxRenderbuffer = IntArray(1)
                GLES20.glGetIntegerv(GLES20.GL_MAX_RENDERBUFFER_SIZE, maxRenderbuffer, 0)
                val viewport = IntArray(2)
                GLES20.glGetIntegerv(GLES20.GL_MAX_VIEWPORT_DIMS, viewport, 0)
                val limit = minOf(maxSize[0], maxRenderbuffer[0].takeIf { it > 0 } ?: maxSize[0], viewport[0].takeIf { it > 0 } ?: maxSize[0])
                return ColorEditRenderer(display, context, surface, program, limit)
            } catch (e: Exception) {
                Log.w(TAG, "OpenGL color pipeline unavailable, using the CPU fallback", e)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
                return null
            }
        }

        private fun linkProgram(vertexSource: String, fragmentSource: String): Int {
            val vertex = compile(GLES20.GL_VERTEX_SHADER, vertexSource)
            val fragment = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vertex)
            GLES20.glAttachShader(program, fragment)
            GLES20.glLinkProgram(program)
            GLES20.glDeleteShader(vertex)
            GLES20.glDeleteShader(fragment)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES20.glGetProgramInfoLog(program)
                GLES20.glDeleteProgram(program)
                error("link failed: $log")
            }
            return program
        }

        private fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                error("compile failed: $log")
            }
            return shader
        }

        private fun checkGl(step: String) {
            val error = GLES20.glGetError()
            check(error == GLES20.GL_NO_ERROR) { "GL error 0x${Integer.toHexString(error)} at $step" }
        }
    }
}
