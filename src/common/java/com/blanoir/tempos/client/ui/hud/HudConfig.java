package com.blanoir.tempos.client.ui.hud;

import com.blanoir.tempos.client.chat.ClientChat;
import com.blanoir.tempos.client.config.ClientBranding;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.config.settings.DoubleSetting;
import com.blanoir.tempos.client.config.settings.IntSetting;
import com.blanoir.tempos.client.config.settings.ModeSetting;
import com.blanoir.tempos.client.config.settings.StringSetting;
import com.blanoir.tempos.client.utils.render.ColorCodec;

import net.minecraft.client.Minecraft;

import java.util.List;

/** Persistent HUD options and their command-facing mutations. */
final class HudConfig {
    private HudConfig() {}

    enum TextGuiStyle {
        TEMPOS,
        NOVOLINE,
        FLUX_B14,
        JELLO,
        SIGMA_4_11,
        OPEN_ASTOLFO,
        REMIX,
        ADJUST,
        ASTRALIS
    }

    enum AdjustColorMode { DEFAULT, RAINBOW, ASTOLFO, RANDOM }

    enum AdjustBorder { FULL, RIGHT, NONE }

    enum AdjustPadding { NORMAL, COMPACT }

    enum AdjustPrimaryMode { PLAIN, RAINBOW }

    enum AdjustSecondaryMode { PLAIN, RAINBOW }

    enum AstralisDisplayMode { DEFAULT, SIMPLE }

    enum AstralisSideLineMode { DEFAULT, FULL }

    enum AstralisFont { PRODUCT_SANS, INTER, SF_PRO, TAHOMA, GEIST, IBM_PLEX_SANS }

    enum AstralisColorMode { CLIENT, PLAIN, GRADIENT }

    enum RemixTheme {
        ROUNDED,
        FLAT,
        OLD,
        TEST,
        EXHIBITION
    }

    enum RemixColorMode {
        CLIENT,
        WHITE,
        RED,
        GREEN,
        BLUE,
        PINK,
        ORANGE,
        RANDOM,
        RAINBOW,
        CATEGORY
    }

    enum RemixSorting {
        ALPHABET,
        LENGTH,
        INVERSE,
        RED,
        GREEN,
        BLUE
    }

    enum OpenAstolfoMode {
        STATIC,
        WAVY,
        RAINBOW,
        RAINBOW_2,
        CATEGORY,
        TRANS
    }

    enum OpenAstolfoAnimation {
        OFF,
        IN,
        IN_VERTICAL
    }

    enum OpenAstolfoBar {
        NONE,
        LEFT,
        RIGHT,
        FULL
    }

    enum OpenAstolfoPosition {
        UP,
        DOWN
    }

    enum OpenAstolfoSort {
        WIDTH,
        ABC
    }

    enum Sigma411Mode {
        SIGMA,
        JIGSAW
    }

    enum Sigma411ColorMode {
        RAINBOW,
        RANDOM,
        DEFAULT,
        CATEGORY
    }

    enum Sigma411Font {
        SIGMA,
        VANILLA
    }

    enum Sigma411Animation {
        SLIDE,
        SMOOTH
    }

    enum FluxB14Theme {
        DEFAULT,
        COLOR,
        MONKER
    }

    enum NovolineBackground {
        BAR,
        OUTLINE,
        SIMPLE,
        SPLIT
    }

    enum NovolineSuffix {
        SIMPLE,
        DASH,
        BRACKET,
        NONE
    }

    enum NovolineColorMode {
        STATIC,
        RAINBOW,
        ASTOLFO,
        DYNAMIC,
        TYPE
    }

    enum NameColorMode {
        FIXED,
        GRADIENT,
        RAINBOW
    }

    enum GradientDirection {
        HORIZONTAL,
        TOP_TO_BOTTOM,
        BOTTOM_TO_TOP
    }

    enum HudFontMode {
        ORIGINAL,
        MINECRAFT,
        SMOOTH
    }

    static final BooleanSetting VISIBLE =
            new BooleanSetting.Builder().name("featurehud.enabled").defaultValue(true).build();

    static final ModeSetting<TextGuiStyle> STYLE =
            new ModeSetting.Builder<TextGuiStyle>()
                    .name("featurehud.style")
                    .defaultValue(TextGuiStyle.TEMPOS)
                    .option(TextGuiStyle.TEMPOS, "tempos")
                    .option(TextGuiStyle.NOVOLINE, "novoline")
                    .option(TextGuiStyle.FLUX_B14, "flux_b14")
                    .option(TextGuiStyle.JELLO, "jello")
                    .option(TextGuiStyle.SIGMA_4_11, "sigma_4_11")
                    .option(TextGuiStyle.OPEN_ASTOLFO, "open_astolfo")
                    .option(TextGuiStyle.REMIX, "remix")
                    .option(TextGuiStyle.ADJUST, "adjust")
                    .option(TextGuiStyle.ASTRALIS, "astralis")
                    .build();

    static final BooleanSetting ADJUST_ARRAYLIST =
            new BooleanSetting.Builder()
                    .name("featurehud.adjust.arraylist")
                    .defaultValue(true)
                    .build();

    static final BooleanSetting ADJUST_BACKGROUND =
            new BooleanSetting.Builder()
                    .name("featurehud.adjust.background")
                    .defaultValue(true)
                    .build();

    static final BooleanSetting ADJUST_SUFFIX =
            new BooleanSetting.Builder()
                    .name("featurehud.adjust.suffix")
                    .defaultValue(true)
                    .build();

    static final ModeSetting<AdjustColorMode> ADJUST_COLOR_MODE =
            new ModeSetting.Builder<AdjustColorMode>()
                    .name("featurehud.adjust.colorMode")
                    .defaultValue(AdjustColorMode.DEFAULT)
                    .option(AdjustColorMode.DEFAULT, "default")
                    .option(AdjustColorMode.RAINBOW, "rainbow")
                    .option(AdjustColorMode.ASTOLFO, "astolfo")
                    .option(AdjustColorMode.RANDOM, "random")
                    .build();

    static final ModeSetting<AdjustBorder> ADJUST_BORDER =
            new ModeSetting.Builder<AdjustBorder>()
                    .name("featurehud.adjust.border")
                    .defaultValue(AdjustBorder.FULL)
                    .option(AdjustBorder.FULL, "full")
                    .option(AdjustBorder.RIGHT, "right")
                    .option(AdjustBorder.NONE, "none")
                    .build();

    static final ModeSetting<AdjustPadding> ADJUST_PADDING =
            new ModeSetting.Builder<AdjustPadding>()
                    .name("featurehud.adjust.padding")
                    .defaultValue(AdjustPadding.NORMAL)
                    .option(AdjustPadding.NORMAL, "normal")
                    .option(AdjustPadding.COMPACT, "compact")
                    .build();

    static final ModeSetting<AdjustPrimaryMode> ADJUST_PRIMARY_MODE =
            new ModeSetting.Builder<AdjustPrimaryMode>()
                    .name("featurehud.adjust.primaryMode")
                    .defaultValue(AdjustPrimaryMode.PLAIN)
                    .option(AdjustPrimaryMode.PLAIN, "plain")
                    .option(AdjustPrimaryMode.RAINBOW, "rainbow")
                    .build();

    static final StringSetting ADJUST_PRIMARY_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.adjust.primaryColor")
                    .defaultValue("#435ad1")
                    .build();

    static final BooleanSetting ADJUST_USE_SECONDARY =
            new BooleanSetting.Builder()
                    .name("featurehud.adjust.useSecondary")
                    .defaultValue(false)
                    .build();

    static final ModeSetting<AdjustSecondaryMode> ADJUST_SECONDARY_MODE =
            new ModeSetting.Builder<AdjustSecondaryMode>()
                    .name("featurehud.adjust.secondaryMode")
                    .defaultValue(AdjustSecondaryMode.PLAIN)
                    .option(AdjustSecondaryMode.PLAIN, "plain")
                    .option(AdjustSecondaryMode.RAINBOW, "rainbow")
                    .build();

    static final StringSetting ADJUST_SECONDARY_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.adjust.secondaryColor")
                    .defaultValue("#9451ab")
                    .build();

    static final ModeSetting<AstralisDisplayMode> ASTRALIS_DISPLAY_MODE =
            new ModeSetting.Builder<AstralisDisplayMode>()
                    .name("featurehud.astralis.displayMode")
                    .defaultValue(AstralisDisplayMode.DEFAULT)
                    .option(AstralisDisplayMode.DEFAULT, "default")
                    .option(AstralisDisplayMode.SIMPLE, "simple")
                    .build();

    static final BooleanSetting ASTRALIS_LOWER_CASE =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.lowerCase")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_NO_SPACES =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.noSpaces")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_BACKGROUND =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.background")
                    .defaultValue(false)
                    .build();

    static final DoubleSetting ASTRALIS_RADIUS =
            new DoubleSetting.Builder()
                    .name("featurehud.astralis.radius")
                    .defaultValue(3)
                    .range(0, 8)
                    .build();

    static final BooleanSetting ASTRALIS_DYNAMIC_RADIUS =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.dynamicRadius")
                    .defaultValue(true)
                    .build();

    static final DoubleSetting ASTRALIS_SPACING =
            new DoubleSetting.Builder()
                    .name("featurehud.astralis.spacing")
                    .defaultValue(0)
                    .range(0, 10)
                    .build();

    static final BooleanSetting ASTRALIS_SIDE_LINE =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.sideLine")
                    .defaultValue(false)
                    .build();

    static final ModeSetting<AstralisSideLineMode> ASTRALIS_SIDE_LINE_MODE =
            new ModeSetting.Builder<AstralisSideLineMode>()
                    .name("featurehud.astralis.sideLineMode")
                    .defaultValue(AstralisSideLineMode.DEFAULT)
                    .option(AstralisSideLineMode.DEFAULT, "default")
                    .option(AstralisSideLineMode.FULL, "full")
                    .build();

    static final ModeSetting<AstralisFont> ASTRALIS_FONT =
            new ModeSetting.Builder<AstralisFont>()
                    .name("featurehud.astralis.font")
                    .defaultValue(AstralisFont.PRODUCT_SANS)
                    .option(AstralisFont.PRODUCT_SANS, "product_sans")
                    .option(AstralisFont.INTER, "inter")
                    .option(AstralisFont.SF_PRO, "sf_pro")
                    .option(AstralisFont.TAHOMA, "tahoma")
                    .option(AstralisFont.GEIST, "geist")
                    .option(AstralisFont.IBM_PLEX_SANS, "ibm_plex_sans")
                    .build();

    static final IntSetting ASTRALIS_FONT_SIZE =
            new IntSetting.Builder()
                    .name("featurehud.astralis.fontSize")
                    .defaultValue(10)
                    .range(6, 18)
                    .build();

    static final BooleanSetting ASTRALIS_SEMI_BOLD =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.semiBold")
                    .defaultValue(true)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_COMBAT =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hideCombat")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_PLAYER =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hidePlayer")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_MOVEMENT =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hideMovement")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_RENDER =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hideRender")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_WORLD =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hideWorld")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_MISC =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hideMisc")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_NETWORK =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hideNetwork")
                    .defaultValue(false)
                    .build();

    static final BooleanSetting ASTRALIS_HIDE_EXPERIMENT =
            new BooleanSetting.Builder()
                    .name("featurehud.astralis.hideExperiment")
                    .defaultValue(false)
                    .build();

    static final ModeSetting<AstralisColorMode> ASTRALIS_COLOR_MODE =
            new ModeSetting.Builder<AstralisColorMode>()
                    .name("featurehud.astralis.colorMode")
                    .defaultValue(AstralisColorMode.CLIENT)
                    .option(AstralisColorMode.CLIENT, "client")
                    .option(AstralisColorMode.PLAIN, "plain")
                    .option(AstralisColorMode.GRADIENT, "gradient")
                    .build();

    static final StringSetting ASTRALIS_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.astralis.color")
                    .defaultValue("#ffffff")
                    .build();

    static final StringSetting ASTRALIS_GRADIENT_FIRST =
            new StringSetting.Builder()
                    .name("featurehud.astralis.gradientFirst")
                    .defaultValue("#ffffff")
                    .build();

    static final StringSetting ASTRALIS_GRADIENT_SECOND =
            new StringSetting.Builder()
                    .name("featurehud.astralis.gradientSecond")
                    .defaultValue("#ffffff")
                    .build();

    static final StringSetting ASTRALIS_CLIENT_FIRST =
            new StringSetting.Builder()
                    .name("featurehud.astralis.clientFirst")
                    .defaultValue("#191970")
                    .build();

    static final StringSetting ASTRALIS_CLIENT_SECOND =
            new StringSetting.Builder()
                    .name("featurehud.astralis.clientSecond")
                    .defaultValue("#483d8b")
                    .build();

    static final IntSetting ASTRALIS_BACKGROUND_OPACITY =
            new IntSetting.Builder()
                    .name("featurehud.astralis.backgroundOpacity")
                    .defaultValue(55)
                    .range(0, 100)
                    .build();

    static final ModeSetting<RemixTheme> REMIX_THEME =
            new ModeSetting.Builder<RemixTheme>()
                    .name("featurehud.remix.theme")
                    .defaultValue(RemixTheme.ROUNDED)
                    .option(RemixTheme.ROUNDED, "rounded")
                    .option(RemixTheme.FLAT, "flat")
                    .option(RemixTheme.OLD, "old")
                    .option(RemixTheme.TEST, "test")
                    .option(RemixTheme.EXHIBITION, "exhibition")
                    .build();

    static final ModeSetting<RemixColorMode> REMIX_COLOR_MODE =
            new ModeSetting.Builder<RemixColorMode>()
                    .name("featurehud.remix.colorMode")
                    .defaultValue(RemixColorMode.CLIENT)
                    .option(RemixColorMode.CLIENT, "client")
                    .option(RemixColorMode.WHITE, "white")
                    .option(RemixColorMode.RED, "red")
                    .option(RemixColorMode.GREEN, "green")
                    .option(RemixColorMode.BLUE, "blue")
                    .option(RemixColorMode.PINK, "pink")
                    .option(RemixColorMode.ORANGE, "orange")
                    .option(RemixColorMode.RANDOM, "random")
                    .option(RemixColorMode.RAINBOW, "rainbow")
                    .option(RemixColorMode.CATEGORY, "category")
                    .build();

    static final ModeSetting<RemixSorting> REMIX_SORTING =
            new ModeSetting.Builder<RemixSorting>()
                    .name("featurehud.remix.sorting")
                    .defaultValue(RemixSorting.LENGTH)
                    .option(RemixSorting.ALPHABET, "alphabet")
                    .option(RemixSorting.LENGTH, "length")
                    .option(RemixSorting.INVERSE, "inverse")
                    .option(RemixSorting.RED, "red")
                    .option(RemixSorting.GREEN, "green")
                    .option(RemixSorting.BLUE, "blue")
                    .build();

    static final DoubleSetting REMIX_BORDER_SIZE =
            new DoubleSetting.Builder()
                    .name("featurehud.remix.borderSize")
                    .defaultValue(1.0D)
                    .range(0.0D, 5.0D)
                    .build();

    static final BooleanSetting REMIX_BREATHING =
            new BooleanSetting.Builder()
                    .name("featurehud.remix.breathing")
                    .defaultValue(true)
                    .build();

    static final BooleanSetting REMIX_MODLIST =
            new BooleanSetting.Builder()
                    .name("featurehud.remix.modlist")
                    .defaultValue(true)
                    .build();

    static final StringSetting REMIX_CLIENT_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.remix.clientColor")
                    .defaultValue("#2ecc71")
                    .build();

    static final ModeSetting<OpenAstolfoAnimation> OPEN_ASTOLFO_ANIMATION =
            new ModeSetting.Builder<OpenAstolfoAnimation>()
                    .name("featurehud.openAstolfo.animation")
                    .defaultValue(OpenAstolfoAnimation.IN)
                    .option(OpenAstolfoAnimation.OFF, "off")
                    .option(OpenAstolfoAnimation.IN, "in")
                    .option(OpenAstolfoAnimation.IN_VERTICAL, "in_vertical")
                    .build();

    static final IntSetting OPEN_ASTOLFO_SPACING =
            new IntSetting.Builder()
                    .name("featurehud.openAstolfo.spacing")
                    .defaultValue(0)
                    .range(0, 2)
                    .build();

    static final IntSetting OPEN_ASTOLFO_BACKGROUND =
            new IntSetting.Builder()
                    .name("featurehud.openAstolfo.background")
                    .defaultValue(60)
                    .range(0, 255)
                    .build();

    static final BooleanSetting OPEN_ASTOLFO_ARRAYLIST =
            new BooleanSetting.Builder()
                    .name("featurehud.openAstolfo.arraylist")
                    .defaultValue(true)
                    .build();

    static final ModeSetting<OpenAstolfoSort> OPEN_ASTOLFO_SORT =
            new ModeSetting.Builder<OpenAstolfoSort>()
                    .name("featurehud.openAstolfo.sort")
                    .defaultValue(OpenAstolfoSort.WIDTH)
                    .option(OpenAstolfoSort.WIDTH, "width")
                    .option(OpenAstolfoSort.ABC, "abc")
                    .build();

    static final StringSetting OPEN_ASTOLFO_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.openAstolfo.color")
                    .defaultValue("#a43691")
                    .build();

    static final ModeSetting<OpenAstolfoMode> OPEN_ASTOLFO_MODE =
            new ModeSetting.Builder<OpenAstolfoMode>()
                    .name("featurehud.openAstolfo.mode")
                    .defaultValue(OpenAstolfoMode.WAVY)
                    .option(OpenAstolfoMode.STATIC, "static")
                    .option(OpenAstolfoMode.WAVY, "wavy")
                    .option(OpenAstolfoMode.RAINBOW, "rainbow")
                    .option(OpenAstolfoMode.RAINBOW_2, "rainbow_2")
                    .option(OpenAstolfoMode.CATEGORY, "category")
                    .option(OpenAstolfoMode.TRANS, "trans")
                    .build();

    static final ModeSetting<OpenAstolfoBar> OPEN_ASTOLFO_BAR =
            new ModeSetting.Builder<OpenAstolfoBar>()
                    .name("featurehud.openAstolfo.bar")
                    .defaultValue(OpenAstolfoBar.NONE)
                    .option(OpenAstolfoBar.NONE, "none")
                    .option(OpenAstolfoBar.LEFT, "left")
                    .option(OpenAstolfoBar.RIGHT, "right")
                    .option(OpenAstolfoBar.FULL, "full")
                    .build();

    static final ModeSetting<OpenAstolfoPosition> OPEN_ASTOLFO_POSITION =
            new ModeSetting.Builder<OpenAstolfoPosition>()
                    .name("featurehud.openAstolfo.position")
                    .defaultValue(OpenAstolfoPosition.UP)
                    .option(OpenAstolfoPosition.UP, "up")
                    .option(OpenAstolfoPosition.DOWN, "down")
                    .build();

    static final BooleanSetting JELLO_ARRAYLIST =
            new BooleanSetting.Builder()
                    .name("featurehud.jello.arraylist")
                    .defaultValue(true)
                    .build();

    static final IntSetting JELLO_SHADOW_OPACITY =
            new IntSetting.Builder()
                    .name("featurehud.jello.shadowOpacity")
                    .defaultValue(70)
                    .range(0, 100)
                    .build();

    static final ModeSetting<Sigma411Mode> SIGMA_4_11_MODE =
            new ModeSetting.Builder<Sigma411Mode>()
                    .name("featurehud.sigma411.mode")
                    .defaultValue(Sigma411Mode.SIGMA)
                    .option(Sigma411Mode.SIGMA, "sigma")
                    .option(Sigma411Mode.JIGSAW, "jigsaw")
                    .build();

    static final ModeSetting<Sigma411ColorMode> SIGMA_4_11_COLOR_MODE =
            new ModeSetting.Builder<Sigma411ColorMode>()
                    .name("featurehud.sigma411.colorMode")
                    .defaultValue(Sigma411ColorMode.RAINBOW)
                    .option(Sigma411ColorMode.RAINBOW, "rainbow")
                    .option(Sigma411ColorMode.RANDOM, "random")
                    .option(Sigma411ColorMode.DEFAULT, "default")
                    .option(Sigma411ColorMode.CATEGORY, "category")
                    .build();

    static final ModeSetting<Sigma411Font> SIGMA_4_11_FONT =
            new ModeSetting.Builder<Sigma411Font>()
                    .name("featurehud.sigma411.font")
                    .defaultValue(Sigma411Font.SIGMA)
                    .option(Sigma411Font.SIGMA, "sigma")
                    .option(Sigma411Font.VANILLA, "vanilla")
                    .build();

    static final ModeSetting<Sigma411Animation> SIGMA_4_11_ANIMATION =
            new ModeSetting.Builder<Sigma411Animation>()
                    .name("featurehud.sigma411.animation")
                    .defaultValue(Sigma411Animation.SMOOTH)
                    .option(Sigma411Animation.SLIDE, "slide")
                    .option(Sigma411Animation.SMOOTH, "smooth")
                    .build();

    static final BooleanSetting SIGMA_4_11_SUFFIX =
            new BooleanSetting.Builder()
                    .name("featurehud.sigma411.suffix")
                    .defaultValue(true)
                    .build();

    // The source calls this Brightness, but passes it as HSB saturation (value is fixed at 1).
    static final DoubleSetting SIGMA_4_11_BRIGHTNESS =
            new DoubleSetting.Builder()
                    .name("featurehud.sigma411.brightness")
                    .defaultValue(0.6D)
                    .range(0.25D, 1.0D)
                    .build();

    static final DoubleSetting SIGMA_4_11_SPEED =
            new DoubleSetting.Builder()
                    .name("featurehud.sigma411.speed")
                    .defaultValue(3.0D)
                    .range(1.0D, 15.0D)
                    .build();

    static final DoubleSetting SIGMA_4_11_WIDTH =
            new DoubleSetting.Builder()
                    .name("featurehud.sigma411.width")
                    .defaultValue(10.0D)
                    .range(1.0D, 20.0D)
                    .build();

    static final StringSetting SIGMA_4_11_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.sigma411.color")
                    .defaultValue("#00c0ff")
                    .build();

    static final ModeSetting<FluxB14Theme> FLUX_B14_THEME =
            new ModeSetting.Builder<FluxB14Theme>()
                    .name("featurehud.fluxB14.theme")
                    .defaultValue(FluxB14Theme.DEFAULT)
                    .option(FluxB14Theme.DEFAULT, "default")
                    .option(FluxB14Theme.COLOR, "color")
                    .option(FluxB14Theme.MONKER, "monker")
                    .build();

    static final BooleanSetting FLUX_B14_ARRAYLIST =
            new BooleanSetting.Builder()
                    .name("featurehud.fluxB14.arraylist")
                    .defaultValue(true)
                    .build();

    static final DoubleSetting FLUX_B14_HUE =
            new DoubleSetting.Builder()
                    .name("featurehud.fluxB14.hue")
                    .defaultValue(0.2D)
                    .range(0.0D, 1.0D)
                    .build();

    static final DoubleSetting FLUX_B14_SATURATION =
            new DoubleSetting.Builder()
                    .name("featurehud.fluxB14.saturation")
                    .defaultValue(0.2D)
                    .range(0.0D, 1.0D)
                    .build();

    static final DoubleSetting FLUX_B14_BRIGHTNESS =
            new DoubleSetting.Builder()
                    .name("featurehud.fluxB14.brightness")
                    .defaultValue(0.2D)
                    .range(0.0D, 1.0D)
                    .build();

    static final ModeSetting<NovolineBackground> NOVOLINE_BACKGROUND =
            new ModeSetting.Builder<NovolineBackground>()
                    .name("featurehud.novoline.background")
                    .defaultValue(NovolineBackground.BAR)
                    .option(NovolineBackground.BAR, "bar")
                    .option(NovolineBackground.OUTLINE, "outline")
                    .option(NovolineBackground.SIMPLE, "simple")
                    .option(NovolineBackground.SPLIT, "split")
                    .build();

    static final ModeSetting<NovolineSuffix> NOVOLINE_SUFFIX =
            new ModeSetting.Builder<NovolineSuffix>()
                    .name("featurehud.novoline.suffix")
                    .defaultValue(NovolineSuffix.SIMPLE)
                    .option(NovolineSuffix.SIMPLE, "simple")
                    .option(NovolineSuffix.DASH, "dash")
                    .option(NovolineSuffix.BRACKET, "bracket")
                    .option(NovolineSuffix.NONE, "none")
                    .build();

    static final ModeSetting<NovolineColorMode> NOVOLINE_COLOR_MODE =
            new ModeSetting.Builder<NovolineColorMode>()
                    .name("featurehud.novoline.colorMode")
                    .defaultValue(NovolineColorMode.STATIC)
                    .option(NovolineColorMode.STATIC, "static")
                    .option(NovolineColorMode.RAINBOW, "rainbow")
                    .option(NovolineColorMode.ASTOLFO, "astolfo")
                    .option(NovolineColorMode.DYNAMIC, "dynamic")
                    .option(NovolineColorMode.TYPE, "type")
                    .build();

    static final StringSetting NOVOLINE_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.novoline.color")
                    .defaultValue("#8a8aff")
                    .build();

    static final BooleanSetting TEXT_SHADOW =
            new BooleanSetting.Builder().name("featurehud.textShadow").defaultValue(true).build();

    static final IntSetting PANEL_OPACITY =
            new IntSetting.Builder()
                    .name("featurehud.panelOpacity")
                    .defaultValue(35)
                    .range(0, 100)
                    .build();

    static final BooleanSetting USE_THEME_BACKGROUND =
            new BooleanSetting.Builder()
                    .name("featurehud.useThemeBackground")
                    .defaultValue(true)
                    .build();

    static final StringSetting BACKGROUND_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.backgroundColor")
                    .defaultValue("#2d2723")
                    .build();

    static final DoubleSetting SCALE =
            new DoubleSetting.Builder()
                    .name("featurehud.scale")
                    .defaultValue(0.78D)
                    .range(0.5D, 2.0D)
                    .build();

    /** -1 keeps the historic responsive right alignment until the user drags the HUD. */
    static final IntSetting POSITION_X =
            new IntSetting.Builder().name("featurehud.x").defaultValue(-1).range(-1, 10000).build();

    static final IntSetting POSITION_Y =
            new IntSetting.Builder().name("featurehud.y").defaultValue(5).range(0, 10000).build();

    static final BooleanSetting USE_THEME_COLOR =
            new BooleanSetting.Builder()
                    .name("featurehud.useThemeColor")
                    .defaultValue(true)
                    .build();

    static final StringSetting COLOR =
            new StringSetting.Builder().name("featurehud.color").defaultValue("#c49a6c").build();

    static final BooleanSetting SHOW_TITLE =
            new BooleanSetting.Builder().name("featurehud.showTitle").defaultValue(true).build();

    static final StringSetting TITLE =
            new StringSetting.Builder()
                    .name("featurehud.title")
                    .defaultValue(ClientBranding.name())
                    .build();

    static final StringSetting TITLE_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.titleColor")
                    .defaultValue("#ffffff")
                    .build();

    static final BooleanSetting SHOW_FPS =
            new BooleanSetting.Builder().name("featurehud.showFps").defaultValue(true).build();

    static final ModeSetting<HudFontMode> FONT_MODE =
            new ModeSetting.Builder<HudFontMode>()
                    .name("featurehud.fontMode")
                    .defaultValue(HudFontMode.SMOOTH)
                    .option(HudFontMode.ORIGINAL, "original")
                    .option(HudFontMode.MINECRAFT, "minecraft")
                    .option(HudFontMode.SMOOTH, "smooth")
                    .build();

    static final ModeSetting<NameColorMode> NAME_COLOR_MODE =
            new ModeSetting.Builder<NameColorMode>()
                    .name("featurehud.nameColorMode")
                    .defaultValue(NameColorMode.GRADIENT)
                    .option(NameColorMode.FIXED, "fixed")
                    .option(NameColorMode.GRADIENT, "gradient")
                    .option(NameColorMode.RAINBOW, "rainbow")
                    .build();

    static final ModeSetting<GradientDirection> GRADIENT_DIRECTION =
            new ModeSetting.Builder<GradientDirection>()
                    .name("featurehud.gradientDirection")
                    .defaultValue(GradientDirection.HORIZONTAL)
                    .option(GradientDirection.HORIZONTAL, "horizontal")
                    .option(GradientDirection.TOP_TO_BOTTOM, "top_to_bottom")
                    .option(GradientDirection.BOTTOM_TO_TOP, "bottom_to_top")
                    .build();

    static final StringSetting GRADIENT_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.gradientColor")
                    .defaultValue("#765cff")
                    .build();

    static final StringSetting PARAMETER_COLOR =
            new StringSetting.Builder()
                    .name("featurehud.parameterColor")
                    .defaultValue("#969696")
                    .build();

    static final DoubleSetting COLOR_SPEED =
            new DoubleSetting.Builder()
                    .name("featurehud.colorSpeed")
                    .defaultValue(0.35D)
                    .range(0.0D, 3.0D)
                    .build();

    static final DoubleSetting COLOR_SPREAD =
            new DoubleSetting.Builder()
                    .name("featurehud.colorSpread")
                    .defaultValue(0.025D)
                    .range(0.0D, 1.0D)
                    .build();

    static final DoubleSetting CHARACTER_COLOR_SPREAD =
            new DoubleSetting.Builder()
                    .name("featurehud.characterColorSpread")
                    .defaultValue(0.004D)
                    .range(0.0D, 0.05D)
                    .build();

    static final IntSetting ALPHA =
            new IntSetting.Builder()
                    .name("featurehud.alpha")
                    .defaultValue(100)
                    .range(0, 100)
                    .build();

    static boolean isVisible() {
        return VISIBLE.get();
    }

    static int setVisible(Minecraft client, boolean value) {
        VISIBLE.set(value);
        return showStatus(client);
    }

    static boolean isNovolineStyle() {
        return STYLE.get() == TextGuiStyle.NOVOLINE;
    }

    static boolean isTemposStyle() {
        return STYLE.get() == TextGuiStyle.TEMPOS;
    }

    static boolean isFluxB14Style() {
        return STYLE.get() == TextGuiStyle.FLUX_B14;
    }

    static int setAdjustArraylist(boolean value) {
        ADJUST_ARRAYLIST.set(value);
        return 1;
    }

    static int setAdjustBackground(boolean value) {
        ADJUST_BACKGROUND.set(value);
        return 1;
    }

    static int setAdjustSuffix(boolean value) {
        ADJUST_SUFFIX.set(value);
        return 1;
    }

    static List<String> adjustColorModeOptions() { return ADJUST_COLOR_MODE.optionIds(); }

    static int setAdjustColorMode(String value) {
        return ADJUST_COLOR_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> adjustBorderOptions() { return ADJUST_BORDER.optionIds(); }

    static int setAdjustBorder(String value) {
        return ADJUST_BORDER.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> adjustPaddingOptions() { return ADJUST_PADDING.optionIds(); }

    static int setAdjustPadding(String value) {
        return ADJUST_PADDING.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> adjustPrimaryModeOptions() { return ADJUST_PRIMARY_MODE.optionIds(); }

    static int setAdjustPrimaryMode(String value) {
        return ADJUST_PRIMARY_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static int setAdjustPrimaryColor(String value) {
        if (parseColor(value) == null) return 0;
        ADJUST_PRIMARY_COLOR.set(normalizeColor(value));
        return 1;
    }

    static int setAdjustUseSecondary(boolean value) {
        ADJUST_USE_SECONDARY.set(value);
        return 1;
    }

    static List<String> adjustSecondaryModeOptions() { return ADJUST_SECONDARY_MODE.optionIds(); }

    static int setAdjustSecondaryMode(String value) {
        return ADJUST_SECONDARY_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static int setAdjustSecondaryColor(String value) {
        if (parseColor(value) == null) return 0;
        ADJUST_SECONDARY_COLOR.set(normalizeColor(value));
        return 1;
    }

    static List<String> astralisDisplayModeOptions() { return ASTRALIS_DISPLAY_MODE.optionIds(); }

    static int setAstralisDisplayMode(String value) {
        return ASTRALIS_DISPLAY_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static int setAstralisLowerCase(boolean value) {
        ASTRALIS_LOWER_CASE.set(value);
        return 1;
    }

    static int setAstralisNoSpaces(boolean value) {
        ASTRALIS_NO_SPACES.set(value);
        return 1;
    }

    static int setAstralisBackground(boolean value) {
        ASTRALIS_BACKGROUND.set(value);
        return 1;
    }

    static int setAstralisRadius(double value) {
        ASTRALIS_RADIUS.set(value);
        return 1;
    }

    static int setAstralisDynamicRadius(boolean value) {
        ASTRALIS_DYNAMIC_RADIUS.set(value);
        return 1;
    }

    static int setAstralisSpacing(double value) {
        ASTRALIS_SPACING.set(value);
        return 1;
    }

    static int setAstralisSideLine(boolean value) {
        ASTRALIS_SIDE_LINE.set(value);
        return 1;
    }

    static List<String> astralisSideLineModeOptions() { return ASTRALIS_SIDE_LINE_MODE.optionIds(); }

    static int setAstralisSideLineMode(String value) {
        return ASTRALIS_SIDE_LINE_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> astralisFontOptions() { return ASTRALIS_FONT.optionIds(); }

    static int setAstralisFont(String value) {
        return ASTRALIS_FONT.tryDeserialize(value) ? 1 : 0;
    }

    static int setAstralisFontSize(int value) {
        ASTRALIS_FONT_SIZE.set(value);
        return 1;
    }

    static int setAstralisSemiBold(boolean value) {
        ASTRALIS_SEMI_BOLD.set(value);
        return 1;
    }

    static int setAstralisHideCombat(boolean value) {
        ASTRALIS_HIDE_COMBAT.set(value);
        return 1;
    }

    static int setAstralisHidePlayer(boolean value) {
        ASTRALIS_HIDE_PLAYER.set(value);
        return 1;
    }

    static int setAstralisHideMovement(boolean value) {
        ASTRALIS_HIDE_MOVEMENT.set(value);
        return 1;
    }

    static int setAstralisHideRender(boolean value) {
        ASTRALIS_HIDE_RENDER.set(value);
        return 1;
    }

    static int setAstralisHideWorld(boolean value) {
        ASTRALIS_HIDE_WORLD.set(value);
        return 1;
    }

    static int setAstralisHideMisc(boolean value) {
        ASTRALIS_HIDE_MISC.set(value);
        return 1;
    }

    static int setAstralisHideNetwork(boolean value) {
        ASTRALIS_HIDE_NETWORK.set(value);
        return 1;
    }

    static int setAstralisHideExperiment(boolean value) {
        ASTRALIS_HIDE_EXPERIMENT.set(value);
        return 1;
    }

    static List<String> astralisColorModeOptions() { return ASTRALIS_COLOR_MODE.optionIds(); }

    static int setAstralisColorMode(String value) {
        return ASTRALIS_COLOR_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static int setAstralisColor(String value) {
        if (parseColor(value) == null) return 0;
        ASTRALIS_COLOR.set(normalizeColor(value));
        return 1;
    }

    static int setAstralisGradientFirst(String value) {
        if (parseColor(value) == null) return 0;
        ASTRALIS_GRADIENT_FIRST.set(normalizeColor(value));
        return 1;
    }

    static int setAstralisGradientSecond(String value) {
        if (parseColor(value) == null) return 0;
        ASTRALIS_GRADIENT_SECOND.set(normalizeColor(value));
        return 1;
    }

    static int setAstralisClientFirst(String value) {
        if (parseColor(value) == null) return 0;
        ASTRALIS_CLIENT_FIRST.set(normalizeColor(value));
        return 1;
    }

    static int setAstralisClientSecond(String value) {
        if (parseColor(value) == null) return 0;
        ASTRALIS_CLIENT_SECOND.set(normalizeColor(value));
        return 1;
    }

    static int setAstralisBackgroundOpacity(int value) {
        ASTRALIS_BACKGROUND_OPACITY.set(value);
        return 1;
    }

    static boolean isAdjustStyle() { return STYLE.get() == TextGuiStyle.ADJUST; }

    static boolean isAdjustList() { return isAdjustStyle() && ADJUST_ARRAYLIST.get(); }

    static boolean isAdjustDefaultColor() { return isAdjustStyle() && ADJUST_COLOR_MODE.get() == AdjustColorMode.DEFAULT; }

    static boolean isAdjustPlainPrimary() { return isAdjustDefaultColor() && ADJUST_PRIMARY_MODE.get() == AdjustPrimaryMode.PLAIN; }

    static boolean isAdjustSecondary() { return isAdjustPlainPrimary() && ADJUST_USE_SECONDARY.get(); }

    static boolean isAdjustPlainSecondary() { return isAdjustSecondary() && ADJUST_SECONDARY_MODE.get() == AdjustSecondaryMode.PLAIN; }

    static boolean isAstralisStyle() { return STYLE.get() == TextGuiStyle.ASTRALIS; }

    static boolean isAstralisDefault() { return isAstralisStyle() && ASTRALIS_DISPLAY_MODE.get() == AstralisDisplayMode.DEFAULT; }

    static boolean isAstralisBackground() { return isAstralisDefault() && ASTRALIS_BACKGROUND.get(); }

    static boolean isAstralisAnyBackground() { return isAstralisStyle() && (!isAstralisDefault() || ASTRALIS_BACKGROUND.get()); }

    static boolean isAstralisSideLine() { return isAstralisDefault() && ASTRALIS_SIDE_LINE.get(); }

    static boolean isAstralisProductSans() { return isAstralisDefault() && ASTRALIS_FONT.get() == AstralisFont.PRODUCT_SANS; }

    static boolean isAstralisPlainColor() { return isAstralisStyle() && ASTRALIS_COLOR_MODE.get() == AstralisColorMode.PLAIN; }

    static boolean isAstralisGradientColor() { return isAstralisStyle() && ASTRALIS_COLOR_MODE.get() == AstralisColorMode.GRADIENT; }

    static boolean isAstralisClientColor() { return isAstralisStyle() && ASTRALIS_COLOR_MODE.get() == AstralisColorMode.CLIENT; }

    static boolean isRemixStyle() {
        return STYLE.get() == TextGuiStyle.REMIX;
    }

    static boolean isRemixClientColor() {
        return isRemixStyle() && REMIX_COLOR_MODE.get() == RemixColorMode.CLIENT;
    }

    static boolean isRemixBorderTheme() {
        return isRemixStyle() && REMIX_THEME.get() != RemixTheme.ROUNDED && REMIX_THEME.get() != RemixTheme.OLD;
    }

    static boolean isRemixOldTheme() {
        return isRemixStyle() && REMIX_THEME.get() == RemixTheme.OLD;
    }

    static List<String> remixThemeOptions() {
        return REMIX_THEME.optionIds();
    }

    static int setRemixTheme(String value) {
        return REMIX_THEME.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> remixColorModeOptions() {
        return REMIX_COLOR_MODE.optionIds();
    }

    static int setRemixColorMode(String value) {
        return REMIX_COLOR_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> remixSortingOptions() {
        return REMIX_SORTING.optionIds();
    }

    static int setRemixSorting(String value) {
        return REMIX_SORTING.tryDeserialize(value) ? 1 : 0;
    }

    static int setRemixBorderSize(double value) {
        REMIX_BORDER_SIZE.set(value);
        return 1;
    }

    static int setRemixBreathing(boolean value) {
        REMIX_BREATHING.set(value);
        return 1;
    }

    static int setRemixModlist(boolean value) {
        REMIX_MODLIST.set(value);
        return 1;
    }

    static int setRemixClientColor(String value) {
        if (parseColor(value) == null) return 0;
        REMIX_CLIENT_COLOR.set(normalizeColor(value));
        return 1;
    }

    static boolean isOpenAstolfoStyle() {
        return STYLE.get() == TextGuiStyle.OPEN_ASTOLFO;
    }

    static boolean isOpenAstolfoDown() {
        return isOpenAstolfoStyle() && OPEN_ASTOLFO_POSITION.get() == OpenAstolfoPosition.DOWN;
    }

    static boolean isOpenAstolfoCustomColor() {
        return isOpenAstolfoStyle() &&
                (OPEN_ASTOLFO_MODE.get() == OpenAstolfoMode.STATIC || OPEN_ASTOLFO_MODE.get() == OpenAstolfoMode.WAVY);
    }

    static List<String> openAstolfoAnimationOptions() {
        return OPEN_ASTOLFO_ANIMATION.optionIds();
    }

    static int setOpenAstolfoAnimation(String value) {
        return OPEN_ASTOLFO_ANIMATION.tryDeserialize(value) ? 1 : 0;
    }

    static int setOpenAstolfoSpacing(int value) {
        OPEN_ASTOLFO_SPACING.set(value);
        return 1;
    }

    static int setOpenAstolfoBackground(int value) {
        OPEN_ASTOLFO_BACKGROUND.set(value);
        return 1;
    }

    static int setOpenAstolfoArraylist(boolean value) {
        OPEN_ASTOLFO_ARRAYLIST.set(value);
        return 1;
    }

    static List<String> openAstolfoSortOptions() {
        return OPEN_ASTOLFO_SORT.optionIds();
    }

    static int setOpenAstolfoSort(String value) {
        return OPEN_ASTOLFO_SORT.tryDeserialize(value) ? 1 : 0;
    }

    static int setOpenAstolfoColor(String value) {
        if (parseColor(value) == null) return 0;
        OPEN_ASTOLFO_COLOR.set(normalizeColor(value));
        return 1;
    }

    static List<String> openAstolfoModeOptions() {
        return OPEN_ASTOLFO_MODE.optionIds();
    }

    static int setOpenAstolfoMode(String value) {
        return OPEN_ASTOLFO_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> openAstolfoBarOptions() {
        return OPEN_ASTOLFO_BAR.optionIds();
    }

    static int setOpenAstolfoBar(String value) {
        return OPEN_ASTOLFO_BAR.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> openAstolfoPositionOptions() {
        return OPEN_ASTOLFO_POSITION.optionIds();
    }

    static int setOpenAstolfoPosition(String value) {
        return OPEN_ASTOLFO_POSITION.tryDeserialize(value) ? 1 : 0;
    }

    static boolean isJelloStyle() {
        return STYLE.get() == TextGuiStyle.JELLO;
    }

    static boolean isSigma411Style() {
        return STYLE.get() == TextGuiStyle.SIGMA_4_11;
    }

    static boolean isSigma411Rainbow() {
        return isSigma411Style() && SIGMA_4_11_COLOR_MODE.get() == Sigma411ColorMode.RAINBOW;
    }

    static boolean isSigma411DefaultColor() {
        return isSigma411Style() && SIGMA_4_11_COLOR_MODE.get() == Sigma411ColorMode.DEFAULT;
    }

    static boolean isSigma411SigmaMode() {
        return isSigma411Style() && SIGMA_4_11_MODE.get() == Sigma411Mode.SIGMA;
    }

    static int setJelloArraylist(boolean value) {
        JELLO_ARRAYLIST.set(value);
        return 1;
    }

    static int setJelloShadowOpacity(int value) {
        JELLO_SHADOW_OPACITY.set(value);
        return 1;
    }

    static List<String> sigma411ModeOptions() {
        return SIGMA_4_11_MODE.optionIds();
    }

    static int setSigma411Mode(String value) {
        return SIGMA_4_11_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> sigma411ColorModeOptions() {
        return SIGMA_4_11_COLOR_MODE.optionIds();
    }

    static int setSigma411ColorMode(String value) {
        return SIGMA_4_11_COLOR_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> sigma411FontOptions() {
        return SIGMA_4_11_FONT.optionIds();
    }

    static int setSigma411Font(String value) {
        return SIGMA_4_11_FONT.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> sigma411AnimationOptions() {
        return SIGMA_4_11_ANIMATION.optionIds();
    }

    static int setSigma411Animation(String value) {
        return SIGMA_4_11_ANIMATION.tryDeserialize(value) ? 1 : 0;
    }

    static int setSigma411Suffix(boolean value) {
        SIGMA_4_11_SUFFIX.set(value);
        return 1;
    }

    static int setSigma411Brightness(double value) {
        SIGMA_4_11_BRIGHTNESS.set(value);
        return 1;
    }

    static int setSigma411Speed(double value) {
        SIGMA_4_11_SPEED.set(value);
        return 1;
    }

    static int setSigma411Width(double value) {
        SIGMA_4_11_WIDTH.set(value);
        return 1;
    }

    static int setSigma411Color(String value) {
        if (parseColor(value) == null) return 0;
        SIGMA_4_11_COLOR.set(normalizeColor(value));
        return 1;
    }

    static boolean isFluxB14ColorTheme() {
        return isFluxB14Style() && FLUX_B14_THEME.get() == FluxB14Theme.COLOR;
    }

    static List<String> fluxB14ThemeOptions() {
        return FLUX_B14_THEME.optionIds();
    }

    static int setFluxB14Theme(String value) {
        return FLUX_B14_THEME.tryDeserialize(value) ? 1 : 0;
    }

    static int setFluxB14Arraylist(boolean value) {
        FLUX_B14_ARRAYLIST.set(value);
        return 1;
    }

    static int setFluxB14Hue(double value) {
        FLUX_B14_HUE.set(value);
        return 1;
    }

    static int setFluxB14Saturation(double value) {
        FLUX_B14_SATURATION.set(value);
        return 1;
    }

    static int setFluxB14Brightness(double value) {
        FLUX_B14_BRIGHTNESS.set(value);
        return 1;
    }

    static List<String> styleOptions() {
        return STYLE.optionIds();
    }

    static int setStyle(String value) {
        return STYLE.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> novolineBackgroundOptions() {
        return NOVOLINE_BACKGROUND.optionIds();
    }

    static int setNovolineBackground(String value) {
        return NOVOLINE_BACKGROUND.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> novolineSuffixOptions() {
        return NOVOLINE_SUFFIX.optionIds();
    }

    static int setNovolineSuffix(String value) {
        return NOVOLINE_SUFFIX.tryDeserialize(value) ? 1 : 0;
    }

    static List<String> novolineColorModeOptions() {
        return NOVOLINE_COLOR_MODE.optionIds();
    }

    static int setNovolineColorMode(String value) {
        return NOVOLINE_COLOR_MODE.tryDeserialize(value) ? 1 : 0;
    }

    static int setNovolineColor(String value) {
        if (parseColor(value) == null) return 0;
        NOVOLINE_COLOR.set(normalizeColor(value));
        return 1;
    }

    static boolean isTextShadowEnabled() {
        return TEXT_SHADOW.get();
    }

    static int setTextShadowEnabled(boolean value) {
        TEXT_SHADOW.set(value);
        return 1;
    }

    static int setPanelOpacity(int value) {
        PANEL_OPACITY.set(value);
        return 1;
    }

    static int setUseThemeBackground(boolean value) {
        USE_THEME_BACKGROUND.set(value);
        return 1;
    }

    static int setBackgroundColor(String value) {
        if (parseColor(value) == null) return 0;
        BACKGROUND_COLOR.set(normalizeColor(value));
        USE_THEME_BACKGROUND.set(false);
        return 1;
    }

    static double scale() {
        return SCALE.get();
    }

    static int setScale(double value) {
        SCALE.set(value);
        return 1;
    }

    static int setShowTitle(boolean value) {
        SHOW_TITLE.set(value);
        return 1;
    }

    static int setShowFps(boolean value) {
        SHOW_FPS.set(value);
        return 1;
    }

    static int setTitleColor(String value) {
        if (parseColor(value) == null) return 0;
        TITLE_COLOR.set(normalizeColor(value));
        return 1;
    }

    static List<String> fontModeOptions() {
        return FONT_MODE.optionIds();
    }

    static int setFontMode(String value) {
        FONT_MODE.deserialize(value);
        return 1;
    }

    static int setUseThemeColor(boolean value) {
        USE_THEME_COLOR.set(value);
        return 1;
    }

    static int setColor(String value) {
        if (parseColor(value) == null) return 0;
        COLOR.set(normalizeColor(value));
        USE_THEME_COLOR.set(false);
        return 1;
    }

    static List<String> nameColorModeOptions() {
        return NAME_COLOR_MODE.optionIds();
    }

    static int setNameColorMode(String value) {
        NAME_COLOR_MODE.deserialize(value);
        return 1;
    }

    static List<String> gradientDirectionOptions() {
        return GRADIENT_DIRECTION.optionIds();
    }

    static int setGradientDirection(String value) {
        GRADIENT_DIRECTION.deserialize(value);
        return 1;
    }

    static int setGradientColor(String value) {
        if (parseColor(value) == null) return 0;
        GRADIENT_COLOR.set(normalizeColor(value));
        return 1;
    }

    static int setParameterColor(String value) {
        if (parseColor(value) == null) return 0;
        PARAMETER_COLOR.set(normalizeColor(value));
        return 1;
    }

    static int setColorSpeed(double value) {
        COLOR_SPEED.set(value);
        return 1;
    }

    static int setColorSpread(double value) {
        COLOR_SPREAD.set(value);
        return 1;
    }

    static int setCharacterColorSpread(double value) {
        CHARACTER_COLOR_SPREAD.set(value);
        return 1;
    }

    static int setAlpha(int value) {
        ALPHA.set(value);
        return 1;
    }

    static int setPositionX(int value) {
        POSITION_X.set(value);
        return 1;
    }

    static int setPositionY(int value) {
        POSITION_Y.set(value);
        return 1;
    }

    static int showStatus(Minecraft client) {
        ClientChat.send(
                client, "Native feature HUD " + (VISIBLE.get() ? "enabled" : "disabled") + ".");
        return 1;
    }

    static int setTitle(Minecraft client, String value) {
        String next = normalizeTitle(value);
        if (next.isEmpty()) {
            ClientChat.send(client, "HUD title cannot be empty.");
            return 0;
        }
        TITLE.set(next);
        return showTitle(client);
    }

    static int showTitle(Minecraft client) {
        ClientChat.send(client, "HUD title: " + title() + ". Usage: .tempos hud title <text>.");
        return 1;
    }

    static String title() {
        String configured = TITLE.get().trim();
        return configured.isEmpty() ? ClientBranding.name() : configured;
    }

    static String titleText() {
        return title();
    }

    private static String lastHeaderTitle;
    private static int lastHeaderFps;
    private static String headerWithFps;

    static String header(Minecraft client) {
        String text = title();
        if (!SHOW_FPS.get()) return text;
        int fps = client.getFps();
        if (fps != lastHeaderFps || !text.equals(lastHeaderTitle)) {
            lastHeaderTitle = text;
            lastHeaderFps = fps;
            headerWithFps = text + " [" + fps + "]";
        }
        return headerWithFps;
    }

    static String normalizeTitle(String value) {
        String normalized = value == null ? "" : value.replaceAll("[\\p{Cntrl}]", "").trim();
        return normalized.length() <= 32 ? normalized : normalized.substring(0, 32);
    }

    static Integer parseColor(String raw) {
        if (raw == null) return null;
        String value = raw.trim().replace("#", "");
        try {
            if (value.length() == 6 || value.length() == 8) return ColorCodec.parseRgbOrArgb(value);
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    static String normalizeColor(String raw) {
        String value = raw.trim().replace("#", "");
        return "#" + value.toLowerCase(java.util.Locale.ROOT);
    }
}
