package dev.coloros17.gboard.extension.glass;

/**
 * Pure-Java optical material recipes, defaults, and contrast math for Screen Glass mode
 * (true live cross-window display blur behind transparent Liquid Glass keycaps).
 *
 * <p>Kept free of Android framework classes so every default, alpha composition, and contrast
 * formula can be unit tested directly on the JVM.
 */
public final class ScreenGlassStyle {
    // Key role indices matching CouiGlassKeyDrawable + ROLE_ACTION
    public static final int ROLE_LETTER = 0;
    public static final int ROLE_MODIFIER = 1;
    public static final int ROLE_SPACE = 2;
    public static final int ROLE_CIRCLE_PILL = 3;
    public static final int ROLE_CHIP = 4;
    public static final int ROLE_POPUP = 5;
    public static final int ROLE_ACTION = 6;

    public static final int DEFAULT_BEND_PCT = 100;
    public static final int MAX_BEND_PCT = 200;

    public static float bend(int percent) {
        return clamp(percent, 0, MAX_BEND_PCT) / 100f;
    }

    // Material defaults
    public static final int DEFAULT_BLUR_PX = 32;
    public static final int DEFAULT_PANEL_AUTO = -1;
    public static final int DEFAULT_PANEL_DARK_PCT = 20;
    public static final int DEFAULT_PANEL_LIGHT_PCT = 18;
    public static final int DEFAULT_KEY_OPACITY_PCT = 12;
    public static final int DEFAULT_BEVEL_PCT = 100;
    public static final int DEFAULT_SHINE_PCT = 100;
    public static final int DEFAULT_PRISM_PCT = 42;
    public static final int DEFAULT_SHADOW_PCT = 100;
    public static final int DEFAULT_PRESS_PCT = 100;
    public static final int DEFAULT_HEADER_AUTO = -1;
    public static final int DEFAULT_HEADER_DARK_PCT = 18;
    public static final int DEFAULT_HEADER_LIGHT_PCT = 22;
    public static final int DEFAULT_FADE_DP = 18;
    public static final int DEFAULT_DENSE_PCT = 44;
    public static final int DEFAULT_ACTION_PCT = 58;
    public static final boolean DEFAULT_ENHANCED_READABILITY = false;

    // Ranges
    public static final int MIN_BLUR_PX = 0;
    public static final int MAX_BLUR_PX = 100;
    public static final int MIN_PANEL_PCT = 0;
    public static final int MAX_PANEL_PCT = 65;
    public static final int MIN_KEY_PCT = 0;
    public static final int MAX_KEY_PCT = 45;
    public static final int MIN_BEVEL_PCT = 40;
    public static final int MAX_BEVEL_PCT = 160;
    public static final int MIN_SHINE_PCT = 0;
    public static final int MAX_SHINE_PCT = 160;
    public static final int MIN_PRISM_PCT = 0;
    public static final int MAX_PRISM_PCT = 100;
    public static final int MIN_SHADOW_PCT = 0;
    public static final int MAX_SHADOW_PCT = 160;
    public static final int MIN_PRESS_PCT = 0;
    public static final int MAX_PRESS_PCT = 160;
    public static final int MIN_HEADER_PCT = 0;
    public static final int MAX_HEADER_PCT = 60;
    public static final int MIN_FADE_DP = 0;
    public static final int MAX_FADE_DP = 48;
    public static final int MIN_DENSE_PCT = 20;
    public static final int MAX_DENSE_PCT = 75;
    public static final int MIN_ACTION_PCT = 35;
    public static final int MAX_ACTION_PCT = 80;

    // Panel & fallback base colors
    public static final int PANEL_RGB_DARK = 0x0E111A;
    public static final int PANEL_RGB_LIGHT = 0xF4F7FC;
    public static final int FALLBACK_DARK = 0xDB10131B;   // 86% dark frost when requested blur fails
    public static final int FALLBACK_LIGHT = 0xE3F2F5FA;  // 89% light frost when requested blur fails
    public static final int SOLID_DARK = 0xFF171A22;
    public static final int SOLID_LIGHT = 0xFFF2F4F8;

    public static final int DEFAULT_INK_DARK_APPEARANCE = 0xFFFFFFFF;
    public static final int DEFAULT_INK_LIGHT_APPEARANCE = 0xFF10131A;

    // Role RGB tints (opaque RGB; opacity applied independently via face.x)
    public static final int KEY_RGB_LETTER_DARK = 0x8999B3;
    public static final int KEY_RGB_LETTER_LIGHT = 0xFFFFFF;
    public static final int KEY_RGB_MODIFIER_DARK = 0x71819C;
    public static final int KEY_RGB_MODIFIER_LIGHT = 0xDDE7F5;
    public static final int KEY_RGB_SPACE_DARK = 0x93A3BC;
    public static final int KEY_RGB_SPACE_LIGHT = 0xFFFFFF;
    public static final int KEY_RGB_PILL_DARK = 0x8192AB;
    public static final int KEY_RGB_PILL_LIGHT = 0xFFFFFF;
    public static final int KEY_RGB_CHIP_DARK = 0x788AA6;
    public static final int KEY_RGB_CHIP_LIGHT = 0xFFFFFF;
    public static final int KEY_RGB_POPUP_DARK = 0x151923;
    public static final int KEY_RGB_POPUP_LIGHT = 0xF8FAFD;

    /** Immutable snapshot of all user-configurable Screen Glass parameters. */
    public static final class Spec {
        public final int blurPx;
        public final int panelPct;        // -1 = auto (20% dark / 18% light), else 0..65
        public final int keyOpacityPct;   // 0..45
        public final float bevelScale;    // 0.40..1.60
        public final float shine;         // 0.00..1.60
        public final float prism;         // 0.00..1.00
        public final float shadow;        // 0.00..1.60
        public final float pressGlow;     // 0.00..1.60
        public final int headerPct;       // -1 = auto (18% dark / 22% light), else 0..60
        public final int fadeDp;          // 0..48
        public final int densePct;        // 20..75
        public final int actionPct;       // 35..80
        public final boolean enhancedReadability;

        public Spec(
                int blurPx,
                int panelPct,
                int keyOpacityPct,
                float bevelScale,
                float shine,
                float prism,
                float shadow,
                float pressGlow,
                int headerPct,
                int fadeDp,
                int densePct,
                int actionPct,
                boolean enhancedReadability) {
            this.blurPx = clamp(blurPx, MIN_BLUR_PX, MAX_BLUR_PX);
            this.panelPct = panelPct < 0 ? DEFAULT_PANEL_AUTO : clamp(panelPct, MIN_PANEL_PCT, MAX_PANEL_PCT);
            this.keyOpacityPct = clamp(keyOpacityPct, MIN_KEY_PCT, MAX_KEY_PCT);
            this.bevelScale = clampF(bevelScale, MIN_BEVEL_PCT / 100f, MAX_BEVEL_PCT / 100f);
            this.shine = clampF(shine, MIN_SHINE_PCT / 100f, MAX_SHINE_PCT / 100f);
            this.prism = clampF(prism, MIN_PRISM_PCT / 100f, MAX_PRISM_PCT / 100f);
            this.shadow = clampF(shadow, MIN_SHADOW_PCT / 100f, MAX_SHADOW_PCT / 100f);
            this.pressGlow = clampF(pressGlow, MIN_PRESS_PCT / 100f, MAX_PRESS_PCT / 100f);
            this.headerPct = headerPct < 0 ? DEFAULT_HEADER_AUTO : clamp(headerPct, MIN_HEADER_PCT, MAX_HEADER_PCT);
            this.fadeDp = clamp(fadeDp, MIN_FADE_DP, MAX_FADE_DP);
            this.densePct = clamp(densePct, MIN_DENSE_PCT, MAX_DENSE_PCT);
            this.actionPct = clamp(actionPct, MIN_ACTION_PCT, MAX_ACTION_PCT);
            this.enhancedReadability = enhancedReadability;
        }

        public static Spec defaults() {
            return new Spec(
                    DEFAULT_BLUR_PX,
                    DEFAULT_PANEL_AUTO,
                    DEFAULT_KEY_OPACITY_PCT,
                    DEFAULT_BEVEL_PCT / 100f,
                    DEFAULT_SHINE_PCT / 100f,
                    DEFAULT_PRISM_PCT / 100f,
                    DEFAULT_SHADOW_PCT / 100f,
                    DEFAULT_PRESS_PCT / 100f,
                    DEFAULT_HEADER_AUTO,
                    DEFAULT_FADE_DP,
                    DEFAULT_DENSE_PCT,
                    DEFAULT_ACTION_PCT,
                    DEFAULT_ENHANCED_READABILITY);
        }

        public int effectivePanelPct(boolean materialDark) {
            return panelPct < 0
                    ? (materialDark ? DEFAULT_PANEL_DARK_PCT : DEFAULT_PANEL_LIGHT_PCT)
                    : panelPct;
        }

        public int effectiveHeaderPct(boolean materialDark) {
            return headerPct < 0
                    ? (materialDark ? DEFAULT_HEADER_DARK_PCT : DEFAULT_HEADER_LIGHT_PCT)
                    : headerPct;
        }
    }

    /** Resolved material tuple for one key/pill/action/popup surface in Screen Glass mode. */
    public static final class RoleMaterial {
        public final int filmRgb;
        public final float faceOpacity;
        public final float shineMultiplier;
        public final float shadowMultiplier;

        public RoleMaterial(int filmRgb, float faceOpacity, float shineMultiplier, float shadowMultiplier) {
            this.filmRgb = filmRgb & 0x00FFFFFF;
            this.faceOpacity = clampF(faceOpacity, 0f, 1f);
            this.shineMultiplier = shineMultiplier;
            this.shadowMultiplier = shadowMultiplier;
        }
    }

    private ScreenGlassStyle() {
    }

    /**
     * Resolves the keyboard & navigation panel tint ARGB according to live blur availability:
     * <ul>
     *   <li>Solid tier → fully opaque solid surface</li>
     *   <li>User requested blur (&gt;0 px) but system blur unavailable/failed → dense readable fallback (86% dark / 89% light)</li>
     *   <li>User deliberately selected 0 px blur OR live blur is active → configured translucent tint (default 20% dark / 18% light)</li>
     * </ul>
     */
    public static int resolvePanelColor(
            boolean materialDark,
            int panelPct,
            int requestedBlurPx,
            boolean blurWorking,
            boolean solidTier) {
        if (solidTier) {
            return materialDark ? SOLID_DARK : SOLID_LIGHT;
        }
        if (requestedBlurPx > 0 && !blurWorking) {
            return materialDark ? FALLBACK_DARK : FALLBACK_LIGHT;
        }
        int pct = panelPct < 0
                ? (materialDark ? DEFAULT_PANEL_DARK_PCT : DEFAULT_PANEL_LIGHT_PCT)
                : clamp(panelPct, MIN_PANEL_PCT, MAX_PANEL_PCT);
        int alpha = Math.round(pct * 255f / 100f);
        int rgb = materialDark ? PANEL_RGB_DARK : PANEL_RGB_LIGHT;
        return (alpha << 24) | rgb;
    }

    /**
     * Resolves the additional localized scrim opacity (0..1) for toolbar, Rambler active bar,
     * or dense pages (Emoji / GIF / Clipboard / Toolbox).
     */
    public static float resolveScrimOpacity(
            boolean materialDark,
            Spec spec,
            boolean densePage,
            boolean ramblerActive) {
        Spec s = spec != null ? spec : Spec.defaults();
        if (densePage) {
            return clamp(s.densePct, MIN_DENSE_PCT, MAX_DENSE_PCT) / 100f;
        }
        int baseHeader = s.effectiveHeaderPct(materialDark);
        if (ramblerActive) {
            int boosted = materialDark
                    ? Math.max(baseHeader + 6, 24)
                    : Math.max(baseHeader + 4, 26);
            return Math.min(0.65f, boosted / 100f);
        }
        return clamp(baseHeader, MIN_HEADER_PCT, MAX_HEADER_PCT) / 100f;
    }

    /** Resolves exact per-role optical film color, face opacity, shine multiplier, and shadow multiplier. */
    public static RoleMaterial resolveRoleMaterial(
            int role,
            boolean activated,
            boolean materialDark,
            int keyOpacityPct,
            int actionOpacityPct,
            int explicitAccentRgb) {
        float base = clamp(keyOpacityPct, MIN_KEY_PCT, MAX_KEY_PCT) / 100f;
        float actionAlpha = clamp(actionOpacityPct, MIN_ACTION_PCT, MAX_ACTION_PCT) / 100f;

        if (role == ROLE_POPUP) {
            return new RoleMaterial(
                    materialDark ? KEY_RGB_POPUP_DARK : KEY_RGB_POPUP_LIGHT,
                    1.00f,
                    0.95f,
                    0.00f);
        }
        if (role == ROLE_ACTION && explicitAccentRgb != 0) {
            return new RoleMaterial(
                    explicitAccentRgb & 0x00FFFFFF,
                    actionAlpha,
                    1.15f,
                    1.15f);
        }
        if (activated && role != ROLE_ACTION) {
            int rgb = explicitAccentRgb != 0
                    ? (explicitAccentRgb & 0x00FFFFFF)
                    : (materialDark ? 0xFFFFFF : 0x246BFD);
            return new RoleMaterial(rgb, 0.40f, 1.12f, 1.05f);
        }
        switch (role) {
            case ROLE_MODIFIER:
                return new RoleMaterial(
                        materialDark ? KEY_RGB_MODIFIER_DARK : KEY_RGB_MODIFIER_LIGHT,
                        Math.min(0.60f, base + 0.08f),
                        1.05f,
                        1.06f);
            case ROLE_SPACE:
                return new RoleMaterial(
                        materialDark ? KEY_RGB_SPACE_DARK : KEY_RGB_SPACE_LIGHT,
                        Math.min(0.55f, base + 0.04f),
                        0.90f,
                        0.90f);
            case ROLE_CIRCLE_PILL:
                return new RoleMaterial(
                        materialDark ? KEY_RGB_PILL_DARK : KEY_RGB_PILL_LIGHT,
                        Math.min(0.65f, base + 0.09f),
                        1.00f,
                        0.90f);
            case ROLE_CHIP:
                return new RoleMaterial(
                        materialDark ? KEY_RGB_CHIP_DARK : KEY_RGB_CHIP_LIGHT,
                        Math.min(0.65f, base + 0.10f),
                        0.90f,
                        0.75f);
            case ROLE_LETTER:
            case ROLE_ACTION:
            default:
                return new RoleMaterial(
                        materialDark ? KEY_RGB_LETTER_DARK : KEY_RGB_LETTER_LIGHT,
                        base,
                        1.00f,
                        1.00f);
        }
    }

    /**
     * Computes the minimum opposite-luminance backing opacity (0..1) behind a glyph to hit WCAG AA
     * 4.5:1 contrast even against the worst-case screen extreme behind the keyboard.
     */
    public static float computeReadabilityProtection(int inkArgb, boolean lightInk) {
        int ink = inkArgb | 0xFF000000;
        int worst = lightInk ? 0xFFFFFFFF : 0xFF000000;
        int backing = lightInk ? 0xFF090B12 : 0xFFFFFFFF;
        float protection = 0f;
        while (protection < 1f
                && GlassTone.contrast(ink, GlassTone.mix(worst, backing, protection)) < 4.5) {
            protection = Math.min(1f, protection + 0.01f);
        }
        return protection;
    }

    /** Approximate underlying-display light transmission through the center of an ordinary resting key. */
    public static float underlyingTransmission(int panelPct, int keyPct) {
        float p = clamp(panelPct, MIN_PANEL_PCT, MAX_PANEL_PCT) / 100f;
        float k = clamp(keyPct, MIN_KEY_PCT, MAX_KEY_PCT) / 100f;
        return (1f - p) * (1f - k);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampF(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
