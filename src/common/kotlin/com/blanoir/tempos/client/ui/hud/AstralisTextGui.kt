package com.blanoir.tempos.client.ui.hud

import com.blanoir.tempos.client.api.hud.Bounds
import com.blanoir.tempos.client.module.framework.ModuleCategory
import com.blanoir.tempos.client.module.framework.ModuleModel
import com.blanoir.tempos.client.module.framework.ModuleRegistry
import com.blanoir.tempos.client.ui.paint.UiBackend
import com.blanoir.tempos.client.ui.paint.UiPainter
import com.blanoir.tempos.client.utils.render.ArgbColors
import java.util.Locale
import net.minecraft.client.Minecraft
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** OpenAstralis 2.2 Array List drawing/configuration only; see Astralis-SOURCE-NOTICE.txt. */
internal object AstralisTextGui {
    private var font: PortedTextGuiFont? = null
    private val entries = LinkedHashMap<String, Entry>()
    private val rows = ArrayList<Row>()
    private val byWidth = compareByDescending<Row> { it.textWidth }.thenBy { it.name }
    private val corners = FloatArray(4)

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

    private fun hidden(category: ModuleCategory): Boolean = when (category) {
        ModuleCategory.COMBAT -> HudConfig.ASTRALIS_HIDE_COMBAT.get()
        ModuleCategory.PLAYER -> HudConfig.ASTRALIS_HIDE_PLAYER.get()
        ModuleCategory.MOVEMENT -> HudConfig.ASTRALIS_HIDE_MOVEMENT.get()
        ModuleCategory.RENDER -> HudConfig.ASTRALIS_HIDE_RENDER.get()
        ModuleCategory.WORLD -> HudConfig.ASTRALIS_HIDE_WORLD.get()
        ModuleCategory.MISC -> HudConfig.ASTRALIS_HIDE_MISC.get()
        ModuleCategory.NETWORK -> HudConfig.ASTRALIS_HIDE_NETWORK.get()
        ModuleCategory.EXPERIMENT -> HudConfig.ASTRALIS_HIDE_EXPERIMENT.get()
    }

    private fun fontFace(simple: Boolean): String =
        if (simple) "tahoma" else when (HudConfig.ASTRALIS_FONT.get()) {
            HudConfig.AstralisFont.INTER -> "inter_medium"
            HudConfig.AstralisFont.SF_PRO -> "sf_pro_regular"
            HudConfig.AstralisFont.TAHOMA -> "tahoma"
            HudConfig.AstralisFont.GEIST -> "geist"
            HudConfig.AstralisFont.IBM_PLEX_SANS -> "ibm_plex_sans"
            else -> if (HudConfig.ASTRALIS_SEMI_BOLD.get()) "product_sans_medium" else "product_sans_regular"
        }

    private fun color(index: Int, seconds: Double, opacity: Int): Int {
        val first: Int
        val second: Int
        when (HudConfig.ASTRALIS_COLOR_MODE.get()) {
            HudConfig.AstralisColorMode.CLIENT -> {
                first = HudConfig.parseColor(HudConfig.ASTRALIS_CLIENT_FIRST.get()) ?: 0xFF191970.toInt()
                second = HudConfig.parseColor(HudConfig.ASTRALIS_CLIENT_SECOND.get()) ?: 0xFF483D8B.toInt()
            }
            HudConfig.AstralisColorMode.GRADIENT -> {
                first = HudConfig.parseColor(HudConfig.ASTRALIS_GRADIENT_FIRST.get()) ?: -1
                second = HudConfig.parseColor(HudConfig.ASTRALIS_GRADIENT_SECOND.get()) ?: -1
            }
            else -> {
                first = HudConfig.parseColor(HudConfig.ASTRALIS_COLOR.get()) ?: -1
                second = first
            }
        }
        val phase = (((seconds * 1000.0).toLong() / 10L + 3L + index * 20L) % 360L).toInt()
        val amount = (if (phase >= 180) 360 - phase else phase) / 180f
        var result = 0
        for (shift in 0..24 step 8) {
            val start = first ushr shift and 255
            val end = second ushr shift and 255
            result = result or ((start + (end - start) * amount).toInt() shl shift)
        }
        return ArgbColors.withAlpha(result, (result ushr 24) * opacity / 255)
    }

    private fun updateCorners(index: Int, scale: Float, sideLine: Boolean) {
        val row = rows[index]
        val radius = min(HudConfig.ASTRALIS_RADIUS.get().toFloat() * scale, row.drawWidth * .5f)
        var previous: Row? = null
        var next: Row? = null
        for (i in index - 1 downTo 0) if (rows[i].progress >= .1f) {
            previous = rows[i]
            break
        }
        for (i in index + 1 until rows.size) if (rows[i].progress >= .1f) {
            next = rows[i]
            break
        }
        val dynamic = HudConfig.ASTRALIS_DYNAMIC_RADIUS.get()
        corners[0] = if (previous == null) radius else if (dynamic) (previous.targetX - row.targetX).coerceIn(0f, radius) else 0f
        corners[1] = if (previous == null) radius else 0f
        corners[2] = if (next == null) radius else 0f
        corners[3] = if (next == null) radius else if (dynamic) (next.targetX - row.targetX).coerceIn(0f, radius) else 0f
        val sum = max(corners[0] + corners[3], corners[1] + corners[2])
        if (sum > row.height && sum > 0f) {
            for (i in corners.indices) corners[i] *= row.height / sum
        }
        if (sideLine) {
            corners[1] = 0f
            corners[2] = 0f
        }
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
        val simple = HudConfig.ASTRALIS_DISPLAY_MODE.get() == HudConfig.AstralisDisplayMode.SIMPLE
        val face = fontFace(simple)
        val em = HudConfig.ASTRALIS_FONT_SIZE.get().toFloat() * scale
        if (font == null || font?.size != em || font?.face != face) {
            font?.close()
            font = PortedTextGuiFont(backend, face, em)
        }
        val resources = requireNotNull(font)
        val spacing = if (simple) 0f else HudConfig.ASTRALIS_SPACING.get().toFloat() * scale
        val step = em + 3f * scale + spacing
        rows.clear()
        entries.values.forEach { it.present = false }
        for (module in ModuleRegistry.enabledModules()) {
            if (hidden(module.category())) continue
            val entry = entries.getOrPut(module.id()) { Entry(module) }
            entry.module = module
            entry.present = true
        }
        val iterator = entries.values.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val progress = entry.animation.update(if (entry.present) 1f else 0f, animationSeconds)
            if (hidden(entry.module.category()) || (!entry.present && progress <= 0f)) {
                iterator.remove()
                continue
            }
            var name = entry.module.name()
            var tag = NativeTextGui.safeTag(entry.module)
            if (HudConfig.ASTRALIS_NO_SPACES.get()) name = name.replace(" ", "")
            if (HudConfig.ASTRALIS_LOWER_CASE.get()) {
                name = name.lowercase(Locale.ROOT)
                tag = tag.lowercase(Locale.ROOT)
            }
            val text = if (tag.isBlank()) name else "$name $tag"
            rows.add(Row(name, tag, resources.width(text), if (tag.isBlank()) 0f else resources.width(tag), progress))
        }
        rows.sortWith(byWidth)
        if (editing && rows.isEmpty()) rows.add(Row("HUD Preview", "", resources.width("HUD Preview"), 0f, 1f))
        val header = if (HudConfig.SHOW_TITLE.get()) HudConfig.header(client) else ""
        if (header.isBlank() && rows.isEmpty()) {
            clearBounds()
            return
        }
        val titleWidth = if (header.isBlank()) 0f else resources.width(header)
        val titleHeight = if (header.isBlank()) 0f else step + 3f * scale
        val width = max(1f, max(titleWidth, (rows.maxOfOrNull { it.textWidth } ?: 0f) + (if (simple) 6.5f else 4f) * scale))
        val listHeight = rows.sumOf { (step * it.progress).toDouble() }.toFloat()
        val bottomLine = if (simple && rows.isNotEmpty()) .5f * scale else 0f
        val guiWidth = client.window.width / guiScale
        val guiHeight = client.window.height / guiScale
        val logicalWidth = floor(guiWidth / hudScale)
        val right = (if (HudConfig.POSITION_X.get() < 0) logicalWidth - 5f else min(logicalWidth, HudConfig.POSITION_X.get().toFloat())) * scale
        val top = min(floor(guiHeight / hudScale), HudConfig.POSITION_Y.get().toFloat()) * scale
        TemposHud.updateExternalBounds(
            Bounds(((right - width) / guiScale).toDouble(), (top / guiScale).toDouble(),
                (width / guiScale).toDouble(), ((titleHeight + listHeight + bottomLine) / guiScale).toDouble()), hudScale.toDouble())
        val alpha = (255.0 * HudConfig.ALPHA.get() / 100.0).toInt().coerceIn(0, 255)
        val backgroundAlpha = (HudConfig.ASTRALIS_BACKGROUND_OPACITY.get() * 255.0 / 100.0).toInt() * alpha / 255
        val shadow = if (HudConfig.TEXT_SHADOW.get()) (if (simple) .5f * scale else 1f) else 0f
        if (header.isNotBlank()) resources.centered(canvas, header, right - titleWidth, top, step, color(0, seconds, alpha), shadow)
        if (rows.isEmpty()) return

        var y = top + titleHeight
        for (row in rows) {
            row.fullWidth = row.textWidth + (if (simple) 6f else 5f) * scale
            row.targetX = if (simple) right - row.fullWidth else right + scale - row.fullWidth
            row.x = if (simple) right - row.fullWidth * row.progress else right + scale - row.fullWidth * row.progress
            row.drawWidth = if (simple) row.fullWidth else max(0f, right - scale - row.x)
            row.y = y
            row.height = step * row.progress
            y += row.height
        }
        val sideLine = !simple && HudConfig.ASTRALIS_SIDE_LINE.get()
        val fullLine = HudConfig.ASTRALIS_SIDE_LINE_MODE.get() == HudConfig.AstralisSideLineMode.FULL
        canvas.pushClip(right - width, top + titleHeight, width, listHeight + bottomLine)
        for ((index, row) in rows.withIndex()) {
            val tint = color(index, seconds, alpha)
            if (row.progress >= .1f) {
                if (simple) {
                    canvas.fill(row.x, row.y, row.fullWidth, row.height, 0f, ArgbColors.withAlpha(0x191919, backgroundAlpha))
                    canvas.fill(row.x - .5f * scale, row.y, .5f * scale, row.height + .5f * scale, 0f, tint)
                    if (index > 0) {
                        val previousWidth = rows[index - 1].fullWidth
                        val trailWidth = previousWidth - row.fullWidth * row.progress
                        if (trailWidth > 0f) canvas.fill(row.x - (previousWidth - row.fullWidth), row.y, trailWidth, .5f * scale, 0f, tint)
                    }
                    if (index == rows.lastIndex) canvas.fill(row.x, row.y + row.height, row.fullWidth, .5f * scale, 0f, tint)
                } else {
                    if (HudConfig.ASTRALIS_BACKGROUND.get() && row.drawWidth > 0f) {
                        updateCorners(index, scale, sideLine)
                        canvas.rounded(row.x, row.y, row.drawWidth, row.height, corners[0], corners[1], corners[2], corners[3],
                            ArgbColors.withAlpha(0x05050A, backgroundAlpha), ArgbColors.withAlpha(0x05050A, backgroundAlpha))
                    }
                    if (sideLine) {
                        val lineInset = if (fullLine) 0f else scale + spacing * row.progress * .5f
                        val lineTrim = if (fullLine) 0f else 3f * scale + spacing * row.progress
                        canvas.fill(right - scale, row.y + lineInset, scale, max(0f, row.height - lineTrim),
                            if (fullLine) 0f else 2f * scale, tint)
                    }
                }
            }
            val textLeft = row.x + (if (simple) 3f else 1.5f) * scale
            val textRight = textLeft + row.textWidth
            val textTop = if (simple) row.y + (row.height - em) * .5f - 1.5f * scale else row.y + spacing * row.progress * .5f
            if (!simple) canvas.pushClip(row.x, row.y, row.drawWidth, row.height)
            val shadowColor = if (simple) ArgbColors.withAlpha(0x111111, min(200, tint ushr 24)) else null
            resources.text(canvas, row.name, textLeft, textTop, tint, shadow, shadowColor)
            if (row.tag.isNotBlank()) {
                // The actual numeric suffix ends at the same edge as the combined measured run.
                resources.text(canvas, row.tag, textRight - row.tagWidth, textTop,
                    ArgbColors.withAlpha(0xAAAAAA, tint ushr 24), shadow, shadowColor)
            }
            if (!simple) canvas.popClip()
        }
        canvas.popClip()
    }

    private class Entry(var module: ModuleModel.Module) {
        var present = false
        val animation = PortedTextGuiTween(.5)
    }

    private class Row(val name: String, val tag: String, val textWidth: Float, val tagWidth: Float, val progress: Float) {
        var fullWidth = 0f
        var targetX = 0f
        var x = 0f
        var drawWidth = 0f
        var y = 0f
        var height = 0f
    }
}
