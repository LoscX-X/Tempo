package com.blanoir.tempos.client.ui.hud

import com.blanoir.tempos.client.api.hud.Bounds
import com.blanoir.tempos.client.module.framework.ModuleModel
import com.blanoir.tempos.client.module.framework.ModuleRegistry
import com.blanoir.tempos.client.ui.paint.UiBackend
import com.blanoir.tempos.client.ui.paint.UiPainter
import com.blanoir.tempos.client.utils.render.ArgbColors
import net.minecraft.client.Minecraft
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Static port of OpenAdjust's Toggled list. See Adjust-SOURCE-NOTICE.txt. */
internal object AdjustTextGui {
    private var font: PortedTextGuiFont? = null
    private val entries = LinkedHashMap<String, Entry>()
    private val rows = ArrayList<Row>()
    private val byWidth = compareByDescending<Row> { it.width }.thenBy { it.name }

    fun reset() {
        entries.clear()
        rows.clear()
    }

    fun close() {
        reset()
        font?.close()
        font = null
    }

    private fun clearBounds() = TemposHud.updateExternalBounds(Bounds.EMPTY, HudConfig.SCALE.get())

    private fun color(rowY: Float, random: Int, seconds: Double, alpha: Int): Int {
        var mode = HudConfig.ADJUST_COLOR_MODE.get()
        if (mode == HudConfig.AdjustColorMode.DEFAULT && HudConfig.ADJUST_PRIMARY_MODE.get() == HudConfig.AdjustPrimaryMode.RAINBOW) {
            mode = HudConfig.AdjustColorMode.RAINBOW
        }
        val rgb = when (mode) {
            HudConfig.AdjustColorMode.RAINBOW -> ArgbColors.hsvToOpaqueRgb(seconds / 5.0 + 1.0 - rowY * .006, .45, .8)
            HudConfig.AdjustColorMode.ASTOLFO -> {
                val cycle = (seconds * 1000.0 - (rowY * 50f).toInt()) % 8000.0
                ArgbColors.hsvToOpaqueRgb(abs(cycle / 4000.0 - 1.0) * .5 + .5, .45, .8)
            }
            HudConfig.AdjustColorMode.RANDOM -> random
            else -> {
                val primary = HudConfig.parseColor(HudConfig.ADJUST_PRIMARY_COLOR.get()) ?: 0xFF435AD1.toInt()
                val secondary =
                    if (HudConfig.ADJUST_USE_SECONDARY.get()) {
                        if (HudConfig.ADJUST_SECONDARY_MODE.get() == HudConfig.AdjustSecondaryMode.RAINBOW)
                            ArgbColors.hsvToOpaqueRgb(seconds / 5.0, .45, .8)
                        else HudConfig.parseColor(HudConfig.ADJUST_SECONDARY_COLOR.get()) ?: 0xFF9451AB.toInt()
                    } else {
                        (primary and 0xFF000000.toInt()) or
                            (((primary ushr 16 and 255) * .8f).toInt() shl 16) or
                            (((primary ushr 8 and 255) * .8f).toInt() shl 8) or
                            ((primary and 255) * .8f).toInt()
                    }
                blend(primary, secondary, (cos(seconds * -3.0 + rowY * .075) + 1.0) * .5)
            }
        }
        return ArgbColors.withAlpha(rgb, (rgb ushr 24) * alpha / 255)
    }

    // The reference truncates each interpolated channel rather than rounding it.
    private fun blend(primary: Int, secondary: Int, amount: Double): Int {
        var result = 0
        for (shift in 0..24 step 8) {
            val first = primary ushr shift and 255
            val second = secondary ushr shift and 255
            result = result or ((first * amount + second * (1.0 - amount)).toInt() shl shift)
        }
        return result
    }

    fun draw(canvas: UiPainter, backend: UiBackend, client: Minecraft, editing: Boolean, seconds: Double, animationSeconds: Double) {
        if (!editing && !HudConfig.VISIBLE.get()) {
            reset()
            clearBounds()
            return
        }
        val guiScale = client.window.guiScale.coerceAtLeast(1).toFloat()
        val hudScale = HudConfig.SCALE.get().toFloat()
        val scale = guiScale * hudScale
        if (font == null || font?.size != 6f * scale) {
            font?.close()
            font = PortedTextGuiFont(backend, "tahoma", 6f * scale)
        }
        val resources = requireNotNull(font)
        val rowHeight = if (HudConfig.ADJUST_PADDING.get() == HudConfig.AdjustPadding.COMPACT) 7.5f else 8f
        val border = HudConfig.ADJUST_BORDER.get()
        rows.clear()
        if (HudConfig.ADJUST_ARRAYLIST.get()) {
            entries.values.forEach { it.present = false }
            for (module in ModuleRegistry.enabledModules()) {
                val entry = entries.getOrPut(module.id()) { Entry(module) }
                entry.module = module
                entry.present = true
            }
            val iterator = entries.values.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (!entry.present && entry.x.value == 4f) {
                    iterator.remove()
                    continue
                }
                val tag = if (HudConfig.ADJUST_SUFFIX.get()) NativeTextGui.safeTag(entry.module) else ""
                val name = entry.module.name()
                val text = if (tag.isBlank()) name else "$name $tag"
                rows.add(Row(entry, name, tag, resources.width(text) / scale,
                    if (tag.isBlank()) 0f else resources.width(tag)))
            }
            rows.sortWith(byWidth)
            if (editing && rows.isEmpty()) {
                rows.add(Row(null, "HUD Preview", "", resources.width("HUD Preview") / scale, 0f))
            }
        } else entries.clear()

        var activeRow = 0
        for (row in rows) {
            val entry = row.entry
            if (entry == null) {
                row.x = -row.width
                row.y = activeRow++ * rowHeight
            } else {
                row.x = entry.x.update(if (entry.present) -row.width else 4f, animationSeconds)
                val targetY = activeRow * rowHeight - if (entry.present) 0f else 16f
                if (entry.y == null) entry.y = PortedTextGuiTween(.6, targetY - 16f)
                row.y = requireNotNull(entry.y).update(targetY, animationSeconds)
                if (entry.present) activeRow++
            }
        }
        val header = if (HudConfig.SHOW_TITLE.get()) HudConfig.header(client) else ""
        if (header.isBlank() && rows.isEmpty()) {
            clearBounds()
            return
        }
        val titleWidth = if (header.isBlank()) 0f else resources.width(header)
        val titleHeight = if (header.isBlank()) 0f else (rowHeight + 3f) * scale
        val width = max(1f, max(titleWidth, ((rows.maxOfOrNull { it.width } ?: 0f) + 3.5f) * scale))
        val listHeight = if (rows.isEmpty()) 0f else max(rowHeight, rows.maxOf { it.y } + rowHeight) * scale
        val closingLine = if (rows.isNotEmpty() && border == HudConfig.AdjustBorder.FULL) .5f * scale else 0f
        val guiWidth = client.window.width / guiScale
        val guiHeight = client.window.height / guiScale
        val logicalWidth = floor(guiWidth / hudScale)
        val right = (if (HudConfig.POSITION_X.get() < 0) logicalWidth - 5f else min(logicalWidth, HudConfig.POSITION_X.get().toFloat())) * scale
        val top = min(floor(guiHeight / hudScale), HudConfig.POSITION_Y.get().toFloat()) * scale
        TemposHud.updateExternalBounds(
            Bounds(((right - width) / guiScale).toDouble(), (top / guiScale).toDouble(),
                (width / guiScale).toDouble(), ((titleHeight + listHeight + closingLine) / guiScale).toDouble()), hudScale.toDouble())
        val alpha = (255.0 * HudConfig.ALPHA.get() / 100.0).toInt().coerceIn(0, 255)
        val shadow = if (HudConfig.TEXT_SHADOW.get()) .5f * scale else 0f
        if (header.isNotBlank()) {
            resources.centered(canvas, header, right - titleWidth, top, rowHeight * scale, color(0f, 0xFF435AD1.toInt(), seconds, alpha), shadow)
        }
        if (rows.isEmpty()) return
        canvas.pushClip(right - width, top + titleHeight, width, listHeight + closingLine)
        var previous: Row? = null
        for ((index, row) in rows.withIndex()) {
            val left = right + row.x * scale
            val y = top + titleHeight + row.y * scale
            val rowRight = left + row.width * scale
            val tint = color(row.y, (row.entry?.module?.hashCode() ?: 0x435AD1) or 0xFF000000.toInt(), seconds, alpha)
            if (HudConfig.ADJUST_BACKGROUND.get()) {
                val inset = if (border == HudConfig.AdjustBorder.RIGHT) 3.5f else 3f
                canvas.fill(left - inset * scale, y, (row.width + inset) * scale, rowHeight * scale, 0f,
                    ArgbColors.withAlpha(0x131313, 70 * alpha / 255))
            }
            if (border == HudConfig.AdjustBorder.FULL) {
                canvas.fill(left - 3.5f * scale, y, .5f * scale, rowHeight * scale, 0f, tint)
                val prior = previous
                if (prior != null && (row.entry?.present != false || index == rows.lastIndex)) {
                    val priorX = right + prior.x * scale - 3.5f * scale
                    val currentX = left - 3.5f * scale
                    canvas.fill(min(priorX, currentX), y, abs(currentX - priorX), .5f * scale, 0f, tint)
                }
                if (index == rows.lastIndex) {
                    canvas.fill(left - 3.5f * scale, y + rowHeight * scale, (row.width + 3.5f) * scale, .5f * scale, 0f, tint)
                }
            } else if (border == HudConfig.AdjustBorder.RIGHT) {
                canvas.fill(rowRight - .5f * scale, y, .5f * scale, rowHeight * scale, 0f, tint)
            }
            val textRight = rowRight - (if (border == HudConfig.AdjustBorder.RIGHT) 2f else 1.5f) * scale
            val baseline = y + (rowHeight * .5f + 2f) * scale
            resources.baseline(canvas, row.name, textRight - row.width * scale, baseline, tint, shadow)
            if (row.tag.isNotBlank()) {
                resources.baseline(canvas, row.tag, textRight - row.tagWidth, baseline,
                    ArgbColors.withAlpha(0xAAAAAA, tint ushr 24), shadow)
            }
            if (row.entry?.present != false) previous = row
        }
        canvas.popClip()
    }

    private class Entry(var module: ModuleModel.Module) {
        var present = false
        val x = PortedTextGuiTween(.6, 3.5f)
        var y: PortedTextGuiTween? = null
    }

    private class Row(val entry: Entry?, val name: String, val tag: String, val width: Float, val tagWidth: Float) {
        var x = 0f
        var y = 0f
    }
}
