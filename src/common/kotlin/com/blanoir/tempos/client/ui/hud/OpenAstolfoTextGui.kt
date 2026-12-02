package com.blanoir.tempos.client.ui.hud

import com.blanoir.tempos.client.api.hud.Bounds
import com.blanoir.tempos.client.module.framework.ModuleCategory
import com.blanoir.tempos.client.module.framework.ModuleModel
import com.blanoir.tempos.client.module.framework.ModuleRegistry
import com.blanoir.tempos.client.ui.paint.UiBackend
import com.blanoir.tempos.client.ui.paint.UiFont
import com.blanoir.tempos.client.ui.paint.UiPainter
import com.blanoir.tempos.client.utils.render.ArgbColors
import net.minecraft.client.Minecraft
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** OpenAstolfo HUD's Array group only; see licenses/OpenAstolfo-SOURCE-NOTICE.txt. */
internal object OpenAstolfoTextGui {
    private var font: UiFont? = null
    private var fontScale = Float.NaN
    private var pixelFont = false
    private val entries = LinkedHashMap<String, Entry>()
    private val rows = ArrayList<Row>()
    private val byWidth = compareByDescending<Row> { it.width }.thenBy { it.text }
    private val byName = Comparator<Row> { left, right -> left.text.compareTo(right.text, ignoreCase = true) }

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

    private fun color(category: ModuleCategory, index: Int, seconds: Double, alpha: Int): Int {
        val mode = HudConfig.OPEN_ASTOLFO_MODE.get()
        val base = HudConfig.parseColor(HudConfig.OPEN_ASTOLFO_COLOR.get()) ?: 0xFFA43691.toInt()
        val rowDelay = if (mode == HudConfig.OpenAstolfoMode.RAINBOW) 100.0 else 280.0
        val milliseconds = seconds * 1000.0 - index * rowDelay
        val rgb = when (mode) {
            HudConfig.OpenAstolfoMode.STATIC -> base
            HudConfig.OpenAstolfoMode.WAVY -> {
                val strength = 1.0 - abs(sin(milliseconds % 4500.0 / 4500.0 * Math.PI * 2.0) * .6)
                0xFF000000.toInt() or (((base ushr 16 and 255) * strength).toInt() shl 16) or
                    (((base ushr 8 and 255) * strength).toInt() shl 8) or ((base and 255) * strength).toInt()
            }
            HudConfig.OpenAstolfoMode.RAINBOW -> {
                val hue = 1.0 - abs(sin(milliseconds % 4500.0 / 4500.0 * Math.PI * 2.0) * .5)
                ArgbColors.hsvToOpaqueRgb(hue, .5, 1.0)
            }
            HudConfig.OpenAstolfoMode.RAINBOW_2 ->
                ArgbColors.hsvToOpaqueRgb(seconds * .2 + index * .04, 1.0, 1.0)
            HudConfig.OpenAstolfoMode.CATEGORY -> when (category) {
                ModuleCategory.COMBAT -> -1618884
                ModuleCategory.MOVEMENT -> -13710223
                ModuleCategory.PLAYER -> -7453523
                ModuleCategory.RENDER -> -13172530
                ModuleCategory.NETWORK -> -13330213
                ModuleCategory.EXPERIMENT -> -337057
                else -> -812014
            }
            HudConfig.OpenAstolfoMode.TRANS -> when (index % 3) {
                0 -> 0xFF55CDFC.toInt()
                1 -> 0xFFFFFFFF.toInt()
                else -> 0xFFF7A8B8.toInt()
            }
        }
        return ArgbColors.withAlpha(rgb, if (mode == HudConfig.OpenAstolfoMode.STATIC) (base ushr 24) * alpha / 255 else alpha)
    }

    fun draw(
        canvas: UiPainter,
        backend: UiBackend,
        client: Minecraft,
        editing: Boolean,
        seconds: Double,
        animationSeconds: Double,
    ) {
        if (!editing && !HudConfig.VISIBLE.get()) {
            reset()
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
        val animation = HudConfig.OPEN_ASTOLFO_ANIMATION.get()
        val animated = animation != HudConfig.OpenAstolfoAnimation.OFF
        val rowHeight = (11 - HudConfig.OPEN_ASTOLFO_SPACING.get()) * scale
        rows.clear()
        if (HudConfig.OPEN_ASTOLFO_ARRAYLIST.get()) {
            entries.values.forEach { it.present = false }
            for (module in ModuleRegistry.enabledModules()) {
                val entry = entries.getOrPut(module.id()) { Entry(module) }
                entry.module = module
                entry.present = true
            }
            val iterator = entries.values.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                // TimedAnimation duration is 250ms. Its published ease() ignores apply()'s result,
                // so the visible source behavior is linear even though INERTIA is declared.
                entry.progress =
                    if (!animated) if (entry.present) 1.0 else 0.0
                    else (entry.progress + animationSeconds / .25 * (if (entry.present) 1.0 else -1.0)).coerceIn(0.0, 1.0)
                if (!entry.present && entry.progress <= 0.0) {
                    iterator.remove()
                    continue
                }
                val module = entry.module
                val tag = NativeTextGui.safeTag(module)
                val text = if (tag.isBlank()) module.name() else "${module.name()} $tag"
                rows.add(
                    Row(module.name(), tag, text, module.category(), resources.width(text),
                        if (tag.isBlank()) 0f else resources.width(tag), entry.progress.toFloat()),
                )
            }
            rows.sortWith(if (HudConfig.OPEN_ASTOLFO_SORT.get() == HudConfig.OpenAstolfoSort.ABC) byName else byWidth)
            if (editing && rows.isEmpty()) {
                rows.add(Row("HUD Preview", "", "HUD Preview", ModuleCategory.RENDER, resources.width("HUD Preview"), 0f, 1f))
            }
        } else {
            entries.clear()
        }
        val header = if (HudConfig.SHOW_TITLE.get()) HudConfig.header(client) else ""
        if (header.isBlank() && rows.isEmpty()) {
            clearBounds()
            return
        }
        val bar = HudConfig.OPEN_ASTOLFO_BAR.get()
        val down = HudConfig.isOpenAstolfoDown()
        val rightInset = (if (bar == HudConfig.OpenAstolfoBar.RIGHT) 4f else 2f) * scale
        val titleWidth = if (header.isBlank()) 0f else resources.width(header)
        val titleHeight = if (header.isBlank()) 0f else 14f * scale
        val width = max(1f, max(titleWidth, (rows.maxOfOrNull { it.width } ?: 0f) + rightInset + 2.5f * scale))
        val coreListHeight = rows.sumOf { (it.progress * rowHeight).toDouble() }.toFloat()
        val outlineExtra = if (bar == HudConfig.OpenAstolfoBar.FULL && rows.isNotEmpty()) scale else 0f
        val height = titleHeight + coreListHeight + outlineExtra
        val guiWidth = client.window.width / guiScale
        // Editor coordinates use the game's integer GUI viewport, including fractional edge pixels.
        val guiHeight = client.window.guiScaledHeight.toFloat()
        val unscaledWidth = floor(guiWidth / hudScale)
        val rightLogical =
            if (HudConfig.POSITION_X.get() < 0) unscaledWidth - 5f
            else min(unscaledWidth, HudConfig.POSITION_X.get().toFloat())
        val right = rightLogical * scale
        val yOffset = min(floor(guiHeight / hudScale), HudConfig.POSITION_Y.get().toFloat()) * scale
        val top = if (down) guiHeight * guiScale - yOffset - height else yOffset
        TemposHud.updateExternalBounds(
            Bounds(((right - width) / guiScale).toDouble(), (top / guiScale).toDouble(),
                (width / guiScale).toDouble(), (height / guiScale).toDouble()),
            hudScale.toDouble(),
        )
        val alpha = (255.0 * HudConfig.ALPHA.get() / 100.0).toInt().coerceIn(0, 255)
        val shadow = if (HudConfig.TEXT_SHADOW.get()) 170 else 0
        if (header.isNotBlank()) {
            val split = Character.charCount(header.codePointAt(0))
            val first = header.substring(0, split)
            val remainder = header.substring(split)
            val remainderWidth = resources.width(remainder)
            resources.hudText(canvas, first, right - titleWidth, top, 11f * scale,
                color(ModuleCategory.RENDER, 0, seconds, alpha), shadow, null)
            resources.hudText(canvas, remainder, right - remainderWidth, top, 11f * scale,
                ArgbColors.withAlpha(0xFFFFFFFF.toInt(), alpha), shadow, null)
        }
        val listTop = top + titleHeight
        var distance = 0f
        for (row in rows) {
            val advance = rowHeight * row.progress
            row.top =
                if (down) listTop + coreListHeight - distance - rowHeight
                else listTop + distance -
                    (if (animation == HudConfig.OpenAstolfoAnimation.IN_VERTICAL) distance * (1f - row.progress) else 0f)
            row.left = right - rightInset - row.width + (row.width + scale) * (1f - row.progress)
            distance += advance
        }
        if (rows.isEmpty()) return
        canvas.pushClip(right - width, listTop, width, coreListHeight + outlineExtra)
        val background = ((HudConfig.OPEN_ASTOLFO_BACKGROUND.get() * alpha / 255) shl 24) or 0x00010101
        for ((index, row) in rows.withIndex()) {
            val rowColor = color(row.category, index, seconds, alpha)
            val border = row.left - 2.5f * scale
            if (HudConfig.OPEN_ASTOLFO_BACKGROUND.get() > 0) {
                canvas.fill(border, row.top, right - border, rowHeight, 0f, background)
            }
            when (bar) {
                HudConfig.OpenAstolfoBar.RIGHT ->
                    canvas.fill(right - scale, row.top, scale, rowHeight, 0f, rowColor)
                HudConfig.OpenAstolfoBar.LEFT, HudConfig.OpenAstolfoBar.FULL -> {
                    canvas.fill(border, row.top, scale, rowHeight, 0f, rowColor)
                    if (bar == HudConfig.OpenAstolfoBar.FULL) {
                        val next = rows.getOrNull(index + 1)
                        val edgeY = if (down) row.top else row.top + rowHeight
                        if (next == null) {
                            canvas.fill(border, edgeY, right - border, scale, 0f, rowColor)
                        } else {
                            val nextBorder = next.left - 2.5f * scale
                            canvas.fill(min(border, nextBorder), edgeY, abs(border - nextBorder) + scale, scale, 0f, rowColor)
                        }
                    }
                }
                else -> Unit
            }
            resources.hudText(canvas, row.name, row.left, row.top, rowHeight, rowColor, shadow, null)
            if (row.tag.isNotBlank()) {
                resources.hudText(canvas, row.tag, row.left + row.width - row.tagWidth, row.top, rowHeight,
                    ArgbColors.withAlpha(0xFFAAAAAA.toInt(), alpha), shadow, null)
            }
        }
        canvas.popClip()
    }

    private class Entry(var module: ModuleModel.Module) {
        var present = true
        var progress = 0.0
    }

    private data class Row(
        val name: String,
        val tag: String,
        val text: String,
        val category: ModuleCategory,
        val width: Float,
        val tagWidth: Float,
        val progress: Float,
        var top: Float = 0f,
        var left: Float = 0f,
    )
}
