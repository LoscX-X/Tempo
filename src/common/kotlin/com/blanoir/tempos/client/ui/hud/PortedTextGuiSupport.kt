package com.blanoir.tempos.client.ui.hud

import com.blanoir.tempos.client.ui.paint.UiBackend
import com.blanoir.tempos.client.ui.paint.UiPainter
import com.blanoir.tempos.client.ui.paint.UiTexture
import com.google.gson.JsonParser
import javax.imageio.ImageIO
import org.lwjgl.system.MemoryUtil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Reads only bundled font JSON/PNG data. Neither reference client's classes or shaders are loaded. */
internal class PortedTextGuiFont(backend: UiBackend, val face: String, val size: Float) : AutoCloseable {
    private data class Glyph(
        val advance: Float, val left: Float, val top: Float, val width: Float, val height: Float,
        val u0: Float, val v0: Float, val u1: Float, val v1: Float,
    )

    private val glyphs = HashMap<Int, Glyph>()
    private val kernings = HashMap<Long, Float>()
    private val texture: UiTexture
    private val ascender: Float
    private val lineHeight: Float

    init {
        val path = "/assets/tempos/hud/astralis-fonts/$face"
        val json = requireNotNull(javaClass.getResourceAsStream("$path.json")).reader(Charsets.UTF_8)
            .use { JsonParser.parseReader(it).asJsonObject }
        val atlas = json.getAsJsonObject("atlas")
        val metrics = json.getAsJsonObject("metrics")
        ascender = metrics["ascender"].asFloat
        lineHeight = metrics["lineHeight"].asFloat
        val width = atlas["width"].asInt
        val height = atlas["height"].asInt
        for (element in json.getAsJsonArray("glyphs")) {
            val glyph = element.asJsonObject
            val plane = glyph.getAsJsonObject("planeBounds")
            val uv = glyph.getAsJsonObject("atlasBounds")
            val key = glyph["unicode"].asInt
            glyphs[key] =
                if (plane == null || uv == null) Glyph(glyph["advance"].asFloat, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
                else Glyph(glyph["advance"].asFloat,
                    plane["left"].asFloat, plane["top"].asFloat,
                    plane["right"].asFloat - plane["left"].asFloat,
                    plane["top"].asFloat - plane["bottom"].asFloat,
                    uv["left"].asFloat / width, 1f - uv["top"].asFloat / height,
                    uv["right"].asFloat / width, 1f - uv["bottom"].asFloat / height)
        }
        json.getAsJsonArray("kerning")?.forEach {
            val pair = it.asJsonObject
            kernings[pairKey(pair["unicode1"].asInt, pair["unicode2"].asInt)] = pair["advance"].asFloat
        }
        val picture = requireNotNull(javaClass.getResourceAsStream("$path.png"))
            .use { requireNotNull(ImageIO.read(it)) }
        require(picture.width == width && picture.height == height)
        val rgba = MemoryUtil.memAlloc(width * height * 4)
        // Evaluate the source distance atlas at the requested physical em size once per font change.
        // The existing painter receives an ordinary coverage atlas, so no source GPU program is needed.
        val range = max(1f, atlas["distanceRange"].asFloat * size / atlas["size"].asFloat)
        try {
            for (y in 0 until height) for (x in 0 until width) {
                val rgb = picture.getRGB(x, y)
                val red = rgb ushr 16 and 255
                val green = rgb ushr 8 and 255
                val blue = rgb and 255
                val median = max(min(red, green), min(max(red, green), blue)) / 255f
                val coverage = ((median - .5f) * range + .5f).coerceIn(0f, 1f)
                rgba.put(255.toByte()).put(255.toByte()).put(255.toByte()).put((coverage * 255f).toInt().toByte())
            }
            rgba.flip()
            val uploaded = backend.createTexture(width, height)
            try {
                uploaded.update(0, 0, width, height, rgba)
            } catch (failure: Throwable) {
                uploaded.close()
                throw failure
            }
            texture = uploaded
        } finally {
            MemoryUtil.memFree(rgba)
        }
    }

    fun width(text: String): Float {
        var result = 0f
        var previous = -1
        for (codePoint in text.codePoints().toArray()) {
            val glyph = glyphs[codePoint] ?: glyphs['?'.code] ?: continue
            result += ((kernings[pairKey(previous, codePoint)] ?: 0f) + glyph.advance) * size
            previous = codePoint
        }
        return result
    }

    fun baseline(canvas: UiPainter, text: String, x: Float, baseline: Float, color: Int, shadow: Float = 0f, shadowColor: Int? = null) {
        if (shadow > 0f) draw(canvas, text, x + shadow, baseline + shadow,
            shadowColor ?: ((color and 0xFF000000.toInt()) or ((color and 0xFCFCFC) ushr 2)))
        draw(canvas, text, x, baseline, color)
    }

    fun text(canvas: UiPainter, text: String, x: Float, top: Float, color: Int, shadow: Float = 0f, shadowColor: Int? = null) =
        baseline(canvas, text, x, top + ascender * size, color, shadow, shadowColor)

    fun centered(canvas: UiPainter, text: String, x: Float, top: Float, rowHeight: Float, color: Int, shadow: Float = 0f) =
        baseline(canvas, text, x, top + (rowHeight - lineHeight * size) * .5f + ascender * size, color, shadow)

    private fun draw(canvas: UiPainter, text: String, x: Float, baseline: Float, color: Int) {
        var cursor = x
        var previous = -1
        for (codePoint in text.codePoints().toArray()) {
            val glyph = glyphs[codePoint] ?: glyphs['?'.code] ?: continue
            cursor += (kernings[pairKey(previous, codePoint)] ?: 0f) * size
            if (glyph.width > 0f) {
                canvas.image(texture, cursor + glyph.left * size, baseline - glyph.top * size,
                    glyph.width * size, glyph.height * size, glyph.u0, glyph.v0, glyph.u1, glyph.v1, color)
            }
            cursor += glyph.advance * size
            previous = codePoint
        }
    }

    override fun close() = texture.close()

    private fun pairKey(first: Int, second: Int) = (first.toLong() shl 32) or (second.toLong() and 0xFFFFFFFFL)
}

/** The two sources use fixed-duration EASE_OUT_EXPO transitions, including when a target changes mid-slide. */
internal class PortedTextGuiTween(private val duration: Double, initial: Float = 0f) {
    var value = initial
        private set
    private var from = initial
    private var target = initial
    private var elapsed = duration
    fun update(requested: Float, delta: Double): Float {
        if (target != requested) {
            from = value
            target = requested
            elapsed = 0.0
        }
        elapsed = (elapsed + delta.coerceAtLeast(0.0)).coerceAtMost(duration)
        val progress = elapsed / duration
        value = if (progress >= 1.0) target else from + (target - from) * (1.0 - 2.0.pow(-10.0 * progress)).toFloat()
        return value
    }
}
