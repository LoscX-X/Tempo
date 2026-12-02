package com.blanoir.tempos.client.ui.hud

import com.blanoir.tempos.client.api.hud.Bounds
import com.blanoir.tempos.client.module.framework.ModuleRegistry
import com.blanoir.tempos.client.ui.paint.UiBackend
import com.blanoir.tempos.client.ui.paint.UiFont
import com.blanoir.tempos.client.ui.paint.UiPainter
import com.blanoir.tempos.client.utils.render.ArgbColors
import net.minecraft.client.Minecraft
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * B14 TextGUI geometry and HSB palettes adapted from static class-file inspection.
 * Source and mirror notice: assets/tempos/licenses/Flux-B14-SOURCE-NOTICE.txt.
 * No original client classes, binaries, fonts or initialization are used here.
 */
internal object FluxB14TextGui {
    private var font: UiFont? = null
    private var fontScale = Float.NaN
    private var pixelFont = false
    private val rows = ArrayList<Row>()
    private val byNameWidth = compareByDescending<Row> { it.nameWidth }.thenBy { it.name }

    fun reset() {
        rows.clear()
    }

    fun close() {
        reset()
        font?.close()
        font = null
    }

    private fun clearBounds() = TemposHud.updateExternalBounds(Bounds.EMPTY, HudConfig.SCALE.get())

    /** Default and Monker differ in saturation; Color consumes the three B14 HSB sliders. */
    private fun color(row: Int, seconds: Double, alpha: Int): Int {
        val theme = HudConfig.FLUX_B14_THEME.get()
        val rgb =
            if (theme == HudConfig.FluxB14Theme.COLOR) {
                ArgbColors.hsvToOpaqueRgb(
                    HudConfig.FLUX_B14_HUE.get(),
                    HudConfig.FLUX_B14_SATURATION.get(),
                    HudConfig.FLUX_B14_BRIGHTNESS.get(),
                )
            } else {
                // B14 advances hue by elapsed milliseconds * .0004 and .04 for each row.
                ArgbColors.hsvToOpaqueRgb(
                    seconds * .4 + row * .04,
                    if (theme == HudConfig.FluxB14Theme.MONKER) .8 else .5,
                    1.0,
                )
            }
        return ArgbColors.withAlpha(rgb, alpha)
    }

    fun draw(
        canvas: UiPainter,
        backend: UiBackend,
        client: Minecraft,
        editing: Boolean,
        seconds: Double,
    ) {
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
            font = UiFont.hudAtEm(backend, 8f * scale, pixelMode)
            fontScale = scale
            pixelFont = pixelMode
        }
        val resources = requireNotNull(font)
        val titleFont = resources.atSize(resources.size() * 1.5f)
        val rowHeight = 11f * scale
        val titleRowHeight = rowHeight * 1.5f
        val header = if (HudConfig.SHOW_TITLE.get()) HudConfig.header(client) else ""
        val showList = HudConfig.FLUX_B14_ARRAYLIST.get()

        rows.clear()
        if (showList) {
            for (module in ModuleRegistry.enabledModules()) {
                val name = module.name()
                val tag = NativeTextGui.safeTag(module)
                val nameWidth = resources.width(name)
                val tagWidth = if (tag.isBlank()) 0f else resources.width(tag)
                val textWidth = if (tag.isBlank()) nameWidth else resources.width("$name $tag")
                rows.add(Row(name, tag, nameWidth, textWidth - tagWidth, textWidth + 7f * scale))
            }
            rows.sortWith(byNameWidth)
        }
        val preview = editing && showList && rows.isEmpty()
        if (header.isBlank() && rows.isEmpty() && !preview) {
            clearBounds()
            return
        }

        val titleWidth = if (header.isBlank()) 0f else titleFont.width(header)
        val previewText = "HUD Preview"
        val previewWidth = if (preview) resources.width(previewText) + 7f * scale else 0f
        val width = max(1f, max(titleWidth, max(previewWidth, rows.maxOfOrNull { it.width } ?: 0f)))
        val guiWidth = client.window.width / guiScale
        val guiHeight = client.window.height / guiScale
        val unscaledWidth = floor(guiWidth / hudScale)
        val rightLogical =
            if (HudConfig.POSITION_X.get() < 0) unscaledWidth - 5f
            else min(unscaledWidth, HudConfig.POSITION_X.get().toFloat())
        val topLogical = min(floor(guiHeight / hudScale), HudConfig.POSITION_Y.get().toFloat())
        val right = rightLogical * scale
        val top = topLogical * scale
        val listHeight = (rows.size + if (preview) 1 else 0) * rowHeight
        val titleHeight =
            if (header.isBlank()) 0f
            else titleRowHeight + (if (listHeight > 0f) 3f * scale else 0f)
        TemposHud.updateExternalBounds(
            Bounds(
                ((right - width) / guiScale).toDouble(),
                (top / guiScale).toDouble(),
                (width / guiScale).toDouble(),
                ((titleHeight + listHeight) / guiScale).toDouble(),
            ),
            hudScale.toDouble(),
        )

        val alpha = (255.0 * HudConfig.ALPHA.get() / 100.0).toInt().coerceIn(0, 255)
        val shadow = if (HudConfig.TEXT_SHADOW.get()) 170 else 0
        if (header.isNotBlank()) {
            titleFont.hudText(
                canvas, header, right - titleWidth, top, titleRowHeight,
                color(0, seconds, alpha), shadow, null,
            )
        }
        var y = top + titleHeight
        if (preview) {
            drawPanel(
                canvas, right, y, previewWidth, rowHeight, scale, color(0, seconds, alpha), alpha,
            )
            resources.hudText(
                canvas, previewText, right - previewWidth + 2.5f * scale, y, rowHeight,
                color(0, seconds, alpha), shadow, null,
            )
        }
        for ((index, row) in rows.withIndex()) {
            val rowColor = color(index, seconds, alpha)
            drawPanel(canvas, right, y, row.width, rowHeight, scale, rowColor, alpha)
            val textX = right - row.width + 2.5f * scale
            resources.hudText(canvas, row.name, textX, y, rowHeight, rowColor, shadow, null)
            if (row.tag.isNotBlank()) {
                resources.hudText(
                    canvas, row.tag, textX + row.tagOffset, y, rowHeight,
                    ArgbColors.withAlpha(0xFFFFFFFF.toInt(), alpha), shadow, null,
                )
            }
            y += rowHeight
        }
    }

    private fun drawPanel(
        canvas: UiPainter,
        right: Float,
        top: Float,
        width: Float,
        height: Float,
        scale: Float,
        color: Int,
        alpha: Int,
    ) {
        // B14 fixes background alpha at 130 and uses a continuous 1.5-pixel right bar.
        canvas.fill(right - width, top, width, height, 0f, (130 * alpha / 255) shl 24)
        canvas.fill(right - 1.5f * scale, top, 1.5f * scale, height, 0f, color)
    }

    private data class Row(
        val name: String,
        val tag: String,
        val nameWidth: Float,
        val tagOffset: Float,
        val width: Float,
    )
}
