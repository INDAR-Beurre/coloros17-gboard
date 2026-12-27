package dev.coloros17.gboard.extension.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.PowerManager;
import android.os.UserManager;
import android.provider.Settings;

import java.util.concurrent.atomic.AtomicInteger;

import dev.coloros17.gboard.extension.glass.GlassPictures;
import dev.coloros17.gboard.extension.glass.GlassTone;
import dev.coloros17.gboard.extension.glass.LiquidGlass;
import dev.coloros17.gboard.extension.glass.ScreenGlassStyle;

/**
 * Direct-Boot-safe settings store for ColorOS 17 Gboard UI & Motion.
 * Exposes immutable Config snapshots so per-frame draw hooks never touch SharedPreferences locks.
 */
public final class ColorOs17Prefs {
    public static final String PREFS_NAME = "coloros17_gboard_prefs";

    public static final int TIER_FULL = 0;
    public static final int TIER_BALANCED = 1;
    public static final int TIER_SOLID = 2;

    public static final int THEME_AUTO = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_LIGHT = 2;

    public static final int ACCENT_MONET = 0;
    public static final int ACCENT_COUI_BLUE = 1;
    public static final int ACCENT_ROSE_PINK = 2;
    public static final int ACCENT_EMERALD = 3;
    public static final int ACCENT_AMBER = 4;
    public static final int ACCENT_CUSTOM = 5;
    public static final int ACCENT_MATCH_KEYS = 6;

    public static final int SPRING_SUBTLE = 0;
    public static final int SPRING_NORMAL = 1;
    public static final int SPRING_BOUNCY = 2;

    public static final int POPUP_GLASS = 0;
    public static final int POPUP_STOCK = 1;

    /** Who draws the keyboard. The order is the one shown in settings. */
    public static final int UI_GBOARD = 0;
    public static final int UI_COLOROS = 1;
    public static final int UI_GLASS = 2;

    /** Liquid Glass material presets (matching Panta-Morphe's Clear / Hybrid / Frosted). */
    public static final int GLASS_KIND_CLEAR = 0;
    public static final int GLASS_KIND_HYBRID = 1;
    public static final int GLASS_KIND_FROSTED = 2;

    /** Letters & glass tint mode on Liquid Glass. */
    public static final int INK_AUTO = 0;
    public static final int INK_WHITE = 1;
    public static final int INK_BLACK = 2;
    public static final int INK_CUSTOM = 3;

    public static final String KEY_UI_STYLE = "ui_style";
    public static final String KEY_GLASS_PICTURE = "glass_picture"; // legacy v1.6.0 int key
    public static final String KEY_GLASS_PICTURE_ID = "glass_picture_id";
    public static final String KEY_GLASS_OWNS = "glass_owns";
    public static final String KEY_GLASS_KIND = "glass_kind";
    public static final String KEY_GLASS_ZOOM = "glass_zoom_pct";
    public static final String KEY_GLASS_X = "glass_x_pct";
    public static final String KEY_GLASS_Y = "glass_y_pct";
    public static final String KEY_GLASS_DIM = "glass_dim_pct";
    public static final String KEY_GLASS_BEND = "glass_bend_pct";
    public static final String KEY_GLASS_RIM = "glass_rim_pct";
    public static final String KEY_GLASS_BLUR = "glass_blur_pct";
    public static final String KEY_GLASS_FRINGE = "glass_fringe_pct";
    public static final String KEY_GLASS_FROST = "glass_frost_pct"; // milk opacity %
    public static final String KEY_GLASS_VIBRANCY = "glass_vibrancy_pct";
    public static final String KEY_GLASS_MAGNIFY = "glass_magnify_pct";
    public static final String KEY_GLASS_SHINE = "glass_shine_pct";
    public static final String KEY_GLASS_GLOW = "glass_glow_pct";
    public static final String KEY_GLASS_PULL = "glass_pull_pct";
    public static final String KEY_GLASS_TOP_MIST = "glass_top_mist";
    public static final String KEY_GLASS_TOP_FADE = "glass_top_fade";
    public static final String KEY_GLASS_LOW_MIST = "glass_low_mist";
    public static final String KEY_GLASS_LOW_FADE = "glass_low_fade";
    public static final String KEY_GLASS_POP_MIST = "glass_pop_mist";
    public static final String KEY_GLASS_POP_BLUR = "glass_pop_blur";
    public static final String KEY_GLASS_INK = "glass_ink";
    public static final String KEY_GLASS_LETTER = "glass_letter_idx";
    public static final String KEY_GLASS_TONE = "glass_tone_signed";
    public static final String KEY_GLASS_ACCENT_COLOR = "glass_accent_color";
    public static final String KEY_GLASS_LIVE_BLUR = "glass_live_blur_px";
    public static final String KEY_GLASS_LIVE_TINT = "glass_live_tint_pct";
    public static final String KEY_GLASS_LIVE_THEME = "glass_live_theme";

    // Dedicated Screen Glass (true display-behind-keyboard blur) preference keys
    public static final String KEY_SCREEN_BLUR = "screen_glass_blur_px";
    public static final String KEY_SCREEN_PANEL = "screen_glass_panel_pct";
    public static final String KEY_SCREEN_KEYS = "screen_glass_keys_pct";
    public static final String KEY_SCREEN_PULL = "screen_glass_pull_pct";
    public static final String KEY_SCREEN_BEND = "screen_glass_bend_pct";
    public static final String KEY_SCREEN_BEVEL = "screen_glass_bevel_pct";
    public static final String KEY_SCREEN_SHINE = "screen_glass_shine_pct";
    public static final String KEY_SCREEN_PRISM = "screen_glass_prism_pct";
    public static final String KEY_SCREEN_SHADOW = "screen_glass_shadow_pct";
    public static final String KEY_SCREEN_PRESS = "screen_glass_press_pct";
    public static final String KEY_SCREEN_HEADER = "screen_glass_header_pct";
    public static final String KEY_SCREEN_FADE = "screen_glass_fade_dp";
    public static final String KEY_SCREEN_DENSE = "screen_glass_dense_pct";
    public static final String KEY_SCREEN_ACTION = "screen_glass_action_pct";
    public static final String KEY_SCREEN_CONTRAST = "screen_glass_enhanced_readability";
    public static final String KEY_SCREEN_THEME = "screen_glass_theme";
    /** Settings-local preview backdrop mode (0=Color, 1=White, 2=Black, 3=Plain). Never alters IME in other apps. */
    public static final String KEY_SCREEN_PREVIEW_BG = "screen_glass_preview_bg";
    public static final int PREVIEW_BG_COLOR = 0;
    public static final int PREVIEW_BG_WHITE = 1;
    public static final int PREVIEW_BG_BLACK = 2;
    public static final int PREVIEW_BG_PLAIN = 3;
    public static final String KEY_GLASS_PHOTO_STAMP = "glass_photo_stamp";
    public static final String KEY_GLASS_PHOTO_LIGHT_INK = "glass_photo_light_ink";
    public static final String KEY_GLASS_PHOTO_ACCENT = "glass_photo_accent";
    public static final String KEY_KEYS_ADJUSTED = "key_defaults_applied";

    // Astra Skia-verified optical defaults per glass kind: {Clear, Hybrid, Frosted}
    public static final int[] DEFAULT_GLASS_BEND_BY_KIND = {100, 82, 58};
    public static final int[] DEFAULT_GLASS_RIM_BY_KIND = {100, 95, 86};
    public static final int[] DEFAULT_GLASS_BLUR_BY_KIND = {6, 24, 58};
    public static final int[] DEFAULT_GLASS_FRINGE_BY_KIND = {25, 15, 5};
    public static final int[] DEFAULT_GLASS_FROST_BY_KIND = {2, 14, 32};
    public static final int[] DEFAULT_GLASS_VIBRANCY_BY_KIND = {104, 103, 100};
    public static final int[] DEFAULT_GLASS_MAGNIFY_BY_KIND = {4, 4, 3};
    public static final int[] DEFAULT_GLASS_SHINE_BY_KIND = {83, 88, 92};

    public static final int DEFAULT_GLASS_ZOOM = 100;
    public static final int DEFAULT_GLASS_POS = 50;
    public static final int DEFAULT_GLASS_DIM = 0;
    public static final int DEFAULT_GLASS_BEND = 100;
    public static final int DEFAULT_GLASS_FROST = 2;
    public static final int DEFAULT_GLASS_SHINE = 83;
    public static final int DEFAULT_GLASS_GLOW = 100;
    public static final int DEFAULT_GLASS_PULL = 100;
    public static final int DEFAULT_GLASS_TOP_MIST = 14;
    public static final int DEFAULT_GLASS_TOP_FADE = 34;
    public static final int DEFAULT_GLASS_LOW_MIST = 14;
    public static final int DEFAULT_GLASS_LOW_FADE = 34;
    public static final int DEFAULT_GLASS_POP_MIST = 20;
    public static final int DEFAULT_GLASS_POP_BLUR = 8;
    public static final int DEFAULT_GLASS_LIVE_BLUR = 64;
    public static final int DEFAULT_GLASS_LIVE_TINT = 22;

    /** Sentinel in {@link #KEY_GLASS_ACCENT_COLOR}: Enter matches plain glass keys. */
    public static final int GLASS_ACCENT_MATCH_KEYS = -1;

    /** Before {@link #KEY_UI_STYLE} there was only an on/off switch under this name. */
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_VISUAL_TIER = "visual_tier";
    public static final String KEY_THEME_MODE = "theme_mode";
    public static final String KEY_BLUR_RADIUS = "blur_radius_px";
    public static final String KEY_PANEL_OPACITY = "panel_opacity";
    public static final String KEY_KEY_OPACITY = "key_opacity";
    public static final String KEY_PANEL_CORNER_DP = "panel_corner_dp";
    public static final String KEY_KEY_CORNER_DP = "key_corner_dp";
    public static final String KEY_CONTOUR_ENABLED = "contour_enabled";
    public static final String KEY_CONTOUR_INTENSITY = "contour_intensity";
    public static final String KEY_PANEL_TOP_GLOW = "panel_top_glow";
    public static final String KEY_KEY_CONTOUR = "key_contour";
    public static final String KEY_RAMBLER_MODE = "rambler_bar_mode";
    public static final String KEY_RAMBLER_COLOR = "rambler_bar_color";
    public static final String KEY_MATCH_GLASS = "rambler_match_glass";
    public static final int BAR_GLASS = 4;
    public static final int BAR_BLUE = 0;
    public static final int BAR_ENTER = 1;
    public static final int BAR_WALLPAPER = 2;
    public static final int BAR_CUSTOM = 3;
    public static final String KEY_ENTER_ACCENT_MODE = "enter_accent_mode";
    public static final String KEY_ENTER_CUSTOM_COLOR = "enter_custom_color";
    public static final String KEY_ENTER_MONET_BOOST = "enter_monet_boost";
    public static final String KEY_SPRING_PRESS = "spring_press_enabled";
    public static final String KEY_SPRING_STRENGTH = "spring_strength";
    public static final String KEY_SPOTLIGHT = "spotlight_enabled";
    public static final String KEY_NEIGHBOR_GLOW = "neighbor_glow_enabled";
    public static final String KEY_POPUP_MODE = "popup_mode";
    public static final String KEY_GLASS_POPUPS = "glass_popups_enabled"; // legacy key
    public static final String KEY_SEAMLESS_NAV = "seamless_nav_bar";
    public static final String KEY_OPLUS_HAPTICS = "oplus_haptics_enabled";
    public static final String KEY_RESPECT_POWER_MODE = "respect_power_mode";
    public static final String KEY_HIDE_SUB_LABELS = "hide_sub_labels";
    public static final String KEY_OPPO_ICONS = "oppo_icons_enabled";
    public static final String KEY_OPPO_FONT = "oppo_font_enabled";
    public static final String KEY_RIGHT_ALIGN_TOOLBAR = "right_align_toolbar";
    public static final String KEY_SIDE_PADDING_DP = "side_padding_dp";
    public static final String KEY_FONT_SCALE_PCT = "key_font_scale_pct";
    public static final String KEY_WRITING_TOOLS_ICON = "writing_tools_gradient_enabled";

    public static final int DEFAULT_BLUR_RADIUS = 56;
    public static final int DEFAULT_PANEL_OPACITY_AUTO = -1;
    public static final int DEFAULT_KEY_OPACITY_AUTO = -1;
    public static final int DEFAULT_PANEL_CORNER_DP = 28;
    public static final int DEFAULT_KEY_CORNER_DP = 11;
    public static final int DEFAULT_CONTOUR_INTENSITY = 80;
    public static final int DEFAULT_CUSTOM_ENTER_COLOR = 0xFFFF2E93;
    public static final int DEFAULT_SIDE_PADDING_DP = 5;
    public static final int DEFAULT_FONT_SCALE_PCT = 100;

    private static final AtomicInteger VERSION = new AtomicInteger(1);
    private static volatile Config cachedConfig;
    private static volatile int cachedVersion = -1;

    private ColorOs17Prefs() {
    }

    public static boolean isUserUnlocked(Context context) {
        if (context == null) {
            return false;
        }
        try {
            UserManager um = context.getSystemService(UserManager.class);
            return um == null || um.isUserUnlocked();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int version() {
        return VERSION.get();
    }

    private static volatile Runnable onChangedListener;

    public static void setOnChangedListener(Runnable listener) {
        onChangedListener = listener;
    }

    public static void notifyChanged() {
        VERSION.incrementAndGet();
        cachedConfig = null;
        Runnable listener = onChangedListener;
        if (listener != null) {
            try {
                listener.run();
            } catch (Throwable ignored) {
            }
        }
    }

    public static SharedPreferences prefs(Context context) {
        if (context == null || !isUserUnlocked(context)) {
            return null;
        }
        try {
            Context app = context.getApplicationContext();
            return (app != null ? app : context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Config snapshot(Context context) {
        int currentVersion = VERSION.get();
        Config local = cachedConfig;
        if (local != null && cachedVersion == currentVersion) {
            return local;
        }
        SharedPreferences sp = prefs(context);
        if (sp == null) {
            return Config.DEFAULTS;
        }
        Config loaded = Config.from(context, sp, currentVersion);
        cachedConfig = loaded;
        cachedVersion = currentVersion;
        return loaded;
    }

    /** Switches the active Liquid Glass material preset (Clear / Hybrid / Frosted) and loads its optical defaults. */
    public static void applyGlassKindPreset(Context context, int kind) {
        SharedPreferences sp = prefs(context);
        if (sp == null) return;
        int k = Math.max(GLASS_KIND_CLEAR, Math.min(GLASS_KIND_FROSTED, kind));
        sp.edit()
                .putInt(KEY_GLASS_KIND, k)
                .remove(KEY_GLASS_BEND)
                .remove(KEY_GLASS_RIM)
                .remove(KEY_GLASS_BLUR)
                .remove(KEY_GLASS_FRINGE)
                .remove(KEY_GLASS_FROST)
                .remove(KEY_GLASS_VIBRANCY)
                .remove(KEY_GLASS_MAGNIFY)
                .remove(KEY_GLASS_SHINE)
                .apply();
        notifyChanged();
    }

    public static int uiStyle(SharedPreferences sp) {
        return resolveUiStyle(sp.getInt(KEY_UI_STYLE, -1), sp.getBoolean(KEY_ENABLED, true));
    }

    /** {@code stored} is -1 for people coming from the old on/off switch. */
    static int resolveUiStyle(int stored, boolean enabledBefore) {
        if (stored >= UI_GBOARD && stored <= UI_GLASS) return stored;
        return enabledBefore ? UI_COLOROS : UI_GBOARD;
    }

    public static void resetDefaults(Context context) {
        SharedPreferences sp = prefs(context);
        if (sp == null) {
            return;
        }
        // Gboard's own emoji and globe keys were already set once; a reset must not hide them again.
        boolean adjusted = sp.getBoolean(KEY_KEYS_ADJUSTED, false);
        sp.edit().clear().putBoolean(KEY_KEYS_ADJUSTED, adjusted).commit();
        notifyChanged();
    }

    public static boolean isHighTextContrastActive(Context context) {
        if (context == null) return false;
        try {
            return Settings.Secure.getInt(context.getContentResolver(), "high_text_contrast_enabled", 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isPowerSaveActive(Context context) {
        if (context == null) return false;
        try {
            PowerManager pm = context.getSystemService(PowerManager.class);
            return pm != null && pm.isPowerSaveMode();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isReduceMotionActive(Context context) {
        return animatorScale(context) <= 0f;
    }

    public static float animatorScale(Context context) {
        try {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? android.animation.ValueAnimator.getDurationScale()
                    : Settings.Global.getFloat(context.getContentResolver(),
                            Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (RuntimeException ignored) {
            return 1f;
        }
    }

    public static final class Config {
        public static final Config DEFAULTS = new Config(
                0,
                true,
                TIER_FULL,
                THEME_AUTO,
                DEFAULT_BLUR_RADIUS,
                DEFAULT_PANEL_OPACITY_AUTO,
                DEFAULT_KEY_OPACITY_AUTO,
                DEFAULT_PANEL_CORNER_DP,
                DEFAULT_KEY_CORNER_DP,
                true,
                DEFAULT_CONTOUR_INTENSITY,
                true,
                true,
                ACCENT_MONET,
                DEFAULT_CUSTOM_ENTER_COLOR,
                BAR_BLUE, DEFAULT_CUSTOM_ENTER_COLOR,
                true,
                true,
                SPRING_NORMAL,
                true,
                true,
                POPUP_GLASS,
                true,
                false,
                true,
                true,
                true,
                true,
                false,
                DEFAULT_SIDE_PADDING_DP,
                DEFAULT_FONT_SCALE_PCT,
                true,
                null,
                DEFAULT_CUSTOM_ENTER_COLOR
        );

        public final int version;
        public final boolean enabled;
        public final int visualTier;
        public final int themeMode;
        public final int blurRadiusPx;
        public final int panelOpacity;
        public final int keyOpacity;
        public final int panelCornerDp;
        public final int keyCornerDp;
        public final boolean contourEnabled;
        public final int contourIntensity;
        public final boolean panelTopGlowEnabled;
        public final boolean keyContourEnabled;
        public final int enterAccentMode;
        public final int enterCustomColor;
        public final int ramblerMode, ramblerColor;
        public final boolean enterMonetBoost;
        public final boolean springPressEnabled;
        public final int springStrength;
        public final boolean spotlightEnabled;
        public final boolean neighborGlowEnabled;
        public final int popupMode;
        public final boolean seamlessNavBar;
        public final boolean oplusHapticsEnabled;
        public final boolean respectPowerMode;
        public final boolean hideSubLabels;
        public final boolean oppoIconsEnabled;
        public final boolean oppoFontEnabled;
        public final boolean rightAlignToolbar;
        public final int sidePaddingDp;
        public final int keyFontScalePct;
        public final boolean writingToolsIconEnabled;
        /** Set while Liquid Glass is the chosen look, null otherwise. */
        public final LiquidGlass.Look glass;
        public final int glassAccent;

        public Config(
                int version,
                boolean enabled,
                int visualTier,
                int themeMode,
                int blurRadiusPx,
                int panelOpacity,
                int keyOpacity,
                int panelCornerDp,
                int keyCornerDp,
                boolean contourEnabled,
                int contourIntensity,
                boolean panelTopGlowEnabled,
                boolean keyContourEnabled,
                int enterAccentMode,
                int enterCustomColor,
                int ramblerMode, int ramblerColor,
                boolean enterMonetBoost,
                boolean springPressEnabled,
                int springStrength,
                boolean spotlightEnabled,
                boolean neighborGlowEnabled,
                int popupMode,
                boolean seamlessNavBar,
                boolean oplusHapticsEnabled,
                boolean respectPowerMode,
                boolean hideSubLabels,
                boolean oppoIconsEnabled,
                boolean oppoFontEnabled,
                boolean rightAlignToolbar,
                int sidePaddingDp,
                int keyFontScalePct,
                boolean writingToolsIconEnabled,
                LiquidGlass.Look glass,
                int glassAccent) {
            this.version = version;
            this.enabled = enabled;
            this.visualTier = visualTier;
            this.themeMode = themeMode;
            this.blurRadiusPx = blurRadiusPx;
            this.panelOpacity = panelOpacity;
            this.keyOpacity = keyOpacity;
            this.panelCornerDp = panelCornerDp;
            this.keyCornerDp = keyCornerDp;
            this.contourEnabled = contourEnabled;
            this.contourIntensity = contourIntensity;
            this.panelTopGlowEnabled = panelTopGlowEnabled;
            this.keyContourEnabled = keyContourEnabled;
            this.enterAccentMode = enterAccentMode;
            this.enterCustomColor = enterCustomColor;
            this.ramblerMode = ramblerMode;
            this.ramblerColor = ramblerColor;
            this.enterMonetBoost = enterMonetBoost;
            this.springPressEnabled = springPressEnabled;
            this.springStrength = springStrength;
            this.spotlightEnabled = spotlightEnabled;
            this.neighborGlowEnabled = neighborGlowEnabled;
            this.popupMode = popupMode;
            this.seamlessNavBar = seamlessNavBar;
            this.oplusHapticsEnabled = oplusHapticsEnabled;
            this.respectPowerMode = respectPowerMode;
            this.hideSubLabels = hideSubLabels;
            this.oppoIconsEnabled = oppoIconsEnabled;
            this.oppoFontEnabled = oppoFontEnabled;
            this.rightAlignToolbar = rightAlignToolbar;
            this.sidePaddingDp = sidePaddingDp;
            this.keyFontScalePct = keyFontScalePct;
            this.writingToolsIconEnabled = writingToolsIconEnabled;
            this.glass = glass;
            this.glassAccent = glassAccent;
        }

        public static Config from(Context context, SharedPreferences sp, int version) {
            int resolvedPopupMode;
            if (sp.contains(KEY_POPUP_MODE)) {
                int raw = sp.getInt(KEY_POPUP_MODE, POPUP_GLASS);
                resolvedPopupMode = raw == POPUP_STOCK ? POPUP_STOCK : POPUP_GLASS;
            } else {
                resolvedPopupMode = sp.getBoolean(KEY_GLASS_POPUPS, true) ? POPUP_GLASS : POPUP_STOCK;
            }
            int style = ColorOs17Prefs.uiStyle(sp);
            boolean liquid = style == UI_GLASS;
            int tier = clamp(sp.getInt(KEY_VISUAL_TIER, TIER_FULL), TIER_FULL, TIER_SOLID);
            int theme = clamp(sp.getInt(KEY_THEME_MODE, THEME_AUTO), THEME_AUTO, THEME_LIGHT);
            int accent = DEFAULT_CUSTOM_ENTER_COLOR;
            int enterMode = clamp(sp.getInt(KEY_ENTER_ACCENT_MODE, liquid ? ACCENT_MONET : ACCENT_COUI_BLUE),
                    ACCENT_MONET, ACCENT_MATCH_KEYS);
            LiquidGlass.Look glass = null;
            if (liquid) {
                String picture = GlassPictures.resolve(context, sp);
                boolean screen = GlassPictures.isScreen(picture);
                boolean live = GlassPictures.isLive(picture);
                int kind = clamp(sp.getInt(KEY_GLASS_KIND, GLASS_KIND_CLEAR), GLASS_KIND_CLEAR, GLASS_KIND_FROSTED);
                int zoomPct = clamp(sp.getInt(KEY_GLASS_ZOOM, DEFAULT_GLASS_ZOOM), 100, 300);
                int panXPct = clamp(sp.getInt(KEY_GLASS_X, DEFAULT_GLASS_POS), 0, 100);
                int panYPct = clamp(sp.getInt(KEY_GLASS_Y, DEFAULT_GLASS_POS), 0, 100);
                int dimPct = clamp(sp.getInt(KEY_GLASS_DIM, DEFAULT_GLASS_DIM), 0, 80);
                float dim = dimPct / 100f;

                boolean systemDark = true;
                if (context != null) {
                    try {
                        systemDark = (context.getResources().getConfiguration().uiMode
                                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                    } catch (Throwable ignored) {
                    }
                }
                int appearPref = clamp(
                        sp.getInt(screen ? KEY_SCREEN_THEME : KEY_GLASS_LIVE_THEME, THEME_AUTO),
                        THEME_AUTO, THEME_LIGHT);
                boolean appearanceDark = appearPref == THEME_AUTO ? systemDark : (appearPref == THEME_DARK);

                int inkMode = clamp(sp.getInt(KEY_GLASS_INK, INK_AUTO), INK_AUTO, INK_CUSTOM);
                int letterColor;
                boolean lightInk;
                if (inkMode == INK_CUSTOM) {
                    int idx = clamp(sp.getInt(KEY_GLASS_LETTER, 1), 0, GlassTone.LETTER_INKS.length - 1);
                    letterColor = GlassTone.LETTER_INKS[idx];
                    lightInk = GlassTone.isLight(letterColor);
                } else if (inkMode == INK_WHITE) {
                    letterColor = GlassTone.LETTER_INKS[1];
                    lightInk = true;
                } else if (inkMode == INK_BLACK) {
                    letterColor = screen ? ScreenGlassStyle.DEFAULT_INK_LIGHT_APPEARANCE : GlassTone.LETTER_INKS[0];
                    lightInk = false;
                } else if (screen) {
                    lightInk = appearanceDark;
                    letterColor = appearanceDark
                            ? ScreenGlassStyle.DEFAULT_INK_DARK_APPEARANCE
                            : ScreenGlassStyle.DEFAULT_INK_LIGHT_APPEARANCE;
                } else {
                    lightInk = GlassPictures.bestLightInk(context, picture, dim, appearanceDark);
                    letterColor = lightInk ? GlassTone.LETTER_INKS[1] : GlassTone.LETTER_INKS[0];
                }
                // Screen Glass separates material appearance (Dark/Light) from custom letter ink.
                theme = screen
                        ? (appearanceDark ? THEME_DARK : THEME_LIGHT)
                        : (lightInk ? THEME_DARK : THEME_LIGHT);

                int[] monetPair = GlassPictures.readMonetPair(context);
                int themeSeed = (appearanceDark ? 1 : 0) ^ (monetPair[0] * 31) ^ (monetPair[1] * 17);

                int storedGlassAccent = sp.getInt(KEY_GLASS_ACCENT_COLOR, 0);
                if (storedGlassAccent == GLASS_ACCENT_MATCH_KEYS) {
                    enterMode = ACCENT_MATCH_KEYS;
                    accent = (screen || live)
                            ? (HctColorUtil.enhanceColorOsAccent(HctColorUtil.readSystemMonetAccent(context, appearanceDark), appearanceDark) | 0xFF000000)
                            : (GlassPictures.proposeAccents(context, picture, dim, appearanceDark)[0] | 0xFF000000);
                } else if (storedGlassAccent != 0) {
                    enterMode = ACCENT_MONET;
                    accent = storedGlassAccent | 0xFF000000;
                } else {
                    enterMode = ACCENT_MONET;
                    boolean accentDark = screen ? appearanceDark : lightInk;
                    accent = (screen || live)
                            ? (HctColorUtil.enhanceColorOsAccent(HctColorUtil.readSystemMonetAccent(context, accentDark), accentDark) | 0xFF000000)
                            : (GlassPictures.proposeAccents(context, picture, dim, appearanceDark)[0] | 0xFF000000);
                }

                boolean defaultReadability = ScreenGlassStyle.DEFAULT_ENHANCED_READABILITY
                        || isHighTextContrastActive(context);
                ScreenGlassStyle.Spec screenSpec = screen
                        ? new ScreenGlassStyle.Spec(
                                sp.getInt(KEY_SCREEN_BLUR, ScreenGlassStyle.DEFAULT_BLUR_PX),
                                sp.getInt(KEY_SCREEN_PANEL, ScreenGlassStyle.DEFAULT_PANEL_AUTO),
                                sp.getInt(KEY_SCREEN_KEYS, ScreenGlassStyle.DEFAULT_KEY_OPACITY_PCT),
                                sp.getInt(KEY_SCREEN_BEVEL, ScreenGlassStyle.DEFAULT_BEVEL_PCT) / 100f,
                                sp.getInt(KEY_SCREEN_SHINE, ScreenGlassStyle.DEFAULT_SHINE_PCT) / 100f,
                                sp.getInt(KEY_SCREEN_PRISM, ScreenGlassStyle.DEFAULT_PRISM_PCT) / 100f,
                                sp.getInt(KEY_SCREEN_SHADOW, ScreenGlassStyle.DEFAULT_SHADOW_PCT) / 100f,
                                sp.getInt(KEY_SCREEN_PRESS, ScreenGlassStyle.DEFAULT_PRESS_PCT) / 100f,
                                sp.getInt(KEY_SCREEN_HEADER, ScreenGlassStyle.DEFAULT_HEADER_AUTO),
                                sp.getInt(KEY_SCREEN_FADE, ScreenGlassStyle.DEFAULT_FADE_DP),
                                sp.getInt(KEY_SCREEN_DENSE, ScreenGlassStyle.DEFAULT_DENSE_PCT),
                                sp.getInt(KEY_SCREEN_ACTION, ScreenGlassStyle.DEFAULT_ACTION_PCT),
                                sp.contains(KEY_SCREEN_CONTRAST)
                                        ? sp.getBoolean(KEY_SCREEN_CONTRAST, false)
                                        : defaultReadability)
                        : ScreenGlassStyle.Spec.defaults();

                glass = new LiquidGlass.Look(
                        picture,
                        sp.getInt(KEY_GLASS_PHOTO_STAMP, 0),
                        live,
                        appearanceDark,
                        themeSeed,
                        kind,
                        inkMode,
                        letterColor,
                        lightInk,
                        clamp(sp.getInt(KEY_GLASS_TONE, 0), -100, 100) / 100f,
                        zoomPct / 100f,
                        panXPct / 100f,
                        panYPct / 100f,
                        dim,
                        screen ? ScreenGlassStyle.bend(sp.getInt(KEY_SCREEN_BEND, ScreenGlassStyle.DEFAULT_BEND_PCT))
                                : clamp(sp.getInt(KEY_GLASS_BEND, DEFAULT_GLASS_BEND_BY_KIND[kind]), 0, 200) / 100f,
                        clamp(sp.getInt(KEY_GLASS_RIM, DEFAULT_GLASS_RIM_BY_KIND[kind]), 30, 200) / 100f,
                        clamp(sp.getInt(KEY_GLASS_BLUR, DEFAULT_GLASS_BLUR_BY_KIND[kind]), 0, 100) / 100f,
                        clamp(sp.getInt(KEY_GLASS_FRINGE, DEFAULT_GLASS_FRINGE_BY_KIND[kind]), 0, 100) / 100f,
                        clamp(sp.getInt(KEY_GLASS_FROST, DEFAULT_GLASS_FROST_BY_KIND[kind]), 0, 80) / 100f,
                        clamp(sp.getInt(KEY_GLASS_VIBRANCY, DEFAULT_GLASS_VIBRANCY_BY_KIND[kind]), 50, 180) / 100f,
                        clamp(sp.getInt(KEY_GLASS_MAGNIFY, DEFAULT_GLASS_MAGNIFY_BY_KIND[kind]), 0, 15) / 100f,
                        clamp(sp.getInt(KEY_GLASS_SHINE, DEFAULT_GLASS_SHINE_BY_KIND[kind]), 0, 200) / 100f,
                        clamp(sp.getInt(KEY_GLASS_GLOW, DEFAULT_GLASS_GLOW), 0, 200) / 100f,
                        clamp(sp.getInt(screen ? KEY_SCREEN_PULL : KEY_GLASS_PULL, DEFAULT_GLASS_PULL), 0, 200) / 100f,
                        clamp(sp.getInt(KEY_GLASS_TOP_MIST, DEFAULT_GLASS_TOP_MIST), 0, 28),
                        clamp(sp.getInt(KEY_GLASS_TOP_FADE, DEFAULT_GLASS_TOP_FADE), 0, 90),
                        clamp(sp.getInt(KEY_GLASS_LOW_MIST, DEFAULT_GLASS_LOW_MIST), 0, 28),
                        clamp(sp.getInt(KEY_GLASS_LOW_FADE, DEFAULT_GLASS_LOW_FADE), 0, 90),
                        clamp(sp.getInt(KEY_GLASS_POP_MIST, DEFAULT_GLASS_POP_MIST), 0, 28),
                        clamp(sp.getInt(KEY_GLASS_POP_BLUR, DEFAULT_GLASS_POP_BLUR), 0, 28),
                        clamp(sp.getInt(KEY_GLASS_LIVE_BLUR, DEFAULT_GLASS_LIVE_BLUR), 0, 96),
                        clamp(sp.getInt(KEY_GLASS_LIVE_TINT, DEFAULT_GLASS_LIVE_TINT), 0, 80) / 100f,
                        screenSpec,
                        tier);
            }
            return new Config(
                    version,
                    style != UI_GBOARD,
                    tier,
                    theme,
                    clamp(sp.getInt(KEY_BLUR_RADIUS, DEFAULT_BLUR_RADIUS), 0, 120),
                    clampAutoOrRange(sp.getInt(KEY_PANEL_OPACITY, DEFAULT_PANEL_OPACITY_AUTO), 15, 95),
                    clampAutoOrRange(sp.getInt(KEY_KEY_OPACITY, DEFAULT_KEY_OPACITY_AUTO), 8, 95),
                    clamp(sp.getInt(KEY_PANEL_CORNER_DP, DEFAULT_PANEL_CORNER_DP), 0, 36),
                    clamp(sp.getInt(KEY_KEY_CORNER_DP, DEFAULT_KEY_CORNER_DP), 4, 24),
                    sp.getBoolean(KEY_CONTOUR_ENABLED, true),
                    clamp(sp.getInt(KEY_CONTOUR_INTENSITY, DEFAULT_CONTOUR_INTENSITY), 0, 100),
                    sp.getBoolean(KEY_PANEL_TOP_GLOW, true),
                    sp.getBoolean(KEY_KEY_CONTOUR, true),
                    enterMode,
                    sp.getInt(KEY_ENTER_CUSTOM_COLOR, DEFAULT_CUSTOM_ENTER_COLOR) | 0xFF000000,
                    liquid && sp.getBoolean(KEY_MATCH_GLASS, true) ? BAR_GLASS
                            : clamp(sp.getInt(KEY_RAMBLER_MODE, liquid ? BAR_ENTER : BAR_BLUE), BAR_BLUE, BAR_CUSTOM),
                    sp.getInt(KEY_RAMBLER_COLOR, DEFAULT_CUSTOM_ENTER_COLOR) | 0xFF000000,
                    sp.getBoolean(KEY_ENTER_MONET_BOOST, true),
                    sp.getBoolean(KEY_SPRING_PRESS, true),
                    clamp(sp.getInt(KEY_SPRING_STRENGTH, SPRING_NORMAL), SPRING_SUBTLE, SPRING_BOUNCY),
                    sp.getBoolean(KEY_SPOTLIGHT, true),
                    sp.getBoolean(KEY_NEIGHBOR_GLOW, true),
                    resolvedPopupMode,
                    sp.getBoolean(KEY_SEAMLESS_NAV, true),
                    sp.getBoolean(KEY_OPLUS_HAPTICS, false),
                    sp.getBoolean(KEY_RESPECT_POWER_MODE, true),
                    sp.getBoolean(KEY_HIDE_SUB_LABELS, false),
                    sp.getBoolean(KEY_OPPO_ICONS, true),
                    sp.getBoolean(KEY_OPPO_FONT, true),
                    sp.getBoolean(KEY_RIGHT_ALIGN_TOOLBAR, false),
                    clamp(sp.getInt(KEY_SIDE_PADDING_DP, DEFAULT_SIDE_PADDING_DP), 0, 24),
                    clamp(sp.getInt(KEY_FONT_SCALE_PCT, DEFAULT_FONT_SCALE_PCT), 80, 130),
                    sp.getBoolean(KEY_WRITING_TOOLS_ICON, true),
                    glass,
                    accent
            );
        }

        /** The active UI mode: {@link #UI_GBOARD}, {@link #UI_COLOROS}, or {@link #UI_GLASS}. */
        public int uiStyle() {
            return !enabled ? UI_GBOARD : (glass != null ? UI_GLASS : UI_COLOROS);
        }

        /** The glass as it may be drawn now: plain while the phone saves power. */
        public LiquidGlass.Look effectiveGlass(Context context) {
            int tier = effectiveTier(context);
            return glass == null || tier == glass.tier() ? glass : new LiquidGlass.Look(
                    glass.picture(), glass.photoStamp(), glass.live(), glass.appearanceDark(), glass.themeSeed(),
                    glass.kind(), glass.inkMode(),
                    glass.letterColor(), glass.lightInk(), glass.glassTone(),
                    glass.zoom(), glass.panX(), glass.panY(), glass.dim(),
                    glass.bend(), glass.rim(), glass.blur(), glass.fringe(), glass.milk(),
                    glass.vibrancy(), glass.magnify(), glass.shine(), glass.glow(), glass.pull(),
                    glass.topMist(), glass.topFade(), glass.lowMist(), glass.lowFade(),
                    glass.popMist(), glass.popBlur(), glass.liveBlurPx(), glass.liveTint(), glass.screenSpec(), tier);
        }

        public int effectiveTier(Context context) {
            if (respectPowerMode && isPowerSaveActive(context)) {
                return TIER_SOLID;
            }
            return visualTier;
        }

        public boolean effectiveSpotlight(Context context) {
            return enabled
                    && spotlightEnabled
                    && effectiveTier(context) == TIER_FULL
                    && !isReduceMotionActive(context);
        }

        public boolean effectiveNeighborGlow(Context context) {
            return enabled
                    && neighborGlowEnabled
                    && effectiveTier(context) == TIER_FULL
                    && !isReduceMotionActive(context);
        }

        public boolean effectiveSpring(Context context) {
            return enabled
                    && springPressEnabled
                    && effectiveTier(context) != TIER_SOLID
                    && !isReduceMotionActive(context);
        }

        public boolean effectiveBlur(Context context) {
            return enabled && blurRadiusPx > 0 && effectiveTier(context) != TIER_SOLID;
        }

        public float contourScale() {
            return contourEnabled ? (contourIntensity / 100f) : 0f;
        }

        private static int clamp(int value, int min, int max) {
            return Math.max(min, Math.min(max, value));
        }

        private static int clampAutoOrRange(int value, int min, int max) {
            return value < 0 ? -1 : clamp(value, min, max);
        }
    }
}
