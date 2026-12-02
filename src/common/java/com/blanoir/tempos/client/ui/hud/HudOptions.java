package com.blanoir.tempos.client.ui.hud;

import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Renderer-independent HUD option binding used by module descriptors.
 * Rendering and editor state remain owned by {@link TemposHud}.
 */
public final class HudOptions {
    private HudOptions() {}

    public static int setAdjustArraylist(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAdjustArraylist(value);
    }

    public static int setAdjustBackground(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAdjustBackground(value);
    }

    public static int setAdjustSuffix(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAdjustSuffix(value);
    }

    public static List<String> adjustColorModeOptions() { return HudConfig.adjustColorModeOptions(); }

    public static int setAdjustColorMode(Minecraft ignoredClient, String value) {
        return HudConfig.setAdjustColorMode(value);
    }

    public static List<String> adjustBorderOptions() { return HudConfig.adjustBorderOptions(); }

    public static int setAdjustBorder(Minecraft ignoredClient, String value) {
        return HudConfig.setAdjustBorder(value);
    }

    public static List<String> adjustPaddingOptions() { return HudConfig.adjustPaddingOptions(); }

    public static int setAdjustPadding(Minecraft ignoredClient, String value) {
        return HudConfig.setAdjustPadding(value);
    }

    public static List<String> adjustPrimaryModeOptions() { return HudConfig.adjustPrimaryModeOptions(); }

    public static int setAdjustPrimaryMode(Minecraft ignoredClient, String value) {
        return HudConfig.setAdjustPrimaryMode(value);
    }

    public static int setAdjustPrimaryColor(Minecraft ignoredClient, String value) {
        return HudConfig.setAdjustPrimaryColor(value);
    }

    public static int setAdjustUseSecondary(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAdjustUseSecondary(value);
    }

    public static List<String> adjustSecondaryModeOptions() { return HudConfig.adjustSecondaryModeOptions(); }

    public static int setAdjustSecondaryMode(Minecraft ignoredClient, String value) {
        return HudConfig.setAdjustSecondaryMode(value);
    }

    public static int setAdjustSecondaryColor(Minecraft ignoredClient, String value) {
        return HudConfig.setAdjustSecondaryColor(value);
    }

    public static List<String> astralisDisplayModeOptions() { return HudConfig.astralisDisplayModeOptions(); }

    public static int setAstralisDisplayMode(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisDisplayMode(value);
    }

    public static int setAstralisLowerCase(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisLowerCase(value);
    }

    public static int setAstralisNoSpaces(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisNoSpaces(value);
    }

    public static int setAstralisBackground(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisBackground(value);
    }

    public static int setAstralisRadius(Minecraft ignoredClient, double value) {
        return HudConfig.setAstralisRadius(value);
    }

    public static int setAstralisDynamicRadius(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisDynamicRadius(value);
    }

    public static int setAstralisSpacing(Minecraft ignoredClient, double value) {
        return HudConfig.setAstralisSpacing(value);
    }

    public static int setAstralisSideLine(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisSideLine(value);
    }

    public static List<String> astralisSideLineModeOptions() { return HudConfig.astralisSideLineModeOptions(); }

    public static int setAstralisSideLineMode(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisSideLineMode(value);
    }

    public static List<String> astralisFontOptions() { return HudConfig.astralisFontOptions(); }

    public static int setAstralisFont(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisFont(value);
    }

    public static int setAstralisFontSize(Minecraft ignoredClient, int value) {
        return HudConfig.setAstralisFontSize(value);
    }

    public static int setAstralisSemiBold(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisSemiBold(value);
    }

    public static int setAstralisHideCombat(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHideCombat(value);
    }

    public static int setAstralisHidePlayer(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHidePlayer(value);
    }

    public static int setAstralisHideMovement(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHideMovement(value);
    }

    public static int setAstralisHideRender(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHideRender(value);
    }

    public static int setAstralisHideWorld(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHideWorld(value);
    }

    public static int setAstralisHideMisc(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHideMisc(value);
    }

    public static int setAstralisHideNetwork(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHideNetwork(value);
    }

    public static int setAstralisHideExperiment(Minecraft ignoredClient, boolean value) {
        return HudConfig.setAstralisHideExperiment(value);
    }

    public static List<String> astralisColorModeOptions() { return HudConfig.astralisColorModeOptions(); }

    public static int setAstralisColorMode(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisColorMode(value);
    }

    public static int setAstralisColor(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisColor(value);
    }

    public static int setAstralisGradientFirst(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisGradientFirst(value);
    }

    public static int setAstralisGradientSecond(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisGradientSecond(value);
    }

    public static int setAstralisClientFirst(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisClientFirst(value);
    }

    public static int setAstralisClientSecond(Minecraft ignoredClient, String value) {
        return HudConfig.setAstralisClientSecond(value);
    }

    public static int setAstralisBackgroundOpacity(Minecraft ignoredClient, int value) {
        return HudConfig.setAstralisBackgroundOpacity(value);
    }

    public static boolean isAdjustStyle() { return HudConfig.isAdjustStyle(); }

    public static boolean isAdjustList() { return HudConfig.isAdjustList(); }

    public static boolean isAdjustDefaultColor() { return HudConfig.isAdjustDefaultColor(); }

    public static boolean isAdjustPlainPrimary() { return HudConfig.isAdjustPlainPrimary(); }

    public static boolean isAdjustSecondary() { return HudConfig.isAdjustSecondary(); }

    public static boolean isAdjustPlainSecondary() { return HudConfig.isAdjustPlainSecondary(); }

    public static boolean isAstralisStyle() { return HudConfig.isAstralisStyle(); }

    public static boolean isAstralisDefault() { return HudConfig.isAstralisDefault(); }

    public static boolean isAstralisBackground() { return HudConfig.isAstralisBackground(); }

    public static boolean isAstralisAnyBackground() { return HudConfig.isAstralisAnyBackground(); }

    public static boolean isAstralisSideLine() { return HudConfig.isAstralisSideLine(); }

    public static boolean isAstralisProductSans() { return HudConfig.isAstralisProductSans(); }

    public static boolean isAstralisPlainColor() { return HudConfig.isAstralisPlainColor(); }

    public static boolean isAstralisGradientColor() { return HudConfig.isAstralisGradientColor(); }

    public static boolean isAstralisClientColor() { return HudConfig.isAstralisClientColor(); }

    public static boolean isRemixStyle() {
        return HudConfig.isRemixStyle();
    }

    public static boolean isRemixClientColor() {
        return HudConfig.isRemixClientColor();
    }

    public static boolean isRemixBorderTheme() {
        return HudConfig.isRemixBorderTheme();
    }

    public static boolean isRemixOldTheme() {
        return HudConfig.isRemixOldTheme();
    }

    public static List<String> remixThemeOptions() {
        return HudConfig.remixThemeOptions();
    }

    public static List<String> remixColorModeOptions() {
        return HudConfig.remixColorModeOptions();
    }

    public static List<String> remixSortingOptions() {
        return HudConfig.remixSortingOptions();
    }

    public static int setRemixTheme(Minecraft ignoredClient, String value) {
        return HudConfig.setRemixTheme(value);
    }

    public static int setRemixColorMode(Minecraft ignoredClient, String value) {
        return HudConfig.setRemixColorMode(value);
    }

    public static int setRemixSorting(Minecraft ignoredClient, String value) {
        return HudConfig.setRemixSorting(value);
    }

    public static int setRemixBorderSize(Minecraft ignoredClient, double value) {
        return HudConfig.setRemixBorderSize(value);
    }

    public static int setRemixBreathing(Minecraft ignoredClient, boolean value) {
        return HudConfig.setRemixBreathing(value);
    }

    public static int setRemixModlist(Minecraft ignoredClient, boolean value) {
        return HudConfig.setRemixModlist(value);
    }

    public static int setRemixClientColor(Minecraft ignoredClient, String value) {
        return HudConfig.setRemixClientColor(value);
    }

    public static boolean isOpenAstolfoStyle() {
        return HudConfig.isOpenAstolfoStyle();
    }

    public static boolean isOpenAstolfoCustomColor() {
        return HudConfig.isOpenAstolfoCustomColor();
    }

    public static List<String> openAstolfoAnimationOptions() {
        return HudConfig.openAstolfoAnimationOptions();
    }

    public static List<String> openAstolfoSortOptions() {
        return HudConfig.openAstolfoSortOptions();
    }

    public static List<String> openAstolfoModeOptions() {
        return HudConfig.openAstolfoModeOptions();
    }

    public static List<String> openAstolfoBarOptions() {
        return HudConfig.openAstolfoBarOptions();
    }

    public static List<String> openAstolfoPositionOptions() {
        return HudConfig.openAstolfoPositionOptions();
    }

    public static int setOpenAstolfoAnimation(Minecraft ignoredClient, String value) {
        return HudConfig.setOpenAstolfoAnimation(value);
    }

    public static int setOpenAstolfoSpacing(Minecraft ignoredClient, int value) {
        return HudConfig.setOpenAstolfoSpacing(value);
    }

    public static int setOpenAstolfoBackground(Minecraft ignoredClient, int value) {
        return HudConfig.setOpenAstolfoBackground(value);
    }

    public static int setOpenAstolfoArraylist(Minecraft ignoredClient, boolean value) {
        return HudConfig.setOpenAstolfoArraylist(value);
    }

    public static int setOpenAstolfoSort(Minecraft ignoredClient, String value) {
        return HudConfig.setOpenAstolfoSort(value);
    }

    public static int setOpenAstolfoColor(Minecraft ignoredClient, String value) {
        return HudConfig.setOpenAstolfoColor(value);
    }

    public static int setOpenAstolfoMode(Minecraft ignoredClient, String value) {
        return HudConfig.setOpenAstolfoMode(value);
    }

    public static int setOpenAstolfoBar(Minecraft ignoredClient, String value) {
        return HudConfig.setOpenAstolfoBar(value);
    }

    public static int setOpenAstolfoPosition(Minecraft ignoredClient, String value) {
        return HudConfig.setOpenAstolfoPosition(value);
    }

    public static boolean isJelloStyle() {
        return HudConfig.isJelloStyle();
    }

    public static boolean isSigma411Style() {
        return HudConfig.isSigma411Style();
    }

    public static boolean isSigma411Rainbow() {
        return HudConfig.isSigma411Rainbow();
    }

    public static boolean isSigma411DefaultColor() {
        return HudConfig.isSigma411DefaultColor();
    }

    public static boolean isSigma411SigmaMode() {
        return HudConfig.isSigma411SigmaMode();
    }

    public static List<String> sigma411ModeOptions() {
        return HudConfig.sigma411ModeOptions();
    }

    public static List<String> sigma411ColorModeOptions() {
        return HudConfig.sigma411ColorModeOptions();
    }

    public static List<String> sigma411FontOptions() {
        return HudConfig.sigma411FontOptions();
    }

    public static List<String> sigma411AnimationOptions() {
        return HudConfig.sigma411AnimationOptions();
    }

    public static int setJelloArraylist(Minecraft ignoredClient, boolean value) {
        return HudConfig.setJelloArraylist(value);
    }

    public static int setJelloShadowOpacity(Minecraft ignoredClient, int value) {
        return HudConfig.setJelloShadowOpacity(value);
    }

    public static int setSigma411Mode(Minecraft ignoredClient, String value) {
        return HudConfig.setSigma411Mode(value);
    }

    public static int setSigma411ColorMode(Minecraft ignoredClient, String value) {
        return HudConfig.setSigma411ColorMode(value);
    }

    public static int setSigma411Font(Minecraft ignoredClient, String value) {
        return HudConfig.setSigma411Font(value);
    }

    public static int setSigma411Animation(Minecraft ignoredClient, String value) {
        return HudConfig.setSigma411Animation(value);
    }

    public static int setSigma411Suffix(Minecraft ignoredClient, boolean value) {
        return HudConfig.setSigma411Suffix(value);
    }

    public static int setSigma411Brightness(Minecraft ignoredClient, double value) {
        return HudConfig.setSigma411Brightness(value);
    }

    public static int setSigma411Speed(Minecraft ignoredClient, double value) {
        return HudConfig.setSigma411Speed(value);
    }

    public static int setSigma411Width(Minecraft ignoredClient, double value) {
        return HudConfig.setSigma411Width(value);
    }

    public static int setSigma411Color(Minecraft ignoredClient, String value) {
        return HudConfig.setSigma411Color(value);
    }

    public static boolean isVisible() {
        return HudConfig.isVisible();
    }

    public static int setVisible(Minecraft client, boolean value) {
        return HudConfig.setVisible(client, value);
    }

    public static boolean isNovolineStyle() {
        return HudConfig.isNovolineStyle();
    }

    public static boolean isTemposStyle() {
        return HudConfig.isTemposStyle();
    }

    public static boolean isFluxB14Style() {
        return HudConfig.isFluxB14Style();
    }

    public static boolean isFluxB14ColorTheme() {
        return HudConfig.isFluxB14ColorTheme();
    }

    public static List<String> fluxB14ThemeOptions() {
        return HudConfig.fluxB14ThemeOptions();
    }

    public static int setFluxB14Theme(Minecraft ignoredClient, String value) {
        return HudConfig.setFluxB14Theme(value);
    }

    public static int setFluxB14Arraylist(Minecraft ignoredClient, boolean value) {
        return HudConfig.setFluxB14Arraylist(value);
    }

    public static int setFluxB14Hue(Minecraft ignoredClient, double value) {
        return HudConfig.setFluxB14Hue(value);
    }

    public static int setFluxB14Saturation(Minecraft ignoredClient, double value) {
        return HudConfig.setFluxB14Saturation(value);
    }

    public static int setFluxB14Brightness(Minecraft ignoredClient, double value) {
        return HudConfig.setFluxB14Brightness(value);
    }

    public static List<String> styleOptions() {
        return HudConfig.styleOptions();
    }

    public static int setStyle(Minecraft ignoredClient, String value) {
        return HudConfig.setStyle(value);
    }

    public static List<String> novolineBackgroundOptions() {
        return HudConfig.novolineBackgroundOptions();
    }

    public static int setNovolineBackground(Minecraft ignoredClient, String value) {
        return HudConfig.setNovolineBackground(value);
    }

    public static List<String> novolineSuffixOptions() {
        return HudConfig.novolineSuffixOptions();
    }

    public static int setNovolineSuffix(Minecraft ignoredClient, String value) {
        return HudConfig.setNovolineSuffix(value);
    }

    public static List<String> novolineColorModeOptions() {
        return HudConfig.novolineColorModeOptions();
    }

    public static int setNovolineColorMode(Minecraft ignoredClient, String value) {
        return HudConfig.setNovolineColorMode(value);
    }

    public static int setNovolineColor(Minecraft ignoredClient, String value) {
        return HudConfig.setNovolineColor(value);
    }

    public static int setShowTitle(Minecraft ignoredClient, boolean value) {
        return HudConfig.setShowTitle(value);
    }

    public static String titleText() {
        return HudConfig.titleText();
    }

    public static int setTitle(Minecraft client, String value) {
        return HudConfig.setTitle(client, value);
    }

    public static int setTitleColor(Minecraft ignoredClient, String value) {
        return HudConfig.setTitleColor(value);
    }

    public static int setShowFps(Minecraft ignoredClient, boolean value) {
        return HudConfig.setShowFps(value);
    }

    public static List<String> fontModeOptions() {
        return HudConfig.fontModeOptions();
    }

    public static int setFontMode(Minecraft ignoredClient, String value) {
        return HudConfig.setFontMode(value);
    }

    public static int setTextShadowEnabled(Minecraft ignoredClient, boolean value) {
        return HudConfig.setTextShadowEnabled(value);
    }

    public static int setPanelOpacity(Minecraft ignoredClient, int value) {
        return HudConfig.setPanelOpacity(value);
    }

    public static int setUseThemeBackground(Minecraft ignoredClient, boolean value) {
        return HudConfig.setUseThemeBackground(value);
    }

    public static int setBackgroundColor(Minecraft ignoredClient, String value) {
        return HudConfig.setBackgroundColor(value);
    }

    public static int setScale(Minecraft ignoredClient, double value) {
        return HudConfig.setScale(value);
    }

    public static int setPositionX(Minecraft ignoredClient, int value) {
        return HudConfig.setPositionX(value);
    }

    public static int setPositionY(Minecraft ignoredClient, int value) {
        return HudConfig.setPositionY(value);
    }

    public static int setUseThemeColor(Minecraft ignoredClient, boolean value) {
        return HudConfig.setUseThemeColor(value);
    }

    public static List<String> nameColorModeOptions() {
        return HudConfig.nameColorModeOptions();
    }

    public static int setNameColorMode(Minecraft ignoredClient, String value) {
        return HudConfig.setNameColorMode(value);
    }

    public static List<String> gradientDirectionOptions() {
        return HudConfig.gradientDirectionOptions();
    }

    public static int setGradientDirection(Minecraft ignoredClient, String value) {
        return HudConfig.setGradientDirection(value);
    }

    public static int setColor(Minecraft ignoredClient, String value) {
        return HudConfig.setColor(value);
    }

    public static int setGradientColor(Minecraft ignoredClient, String value) {
        return HudConfig.setGradientColor(value);
    }

    public static int setParameterColor(Minecraft ignoredClient, String value) {
        return HudConfig.setParameterColor(value);
    }

    public static int setColorSpeed(Minecraft ignoredClient, double value) {
        return HudConfig.setColorSpeed(value);
    }

    public static int setColorSpread(Minecraft ignoredClient, double value) {
        return HudConfig.setColorSpread(value);
    }

    public static int setCharacterColorSpread(Minecraft ignoredClient, double value) {
        return HudConfig.setCharacterColorSpread(value);
    }

    public static int setAlpha(Minecraft ignoredClient, int value) {
        return HudConfig.setAlpha(value);
    }
}
