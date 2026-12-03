package com.blanoir.tempos.client.module.impl.render;

import static com.blanoir.tempos.client.module.framework.SettingFactory.bool;
import static com.blanoir.tempos.client.module.framework.SettingFactory.cfgBool;
import static com.blanoir.tempos.client.module.framework.SettingFactory.choice;
import static com.blanoir.tempos.client.module.framework.SettingFactory.colorText;
import static com.blanoir.tempos.client.module.framework.SettingFactory.integer;
import static com.blanoir.tempos.client.module.framework.SettingFactory.number;
import static com.blanoir.tempos.client.module.framework.SettingFactory.text;

import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.ui.hud.HudOptions;
import com.google.gson.JsonPrimitive;

import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.function.BooleanSupplier;

@ModuleInfo(
        category = ModuleCategory.RENDER,
        description = "Configures the title, enabled-module list, colors, and other HUD text.")
public final class TextGui extends ClientFeature {
    public static final TextGui INSTANCE = new TextGui();

    private TextGui() {
        super("hud", "Text GUI");
    }

    @Override
    public boolean isEnabled() {
        return HudOptions.isVisible();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        return HudOptions.setVisible(client, value);
    }

    @Override
    protected Setting[] defineSettings() {
        BooleanSupplier temposStyle = HudOptions::isTemposStyle;
        BooleanSupplier showTitle = cfgBool("featurehud.showTitle", true);
        return new Setting[] {
            styleSetting(),
            choice(
                            "novoline_background",
                            "Novoline background",
                            "featurehud.novoline.background",
                            "bar",
                            HudOptions.novolineBackgroundOptions(),
                            HudOptions::setNovolineBackground)
                    .visibleWhen(HudOptions::isNovolineStyle),
            choice(
                            "novoline_suffix",
                            "Novoline suffix",
                            "featurehud.novoline.suffix",
                            "simple",
                            HudOptions.novolineSuffixOptions(),
                            HudOptions::setNovolineSuffix)
                    .visibleWhen(HudOptions::isNovolineStyle),
            choice(
                            "novoline_color_mode",
                            "Novoline color mode",
                            "featurehud.novoline.colorMode",
                            "static",
                            HudOptions.novolineColorModeOptions(),
                            HudOptions::setNovolineColorMode)
                    .visibleWhen(HudOptions::isNovolineStyle),
            colorText(
                            "novoline_color",
                            "Novoline color",
                            "featurehud.novoline.color",
                            "#8a8aff",
                            HudOptions::setNovolineColor)
                    .visibleWhen(HudOptions::isNovolineStyle),
            choice(
                            "flux_b14_theme",
                            "Flux B14 theme",
                            "featurehud.fluxB14.theme",
                            "default",
                            HudOptions.fluxB14ThemeOptions(),
                            HudOptions::setFluxB14Theme)
                    .visibleWhen(HudOptions::isFluxB14Style),
            bool(
                            "flux_b14_arraylist",
                            "Show module list",
                            "featurehud.fluxB14.arraylist",
                            true,
                            HudOptions::setFluxB14Arraylist)
                    .visibleWhen(HudOptions::isFluxB14Style),
            number(
                            "flux_b14_hue",
                            "Hue",
                            "featurehud.fluxB14.hue",
                            .2,
                            0,
                            1,
                            .01,
                            HudOptions::setFluxB14Hue)
                    .visibleWhen(HudOptions::isFluxB14ColorTheme),
            number(
                            "flux_b14_saturation",
                            "Saturation",
                            "featurehud.fluxB14.saturation",
                            .2,
                            0,
                            1,
                            .01,
                            HudOptions::setFluxB14Saturation)
                    .visibleWhen(HudOptions::isFluxB14ColorTheme),
            number(
                            "flux_b14_brightness",
                            "Brightness",
                            "featurehud.fluxB14.brightness",
                            .2,
                            0,
                            1,
                            .01,
                            HudOptions::setFluxB14Brightness)
                    .visibleWhen(HudOptions::isFluxB14ColorTheme),
            bool(
                            "jello_arraylist",
                            "Show module list",
                            "featurehud.jello.arraylist",
                            true,
                            HudOptions::setJelloArraylist)
                    .visibleWhen(HudOptions::isJelloStyle),
            integer(
                            "jello_shadow_opacity",
                            "Jello shadow opacity",
                            "featurehud.jello.shadowOpacity",
                            70, 0, 100, 1,
                            HudOptions::setJelloShadowOpacity)
                    .visibleWhen(HudOptions::isJelloStyle),
            choice(
                            "sigma411_mode",
                            "Sigma HUD mode",
                            "featurehud.sigma411.mode",
                            "sigma", HudOptions.sigma411ModeOptions(),
                            HudOptions::setSigma411Mode)
                    .visibleWhen(HudOptions::isSigma411Style),
            choice(
                            "sigma411_color_mode",
                            "Sigma color mode",
                            "featurehud.sigma411.colorMode",
                            "rainbow", HudOptions.sigma411ColorModeOptions(),
                            HudOptions::setSigma411ColorMode)
                    .visibleWhen(HudOptions::isSigma411Style),
            choice(
                            "sigma411_font",
                            "Sigma font",
                            "featurehud.sigma411.font",
                            "sigma", HudOptions.sigma411FontOptions(),
                            HudOptions::setSigma411Font)
                    .visibleWhen(HudOptions::isSigma411SigmaMode),
            choice(
                            "sigma411_animation",
                            "Sigma animation",
                            "featurehud.sigma411.animation",
                            "smooth", HudOptions.sigma411AnimationOptions(),
                            HudOptions::setSigma411Animation)
                    .visibleWhen(HudOptions::isSigma411Style),
            bool(
                            "sigma411_suffix",
                            "Show module suffix",
                            "featurehud.sigma411.suffix",
                            true,
                            HudOptions::setSigma411Suffix)
                    .visibleWhen(HudOptions::isSigma411Style),
            number(
                            "sigma411_brightness",
                            "Rainbow saturation",
                            "featurehud.sigma411.brightness",
                            .6, .25, 1, .05,
                            HudOptions::setSigma411Brightness)
                    .visibleWhen(HudOptions::isSigma411Rainbow),
            number(
                            "sigma411_speed",
                            "Rainbow speed",
                            "featurehud.sigma411.speed",
                            3, 1, 15, .05,
                            HudOptions::setSigma411Speed)
                    .visibleWhen(HudOptions::isSigma411Rainbow),
            number(
                            "sigma411_width",
                            "Rainbow width",
                            "featurehud.sigma411.width",
                            10, 1, 20, .05,
                            HudOptions::setSigma411Width)
                    .visibleWhen(HudOptions::isSigma411Rainbow),
            colorText(
                            "sigma411_color",
                            "Sigma fixed color",
                            "featurehud.sigma411.color",
                            "#00c0ff",
                            HudOptions::setSigma411Color)
                    .visibleWhen(HudOptions::isSigma411DefaultColor),
            choice(
                            "open_astolfo_animation",
                            "OpenAstolfo animation",
                            "featurehud.openAstolfo.animation",
                            "in", HudOptions.openAstolfoAnimationOptions(),
                            HudOptions::setOpenAstolfoAnimation)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            integer(
                            "open_astolfo_spacing",
                            "Row spacing",
                            "featurehud.openAstolfo.spacing",
                            0, 0, 2, 1,
                            HudOptions::setOpenAstolfoSpacing)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            integer(
                            "open_astolfo_background",
                            "Background opacity",
                            "featurehud.openAstolfo.background",
                            60, 0, 255, 1,
                            HudOptions::setOpenAstolfoBackground)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            bool(
                            "open_astolfo_arraylist",
                            "Show module list",
                            "featurehud.openAstolfo.arraylist",
                            true,
                            HudOptions::setOpenAstolfoArraylist)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            choice(
                            "open_astolfo_sort",
                            "Sort modules",
                            "featurehud.openAstolfo.sort",
                            "width", HudOptions.openAstolfoSortOptions(),
                            HudOptions::setOpenAstolfoSort)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            colorText(
                            "open_astolfo_color",
                            "OpenAstolfo color",
                            "featurehud.openAstolfo.color",
                            "#a43691",
                            HudOptions::setOpenAstolfoColor)
                    .visibleWhen(HudOptions::isOpenAstolfoCustomColor),
            choice(
                            "open_astolfo_mode",
                            "OpenAstolfo color mode",
                            "featurehud.openAstolfo.mode",
                            "wavy", HudOptions.openAstolfoModeOptions(),
                            HudOptions::setOpenAstolfoMode)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            choice(
                            "open_astolfo_bar",
                            "OpenAstolfo bar",
                            "featurehud.openAstolfo.bar",
                            "none", HudOptions.openAstolfoBarOptions(),
                            HudOptions::setOpenAstolfoBar)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            choice(
                            "open_astolfo_position",
                            "List position",
                            "featurehud.openAstolfo.position",
                            "up", HudOptions.openAstolfoPositionOptions(),
                            HudOptions::setOpenAstolfoPosition)
                    .visibleWhen(HudOptions::isOpenAstolfoStyle),
            bool(
                            "adjust_arraylist", "Show module list",
                            "featurehud.adjust.arraylist", true,
                            HudOptions::setAdjustArraylist)
                    .visibleWhen(HudOptions::isAdjustStyle),
            bool(
                            "adjust_background", "Adjust background",
                            "featurehud.adjust.background", true,
                            HudOptions::setAdjustBackground)
                    .visibleWhen(HudOptions::isAdjustList),
            bool(
                            "adjust_suffix", "Adjust suffix",
                            "featurehud.adjust.suffix", true,
                            HudOptions::setAdjustSuffix)
                    .visibleWhen(HudOptions::isAdjustList),
            choice(
                            "adjust_color_mode", "Adjust color",
                            "featurehud.adjust.colorMode", "default", HudOptions.adjustColorModeOptions(),
                            HudOptions::setAdjustColorMode)
                    .visibleWhen(HudOptions::isAdjustStyle),
            choice(
                            "adjust_border", "Adjust border",
                            "featurehud.adjust.border", "full", HudOptions.adjustBorderOptions(),
                            HudOptions::setAdjustBorder)
                    .visibleWhen(HudOptions::isAdjustList),
            choice(
                            "adjust_padding", "Adjust padding",
                            "featurehud.adjust.padding", "normal", HudOptions.adjustPaddingOptions(),
                            HudOptions::setAdjustPadding)
                    .visibleWhen(HudOptions::isAdjustList),
            choice(
                            "adjust_primary_mode", "Adjust primary mode",
                            "featurehud.adjust.primaryMode", "plain", HudOptions.adjustPrimaryModeOptions(),
                            HudOptions::setAdjustPrimaryMode)
                    .visibleWhen(HudOptions::isAdjustDefaultColor),
            colorText(
                            "adjust_primary_color", "Adjust primary color",
                            "featurehud.adjust.primaryColor", "#435ad1",
                            HudOptions::setAdjustPrimaryColor)
                    .visibleWhen(HudOptions::isAdjustPlainPrimary),
            bool(
                            "adjust_use_secondary", "Adjust enable secondary",
                            "featurehud.adjust.useSecondary", false,
                            HudOptions::setAdjustUseSecondary)
                    .visibleWhen(HudOptions::isAdjustPlainPrimary),
            choice(
                            "adjust_secondary_mode", "Adjust secondary mode",
                            "featurehud.adjust.secondaryMode", "plain", HudOptions.adjustSecondaryModeOptions(),
                            HudOptions::setAdjustSecondaryMode)
                    .visibleWhen(HudOptions::isAdjustSecondary),
            colorText(
                            "adjust_secondary_color", "Adjust secondary color",
                            "featurehud.adjust.secondaryColor", "#9451ab",
                            HudOptions::setAdjustSecondaryColor)
                    .visibleWhen(HudOptions::isAdjustPlainSecondary),
            choice(
                            "astralis_display_mode", "Astralis display",
                            "featurehud.astralis.displayMode", "default", HudOptions.astralisDisplayModeOptions(),
                            HudOptions::setAstralisDisplayMode)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_lower_case", "Astralis lower case",
                            "featurehud.astralis.lowerCase", false,
                            HudOptions::setAstralisLowerCase)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_no_spaces", "Astralis remove name spaces",
                            "featurehud.astralis.noSpaces", false,
                            HudOptions::setAstralisNoSpaces)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_background", "Astralis background",
                            "featurehud.astralis.background", false,
                            HudOptions::setAstralisBackground)
                    .visibleWhen(HudOptions::isAstralisDefault),
            number(
                            "astralis_radius", "Astralis radius",
                            "featurehud.astralis.radius", 3, 0, 8, 0.5,
                            HudOptions::setAstralisRadius)
                    .visibleWhen(HudOptions::isAstralisBackground),
            bool(
                            "astralis_dynamic_radius", "Astralis dynamic radius",
                            "featurehud.astralis.dynamicRadius", true,
                            HudOptions::setAstralisDynamicRadius)
                    .visibleWhen(HudOptions::isAstralisBackground),
            number(
                            "astralis_spacing", "Astralis spacing",
                            "featurehud.astralis.spacing", 0, 0, 10, 0.5,
                            HudOptions::setAstralisSpacing)
                    .visibleWhen(HudOptions::isAstralisDefault),
            bool(
                            "astralis_side_line", "Astralis side line",
                            "featurehud.astralis.sideLine", false,
                            HudOptions::setAstralisSideLine)
                    .visibleWhen(HudOptions::isAstralisDefault),
            choice(
                            "astralis_side_line_mode", "Astralis side line mode",
                            "featurehud.astralis.sideLineMode", "default", HudOptions.astralisSideLineModeOptions(),
                            HudOptions::setAstralisSideLineMode)
                    .visibleWhen(HudOptions::isAstralisSideLine),
            choice(
                            "astralis_font", "Astralis font",
                            "featurehud.astralis.font", "product_sans", HudOptions.astralisFontOptions(),
                            HudOptions::setAstralisFont)
                    .visibleWhen(HudOptions::isAstralisDefault),
            integer(
                            "astralis_font_size", "Astralis font size",
                            "featurehud.astralis.fontSize", 10, 6, 18, 1,
                            HudOptions::setAstralisFontSize)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_semi_bold", "Astralis semi bold",
                            "featurehud.astralis.semiBold", true,
                            HudOptions::setAstralisSemiBold)
                    .visibleWhen(HudOptions::isAstralisProductSans),
            bool(
                            "astralis_hide_combat", "Astralis hide Combat",
                            "featurehud.astralis.hideCombat", false,
                            HudOptions::setAstralisHideCombat)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_hide_player", "Astralis hide Player",
                            "featurehud.astralis.hidePlayer", false,
                            HudOptions::setAstralisHidePlayer)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_hide_movement", "Astralis hide Movement",
                            "featurehud.astralis.hideMovement", false,
                            HudOptions::setAstralisHideMovement)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_hide_render", "Astralis hide Render",
                            "featurehud.astralis.hideRender", false,
                            HudOptions::setAstralisHideRender)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_hide_world", "Astralis hide World",
                            "featurehud.astralis.hideWorld", false,
                            HudOptions::setAstralisHideWorld)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_hide_misc", "Astralis hide Misc",
                            "featurehud.astralis.hideMisc", false,
                            HudOptions::setAstralisHideMisc)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_hide_network", "Astralis hide Network",
                            "featurehud.astralis.hideNetwork", false,
                            HudOptions::setAstralisHideNetwork)
                    .visibleWhen(HudOptions::isAstralisStyle),
            bool(
                            "astralis_hide_experiment", "Astralis hide Experiment",
                            "featurehud.astralis.hideExperiment", false,
                            HudOptions::setAstralisHideExperiment)
                    .visibleWhen(HudOptions::isAstralisStyle),
            choice(
                            "astralis_color_mode", "Astralis color mode",
                            "featurehud.astralis.colorMode", "client", HudOptions.astralisColorModeOptions(),
                            HudOptions::setAstralisColorMode)
                    .visibleWhen(HudOptions::isAstralisStyle),
            colorText(
                            "astralis_color", "Astralis plain color",
                            "featurehud.astralis.color", "#ffffff",
                            HudOptions::setAstralisColor)
                    .visibleWhen(HudOptions::isAstralisPlainColor),
            colorText(
                            "astralis_gradient_first", "Astralis gradient color 1",
                            "featurehud.astralis.gradientFirst", "#ffffff",
                            HudOptions::setAstralisGradientFirst)
                    .visibleWhen(HudOptions::isAstralisGradientColor),
            colorText(
                            "astralis_gradient_second", "Astralis gradient color 2",
                            "featurehud.astralis.gradientSecond", "#ffffff",
                            HudOptions::setAstralisGradientSecond)
                    .visibleWhen(HudOptions::isAstralisGradientColor),
            colorText(
                            "astralis_client_first", "Astralis theme color 1",
                            "featurehud.astralis.clientFirst", "#191970",
                            HudOptions::setAstralisClientFirst)
                    .visibleWhen(HudOptions::isAstralisClientColor),
            colorText(
                            "astralis_client_second", "Astralis theme color 2",
                            "featurehud.astralis.clientSecond", "#483d8b",
                            HudOptions::setAstralisClientSecond)
                    .visibleWhen(HudOptions::isAstralisClientColor),
            integer(
                            "astralis_background_opacity", "Astralis background opacity",
                            "featurehud.astralis.backgroundOpacity", 55, 0, 100, 1,
                            HudOptions::setAstralisBackgroundOpacity)
                    .visibleWhen(HudOptions::isAstralisAnyBackground),
            choice(
                            "remix_theme",
                            "Remix HUD",
                            "featurehud.remix.theme",
                            "rounded", HudOptions.remixThemeOptions(),
                            HudOptions::setRemixTheme)
                    .visibleWhen(HudOptions::isRemixStyle),
            choice(
                            "remix_color_mode",
                            "Remix color mode",
                            "featurehud.remix.colorMode",
                            "client", HudOptions.remixColorModeOptions(),
                            HudOptions::setRemixColorMode)
                    .visibleWhen(HudOptions::isRemixStyle),
            choice(
                            "remix_sorting",
                            "Remix sorting",
                            "featurehud.remix.sorting",
                            "length", HudOptions.remixSortingOptions(),
                            HudOptions::setRemixSorting)
                    .visibleWhen(HudOptions::isRemixStyle),
            number(
                            "remix_border_size",
                            "Remix border size",
                            "featurehud.remix.borderSize",
                            1, 0, 5, .5,
                            HudOptions::setRemixBorderSize)
                    .visibleWhen(HudOptions::isRemixBorderTheme),
            bool(
                            "remix_breathing",
                            "Remix color breathing",
                            "featurehud.remix.breathing",
                            true,
                            HudOptions::setRemixBreathing)
                    .visibleWhen(HudOptions::isRemixStyle),
            bool(
                            "remix_modlist",
                            "Show module list",
                            "featurehud.remix.modlist",
                            true,
                            HudOptions::setRemixModlist)
                    .visibleWhen(HudOptions::isRemixStyle),
            colorText(
                            "remix_client_color",
                            "Remix client color",
                            "featurehud.remix.clientColor",
                            "#2ecc71",
                            HudOptions::setRemixClientColor)
                    .visibleWhen(HudOptions::isRemixClientColor),
            bool(
                    "show_title",
                    "Show title bar",
                    "featurehud.showTitle",
                    true,
                    HudOptions::setShowTitle),
            text("title", "Custom title", HudOptions::titleText, HudOptions::setTitle)
                    .withDefault(com.blanoir.tempos.client.config.ClientBranding.DEFAULT_NAME)
                    .visibleWhen(showTitle),
            colorText(
                            "title_color",
                            "Title color",
                            "featurehud.titleColor",
                            "#ffffff",
                            HudOptions::setTitleColor)
                    .visibleWhen(() -> temposStyle.getAsBoolean() && showTitle.getAsBoolean()),
            bool("show_fps", "Show FPS", "featurehud.showFps", true, HudOptions::setShowFps)
                    .visibleWhen(showTitle),
            choice(
                    "font_mode",
                    "Font",
                    "featurehud.fontMode",
                    "smooth",
                    HudOptions.fontModeOptions(),
                    HudOptions::setFontMode)
                    .visibleWhen(() -> !HudOptions.isSigma411Style() && !HudOptions.isRemixOldTheme()
                            && !HudOptions.isAdjustStyle() && !HudOptions.isAstralisStyle()),
            bool(
                    "text_shadow",
                    "Text shadow",
                    "featurehud.textShadow",
                    true,
                    HudOptions::setTextShadowEnabled)
                    .visibleWhen(() -> !HudOptions.isJelloStyle()
                            && (!HudOptions.isSigma411Style() || HudOptions.isSigma411SigmaMode())),
            integer(
                    "panel_opacity",
                    "Panel opacity",
                    "featurehud.panelOpacity",
                    35,
                    0,
                    100,
                    1,
                    HudOptions::setPanelOpacity)
                    .visibleWhen(() -> HudOptions.isTemposStyle() || HudOptions.isNovolineStyle()),
            bool(
                    "theme_background",
                    "Use theme background",
                    "featurehud.useThemeBackground",
                    true,
                    HudOptions::setUseThemeBackground)
                    .visibleWhen(temposStyle),
            colorText(
                    "background_color",
                    "Background color",
                    "featurehud.backgroundColor",
                    "#2d2723",
                    HudOptions::setBackgroundColor)
                    .visibleWhen(temposStyle),
            number("scale", "Scale", "featurehud.scale", .78, .5, 2, .01, HudOptions::setScale),
            integer("x", "Position X", "featurehud.x", -1, -1, 10000, 1, HudOptions::setPositionX),
            integer("y", "Position Y", "featurehud.y", 5, 0, 10000, 1, HudOptions::setPositionY),
            bool(
                    "theme_color",
                    "Use theme color",
                    "featurehud.useThemeColor",
                    true,
                    HudOptions::setUseThemeColor)
                    .visibleWhen(temposStyle),
            choice(
                    "name_color_mode",
                    "Name color mode",
                    "featurehud.nameColorMode",
                    "gradient",
                    HudOptions.nameColorModeOptions(),
                    HudOptions::setNameColorMode)
                    .visibleWhen(temposStyle),
            choice(
                    "gradient_direction",
                    "Gradient direction",
                    "featurehud.gradientDirection",
                    "horizontal",
                    HudOptions.gradientDirectionOptions(),
                    HudOptions::setGradientDirection)
                    .visibleWhen(temposStyle),
            colorText(
                    "color",
                    "Primary name color",
                    "featurehud.color",
                    "#c49a6c",
                    HudOptions::setColor)
                    .visibleWhen(temposStyle),
            colorText(
                    "gradient_color",
                    "Secondary name color",
                    "featurehud.gradientColor",
                    "#765cff",
                    HudOptions::setGradientColor)
                    .visibleWhen(temposStyle),
            colorText(
                    "parameter_color",
                    "Parameter color",
                    "featurehud.parameterColor",
                    "#969696",
                    HudOptions::setParameterColor)
                    .visibleWhen(temposStyle),
            number(
                    "color_speed",
                    "Color speed",
                    "featurehud.colorSpeed",
                    .35,
                    0,
                    3,
                    .01,
                    HudOptions::setColorSpeed)
                    .visibleWhen(temposStyle),
            number(
                    "color_spread",
                    "Color row spread",
                    "featurehud.colorSpread",
                    .025,
                    0,
                    1,
                    .005,
                    HudOptions::setColorSpread)
                    .visibleWhen(temposStyle),
            number(
                    "character_color_spread",
                    "Character color spread",
                    "featurehud.characterColorSpread",
                    .004,
                    0,
                    .05,
                    .001,
                    HudOptions::setCharacterColorSpread)
                    .visibleWhen(temposStyle),
            integer("alpha", "Alpha", "featurehud.alpha", 100, 0, 100, 1, HudOptions::setAlpha)
        };
    }

    private static Setting styleSetting() {
        Setting stored = choice(
                "style", "Style", "featurehud.style", "tempos",
                HudOptions.styleOptions(), HudOptions::setStyle);
        List<String> ids = stored.options();
        List<String> names = ids.stream().map(TextGui::styleName).toList();
        // Display client names while keeping the existing profile IDs and style dispatch.
        return new Setting(
                stored.id(), stored.name(), stored.type(),
                () -> new JsonPrimitive(styleName(stored.value().get().getAsString())),
                null, null, null, names,
                (client, value) -> {
                    String selected = value.getAsString();
                    int index = names.indexOf(selected);
                    stored.apply().apply(client,
                            new JsonPrimitive(index >= 0 ? ids.get(index) : selected));
                }).withDefault(styleName(stored.defaultValue().getAsString()));
    }

    private static String styleName(String id) {
        return switch (id) {
            case "tempos" -> "Tempos";
            case "novoline" -> "Novoline";
            case "flux_b14" -> "Flux";
            case "jello" -> "Jello";
            case "sigma_4_11" -> "Sigma";
            case "open_astolfo" -> "Astolfo";
            case "remix" -> "Remix";
            case "adjust" -> "Adjust";
            case "astralis" -> "Astralis";
            default -> id;
        };
    }

    @Override
    public ModuleModel.Module toDescriptor() {
        return super.toDescriptor().withDefaultEnabled(true);
    }
}
