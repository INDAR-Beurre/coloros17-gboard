package dev.coloros17.gboard.extension.theme;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/**
 * Resolved ColorOS 17 keyboard color and contour tokens for the active Dark/Light theme
 * and user configuration.
 */
public final class ColorOs17Palette {
    public final boolean dark;
    public final int tier;
    public final int panelFill;
    public final int letterKeyFill;
    public final int modifierKeyFill;
    public final int modifierActivatedFill;
    /** Selected emoji category or tab. Tinted, because white and grey both vanish on the panel. */
    public final int selectedFill;
    public final int tabText;
    public final int spaceKeyFill;
    public final int circlePillFill;
    public final int chipFill;
    public final int popupFill;
    public final int enterAccent;
    public final int enterForeground;
    public final int primaryText;
    public final int secondaryText;
    public final float panelContourLineAlpha;
    public final float panelInnerGlowAlpha;
    public final float keyContourLineAlpha;
    public final float keyInnerGlowAlpha;
    public final float circleContourLineAlpha;
    public final float circleInnerGlowAlpha;
    public final float actionContourLineAlpha;
    public final int keyShadowColor;
    public final int configVersion;

    private ColorOs17Palette(
            boolean dark,
            int tier,
            int panelFill,
            int letterKeyFill,
            int modifierKeyFill,
            int modifierActivatedFill,
            int selectedFill,
            int tabText,
            int spaceKeyFill,
            int circlePillFill,
            int chipFill,
            int popupFill,
            int enterAccent,
            int enterForeground,
            int primaryText,
            int secondaryText,
            float panelContourLineAlpha,
            float panelInnerGlowAlpha,
            float keyContourLineAlpha,
            float keyInnerGlowAlpha,
            float circleContourLineAlpha,
            float circleInnerGlowAlpha,
            float actionContourLineAlpha,
            int keyShadowColor,
            int configVersion) {
        this.dark = dark;
        this.tier = tier;
        this.panelFill = panelFill;
        this.letterKeyFill = letterKeyFill;
        this.modifierKeyFill = modifierKeyFill;
        this.modifierActivatedFill = modifierActivatedFill;
        this.selectedFill = selectedFill;
        this.tabText = tabText;
        this.spaceKeyFill = spaceKeyFill;
        this.circlePillFill = circlePillFill;
        this.chipFill = chipFill;
        this.popupFill = popupFill;
        this.enterAccent = enterAccent;
        this.enterForeground = enterForeground;
        this.primaryText = primaryText;
        this.secondaryText = secondaryText;
        this.panelContourLineAlpha = panelContourLineAlpha;
        this.panelInnerGlowAlpha = panelInnerGlowAlpha;
        this.keyContourLineAlpha = keyContourLineAlpha;
        this.keyInnerGlowAlpha = keyInnerGlowAlpha;
        this.circleContourLineAlpha = circleContourLineAlpha;
        this.circleInnerGlowAlpha = circleInnerGlowAlpha;
        this.actionContourLineAlpha = actionContourLineAlpha;
        this.keyShadowColor = keyShadowColor;
        this.configVersion = configVersion;
    }

    public static boolean resolveDarkMode(Context context, ColorOs17Prefs.Config cfg) {
        if (cfg.themeMode == ColorOs17Prefs.THEME_DARK) return true;
        if (cfg.themeMode == ColorOs17Prefs.THEME_LIGHT) return false;
        if (context == null) return true;
        try {
            int uiMode = context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            return uiMode == Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static int resolveEnterAccent(Context context, ColorOs17Prefs.Config cfg, boolean dark) {
        switch (cfg.enterAccentMode) {
            case ColorOs17Prefs.ACCENT_COUI_BLUE:
                return dark ? HctColorUtil.COUI_BLUE_DARK : HctColorUtil.COUI_BLUE_LIGHT;
            case ColorOs17Prefs.ACCENT_ROSE_PINK:
                return HctColorUtil.ROSE_PINK;
            case ColorOs17Prefs.ACCENT_EMERALD:
                return HctColorUtil.EMERALD;
            case ColorOs17Prefs.ACCENT_AMBER:
                return HctColorUtil.AMBER;
            case ColorOs17Prefs.ACCENT_CUSTOM:
                return cfg.enterCustomColor | 0xFF000000;
            case ColorOs17Prefs.ACCENT_MONET:
            default: {
                int raw = HctColorUtil.readSystemMonetAccent(context, dark);
                return cfg.enterMonetBoost ? HctColorUtil.enhanceColorOsAccent(raw, dark) : raw;
            }
        }
    }

    public static ColorOs17Palette resolve(Context context, ColorOs17Prefs.Config cfg) {
        boolean dark = resolveDarkMode(context, cfg);
        int tier = cfg.effectiveTier(context);
        boolean solid = tier == ColorOs17Prefs.TIER_SOLID;
        float contourScale = cfg.contourScale();

        int enterAccent = resolveEnterAccent(context, cfg, dark);
        boolean enterMatchesKeys = cfg.enterAccentMode == ColorOs17Prefs.ACCENT_MATCH_KEYS;
        int primary = dark ? 0xFFF2F4F8 : 0xFF181B22;
        int enterFg = enterMatchesKeys ? primary
                : cfg.enterAccentMode == ColorOs17Prefs.ACCENT_COUI_BLUE ? Color.WHITE
                : HctColorUtil.contrastForeground(enterAccent);

        int panel = surface(dark ? 0xD4121419 : 0xDBE3E6EC, solid, cfg.panelOpacity);
        int letters = surface(dark ? 0xCC393E48 : 0xF7FFFFFF, solid, cfg.keyOpacity);
        int modifier = surface(dark ? 0xE04C5363 : 0xF5BCC4D1, solid, cfg.keyOpacity);
        int toolbar = surface(dark ? 0xCC30343D : 0xF5FFFFFF, solid, cfg.keyOpacity);
        int chip = surface(dark ? 0xD62A2E38 : 0xF5FFFFFF, solid, cfg.keyOpacity);
        int popup = surface(dark ? 0xFA4A5060 : 0xFCFFFFFF, solid, -1);
        float lightEdge = 0.0625f * contourScale;
        float keyLine = dark ? (solid ? 0.070f : 0.080f) * contourScale : lightEdge;
        float keyGlow = dark ? (solid ? 0.055f : 0.078f) * contourScale : 0f;
        float circleLine = dark ? (solid ? 0.070f : 0.080f) * contourScale : lightEdge;
        float circleGlow = dark ? (solid ? 0.055f : 0.078f) * contourScale : 0f;
        float actionLine = dark ? (solid ? 0.080f : 0.100f) * contourScale : lightEdge;
        return new ColorOs17Palette(dark, tier, panel, letters, modifier,
                dark ? 0xFF667086 : Color.WHITE,
                mix(dark ? 0xFF2A2E38 : 0xFFFFFFFF, enterAccent, dark ? 0.62f : 0.30f),
                dark ? 0xFFD3D8E3 : 0xFF383D4A, letters, toolbar, chip, popup, enterAccent, enterFg,
                primary, dark ? 0xFFA4ABBC : 0xFF505666,
                (dark ? 0.15f : 0.75f) * contourScale, 0f,
                keyLine, keyGlow, circleLine, circleGlow, actionLine, 0, cfg.version);
    }

    private static int mix(int base, int tint, float amount) {
        return Color.rgb(
                Math.round(Color.red(base) + (Color.red(tint) - Color.red(base)) * amount),
                Math.round(Color.green(base) + (Color.green(tint) - Color.green(base)) * amount),
                Math.round(Color.blue(base) + (Color.blue(tint) - Color.blue(base)) * amount));
    }

    private static int surface(int color, boolean solid, int opacity) {
        if (solid) return color | 0xFF000000;
        return opacity < 0 ? color : (color & 0x00FFFFFF) | (percentToAlpha(opacity) << 24);
    }

    private static int percentToAlpha(int percent) {
        return Math.max(0, Math.min(255, Math.round(percent * 255f / 100f)));
    }
}
