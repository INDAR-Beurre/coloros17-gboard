package dev.coloros17.gboard.extension.theme;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

import dev.coloros17.gboard.extension.glass.GlassTone;
import dev.coloros17.gboard.extension.glass.LiquidGlass;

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
    /** Selected emoji category or tab, and the ink on it. Kept from the later work: the tab needs its own tone. */
    public final int selectedFill;
    public final int selectedText;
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
    /** Surfaces are drawn as Liquid Glass; the fills say what is mixed into it. */
    public final boolean liquid;

    private ColorOs17Palette(
            boolean dark,
            int tier,
            int panelFill,
            int letterKeyFill,
            int modifierKeyFill,
            int modifierActivatedFill,
            int selectedFill,
            int selectedText,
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
            int configVersion,
            boolean liquid) {
        this.dark = dark;
        this.tier = tier;
        this.panelFill = panelFill;
        this.letterKeyFill = letterKeyFill;
        this.modifierKeyFill = modifierKeyFill;
        this.modifierActivatedFill = modifierActivatedFill;
        this.selectedFill = selectedFill;
        this.selectedText = selectedText;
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
        this.liquid = liquid;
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
                // On glass the picture is the wallpaper.
                if (cfg.glass != null) return cfg.glassAccent;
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
        int enterFg = enterMatchesKeys
                ? (dark ? 0xF2FFFFFF : 0xE6000000)
                : HctColorUtil.contrastForeground(enterAccent);

        if (cfg.glass != null) return liquid(cfg, dark, tier, enterAccent, enterMatchesKeys, enterFg, contourScale);

        if (dark) {
            // Smoked dark obsidian panel and translucent keys so the top/bottom contour bevel reads cleanly.
            // Keep the original smoked ColorOS 17 surface tiers. Very low-alpha key faces make
            // the contour shader disappear against dark wallpapers and read as stock Gboard.
            int panelFill = surface(0xD4121419, solid, cfg.panelOpacity);
            int letterFill = surface(0xCC2F343E, solid, cfg.keyOpacity);
            int modFill = surface(0xE03E4450, solid, cfg.keyOpacity);
            int modActiveFill = solid ? 0xFF474E5E : 0xFF596275;
            int spaceFill = surface(0xCC2F343E, solid, cfg.keyOpacity);
            int pillFill = surface(0xCC2A2E38, solid, cfg.keyOpacity);
            int chipFill = surface(0xD62A2E38, solid, cfg.keyOpacity);
            int popupFill = surface(0xF5282C36, solid, -1);
            // A light icon keeps contrast on the selected slate tab.
            int selectedFill = solid ? 0xFF596275 : 0xD9596275;
            int selectedText = 0xFFFFFFFF;
            int tabText = 0x9EFFFFFF;

            return new ColorOs17Palette(
                    true,
                    tier,
                    panelFill,
                    letterFill,
                    modFill,
                    modActiveFill,
                    selectedFill,
                    selectedText,
                    tabText,
                    spaceFill,
                    pillFill,
                    chipFill,
                    popupFill,
                    enterAccent,
                    enterFg,
                    0xF2FFFFFF,
                    0x9EFFFFFF,
                    (solid ? 0.15f : 0.22f) * contourScale,
                    (solid ? 0.025f : 0.04f) * contourScale,
                    (solid ? 0.105f : 0.125f) * contourScale,
                    (solid ? 0.055f : 0.078f) * contourScale,
                    (solid ? 0.110f : 0.130f) * contourScale,
                    (solid ? 0.055f : 0.078f) * contourScale,
                    (solid ? 0.08f : 0.10f) * contourScale,
                    0x2A000000,
                    cfg.version,
                    false
            );
        } else {
            // ColorOS 17 light surfaces use a cool blue frost instead of stock Gboard's neutral white.
            // Keep letter faces almost white for clean text, and put the color in the panel, modifiers,
            // toolbar pills and selected state so the keyboard feels coherent rather than saturated.
            int panelAlpha = solid ? 255
                    : (cfg.panelOpacity >= 0 ? percentToAlpha(cfg.panelOpacity) : 198);
            int letterAlpha = solid ? 255
                    : (cfg.keyOpacity >= 0 ? percentToAlpha(cfg.keyOpacity) : 228);
            int modAlpha = solid ? 255 : Math.max(120, Math.round(letterAlpha * 0.82f));
            int spaceAlpha = solid ? 255 : Math.min(244, letterAlpha + 6);
            int pillAlpha = solid ? 255 : Math.max(180, Math.round(letterAlpha * 0.94f));

            int panelFill = solid ? 0xFFF0F5FB : Color.argb(panelAlpha, 0xDC, 0xEA, 0xF8);
            int letterFill = solid ? 0xFFF9FCFF : Color.argb(letterAlpha, 0xF9, 0xFC, 0xFF);
            int modFill = solid ? 0xFFD5E5F6 : Color.argb(modAlpha, 0xD7, 0xE8, 0xF9);
            int modActiveFill = solid ? 0xFFFFFFFF : Color.argb(245, 0xFF, 0xFF, 0xFF);
            int spaceFill = Color.argb(spaceAlpha, 0xF8, 0xFB, 0xFF);
            int pillFill = Color.argb(pillAlpha, 0xEE, 0xF6, 0xFF);
            int chipFill = Color.argb(Math.max(150, Math.round(letterAlpha * 0.88f)), 0xEE, 0xF5, 0xFF);
            int popupFill = solid ? 0xFFF7FBFF : 0xF7F9FCFF;
            // A soft blue selection gives the emoji and toolbar pages the ColorOS signature.
            int selectedFill = solid ? 0xFFE0EEFC : Color.argb(245, 0xD7, 0xEA, 0xFF);
            int selectedText = 0xFF173C68;
            int tabText = 0x99516D8C;

            return new ColorOs17Palette(
                    false,
                    tier,
                    panelFill,
                    letterFill,
                    modFill,
                    modActiveFill,
                    selectedFill,
                    selectedText,
                    tabText,
                    spaceFill,
                    pillFill,
                    chipFill,
                    popupFill,
                    enterAccent,
                    enterFg,
                    0xE6000000,
                    0x8A405B76,
                    (solid ? 0.25f : 0.70f) * contourScale,
                    (solid ? 0.04f : 0.17f) * contourScale,
                    (solid ? 0.30f : 0.70f) * contourScale,
                    (solid ? 0.04f : 0.14f) * contourScale,
                    (solid ? 0.34f : 0.74f) * contourScale,
                    (solid ? 0.04f : 0.15f) * contourScale,
                    (solid ? 0.16f : 0.30f) * contourScale,
                    0x14000000,
                    cfg.version,
                    false
            );
        }
    }

    /** Keys are told apart by how much smoke (or milk) is in the glass, never by an opaque color. */
    private static ColorOs17Palette liquid(ColorOs17Prefs.Config cfg, boolean lightInk, int tier,
            int enterAccent, boolean enterMatchesKeys, int enterFg, float contourScale) {
        int tone = lightInk ? 0x0C0D12 : 0xFFFFFF;
        float frost = cfg.glass.frost();
        int letter = tone | Math.round((lightInk ? 14 : 56) + frost * 70) << 24;
        int modifier = tone | Math.round((lightInk ? 58 : 20) + frost * 60) << 24;
        int chip = tone | Math.round((lightInk ? 26 : 66) + frost * 70) << 24;
        int popup = tone | (lightInk ? 0x8C : 0xB4) << 24;
        int active = lightInk ? 0x4DFFFFFF : 0xB8FFFFFF;
        int text = lightInk ? 0xFFFFFFFF : 0xF014130F;
        return new ColorOs17Palette(
                lightInk,
                tier,
                GlassTone.readable(LiquidGlass.average(), lightInk),
                letter,
                modifier,
                active,
                active,
                text,
                lightInk ? 0xC8FFFFFF : 0xB814130F,
                letter,
                chip,
                chip,
                popup,
                enterAccent,
                enterMatchesKeys ? text : enterFg,
                text,
                lightInk ? 0xD0FFFFFF : 0xB014130F,
                (lightInk ? 0.30f : 0.70f) * contourScale,
                0.05f * contourScale,
                0f,
                0f,
                0f,
                0f,
                0f,
                0,
                cfg.version,
                true
        );
    }

    private static int surface(int color, boolean solid, int opacity) {
        if (solid) return color | 0xFF000000;
        return opacity < 0 ? color : (color & 0x00FFFFFF) | (percentToAlpha(opacity) << 24);
    }

    private static int percentToAlpha(int percent) {
        return Math.max(0, Math.min(255, Math.round(percent * 255f / 100f)));
    }
}
