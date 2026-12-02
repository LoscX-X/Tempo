package com.blanoir.tempos.client.ui.hud

import com.blanoir.tempos.client.api.hud.Bounds
import com.blanoir.tempos.client.module.framework.ModuleRegistry
import com.blanoir.tempos.client.ui.paint.UiBackend
import com.blanoir.tempos.client.ui.paint.UiFont
import com.blanoir.tempos.client.ui.paint.UiPainter
import com.blanoir.tempos.client.ui.paint.UiTexture
import com.blanoir.tempos.client.utils.render.ArgbColors
import javax.imageio.ImageIO
import net.minecraft.client.Minecraft
import org.lwjgl.system.MemoryUtil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Jello's active white-text/shadow list; see licenses/Jello-SOURCE-NOTICE.txt. */
internal object JelloTextGui {
    private var font: UiFont? = null
    private var fontScale = Float.NaN
    private var pixelFont = false
    private var shadowTexture: UiTexture? = null
    private val rows = ArrayList<Row>()
    private val byWidth = compareByDescending<Row> { it.width }.thenBy { it.text }

    fun reset() {
        rows.clear()
    }

    fun close() {
        reset()
        font?.close()
        font = null
        shadowTexture?.close()
        shadowTexture = null
    }

    private fun clearBounds() = TemposHud.updateExternalBounds(Bounds.EMPTY, HudConfig.SCALE.get())

    /** Only the bundled PNG is decoded; no original initialization or font renderer is loaded. */
    private fun loadShadow(backend: UiBackend): UiTexture {
        val picture =
            requireNotNull(javaClass.getResourceAsStream("/assets/tempos/hud/jello-arraylist-shadow.png"))
                .use { requireNotNull(ImageIO.read(it)) }
        val rgba = MemoryUtil.memAlloc(picture.width * picture.height * 4)
        try {
            for (y in 0 until picture.height) {
                for (x in 0 until picture.width) {
                    val argb = picture.getRGB(x, y)
                    rgba.put((argb ushr 16).toByte())
                    rgba.put((argb ushr 8).toByte())
                    rgba.put(argb.toByte())
                    rgba.put((argb ushr 24).toByte())
                }
            }
            rgba.flip()
            val texture = backend.createTexture(picture.width, picture.height)
            try {
                texture.update(0, 0, picture.width, picture.height, rgba)
                return texture
            } catch (failure: Throwable) {
                texture.close()
                throw failure
            }
        } finally {
            MemoryUtil.memFree(rgba)
        }
    }

    fun draw(canvas: UiPainter, backend: UiBackend, client: Minecraft, editing: Boolean) {
        if (!editing && !HudConfig.VISIBLE.get()) {
            clearBounds()
            return
        }
        val guiScale = client.window.guiScale.coerceAtLeast(1).toFloat()
        val hudScale = HudConfig.SCALE.get().toFloat()
        val scale = guiScale * hudScale
        val pixelMode = HudConfig.FONT_MODE.get() == HudConfig.HudFontMode.MINECRAFT
        if (font == null || fontScale != scale || pixelFont != pixelMode) {
            font?.close()
            font =
                if (pixelMode) UiFont.hudAtEm(backend, 8f * scale, true)
                else UiFont.hudLightAtEm(backend, 10f * scale)
            fontScale = scale
            pixelFont = pixelMode
        }
        val resources = requireNotNull(font)
        val rowHeight = 12.75f * scale
        val titleFont = resources.atSize(resources.size() * 1.15f)
        val header = if (HudConfig.SHOW_TITLE.get()) HudConfig.header(client) else ""
        val showList = HudConfig.JELLO_ARRAYLIST.get()
        rows.clear()
        if (showList) {
            for (module in ModuleRegistry.enabledModules()) {
                val tag = NativeTextGui.safeTag(module)
                val text = if (tag.isBlank()) module.name() else "${module.name()} $tag"
                rows.add(Row(text, resources.width(text)))
            }
            rows.sortWith(byWidth)
            if (editing && rows.isEmpty()) rows.add(Row("HUD Preview", resources.width("HUD Preview")))
        }
        if (header.isBlank() && rows.isEmpty()) {
            clearBounds()
            return
        }
        val titleWidth = if (header.isBlank()) 0f else titleFont.width(header)
        val titleHeight = if (header.isBlank()) 0f else rowHeight + 3f * scale
        val width = max(1f, max(titleWidth, (rows.maxOfOrNull { it.width } ?: 0f) + 11f * scale))
        val guiWidth = client.window.width / guiScale
        val guiHeight = client.window.height / guiScale
        val unscaledWidth = floor(guiWidth / hudScale)
        val rightLogical =
            if (HudConfig.POSITION_X.get() < 0) unscaledWidth - 5f
            else min(unscaledWidth, HudConfig.POSITION_X.get().toFloat())
        val right = rightLogical * scale
        val top = min(floor(guiHeight / hudScale), HudConfig.POSITION_Y.get().toFloat()) * scale
        // Decorative blur may extend beyond the text's editor rectangle, as a normal drop shadow does.
        TemposHud.updateExternalBounds(
            Bounds(
                ((right - width) / guiScale).toDouble(), (top / guiScale).toDouble(),
                (width / guiScale).toDouble(),
                ((titleHeight + rows.size * rowHeight + (if (rows.isEmpty()) 0f else 7.5f * scale)) / guiScale).toDouble(),
            ),
            hudScale.toDouble(),
        )
        val alpha = (255.0 * HudConfig.ALPHA.get() / 100.0).toInt().coerceIn(0, 255)
        val shadowAlpha = alpha * HudConfig.JELLO_SHADOW_OPACITY.get() / 100
        val listTop = top + titleHeight
        if (shadowAlpha > 0 && rows.isNotEmpty()) {
            val texture = shadowTexture ?: loadShadow(backend).also { shadowTexture = it }
            // The source draws every shadow before any text: adjacent 38.5px shadows overlap.
            for ((index, row) in rows.withIndex()) {
                canvas.image(
                    texture, right - row.width - 11f * scale, listTop + index * rowHeight - 13f * scale,
                    row.width + 30f * scale, 38.5f * scale, 0f, 0f, 1f, 1f,
                    ArgbColors.withAlpha(0xFFFFFFFF.toInt(), shadowAlpha),
                )
            }
        }
        val white = ArgbColors.withAlpha(0xFFFFFFFF.toInt(), alpha)
        if (header.isNotBlank()) {
            titleFont.hudText(canvas, header, right - titleWidth, top, rowHeight, white, 0, null)
        }
        for ((index, row) in rows.withIndex()) {
            // A single measured run keeps numeric suffixes flush with the same right edge.
            resources.hudText(
                canvas, row.text, right - row.width, listTop + index * rowHeight + 7.5f * scale,
                rowHeight, white, 0, null,
            )
        }
    }

    private data class Row(val text: String, val width: Float)
}
