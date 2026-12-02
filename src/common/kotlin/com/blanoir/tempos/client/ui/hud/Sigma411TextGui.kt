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
import kotlin.random.Random

/** Sigma 4.11 Enabled.drawArraylist; source boundaries: licenses/Sigma-4.11-SOURCE-NOTICE.txt. */
internal object Sigma411TextGui {
    private var font: UiFont? = null
    private var fontScale = Float.NaN
    private var fontMode: HudConfig.Sigma411Mode? = null
    private var pixelFont = false
    private var lastAnimation: HudConfig.Sigma411Animation? = null
    private var hue = 0f
    private val entries = LinkedHashMap<String, Entry>()
    private val randomColors = HashMap<String, Int>()
    private val rows = ArrayList<Row>()
    private val byWidth = compareByDescending<Row> { it.textWidth }.thenBy { it.name }

    fun reset() {
        entries.clear()
        rows.clear()
        lastAnimation = null
        hue = 0f
    }

    fun close() {
        reset()
        randomColors.clear()
        font?.close()
        font = null
    }

    private fun clearBounds() = TemposHud.updateExternalBounds(Bounds.EMPTY, HudConfig.SCALE.get())

    /** Source AnimationUtil arithmetic; 1000/60 is integer 16 and the minimum step is .5. */
    private fun compensate(current: Float, target: Float, seconds: Double, speed: Double): Float {
        val delta = (seconds * 1000.0).coerceIn(1.0, 1000.0)
        val difference = current - target
        val step = max(.5, speed * delta / 16.0).toFloat()
        return when {
            difference > speed -> max(target, current - step)
            difference < -speed -> min(target, current + step)
            else -> target
        }
    }

    private fun color(row: Row, rowHue: Double, alpha: Int): Int {
        val rgb = when (HudConfig.SIGMA_4_11_COLOR_MODE.get()) {
            HudConfig.Sigma411ColorMode.RAINBOW -> {
                ArgbColors.hsvToOpaqueRgb(rowHue / 255.0, HudConfig.SIGMA_4_11_BRIGHTNESS.get(), 1.0)
            }
            HudConfig.Sigma411ColorMode.RANDOM ->
                randomColors.getOrPut(row.id) { 0xFF000000.toInt() or Random.nextInt(0x1000000) }
            HudConfig.Sigma411ColorMode.DEFAULT ->
                HudConfig.parseColor(HudConfig.SIGMA_4_11_COLOR.get()) ?: 0xFF00C0FF.toInt()
            HudConfig.Sigma411ColorMode.CATEGORY -> when (row.category) {
                ModuleCategory.COMBAT -> 0xFF96352E.toInt()
                ModuleCategory.RENDER -> 0xFF417692.toInt()
                ModuleCategory.MOVEMENT -> 0xFFC87900.toInt()
                ModuleCategory.PLAYER -> 0xFF41862D.toInt()
                ModuleCategory.EXPERIMENT -> 0xFF426FD6.toInt()
                else -> 0xFF419B67.toInt()
            }
        }
        return ArgbColors.withAlpha(rgb, alpha)
    }

    fun draw(
        canvas: UiPainter,
        backend: UiBackend,
        client: Minecraft,
        editing: Boolean,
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
        val mode = HudConfig.SIGMA_4_11_MODE.get()
        val jigsaw = mode == HudConfig.Sigma411Mode.JIGSAW
        val pixelMode = !jigsaw && HudConfig.SIGMA_4_11_FONT.get() == HudConfig.Sigma411Font.VANILLA
        if (font == null || fontScale != scale || fontMode != mode || pixelFont != pixelMode) {
            font?.close()
            font =
                if (jigsaw) UiFont.hudLightAtEm(backend, 9.5f * scale)
                else UiFont.hudAtEm(backend, 8f * scale, pixelMode)
            fontScale = scale
            fontMode = mode
            pixelFont = pixelMode
        }
        val resources = requireNotNull(font)
        val titleFont = resources.atSize(resources.size() * 1.3f)
        val animation = HudConfig.SIGMA_4_11_ANIMATION.get()
        val smooth = animation == HudConfig.Sigma411Animation.SMOOTH
        if (lastAnimation != animation) {
            entries.values.forEach { it.slide = 0f; it.height = 0f }
            lastAnimation = animation
        }
        entries.values.forEach { it.present = false }
        for (module in ModuleRegistry.enabledModules()) {
            val entry = entries.getOrPut(module.id()) { Entry(module) }
            entry.module = module
            entry.present = true
        }
        val fullRowHeight = (if (pixelMode) 11f else 10f) * scale
        rows.clear()
        val iterator = entries.values.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (smooth) {
                val target = if (entry.present) 10f else 0f
                entry.height = compensate(entry.height, target, animationSeconds, abs(target - entry.height) * .35)
                entry.slide = 700f
            } else {
                // The original Slide animation advances enableTime by 25 / -30 per rendered frame.
                entry.slide = (entry.slide + (if (entry.present) 25f else -30f)).coerceIn(0f, 700f)
            }
            if (!entry.present && (if (smooth) entry.height <= 0f else entry.slide <= 0f)) {
                iterator.remove()
                continue
            }
            val module = entry.module
            val tag = if (HudConfig.SIGMA_4_11_SUFFIX.get()) NativeTextGui.safeTag(module) else ""
            val text = if (tag.isBlank()) module.name() else "${module.name()} $tag"
            rows.add(
                Row(
                    module.id(), module.name(), module.category(), tag,
                    resources.width(text), if (tag.isBlank()) 0f else resources.width(tag),
                    entry.slide / 700f,
                    if (smooth) (entry.height + (if (pixelMode) 1f else 0f)) * scale else fullRowHeight,
                ),
            )
        }
        rows.sortWith(byWidth)
        if (editing && rows.isEmpty()) {
            rows.add(Row("preview", "HUD Preview", ModuleCategory.RENDER, "", resources.width("HUD Preview"), 0f, 1f, fullRowHeight))
        }
        val header = if (HudConfig.SHOW_TITLE.get()) HudConfig.header(client) else ""
        if (header.isBlank() && rows.isEmpty()) {
            clearBounds()
            return
        }
        val baseHue = hue
        hue = compensate(hue, 256f, animationSeconds, HudConfig.SIGMA_4_11_SPEED.get() - 1.0)
        if (hue > 255f) hue = 0f
        val titleWidth = if (header.isBlank()) 0f else titleFont.width(header) + 4f * scale
        val titleHeight = if (header.isBlank()) 0f else fullRowHeight * 1.3f + 3f * scale
        val leftInset = (if (pixelMode) 3f else 2f) * scale
        val width = max(1f, max(titleWidth, (rows.maxOfOrNull { it.textWidth } ?: 0f) + leftInset + scale))
        val listHeight = rows.sumOf { it.advance.toDouble() }.toFloat()
        val guiWidth = client.window.width / guiScale
        val guiHeight = client.window.height / guiScale
        val unscaledWidth = floor(guiWidth / hudScale)
        val rightLogical =
            if (HudConfig.POSITION_X.get() < 0) unscaledWidth - 5f
            else min(unscaledWidth, HudConfig.POSITION_X.get().toFloat())
        val right = rightLogical * scale
        val top = min(floor(guiHeight / hudScale), HudConfig.POSITION_Y.get().toFloat()) * scale
        TemposHud.updateExternalBounds(
            Bounds(
                ((right - width) / guiScale).toDouble(), (top / guiScale).toDouble(),
                (width / guiScale).toDouble(), ((titleHeight + listHeight) / guiScale).toDouble(),
            ),
            hudScale.toDouble(),
        )
        val alpha = (255.0 * HudConfig.ALPHA.get() / 100.0).toInt().coerceIn(0, 255)
        val shadow = if (HudConfig.TEXT_SHADOW.get() && !jigsaw) 170 else 0
        val background = ((if (jigsaw) 190 else 160) * alpha / 255) shl 24
        if (header.isNotBlank()) {
            canvas.fill(right - titleWidth, top, titleWidth, fullRowHeight * 1.3f, 0f, background)
            titleFont.hudText(
                canvas, header, right - titleWidth + 2f * scale, top, fullRowHeight * 1.3f,
                ArgbColors.withAlpha(0xFFFFFFFF.toInt(), alpha), shadow, null,
            )
        }
        var y = top + titleHeight
        var previousBorder: Float? = null
        var rowHue = baseHue.toDouble()
        val outlined = !jigsaw &&
            (HudConfig.SIGMA_4_11_COLOR_MODE.get() == HudConfig.Sigma411ColorMode.RAINBOW ||
                HudConfig.SIGMA_4_11_COLOR_MODE.get() == HudConfig.Sigma411ColorMode.DEFAULT)
        for ((index, row) in rows.withIndex()) {
            val textRight = right - scale + row.textWidth * (1f - row.slide)
            val textLeft = textRight - row.textWidth
            val border = textLeft - leftInset
            if (rowHue > 255.0) rowHue = 0.0
            val rowColor = color(row, rowHue, alpha)
            canvas.pushClip(right - width, y, width, min(fullRowHeight, row.advance))
            canvas.fill(textLeft - scale, y, right - textLeft + scale, fullRowHeight, 0f, background)
            if (outlined) {
                canvas.fill(border, y, scale, fullRowHeight, 0f, rowColor)
                previousBorder?.let {
                    canvas.fill(min(it, border), y, abs(it - border) + scale, scale, 0f, rowColor)
                }
                if (index == rows.lastIndex) {
                    canvas.fill(border, y + fullRowHeight - scale, right - border, scale, 0f, rowColor)
                }
            }
            resources.hudText(canvas, row.name, textLeft, y, fullRowHeight, rowColor, shadow, null)
            if (row.tag.isNotBlank()) {
                resources.hudText(
                    canvas, row.tag, textRight - row.tagWidth, y, fullRowHeight,
                    ArgbColors.withAlpha(if (jigsaw) 0xFFA0A0A0.toInt() else 0xFF969696.toInt(), alpha),
                    shadow, null,
                )
            }
            canvas.popClip()
            previousBorder = border
            y += row.advance
            rowHue += 20.0 - HudConfig.SIGMA_4_11_WIDTH.get()
        }
    }

    private class Entry(var module: ModuleModel.Module) {
        var present = true
        var slide = 0f
        var height = 0f
    }

    private data class Row(
        val id: String,
        val name: String,
        val category: ModuleCategory,
        val tag: String,
        val textWidth: Float,
        val tagWidth: Float,
        val slide: Float,
        val advance: Float,
    )
}
