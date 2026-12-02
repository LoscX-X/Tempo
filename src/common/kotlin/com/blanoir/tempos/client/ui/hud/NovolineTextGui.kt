package com.blanoir.tempos.client.ui.hud

import com.blanoir.tempos.client.module.framework.ModuleCategory
import com.blanoir.tempos.client.ui.paint.UiFont
import com.blanoir.tempos.client.ui.paint.UiPainter
import com.blanoir.tempos.client.utils.render.ArgbColors
import java.awt.Color
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * TextGUI drawing adapted from cc.novoline.modules.visual.HUD and AbstractModule.setSuffix.
 * Copyright (c) 2023 neilhuang007. MIT; see assets/tempos/licenses/Novoline-MIT.txt.
 * Uses only Tempos settings, fonts and drawing commands; no original client code is loaded.
 */
internal object NovolineTextGui {
    private val defaultColor = 0xFF8A8AFF.toInt()
    private var baseRaw: String? = null
    private var baseColor = defaultColor
    private val hsb = FloatArray(3)

    private fun outlined() =
        HudConfig.NOVOLINE_BACKGROUND.get() == HudConfig.NovolineBackground.OUTLINE ||
            HudConfig.NOVOLINE_BACKGROUND.get() == HudConfig.NovolineBackground.SPLIT

    fun textInset(scale: Float) = (if (outlined()) 4f else 2f) * scale

    fun rowPadding(scale: Float): Float =
        (when (HudConfig.NOVOLINE_BACKGROUND.get()) {
            HudConfig.NovolineBackground.BAR -> 6.5f
            HudConfig.NovolineBackground.SIMPLE -> 5.5f
            else -> 7.5f
        }) * scale

    /** The common renderer supplies the space between the name and the formatted suffix. */
    fun suffix(tag: String): String {
        if (tag.isBlank()) return ""
        return when (HudConfig.NOVOLINE_SUFFIX.get()) {
            HudConfig.NovolineSuffix.SIMPLE -> tag
            HudConfig.NovolineSuffix.DASH -> "- $tag"
            HudConfig.NovolineSuffix.BRACKET -> "[$tag]"
            HudConfig.NovolineSuffix.NONE -> ""
        }
    }

    private fun refreshColor() {
        val raw = HudConfig.NOVOLINE_COLOR.get()
        if (raw == baseRaw) return
        baseRaw = raw
        baseColor = HudConfig.parseColor(raw) ?: defaultColor
        Color.RGBtoHSB(baseColor shr 16 and 255, baseColor shr 8 and 255, baseColor and 255, hsb)
    }

    private fun hsv(hue: Double, brightness: Double) =
        ArgbColors.hsvToOpaqueRgb(hue, hsb[1].toDouble(), brightness)

    private fun dynamicColor(milliseconds: Double): Int {
        val brightness = 1.0 - abs(sin(milliseconds % 6000.0 / 6000.0 * Math.PI * 2.0) * 0.6)
        return hsv(hsb[0].toDouble(), brightness)
    }

    fun color(row: Int, category: ModuleCategory, seconds: Double, alpha: Int): Int {
        refreshColor()
        val milliseconds = seconds * 1000.0
        val rotation = ceil(milliseconds - (row + 1) * 110.0) / (11.0 * 360.0)
        val hue = rotation - floor(rotation)
        val rgb = when (HudConfig.NOVOLINE_COLOR_MODE.get()) {
            HudConfig.NovolineColorMode.STATIC -> baseColor
            HudConfig.NovolineColorMode.RAINBOW -> hsv(hue, hsb[2].toDouble())
            HudConfig.NovolineColorMode.ASTOLFO ->
                hsv(if (hue < 0.5) -hue else hue, hsb[2].toDouble())
            HudConfig.NovolineColorMode.DYNAMIC -> dynamicColor(milliseconds - row * 300.0)
            HudConfig.NovolineColorMode.TYPE -> {
                val categoryHue = when (category) {
                    ModuleCategory.COMBAT -> 0.9
                    ModuleCategory.MOVEMENT -> 0.55
                    ModuleCategory.RENDER -> 0.45
                    ModuleCategory.PLAYER -> 0.1
                    else -> 0.0
                }
                hsv(categoryHue, hsb[2].toDouble())
            }
        }
        return ArgbColors.withAlpha(rgb, alpha)
    }

    fun drawPanel(
        canvas: UiPainter,
        left: Float,
        right: Float,
        top: Float,
        height: Float,
        nextLeft: Float?,
        scale: Float,
        color: Int,
        alpha: Int,
    ) {
        val background = HudConfig.NOVOLINE_BACKGROUND.get()
        val stroke = min(scale.coerceAtLeast(1f), right - left)
        val panelLeft = if (outlined()) left + stroke else left
        val panelAlpha = alpha * HudConfig.PANEL_OPACITY.get() / 100
        if (panelAlpha > 0 && right > panelLeft) {
            canvas.fill(panelLeft, top, right - panelLeft, height, 0f, panelAlpha shl 24)
        }
        when (background) {
            HudConfig.NovolineBackground.BAR ->
                canvas.fill(right - stroke, top, stroke, height, 0f, color)
            HudConfig.NovolineBackground.OUTLINE, HudConfig.NovolineBackground.SPLIT -> {
                canvas.fill(left, top, stroke, height, 0f, color)
                if (background == HudConfig.NovolineBackground.OUTLINE) {
                    val end = (nextLeft ?: right).coerceIn(left + stroke, right)
                    canvas.fill(left, top + height - stroke, end - left, stroke, 0f, color)
                }
            }
            HudConfig.NovolineBackground.SIMPLE -> Unit
        }
    }

    /** The original per-character title pulse, kept in the existing draggable TextGUI header. */
    fun drawTitle(
        canvas: UiPainter,
        font: UiFont,
        title: String,
        left: Float,
        top: Float,
        height: Float,
        seconds: Double,
        alpha: Int,
        shadowAlpha: Int,
    ) {
        refreshColor()
        var index = 0
        var character = 0
        while (index < title.length) {
            val end = index + Character.charCount(title.codePointAt(index))
            val glyph = title.substring(index, end)
            val x = left + font.width(title.substring(0, end)) - font.width(glyph)
            val color = ArgbColors.withAlpha(dynamicColor(seconds * 1000 - character * 300), alpha)
            font.hudText(canvas, glyph, x, top, height, color, shadowAlpha, null)
            index = end
            character++
        }
    }
}
