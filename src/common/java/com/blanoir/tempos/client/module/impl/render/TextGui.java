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

import net.minecraft.client.Minecraft;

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
            choice(
                    "style",
                    "Style",
                    "featurehud.style",
                    "tempos",
                    HudOptions.styleOptions(),
                    HudOptions::setStyle),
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
                    .visibleWhen(() -> !HudOptions.isSigma411Style() && !HudOptions.isRemixOldTheme()),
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

    @Override
    public ModuleModel.Module toDescriptor() {
        return super.toDescriptor().withDefaultEnabled(true);
    }
}
