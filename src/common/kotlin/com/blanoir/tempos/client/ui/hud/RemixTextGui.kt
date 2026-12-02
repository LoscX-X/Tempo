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
import kotlin.random.Random

/** R1.4 Hud's module list only; provenance: licenses/Remix-R1.4-SOURCE-NOTICE.txt. */
internal object RemixTextGui {
    private var font: UiFont? = null
    private var fontScale = Float.NaN
    private var pixelFont = false
    private val entries = LinkedHashMap<String, Entry>()
    private val rows = ArrayList<Row>()
    private val byLength = compareByDescending<Row> { it.textWidth }
    private val byInverse = compareBy<Row> { it.textWidth }
    private val byAlphabet = compareBy<Row> { it.text }
    private val headerRandomColor = randomColor()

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

    private fun randomColor() = ArgbColors.hsvToOpaqueRgb(Random.nextDouble(), .7, .75)

    private fun palette(category: ModuleCategory, random: Int, seconds: Double): Int =
        when (HudConfig.REMIX_COLOR_MODE.get()) {
            HudConfig.RemixColorMode.CLIENT ->
                HudConfig.parseColor(HudConfig.REMIX_CLIENT_COLOR.get()) ?: 0xFF2ECC71.toInt()
            HudConfig.RemixColorMode.WHITE -> 0xFFFFFFFF.toInt()
            HudConfig.RemixColorMode.RED -> 0xFFE74C3C.toInt()
            HudConfig.RemixColorMode.GREEN -> 0xFF27AE60.toInt()
            HudConfig.RemixColorMode.BLUE -> 0xFF2980B9.toInt()
            HudConfig.RemixColorMode.PINK -> 0xD7F68FDE.toInt()
            HudConfig.RemixColorMode.ORANGE -> 0xFFF39C12.toInt()
            HudConfig.RemixColorMode.RANDOM -> random
            HudConfig.RemixColorMode.RAINBOW ->
                ArgbColors.hsvToOpaqueRgb((seconds * 1000.0 + 1.0) % 15000.0 / 15000.0, .77, .8)
            HudConfig.RemixColorMode.CATEGORY -> when (category) {
                ModuleCategory.COMBAT -> 0xFFE74C3C.toInt()
                ModuleCategory.MOVEMENT -> 0xFF36D7B7.toInt()
                ModuleCategory.PLAYER -> 0xFF6BB9F0.toInt()
                ModuleCategory.WORLD -> 0xFFA537FD.toInt()
                ModuleCategory.RENDER -> 0xFF4183D7.toInt()
                ModuleCategory.NETWORK -> 0xFFFABE58.toInt()
                else -> 0xFFFFFFFF.toInt()
            }
        }

    /** Source Alpha is RGB breathing, independent of the common HUD opacity slider. */
    private fun breathing(base: Int, index: Int, seconds: Double, alpha: Int): Int {
        if (!HudConfig.REMIX_BREATHING.get()) {
            return ArgbColors.withAlpha(base, (base ushr 24) * alpha / 255)
        }
        val milliseconds = seconds * 1000.0 - index * 150.0
        val strength = 1.0 - abs(sin(milliseconds % 2000.0 / 2000.0 * Math.PI * 2.0) * .6)
        val rgb = (((base ushr 16 and 255) * strength).toInt() shl 16) or
            (((base ushr 8 and 255) * strength).toInt() shl 8) or ((base and 255) * strength).toInt()
        // The source constructs an opaque RGB Color when breathing is on, including for Pink.
        return ArgbColors.withAlpha(rgb, alpha)
    }

    private fun dominant(rgb: Int, sorting: HudConfig.RemixSorting): Int {
        val red = rgb ushr 16 and 255
        val green = rgb ushr 8 and 255
        val blue = rgb and 255
        return when (sorting) {
            HudConfig.RemixSorting.RED -> red - green - blue
            HudConfig.RemixSorting.GREEN -> green - red - blue
            else -> blue - red - green
        }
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
        val theme = HudConfig.REMIX_THEME.get()
        val old = theme == HudConfig.RemixTheme.OLD
        val pixelMode = old || HudConfig.FONT_MODE.get() == HudConfig.HudFontMode.MINECRAFT
        if (font == null || fontScale != scale || pixelFont != pixelMode) {
            font?.close()
            font = UiFont.hudAtEm(backend, 8f * scale, pixelMode)
            fontScale = scale
            pixelFont = pixelMode
        }
        val resources = requireNotNull(font)
        val rowHeight = 12f * scale
        val border = HudConfig.REMIX_BORDER_SIZE.get().toFloat() * scale
        val rightInset = when (theme) {
            HudConfig.RemixTheme.ROUNDED -> 2f * scale
            HudConfig.RemixTheme.OLD -> 3f * scale
            else -> 2.5f * scale + border
        }
        val leftInset = when (theme) {
            HudConfig.RemixTheme.ROUNDED -> 5f * scale
            HudConfig.RemixTheme.FLAT -> 3.5f * scale + border
            HudConfig.RemixTheme.TEST -> 3.5f * scale
            else -> 0f
        }
        rows.clear()
        if (HudConfig.REMIX_MODLIST.get()) {
            entries.values.forEach { it.present = false }
            for (module in ModuleRegistry.enabledModules()) {
                val entry = entries.getOrPut(module.id()) { Entry(module) }
                if (!entry.presentLastFrame) entry.randomColor = randomColor()
                entry.module = module
                entry.present = true
            }
            val iterator = entries.values.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                // Adapt the source's 250ms horizontal/12-unit vertical transitions to frame time.
                // Old draws enabled modules immediately and skips disabled ones in the source.
                entry.progress =
                    if (old) if (entry.present) 1.0 else 0.0
                    else (entry.progress + animationSeconds / .25 * (if (entry.present) 1.0 else -1.0)).coerceIn(0.0, 1.0)
                entry.presentLastFrame = entry.present
                if (!entry.present && entry.progress <= 0.0) {
                    iterator.remove()
                    continue
                }
                val module = entry.module
                val tag = NativeTextGui.safeTag(module)
                val text = if (tag.isBlank()) module.name() else "${module.name()} $tag"
                rows.add(
                    Row(module.name(), tag, text, resources.width(text),
                        if (tag.isBlank()) 0f else resources.width(tag), entry.progress.toFloat(),
                        palette(module.category(), entry.randomColor, seconds)),
                )
            }
            val sorting = HudConfig.REMIX_SORTING.get()
            rows.sortWith(when (sorting) {
                HudConfig.RemixSorting.ALPHABET -> byAlphabet
                HudConfig.RemixSorting.LENGTH -> byLength
                HudConfig.RemixSorting.INVERSE -> byInverse
                else -> compareByDescending<Row> { dominant(it.baseColor, sorting) }
            })
            if (editing && rows.isEmpty()) {
                rows.add(Row("HUD Preview", "", "HUD Preview", resources.width("HUD Preview"), 0f, 1f,
                    palette(ModuleCategory.RENDER, 0xFF2ECC71.toInt(), seconds)))
            }
        } else {
            entries.clear()
        }
        val header = if (HudConfig.SHOW_TITLE.get()) HudConfig.header(client) else ""
        if (header.isBlank() && rows.isEmpty()) {
            clearBounds()
            return
        }
        val titleWidth = if (header.isBlank()) 0f else resources.width(header)
        val titleHeight = if (header.isBlank()) 0f else rowHeight + 3f * scale
        val width = max(1f, max(titleWidth, (rows.maxOfOrNull { it.textWidth } ?: 0f) + leftInset + rightInset))
        val listHeight = rows.sumOf { (it.progress * rowHeight).toDouble() }.toFloat()
        val borderExtra = if (theme == HudConfig.RemixTheme.FLAT && rows.isNotEmpty()) border else 0f
        val guiWidth = client.window.width / guiScale
        val guiHeight = client.window.height / guiScale
        val unscaledWidth = floor(guiWidth / hudScale)
        val rightLogical =
            if (HudConfig.POSITION_X.get() < 0) unscaledWidth - 5f
            else min(unscaledWidth, HudConfig.POSITION_X.get().toFloat())
        val right = rightLogical * scale
        val top = min(floor(guiHeight / hudScale), HudConfig.POSITION_Y.get().toFloat()) * scale
        TemposHud.updateExternalBounds(
            Bounds(((right - width) / guiScale).toDouble(), (top / guiScale).toDouble(),
                (width / guiScale).toDouble(), ((titleHeight + listHeight + borderExtra) / guiScale).toDouble()),
            hudScale.toDouble(),
        )
        val alpha = (255.0 * HudConfig.ALPHA.get() / 100.0).toInt().coerceIn(0, 255)
        val shadow = if (HudConfig.TEXT_SHADOW.get()) 170 else 0
        if (header.isNotBlank()) {
            resources.hudText(canvas, header, right - titleWidth, top, rowHeight,
                breathing(palette(ModuleCategory.RENDER, headerRandomColor, seconds), 0, seconds, alpha), shadow, null)
        }
        if (rows.isEmpty()) return
        var y = top + titleHeight
        canvas.pushClip(right - width, y, width, listHeight + borderExtra)
        for ((index, row) in rows.withIndex()) {
            if (row.progress <= 0f) continue
            val offset = if (old) 0f else (row.textWidth + rightInset + 6f * scale) * (1f - row.progress)
            val textRight = right - rightInset + offset
            val textLeft = textRight - row.textWidth
            val left = textLeft - leftInset
            val rowColor = breathing(row.baseColor, index, seconds, alpha)
            when (theme) {
                HudConfig.RemixTheme.ROUNDED -> {
                    canvas.fill(left, y, right - left, rowHeight, .75f * scale, (200 * alpha / 255) shl 24)
                    canvas.fill(textLeft - 3f * scale, y + 2f * scale, scale, 8f * scale, 0f, rowColor)
                }
                HudConfig.RemixTheme.FLAT -> {
                    // The source draws the colored outer rectangle twice, then the dark interior.
                    canvas.fill(left, y, right - left, rowHeight + border, 0f, rowColor)
                    canvas.fill(left, y, right - left, rowHeight + border, 0f, rowColor)
                    canvas.fill(left + border, y, right - left - 2f * border, rowHeight, 0f,
                        ArgbColors.withAlpha(0xFF191919.toInt(), alpha))
                    canvas.fill(right - border, y, border, rowHeight, 0f, rowColor)
                }
                HudConfig.RemixTheme.TEST -> {
                    canvas.fill(left, y, right - left, rowHeight, 0f, ArgbColors.withAlpha(0xFF202731.toInt(), alpha))
                    canvas.fill(right - border, y, border, rowHeight, 0f, rowColor)
                }
                else -> Unit
            }
            val nameColor =
                if (theme == HudConfig.RemixTheme.EXHIBITION) ArgbColors.withAlpha(0xFFFFFFFF.toInt(), alpha)
                else rowColor
            resources.hudText(canvas, row.name, textLeft, y, rowHeight, nameColor, shadow, null)
            if (row.tag.isNotBlank()) {
                // Reserve the combined run's right edge, including when digit widths change.
                resources.hudText(canvas, row.tag, textRight - row.tagWidth, y, rowHeight,
                    ArgbColors.withAlpha(0xFFAAAAAA.toInt(), alpha), shadow, null)
            }
            y += row.progress * rowHeight
        }
        canvas.popClip()
    }

    private class Entry(var module: ModuleModel.Module) {
        var present = false
        var presentLastFrame = false
        var progress = 0.0
        var randomColor = 0xFF2ECC71.toInt()
    }

    private data class Row(
        val name: String,
        val tag: String,
        val text: String,
        val textWidth: Float,
        val tagWidth: Float,
        val progress: Float,
        val baseColor: Int,
    )
}
