package dev.coloros17.gboard.extension.runtime;

import android.content.Context;
import android.os.Bundle;
import android.graphics.drawable.Icon;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import dev.coloros17.gboard.extension.blur.ColorOs17BlurController;
import dev.coloros17.gboard.extension.drawable.CouiActionKeyDrawable;
import dev.coloros17.gboard.extension.drawable.CouiGlassKeyDrawable;
import dev.coloros17.gboard.extension.drawable.CouiVectorIcons;
import dev.coloros17.gboard.extension.glass.GlassGroundDrawable;
import dev.coloros17.gboard.extension.glass.GlassTone;
import dev.coloros17.gboard.extension.glass.GlassVoicePalette;
import dev.coloros17.gboard.extension.glass.LiquidGlass;
import dev.coloros17.gboard.extension.glass.ScreenFrostDrawable;
import dev.coloros17.gboard.extension.glass.ScreenGlassStyle;
import dev.coloros17.gboard.extension.motion.DampedSpringEngine;
import dev.coloros17.gboard.extension.shader.CouiContourShaderEngine;
import dev.coloros17.gboard.extension.theme.ColorOs17Palette;
import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;
import dev.coloros17.gboard.extension.theme.CouiTypefaceLoader;
import dev.coloros17.gboard.extension.theme.HctColorUtil;

/**
 * Main UI orchestrator hooked onto Gboard's InputView and AccessPointsPanelV2 lifecycles.
 *
 * <p>Applies live frosted-glass panel blur, AGSL contour keycaps, Monet Enter styling, ColorOS
 * outline icons and system typography, sub-panel glass theming (Toolbox, Emoji, Text Editing,
 * One-Handed), and cached neighbor key lookup for proximity glow animations.
 */
public final class ColorOs17KeyboardRuntime {
    private static final String DOCKED_ROOT_TAG = ".keyboard-base-area.keyboard-outline";
    private static final String FLOATING_ROOT_TAG = ".keyboard-base-area";
    private static final long HIDE_GRACE_MS = 450L;

    private static final int KIND_SURFACE = 1;
    private static final int KIND_LETTER_KEY = 2;
    private static final int KIND_MODIFIER_KEY = 4;
    private static final int KIND_SPACE_KEY = 8;
    private static final int KIND_ACTION_KEY = 16;
    private static final int KIND_CIRCLE_PILL = 32;
    private static final String KITCHEN_BUTTON_TAG = ".emoji-kitchen-browse-entry-point.item-ripple.on-surface";
    private static final int KIND_CHIP = 64;
    private static final int KIND_ACTION_FG = 128;
    private static final int KIND_HIDE_DECOR = 256;
    private static final int KIND_MENU_PILL = 1024;
    private static final int KIND_SELECTABLE_CIRCLE = 2048;
    private static final int KIND_EXPRESSION_TAB = 4096;

    private static final WeakHashMap<View, SessionState> SESSIONS = new WeakHashMap<>();
    private static final WeakHashMap<View, ViewTreeObserver.OnGlobalLayoutListener> PANEL_HOOKS = new WeakHashMap<>();
    private static WeakReference<SessionState> activeSessionRef;
    private static final Set<String> LOGGED_FAILURES = Collections.synchronizedSet(new HashSet<>());

    private ColorOs17KeyboardRuntime() {
    }

    /** Larger than any key, so the Enter key is rounded all the way. */
    private static final float PILL_RADIUS = 999f;

    public static void tintRambler(View view, int[] light, int[] dark) {
        try {
            if (light == null || dark == null || light.length < 2 || dark.length < 2) return;
            Context context = view.getContext();
            ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(context);
            if (!cfg.enabled || cfg.ramblerMode == ColorOs17Prefs.BAR_WALLPAPER) return;
            if (cfg.glass != null && cfg.ramblerMode == ColorOs17Prefs.BAR_GLASS) {
                GlassVoicePalette voice = LiquidGlass.voicePalette(cfg.glass);
                light[0] = dark[0] = voice.glow();
                light[1] = dark[1] = voice.body();
                return;
            }
            int accent = ramblerAccent(context, cfg);
            // The native energy palette may substitute another wallpaper hue for the seed.
            light[1] = dark[1] = accent;
            light[0] = dark[0] = Color.argb(255, (Color.red(accent) + 255) / 2,
                    (Color.green(accent) + 255) / 2, (Color.blue(accent) + 255) / 2);
        } catch (RuntimeException ignored) {
        }
    }

    /** The native shader animates the diamonds and supplies their opacity. */
    public static int ramblerSparkleColor(View view, int nativeColor) {
        try {
            ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(view.getContext());
            if (cfg.enabled && cfg.glass != null && cfg.ramblerMode == ColorOs17Prefs.BAR_GLASS) {
                return LiquidGlass.voicePalette(cfg.glass).sparkle();
            }
            if (cfg.enabled && cfg.ramblerMode != ColorOs17Prefs.BAR_WALLPAPER) return Color.WHITE;
        } catch (RuntimeException ignored) {
        }
        return nativeColor;
    }

    private static int ramblerAccent(Context context, ColorOs17Prefs.Config cfg) {
        boolean dark = ColorOs17Palette.resolveDarkMode(context, cfg);
        if (cfg.glass != null && cfg.ramblerMode == ColorOs17Prefs.BAR_GLASS) {
            return LiquidGlass.voicePalette(cfg.glass).confirm();
        }
        if (cfg.ramblerMode == ColorOs17Prefs.BAR_CUSTOM) return cfg.ramblerColor;
        if (cfg.ramblerMode == ColorOs17Prefs.BAR_ENTER) {
            if (cfg.enterAccentMode == ColorOs17Prefs.ACCENT_MATCH_KEYS) {
                return ColorOs17Palette.resolve(context, cfg).letterKeyFill | 0xff000000;
            }
            return ColorOs17Palette.resolveEnterAccent(context, cfg, dark);
        }
        return dark ? HctColorUtil.COUI_BLUE_DARK : HctColorUtil.COUI_BLUE_LIGHT;
    }

    // Keep Gboard's full insets for every editor. Corners clip the panel visually only.
    public static void adjustDockedInsets(InputMethodService service, InputMethodService.Insets insets) {
        try {
            SessionState state = activeSessionRef == null ? null : activeSessionRef.get();
            if (state != null) {
                View live = state.observedInputView;
                if (live != null && live.isAttachedToWindow() && live.isShown()
                        && live.getWindowVisibility() == View.VISIBLE
                        && (state.hiding || state.vto != live.getViewTreeObserver())) {
                    cancelPendingCleanup(state);
                    resumeStyling(live, state);
                }
            }
        } catch (RuntimeException failure) {
            logOnce("insets", failure);
        }
    }

    public static void styleInlineSuggestions(Context context, Bundle styles) {
        try {
            Bundle v1 = styles.getBundle("androidx.autofill.inline.ui.version:v1");
            if (v1 == null || !ColorOs17Prefs.isUserUnlocked(context)) return;
            ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(context);
            if (!cfg.enabled) return;
            ColorOs17Palette palette = ColorOs17Palette.resolve(context, cfg);
            Bundle chip = v1.getBundle("chip_style");
            if (chip != null && chip.get("background") instanceof Icon background) {
                background.setTintMode(PorterDuff.Mode.SRC_IN);
                background.setTint(palette.chipFill | 0xff000000);
            }
            Bundle title = v1.getBundle("title_style");
            Bundle subtitle = v1.getBundle("subtitle_style");
            if (title != null) title.putInt("text_color", palette.primaryText);
            if (subtitle != null) subtitle.putInt("text_color", palette.secondaryText);
        } catch (RuntimeException ignored) {
        }
    }

    public static void onAccessPointsPanelAttached(View panelView) {
        try {
            if (panelView == null) return;
            ensurePanelLayoutHook(panelView);
            styleAccessPointsPanel(panelView);
            panelView.post(() -> styleAccessPointsPanel(panelView));
        } catch (Throwable ignored) {
        }
    }

    public static void onAccessPointsPanelVisibilityChanged(View panelView, int visibility) {
        try {
            if (panelView == null || visibility != View.VISIBLE) return;
            ensurePanelLayoutHook(panelView);
            styleAccessPointsPanel(panelView);
            panelView.post(() -> styleAccessPointsPanel(panelView));
        } catch (Throwable ignored) {
        }
    }

    private static void ensurePanelLayoutHook(View panelView) {
        if (PANEL_HOOKS.containsKey(panelView)) return;
        try {
            ViewTreeObserver vto = panelView.getViewTreeObserver();
            if (vto == null || !vto.isAlive()) return;
            WeakReference<View> weakPanel = new WeakReference<>(panelView);
            ViewTreeObserver.OnGlobalLayoutListener listener = () -> {
                try {
                    View panel = weakPanel.get();
                    if (panel != null && panel.isAttachedToWindow() && panel.getVisibility() == View.VISIBLE) {
                        styleAccessPointsPanel(panel);
                    }
                } catch (Throwable ignored) {
                }
            };
            vto.addOnGlobalLayoutListener(listener);
            PANEL_HOOKS.put(panelView, listener);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Themes Gboard's toolbox overflow menu (AccessPointsPanelV2) in matching frosted glass pills.
     */
    private static void styleAccessPointsPanel(View panelView) {
        try {
            if (panelView == null || !panelView.isAttachedToWindow()) return;
            Context context = panelView.getContext();
            if (!ColorOs17Prefs.isUserUnlocked(context)) return;
            ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(context);
            if (!cfg.enabled) {
                restorePanelTreeRecursive(panelView);
                return;
            }

            ColorOs17Palette palette = ColorOs17Palette.resolve(context, cfg);
            float density = context.getResources().getDisplayMetrics().density;
            boolean keyContour = cfg.contourEnabled && cfg.keyContourEnabled;
            float lineAlpha = keyContour ? palette.keyContourLineAlpha * 0.95f : 0f;
            float glowAlpha = keyContour ? palette.keyInnerGlowAlpha * 0.90f : 0f;
            Typeface tf = cfg.oppoFontEnabled ? CouiTypefaceLoader.getKeyTypeface() : null;

            // Make panel & immediate opaque wrapper transparent so the blurred keyboard glass shows through.
            // In Screen Glass mode, give the toolbox overlay itself a clean denser translucent frost sheet
            // so icons and labels stay legible over arbitrary live apps behind the keyboard.
            if (cfg.glass != null && cfg.glass.screen()) {
                ScreenGlassStyle.Spec spec = cfg.glass.screenSpec() != null
                        ? cfg.glass.screenSpec() : ScreenGlassStyle.Spec.defaults();
                float denseAlpha = ScreenGlassStyle.resolveScrimOpacity(palette.dark, spec, true, false);
                int denseRgb = palette.dark ? ScreenGlassStyle.PANEL_RGB_DARK : ScreenGlassStyle.PANEL_RGB_LIGHT;
                int denseArgb = (Math.round(denseAlpha * 255f) << 24) | denseRgb;
                ScreenFrostDrawable frost = panelView.getBackground() instanceof ScreenFrostDrawable existing
                        ? existing : new ScreenFrostDrawable(denseArgb);
                frost.setBaseColor(denseArgb);
                frost.setCornerRadii(cfg.panelCornerDp * density, 0f);
                if (panelView.getBackground() != frost) panelView.setBackground(frost);
            } else {
                panelView.setBackgroundColor(Color.TRANSPARENT);
            }
            if (panelView.getParent() instanceof View parentView
                    && !(parentView.getTag() instanceof String s && s.contains(".keyboard-base-area"))) {
                Drawable pbg = parentView.getBackground();
                if (pbg != null && !(pbg instanceof ColorDrawable cd && cd.getColor() == Color.TRANSPARENT)) {
                    parentView.setBackgroundColor(Color.TRANSPARENT);
                }
            }

            if (panelView instanceof ViewGroup vg) {
                stylePanelTreeRecursive(vg, palette, cfg, tf, density, lineAlpha, glowAlpha);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restorePanelTreeRecursive(View view) {
        if (view == null) return;
        Drawable bg = view.getBackground();
        if (bg instanceof CouiGlassKeyDrawable glass) {
            view.setBackground(glass.getOriginal());
        } else if (bg instanceof ScreenFrostDrawable) {
            view.setBackground(null);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                restorePanelTreeRecursive(group.getChildAt(i));
            }
        }
    }

    private static void stylePanelTreeRecursive(
            ViewGroup group,
            ColorOs17Palette palette,
            ColorOs17Prefs.Config cfg,
            Typeface tf,
            float density,
            float lineAlpha,
            float glowAlpha) {
        for (int i = 0, c = group.getChildCount(); i < c; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            String cls = child.getClass().getName();
            if (cls.endsWith(".SoftKeyView") || cls.endsWith(".AccessPointsBarItemSoftKeyView")) {
                if (child.getWidth() > 0 && child.getHeight() > 0) {
                    clearPanelPillChildrenBg(child);
                    child.setBackgroundTintList(null);
                    Drawable cur = child.getBackground();
                    CouiGlassKeyDrawable glass;
                    if (cur instanceof CouiGlassKeyDrawable existing) {
                        glass = existing;
                    } else {
                        Rect inset = new Rect();
                        int pad = Math.round(3f * density);
                        inset.set(pad, pad, pad, pad);
                        Rect origPad = new Rect();
                        boolean hasPad = cur != null && cur.getPadding(origPad);
                        glass = new CouiGlassKeyDrawable(
                                cur, CouiGlassKeyDrawable.ROLE_CHIP, density, inset, origPad, hasPad);
                        child.setBackground(glass);
                    }
                    glass.setLiquid(palette.liquid);
                    glass.updateStyle(
                            palette.chipFill,
                            palette.modifierActivatedFill,
                            999f,
                            lineAlpha,
                            glowAlpha,
                            palette.dark,
                            palette.keyShadowColor,
                            palette.configVersion);
                    stylePanelTextAndIcons(child, palette, cfg, tf);
                }
                continue;
            }
            if (child.getBackground() != null
                    && !RamblerCompat.isLiveAnimation(child.getBackground())
                    && !(child.getBackground() instanceof ColorDrawable cd && cd.getColor() == Color.TRANSPARENT)) {
                child.setBackgroundColor(Color.TRANSPARENT);
            }
            if (child instanceof ViewGroup sub) {
                stylePanelTreeRecursive(sub, palette, cfg, tf, density, lineAlpha, glowAlpha);
            }
        }
    }

    private static void clearPanelPillChildrenBg(View root) {
        if (!(root instanceof ViewGroup vg)) return;
        for (int i = 0, c = vg.getChildCount(); i < c; i++) {
            View ch = vg.getChildAt(i);
            if (ch.getBackground() != null) {
                ch.setBackgroundColor(Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && ch.getForeground() != null) {
                ch.setForeground(null);
            }
            if (ch instanceof ViewGroup sub) {
                clearPanelPillChildrenBg(sub);
            }
        }
    }

    private static void stylePanelTextAndIcons(
            View view,
            ColorOs17Palette palette,
            ColorOs17Prefs.Config cfg,
            Typeface tf) {
        if (view instanceof TextView tv) {
            if (tf != null && tv.getTypeface() != tf) {
                tv.setTypeface(tf);
            }
            if (cfg.themeMode != ColorOs17Prefs.THEME_AUTO) {
                tv.setTextColor(palette.primaryText);
            }
        } else if (view instanceof ImageView img) {
            if (cfg.writingToolsIconEnabled && isWritingToolsIcon(img)) {
                float density = img.getResources().getDisplayMetrics().density;
                Drawable cur = img.getDrawable();
                if (!(cur instanceof CouiVectorIcons.CouiIconDrawable existing
                        && existing.getIconType() == CouiVectorIcons.ICON_WRITING_TOOLS)) {
                    img.clearColorFilter();
                    img.setImageTintList(null);
                    img.setImageDrawable(CouiVectorIcons.create(
                            CouiVectorIcons.ICON_WRITING_TOOLS, density, palette.primaryText, 23f));
                }
                return;
            }
            if (cfg.themeMode != ColorOs17Prefs.THEME_AUTO) {
                img.setImageTintList(ColorStateList.valueOf(palette.primaryText));
                img.setColorFilter(palette.primaryText, PorterDuff.Mode.SRC_IN);
            }
        } else if (view instanceof ViewGroup vg) {
            for (int i = 0, c = vg.getChildCount(); i < c; i++) {
                stylePanelTextAndIcons(vg.getChildAt(i), palette, cfg, tf);
            }
        }
    }

    public static void onInputViewAttached(View inputView) {
        try {
            if (inputView == null) return;
            SessionState state = getOrCreateSession(inputView);
            activeSessionRef = new WeakReference<>(state);
            applyKeyDefaultsOnce(inputView.getContext());
            cancelPendingCleanup(state);
            state.hiding = false;
            state.structureDirty = true;
            installObservers(inputView, state);
            applyIfReady(inputView, state);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Turns off Gboard's separate emoji key once, which leaves the space bar more room; emoji stay
     * on the comma key. Gboard puts a globe key in its place, so that goes too (holding or swiping the
     * space bar still switches language). Both can be turned back on in Gboard's Preferences.
     */
    private static void applyKeyDefaultsOnce(Context context) {
        SharedPreferences own = ColorOs17Prefs.prefs(context);
        if (own == null || own.getBoolean(ColorOs17Prefs.KEY_KEYS_ADJUSTED, false)) return;
        context.createDeviceProtectedStorageContext()
                .getSharedPreferences(context.getPackageName() + "_preferences", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("show_emoji_switch_key", false)
                .putBoolean("show_language_switch_key", false)
                .apply();
        own.edit().putBoolean(ColorOs17Prefs.KEY_KEYS_ADJUSTED, true).apply();
    }

    public static void onInputViewDetached(View inputView) {
        try {
            if (inputView == null) return;
            DampedSpringEngine.get().resetAll();
            SessionState state = SESSIONS.remove(inputView);
            if (state != null) {
                teardownSession(inputView, state);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onInputViewWindowVisibilityChanged(View inputView, int visibility) {
        try {
            if (inputView == null) return;
            if (visibility == View.VISIBLE) {
                SessionState state = getOrCreateSession(inputView);
                activeSessionRef = new WeakReference<>(state);
                cancelPendingCleanup(state);
                state.hiding = false;
                state.structureDirty = true;
                state.appliedConfigVersion = -1; // refresh Monet / theme on every keyboard open
                installObservers(inputView, state);
                applyIfReady(inputView, state);
            } else {
                DampedSpringEngine.get().resetAll();
                SessionState state = SESSIONS.get(inputView);
                if (state != null) {
                    scheduleHideGrace(inputView, state);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Ultra-fast cached neighbor lookup called by DampedSpringEngine on key press.
     * Iterates the already-discovered key targets (~35 views, zero hierarchy traversal) to find
     * adjacent keys within radiusPx of the touch point.
     */
    public static void collectNeighborKeyViews(
            View pressedKey,
            float touchScreenX,
            float touchScreenY,
            float radiusPx,
            List<View> out) {
        SessionState state = activeSessionRef != null ? activeSessionRef.get() : null;
        if (state == null || state.hiding) return;

        int keyMask = KIND_LETTER_KEY | KIND_MODIFIER_KEY | KIND_SPACE_KEY | KIND_ACTION_KEY;
        int[] loc = new int[2];
        float rSq = radiusPx * radiusPx;
        for (int i = 0, n = state.targets.size(); i < n; i++) {
            TaggedTarget t = state.targets.get(i);
            if ((t.kind & keyMask) == 0) continue;
            View v = t.view.get();
            if (v == null || v == pressedKey || !v.isAttachedToWindow() || v.getVisibility() != View.VISIBLE) {
                continue;
            }
            // Skip if v is a child inside pressedKey (e.g. .space_bar or .keytop.for-action-key)
            if (isDescendantOf(v, pressedKey) || isDescendantOf(pressedKey, v)) continue;
            int w = v.getWidth();
            int h = v.getHeight();
            if (w <= 0 || h <= 0) continue;
            v.getLocationOnScreen(loc);
            // Measure distance from touch point to closest point on key rect (more accurate for wide keys).
            float closestX = Math.max(loc[0], Math.min(touchScreenX, loc[0] + w));
            float closestY = Math.max(loc[1], Math.min(touchScreenY, loc[1] + h));
            float dx = closestX - touchScreenX;
            float dy = closestY - touchScreenY;
            if (dx * dx + dy * dy <= rSq) {
                out.add(v);
            }
        }
    }

    private static boolean isDescendantOf(View child, View possibleAncestor) {
        if (child == null || possibleAncestor == null) return false;
        android.view.ViewParent p = child.getParent();
        for (int depth = 0; depth < 4 && p != null; depth++) {
            if (p == possibleAncestor) return true;
            p = p.getParent();
        }
        return false;
    }

    /** Forces an already-visible keyboard to re-read settings and redraw on the next frame. */
    public static void invalidateActive() {
        SessionState state = activeSessionRef != null ? activeSessionRef.get() : null;
        if (state == null || state.hiding) return;
        View inputView = state.observedInputView;
        if (inputView == null || !inputView.isAttachedToWindow()) return;
        inputView.post(() -> {
            try {
                if (!inputView.isAttachedToWindow() || state.hiding) return;
                state.structureDirty = true;
                state.appliedConfigVersion = -1;
                View root = state.keyboardRoot != null ? state.keyboardRoot.get() : null;
                if (root != null) root.invalidate();
                inputView.invalidate();
            } catch (Throwable ignored) {
            }
        });
    }

    private static SessionState getOrCreateSession(View inputView) {
        SessionState state = SESSIONS.get(inputView);
        if (state == null) {
            state = new SessionState();
            state.observedInputView = inputView;
            SESSIONS.put(inputView, state);
        }
        return state;
    }

    private static void installObservers(View inputView, SessionState state) {
        ColorOs17Prefs.setOnChangedListener(ColorOs17KeyboardRuntime::invalidateActive);
        ViewTreeObserver vto = inputView.getViewTreeObserver();
        if (state.vto != vto) {
            detachPreDraw(state);
            ViewTreeObserver.OnPreDrawListener preDraw = () -> {
                boolean heldLastFrame = state.awaitingLayout;
                state.awaitingLayout = false;
                try {
                    if (!state.hiding) {
                        applyIfReady(inputView, state);
                    }
                } catch (Throwable failure) {
                    logOnce("styling", failure);
                }
                // Padding set here only counts after the next layout pass. Skip this one frame, or a
                // new page and Rambler's bar would show with the old spacing first and then jump.
                // Never hold two frames in a row: a frozen keyboard is worse than a small jump.
                return heldLastFrame || !state.awaitingLayout;
            };
            ViewTreeObserver.OnGlobalLayoutListener globalLayout = () -> state.structureDirty = true;
            vto.addOnPreDrawListener(preDraw);
            vto.addOnGlobalLayoutListener(globalLayout);
            state.vto = vto;
            state.preDrawListener = preDraw;
            state.globalLayoutListener = globalLayout;
        }
        if (state.layoutListener == null) {
            View.OnLayoutChangeListener layout = (v, l, t, r, b, ol, ot, or, ob) -> {
                state.structureDirty = true;
            };
            inputView.addOnLayoutChangeListener(layout);
            state.layoutListener = layout;
        }
    }

    private static void applyIfReady(View inputView, SessionState state) {
        if (!inputView.isAttachedToWindow()) return;
        Context context = inputView.getContext();
        if (!ColorOs17Prefs.isUserUnlocked(context)) return;

        ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(context);
        if (!cfg.enabled) {
            if (state.wasApplied) {
                restoreAllVisuals(state);
                state.wasApplied = false;
            }
            return;
        }

        ColorOs17Palette palette = state.palette;
        if (palette == null || state.structureDirty || palette.configVersion != cfg.version
                || palette.dark != ColorOs17Palette.resolveDarkMode(context, cfg)) {
            palette = ColorOs17Palette.resolve(context, cfg);
            state.palette = palette;
        }

        // Fast steady-state check: skip work on idle typing frames.
        View cachedRoot = state.keyboardRoot != null ? state.keyboardRoot.get() : null;
        boolean forceTextColors = cfg.themeMode != ColorOs17Prefs.THEME_AUTO;
        boolean canaryStale = false;
        if (forceTextColors) {
            TextView canary = state.tintCanary != null ? state.tintCanary.get() : null;
            if (canary != null && canary.isAttachedToWindow()
                    && canary.getCurrentTextColor() != palette.primaryText) {
                canaryStale = true;
            }
            if (!canaryStale) {
                ImageView iconCanary = state.iconTintCanary != null ? state.iconTintCanary.get() : null;
                if (iconCanary != null && iconCanary.isAttachedToWindow()
                        && !(iconCanary.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable)
                        && iconCanary.getColorFilter() == null) {
                    canaryStale = true;
                }
            }
        }
        if (!canaryStale) {
            // Gboard adds the Emoji Kitchen row above the list later, without a layout pass of the window.
            View emojiList = state.emojiList != null ? state.emojiList.get() : null;
            View kitchen = cachedRoot != null && emojiList != null && emojiList.isAttachedToWindow()
                    ? cachedRoot.findViewWithTag(KITCHEN_BUTTON_TAG) : null;
            canaryStale = kitchen != null && kitchen.isAttachedToWindow()
                    && kitchen.getVisibility() == View.VISIBLE
                    && kitchen.getWidth() > 0 && kitchen.getHeight() > 0
                    && !(kitchen.getBackground() instanceof CouiGlassKeyDrawable);
        }
        if (!canaryStale && cfg.oppoIconsEnabled) {
            ImageView micCanary = state.micIconCanary != null ? state.micIconCanary.get() : null;
            if (micCanary != null && micCanary.isAttachedToWindow()
                    && !(micCanary.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable)) {
                canaryStale = true;
            }
            if (!canaryStale) {
                ImageView entryCanary = state.entryIconCanary != null ? state.entryIconCanary.get() : null;
                if (entryCanary != null && entryCanary.isAttachedToWindow()
                        && !(entryCanary.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable)) {
                    canaryStale = true;
                }
            }
            if (!canaryStale) {
                ImageView shiftCanary = state.shiftIconCanary != null ? state.shiftIconCanary.get() : null;
                if (shiftCanary != null && shiftCanary.isAttachedToWindow()
                        && !(shiftCanary.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable)) {
                    canaryStale = true;
                }
            }
            if (!canaryStale) {
                ImageView actionCanary = state.actionIconCanary != null ? state.actionIconCanary.get() : null;
                if (actionCanary != null && actionCanary.isAttachedToWindow()
                        && !(actionCanary.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable)) {
                    canaryStale = true;
                }
            }
            if (!canaryStale) {
                TextView caseCanary = state.letterCaseCanary != null ? state.letterCaseCanary.get() : null;
                if (caseCanary != null && caseCanary.isAttachedToWindow()) {
                    boolean nowUpper = isTextViewUppercase(caseCanary);
                    if (nowUpper != state.appliedLettersUppercase) {
                        canaryStale = true;
                    }
                }
            }
        }

        if (!canaryStale && state.mainHeaderArea != null) {
            // Gboard adds and removes the light bar without a layout pass.
            View host = state.lightBarHost != null ? state.lightBarHost.get() : null;
            View header = state.mainHeaderArea != null ? state.mainHeaderArea.get() : null;
            View confirm = state.ramblerConfirmSlot != null ? state.ramblerConfirmSlot.get() : null;
            if (host != RamblerCompat.findLightBarHost(header)
                    || state.ramblerActive != (host != null || RamblerCompat.isSessionVisible(header))) {
                canaryStale = true;
            } else if (host != null && confirm != null && cfg.ramblerMode != ColorOs17Prefs.BAR_WALLPAPER
                    && confirmTintLost(confirm, state.voiceStyles)) {
                canaryStale = true;
            }
        }

        if (!state.structureDirty
                && !canaryStale
                && cachedRoot != null
                && cachedRoot.isAttachedToWindow()
                && cachedRoot.getVisibility() == View.VISIBLE
                && state.blurController.holds(cachedRoot)
                && state.appliedConfigVersion == cfg.version
                && state.appliedDark == palette.dark
                && state.appliedAccent == palette.enterAccent
                && state.appliedEnterMode == cfg.enterAccentMode
                && state.appliedSidePaddingDp == cfg.sidePaddingDp
                && state.appliedFontScalePct == cfg.keyFontScalePct
                && state.appliedRootW == cachedRoot.getWidth()
                && state.appliedRootH == cachedRoot.getHeight()) {
            return;
        }

        View root = findKeyboardRoot(inputView);
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) {
            return;
        }
        boolean isDocked = DOCKED_ROOT_TAG.equals(root.getTag());
        float density = context.getResources().getDisplayMetrics().density;

        if (state.appliedDark != palette.dark || state.appliedConfigVersion != cfg.version) {
            CouiContourShaderEngine.clearCache();
        }

        // 1. Apply backdrop blur, rounded top panel outline, seamless nav bar & top contour rim
        state.blurController.apply(inputView, root, isDocked, cfg, palette, density);

        // 2. Discover & style inner surfaces, keycaps, toolbar pills, Enter button, Toolbox menu, icons & font
        if (state.structureDirty || canaryStale || cachedRoot != root) {
            discoverTargets(inputView, root, state);
            state.structureDirty = false;
        }
        applyTargets(root, state, cfg, palette, density);
        if (palette.liquid) {
            state.blurController.setCalm(
                    calmGround(root, state), palette.dark, cfg.version, state.ramblerActive, cfg, density);
        }

        state.keyboardRoot = new WeakReference<>(root);
        state.appliedConfigVersion = cfg.version;
        state.appliedDark = palette.dark;
        state.appliedAccent = palette.enterAccent;
        state.appliedEnterMode = cfg.enterAccentMode;
        state.appliedSidePaddingDp = cfg.sidePaddingDp;
        state.appliedFontScalePct = cfg.keyFontScalePct;
        state.appliedRootW = root.getWidth();
        state.appliedRootH = root.getHeight();
        state.wasApplied = true;
    }

    /** The part of the picture without keys on it: the toolbar, or all of an emoji or clipboard page. */
    private static float calmGround(View root, SessionState state) {
        if (state.denseOverlayVisible) return GlassGroundDrawable.WHOLE;
        int keys = 0;
        for (int i = 0, n = state.targets.size(); i < n; i++) {
            if ((state.targets.get(i).kind & (KIND_LETTER_KEY | KIND_MODIFIER_KEY)) != 0) keys++;
        }
        if (keys < 8) return GlassGroundDrawable.WHOLE;
        View header = state.mainHeaderArea != null ? state.mainHeaderArea.get() : null;
        if (header == null) return 0;
        float bottom = header.getHeight();
        for (View at = header; at != root; ) {
            bottom += at.getTop();
            if (!(at.getParent() instanceof View next)) return 0;
            at = next;
        }
        return bottom + 8 * root.getResources().getDisplayMetrics().density;
    }

    private static void discoverTargets(View inputView, View root, SessionState state) {
        state.targets.clear();
        state.wrapperClearTargets.clear();
        state.bodyAreas.clear();
        state.accessPointsBar = null;
        state.mainHeaderArea = null;
        state.denseOverlayVisible = false;
        collectTargets(root, root, state);
        if (inputView != null && inputView != root) {
            collectOverlayPanels(inputView, root, state);
        }
    }

    /**
     * Scans visible siblings of .keyboard-base-area inside InputView (such as AccessPointsPanelV2
     * and one-handed side controls) so overlay panels match the frosted glass theme.
     */
    private static void collectOverlayPanels(View view, View skipSubtree, SessionState state) {
        if (view == null || view == skipSubtree || view.getVisibility() != View.VISIBLE) return;
        Object rawTag = view.getTag();
        if (rawTag instanceof String tag && hasToken(tag, ".side-frame-button")) {
            state.targets.add(new TaggedTarget(view, tag, KIND_CIRCLE_PILL));
            return;
        }
        String clsName = view.getClass().getName();
        if (clsName.endsWith(".AccessPointsPanelV2")
                || clsName.endsWith(".AccessPointsPanelViewPager")
                || clsName.endsWith(".AccessPointsPanelViewPage")
                || clsName.endsWith(".AccessPointsPanelEditPage")) {
            state.denseOverlayVisible = true;
            state.targets.add(new TaggedTarget(view, ".access-points-panel", KIND_SURFACE));
            if (view instanceof ViewGroup panelVg) {
                collectAccessPointsPanelTargets(panelVg, state);
            }
            return;
        }
        if (view instanceof ViewGroup vg) {
            for (int i = 0, c = vg.getChildCount(); i < c; i++) {
                collectOverlayPanels(vg.getChildAt(i), skipSubtree, state);
            }
        }
    }

    private static void collectTargets(View view, View keyboardRoot, SessionState state) {
        if (view == null || view.getVisibility() != View.VISIBLE) return;

        // Detect Gboard's unobfuscated AccessPointsBar for right-aligned ColorOS 17 toolbar layout
        String clsName = view.getClass().getName();
        if (view instanceof ViewGroup vg && clsName.endsWith(".AccessPointsBar")) {
            state.accessPointsBar = new WeakReference<>(vg);
        }

        // Detect Gboard's Toolbox Overflow Menu (AccessPointsPanelV2: Settings, Sticker, GIF, Theme,
        // One-handed, Text editing, Edit button) so the entire menu matches our ColorOS 17 glass theme!
        if (clsName.endsWith(".AccessPointsPanelV2")
                || clsName.endsWith(".AccessPointsPanelViewPager")
                || clsName.endsWith(".AccessPointsPanelViewPage")
                || clsName.endsWith(".AccessPointsPanelEditPage")) {
            state.denseOverlayVisible = true;
            state.targets.add(new TaggedTarget(view, ".access-points-panel", KIND_SURFACE));
            if (view instanceof ViewGroup panelVg) {
                collectAccessPointsPanelTargets(panelVg, state);
            }
            return;
        }

        if (clsName.endsWith(".EmojiPickerBodyRecyclerView")) {
            state.emojiList = new WeakReference<>(view);
            // The list ends in the middle of a row. Fade it there instead of slicing faces in half.
            if (state.palette != null && state.palette.liquid) {
                view.setForeground(null);
            } else if (state.palette != null) {
                int fill = state.palette.panelFill;
                android.graphics.drawable.GradientDrawable fade = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[]{fill, fill & 0x00FFFFFF});
                int height = Math.round(26f * view.getResources().getDisplayMetrics().density);
                view.setForeground(new android.graphics.drawable.InsetDrawable(
                        fade, 0, Math.max(0, view.getHeight() - height), 0, 0));
            }
        }

        int startIndex = state.targets.size();
        if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                collectTargets(group.getChildAt(i), keyboardRoot, state);
            }
        }
        Object rawTag = view.getTag();
        if (rawTag instanceof String tag) {
            if (tag.equals(".keyboard-header-area") && view.getHeight() > 0 && view.getHeight() < 128 * view.getResources().getDisplayMetrics().density) {
                state.mainHeaderArea = new WeakReference<>(view);
            }
            if (tag.equals(".keyboard-body-area") || tag.startsWith(".keyboard-body-area.")) {
                state.bodyAreas.add(new WeakReference<>(view));
            }
            int kind = classifyTag(tag, view == keyboardRoot);
            if (kind == KIND_LETTER_KEY && hasToken(tag, ".for-bottom-key") && isBottomFunctionKey(view)) {
                kind = KIND_MODIFIER_KEY;
            }
            if (kind != 0) {
                if (kind == KIND_HIDE_DECOR) {
                    state.targets.add(new TaggedTarget(view, tag, kind));
                    return;
                }
                boolean isKeyContainer = (kind & (KIND_LETTER_KEY | KIND_MODIFIER_KEY | KIND_SPACE_KEY
                        | KIND_ACTION_KEY | KIND_CIRCLE_PILL | KIND_CHIP
                        | KIND_SELECTABLE_CIRCLE | KIND_EXPRESSION_TAB)) != 0;
                if (isKeyContainer && hasKeyDescendant(state.targets, startIndex)) {
                    if (view.getBackground() != null) {
                        state.wrapperClearTargets.add(new WeakReference<>(view));
                    }
                    return;
                }
                if (kind == KIND_ACTION_KEY && view instanceof ImageView
                        && (view.getWidth() < 32 || view.getHeight() < 32)) {
                    return;
                }
                boolean isNonActionKey = (kind & (KIND_LETTER_KEY | KIND_MODIFIER_KEY | KIND_SPACE_KEY
                        | KIND_CIRCLE_PILL | KIND_CHIP
                        | KIND_SELECTABLE_CIRCLE | KIND_EXPRESSION_TAB)) != 0;
                if (isNonActionKey && isSoftKeyWrapper(view) && view.getBackground() == null) {
                    return;
                }
                state.targets.add(new TaggedTarget(view, tag, kind));
            }
        }
    }

    private static void collectAccessPointsPanelTargets(ViewGroup group, SessionState state) {
        for (int i = 0, c = group.getChildCount(); i < c; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            String cls = child.getClass().getName();
            if (cls.endsWith(".SoftKeyView") || cls.endsWith(".AccessPointsBarItemSoftKeyView")) {
                if (child.getWidth() > 0 && child.getHeight() > 0) {
                    state.targets.add(new TaggedTarget(child, ".access-points-panel-pill", KIND_MENU_PILL));
                }
                continue;
            }
            if (child.getBackground() != null) {
                state.targets.add(new TaggedTarget(child, ".access-points-panel-bg", KIND_SURFACE));
            }
            if (child instanceof ViewGroup sub) {
                collectAccessPointsPanelTargets(sub, state);
            }
        }
    }

    private static void clearAllBackgroundAndForegroundForChildren(View root, SessionState state) {
        if (!(root instanceof ViewGroup vg)) return;
        for (int i = 0, c = vg.getChildCount(); i < c; i++) {
            View child = vg.getChildAt(i);
            clearAllBackgroundAndForeground(child, state);
            if (child instanceof ViewGroup sub) {
                clearAllBackgroundAndForegroundForChildren(sub, state);
            }
        }
    }

    private static boolean isSoftKeyWrapper(View view) {
        String name = view.getClass().getName();
        return name.endsWith(".SoftKeyView") || name.endsWith(".EnterSoftKeyView")
                || name.endsWith(".ShadowedSoftKeyView") || name.endsWith(".SplittableSoftKeyView")
                || name.endsWith(".AccessPointsBarItemSoftKeyView");
    }

    private static boolean hasKeyDescendant(List<TaggedTarget> list, int fromIndex) {
        int mask = KIND_LETTER_KEY | KIND_MODIFIER_KEY | KIND_SPACE_KEY
                | KIND_ACTION_KEY | KIND_CIRCLE_PILL | KIND_CHIP
                | KIND_SELECTABLE_CIRCLE | KIND_EXPRESSION_TAB;
        for (int i = fromIndex, n = list.size(); i < n; i++) {
            if ((list.get(i).kind & mask) != 0) return true;
        }
        return false;
    }

    private static int classifyTag(String tag, boolean isRoot) {
        if (tag == null || tag.isEmpty()) return 0;
        if (hasToken(tag, ".for-candidate-key")) return 0;

        // Hide stock horizontal header/body dividers & opaque mic-protection discs.
        if (tag.contains(".divider.horizontal")
                || tag.equals(".background-icon.for-mic-protection")
                || tag.startsWith(".background-icon.for-mic-protection.")
                || tag.equals(".background.text-editing-separator")
                || tag.startsWith(".background.text-editing-separator.")) {
            return KIND_HIDE_DECOR;
        }

        // The voice UI owns its ring opacity and animation timing.
        if (tag.contains(".for-voice-ring-animation")
                || tag.contains(".for-voice-animation")
                || tag.equals(".voice-active-mic-circle")
                || tag.startsWith(".voice-active-mic-circle.")) {
            return 0;
        }

        // Action / Enter key background or keytop
        if (hasToken(tag, ".for-action-key") || hasToken(tag, ".for-action-key-holder")) {
            if (tag.contains(".icon.") || tag.startsWith(".icon")) {
                return KIND_ACTION_FG;
            }
            return KIND_ACTION_KEY;
        }

        // Inner surfaces (header/body/candidates/expression footer) stay transparent over backdrop blur.
        if (!isRoot && isInnerSurfaceTag(tag)) {
            return KIND_SURFACE;
        }

        // Top toolbar circular buttons, back buttons, mic pills, and one-handed side controls.
        if (tag.equals(".keyboard-device-intelligence-action-icon")
                || tag.equals(".access-point-menu-icon")
                || tag.startsWith(".access-point-menu-icon.")
                || tag.equals(".access-point-entry-menu-icon")
                || tag.startsWith(".access-point-entry-menu-icon.")
                || tag.equals(".access-point-bar-item-ripple-background")
                || tag.startsWith(".access-point-bar-item-ripple-background.")
                || tag.equals(".icon.for-access-point-icon")
                || tag.startsWith(".icon.for-access-point-icon.")
                || hasToken(tag, ".access-point-item-background")
                || tag.equals(".background-icon.for-mic")
                || tag.startsWith(".background-icon.for-mic.")
                || tag.equals(".background-icon.for-sticky-mic")
                || tag.startsWith(".background-icon.for-sticky-mic.")
                || tag.equals(".nav_back_key")
                || tag.startsWith(".nav_back_key.")
                || tag.equals(".writing-tools-back-button")
                || tag.startsWith(".writing-tools-back-button.")
                || tag.equals(KITCHEN_BUTTON_TAG)
                || hasToken(tag, ".side-frame-button")) {
            return KIND_CIRCLE_PILL;
        }

        // Emoji / expression header category circles (rendered only when selected).
        if (tag.equals(".icon.for-category-key")
                || tag.startsWith(".icon.for-category-key.")
                || tag.equals(".expression-category-item-tablet")
                || tag.startsWith(".expression-category-item-tablet.")
                || tag.equals(".expression-category-item-cn")
                || tag.startsWith(".expression-category-item-cn.")) {
            return KIND_SELECTABLE_CIRCLE;
        }

        // Expression bottom footer tabs (Emoji, GIF, Sticker, Emoticon, Star) & Backspace button
        if (tag.equals(".scrollable-expression-tab")
                || tag.startsWith(".scrollable-expression-tab.")
                || tag.equals(".expression-navigation-del-button")
                || tag.startsWith(".expression-navigation-del-button.")) {
            return KIND_EXPRESSION_TAB;
        }

        // Spacebar
        if (tag.equals(".space_bar") || tag.startsWith(".space_bar.")
                || hasToken(tag, ".for-space-bar")) {
            return KIND_SPACE_KEY;
        }

        // Modifier keys (Shift, Backspace, ?123, Symbols, Globe, Comma, Period)
        if (tag.startsWith(".keytop") && (hasToken(tag, ".dark")
                || hasToken(tag, ".for-modifier-key")
                || hasToken(tag, ".for-capslock-key")
                || hasToken(tag, ".for-capslock-key-holder"))) {
            return KIND_MODIFIER_KEY;
        }

        // Standard alphanumeric keycaps
        if (tag.equals(".keytop") || tag.startsWith(".keytop.")) {
            if (hasToken(tag, ".transparent") || hasToken(tag, ".for-action-key-holder")) {
                return 0;
            }
            return KIND_LETTER_KEY;
        }

        // Suggestion chips, Undo pill, Translate language pills, clipboard cards & Text Editing tiles
        if (hasToken(tag, ".bg-chip-item-suggestion")
                || hasToken(tag, ".bg-chip-item-suggestion-widget")
                || hasToken(tag, ".keyboard-clipboard-item")
                || tag.equals(".expression-search-box")
                || tag.startsWith(".expression-search-box.")
                || tag.startsWith(".translate.language.bg")
                || tag.startsWith(".translate.language.panel.bg")
                || tag.equals(".keyboard-textediting-btn-bg")
                || tag.startsWith(".keyboard-textediting-btn-bg.")
                || tag.equals(".keyboard-textediting-function-btn-bg")
                || tag.startsWith(".keyboard-textediting-function-btn-bg.")
                || tag.equals(".background.text-editing-selected-key")
                || tag.startsWith(".background.text-editing-selected-key.")) {
            return KIND_CHIP;
        }

        return 0;
    }

    private static boolean isInnerSurfaceTag(String tag) {
        return tag.contains(".keyboard-header-area")
                || tag.contains(".keyboard-body-area")
                || tag.startsWith(".candidates-area")
                || tag.equals(".navbar.for-expression-footer")
                || tag.startsWith(".navbar.for-expression-footer.")
                || tag.equals(".bg.expression-keyboard-background");
    }

    private static boolean hasToken(String tag, String token) {
        return tag.equals(token) || tag.endsWith(token) || tag.contains(token + ".");
    }

    private static void applyTargets(
            View root,
            SessionState state,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            float density) {
        float keyRadiusPx = cfg.keyCornerDp * density;
        boolean keyContour = cfg.contourEnabled && cfg.keyContourEnabled;
        float keyLine = keyContour ? palette.keyContourLineAlpha : 0f;
        float keyGlow = keyContour ? palette.keyInnerGlowAlpha : 0f;
        float circleLine = keyContour ? palette.circleContourLineAlpha : 0f;
        float circleGlow = keyContour ? palette.circleInnerGlowAlpha : 0f;
        float actionLine = keyContour ? palette.actionContourLineAlpha : 0f;

        boolean forceTextColors = cfg.themeMode != ColorOs17Prefs.THEME_AUTO;
        if (!forceTextColors && state.appliedConfigVersion != cfg.version) {
            restoreTintedViews(state);
        }
        if (!cfg.oppoIconsEnabled) {
            for (Map.Entry<TextView, Float> e : state.originalTextSizes.entrySet()) {
            try {
                e.getKey().setTextSize(TypedValue.COMPLEX_UNIT_PX, e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.originalTextSizes.clear();

        for (Map.Entry<TextView, ShadowSpec> e : state.originalShadows.entrySet()) {
            try {
                ShadowSpec s = e.getValue();
                e.getKey().setShadowLayer(s.radius, s.dx, s.dy, s.color);
            } catch (Throwable ignored) {
            }
        }
        state.originalShadows.clear();

        for (Map.Entry<TextView, ColorStateList> e : state.originalHintColors.entrySet()) {
            try {
                if (e.getValue() != null) e.getKey().setHintTextColor(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.originalHintColors.clear();

        restoreCustomIcons(state);
        }
        if (!cfg.oppoFontEnabled) {
            restoreTypefaces(state);
        }
        state.tintCanary = null;
        state.iconTintCanary = null;
        state.micIconCanary = null;
        state.entryIconCanary = null;
        state.shiftIconCanary = null;
        state.actionIconCanary = null;
        state.letterCaseCanary = null;

        boolean lettersUppercase = detectLettersUppercase(state);
        state.appliedLettersUppercase = lettersUppercase;

        // 1. Apply authentic ColorOS 17 breathing room at top & user-configurable side padding (width)
        View headerArea = state.mainHeaderArea != null ? state.mainHeaderArea.get() : null;
        if (headerArea != null && headerArea.isAttachedToWindow()) {
            updateRamblerState(headerArea, state);
            applyRootTopBreathingRoom(root, density, state);
            applyHeaderPadding(root, headerArea, cfg.sidePaddingDp, density, state);
            growHeaderForLightBar(root, headerArea, density, state);
        } else {
            clearRamblerState(state);
            applyRootTopBreathingRoom(root, density, state);
        }
        View ramblerConfirmSlot = state.ramblerConfirmSlot != null ? state.ramblerConfirmSlot.get() : null;
        if (ramblerConfirmSlot != null) {
            releaseToGboard(ramblerConfirmSlot, palette.primaryText, state);
            View host = state.lightBarHost == null ? null : state.lightBarHost.get();
            if (host != null && cfg.ramblerMode != ColorOs17Prefs.BAR_WALLPAPER) {
                int accent = ramblerAccent(host.getContext(), cfg);
                int foreground = cfg.ramblerMode == ColorOs17Prefs.BAR_BLUE
                        ? Color.WHITE : HctColorUtil.contrastForeground(accent);
                tintConfirm(ramblerConfirmSlot, accent, foreground, state);
            }
        }
        applyBodySidePadding(state, cfg.sidePaddingDp, density);

        // 2. Right-align pinned draggable tools inside AccessPointsBar next to Mic (with toolbox left)
        ViewGroup bar = state.accessPointsBar != null ? state.accessPointsBar.get() : null;
        if (bar != null && bar.isAttachedToWindow()) {
            configureAccessPointsBarAlignment(bar, cfg.rightAlignToolbar, density, state);
        }

        // 3. Clear duplicate stock backgrounds on outer SoftKeyView wrappers whose inner child is styled
        for (int i = 0, n = state.wrapperClearTargets.size(); i < n; i++) {
            View wrapper = state.wrapperClearTargets.get(i).get();
            if (wrapper == null || !wrapper.isAttachedToWindow()
                    || RamblerCompat.isInside(wrapper, ramblerConfirmSlot)) continue;
            clearRedundantBackground(wrapper, state);
        }

        Typeface keyTypeface = cfg.oppoFontEnabled ? CouiTypefaceLoader.getKeyTypeface() : null;
        int iconColor = palette.primaryText;
        Map<View, Boolean> claimedPillHosts = new IdentityHashMap<>();

        // 4. Style all targets
        for (int i = 0, n = state.targets.size(); i < n; i++) {
            TaggedTarget t = state.targets.get(i);
            View v = t.view.get();
            if (v == null || !v.isAttachedToWindow()
                    || RamblerCompat.isInside(v, ramblerConfirmSlot)) continue;

            switch (t.kind) {
                case KIND_HIDE_DECOR:
                    if (v.getAlpha() > 0.005f) {
                        if (!state.originalAlphas.containsKey(v)) {
                            state.originalAlphas.put(v, v.getAlpha());
                        }
                        v.setAlpha(0f);
                    }
                    break;

                case KIND_SURFACE:
                    if (!state.blurController.isCoexistingWithExternalBlur()) {
                        makeInnerSurfaceTransparent(v, state);
                    }
                    if (t.tag.contains(".keyboard-header-area")) {
                        styleHeaderDescendants(v, forceTextColors, cfg.oppoIconsEnabled,
                                cfg.writingToolsIconEnabled, lettersUppercase,
                                keyTypeface, iconColor, palette.secondaryText, density, state);
                    }
                    break;

                case KIND_LETTER_KEY:
                    applyGlassKey(v, CouiGlassKeyDrawable.ROLE_LETTER,
                            palette.letterKeyFill, palette.modifierActivatedFill,
                            keyRadiusPx, keyLine, keyGlow, palette, density, state);
                    styleKeyContent(v, false, true, lettersUppercase, cfg, keyTypeface,
                            palette.primaryText, palette.secondaryText, density, state);
                    break;

                case KIND_MODIFIER_KEY:
                    applyGlassKey(v, CouiGlassKeyDrawable.ROLE_MODIFIER,
                            palette.modifierKeyFill, palette.modifierActivatedFill,
                            keyRadiusPx, keyLine, keyGlow, palette, density, state);
                    styleKeyContent(v, false, true, lettersUppercase, cfg, keyTypeface,
                            palette.primaryText, palette.secondaryText, density, state);
                    break;

                case KIND_SPACE_KEY:
                    applyGlassKey(v, CouiGlassKeyDrawable.ROLE_SPACE,
                            palette.spaceKeyFill, palette.modifierActivatedFill,
                            keyRadiusPx, keyLine, keyGlow, palette, density, state);
                    styleKeyContent(v, true, forceTextColors, lettersUppercase, cfg, keyTypeface,
                            palette.secondaryText, palette.secondaryText, density, state);
                    break;

                case KIND_CIRCLE_PILL: {
                    View pillTarget = resolveCirclePillTarget(v, t.tag, density);
                    if (isAlreadyClaimedPillChain(pillTarget, claimedPillHosts)) {
                        if (v != pillTarget) {
                            clearAllBackgroundAndForeground(v, state);
                        }
                        break;
                    }
                    claimedPillHosts.put(pillTarget, Boolean.TRUE);
                    clearToolbarNestedDrawables(pillTarget, t.tag, state);
                    // Clear only a known static disc; Gboard owns all animated/unknown voice drawables.
                    if (pillTarget instanceof ImageView stickyImg
                            && t.tag.startsWith(".background-icon.for-sticky-mic")) {
                        Drawable source = stickyImg.getDrawable();
                        if (source instanceof ColorDrawable) {
                            state.clearedVoiceDiscs.put(stickyImg, source);
                            stickyImg.setImageDrawable(null);
                        } else if (source != null) {
                            state.clearedVoiceDiscs.remove(stickyImg);
                        }
                    }
                    applyGlassKey(pillTarget, CouiGlassKeyDrawable.ROLE_CIRCLE_PILL,
                            palette.circlePillFill, palette.modifierActivatedFill,
                            999f, circleLine, circleGlow, palette, density, state);
                    if (forceTextColors) {
                        styleKeyContent(pillTarget, false, true, lettersUppercase, cfg, keyTypeface,
                                palette.primaryText, palette.secondaryText, density, state);
                    } else if (cfg.oppoIconsEnabled || cfg.writingToolsIconEnabled) {
                        applyOppoIconsInScope(pillTarget, iconColor, cfg.oppoIconsEnabled,
                                cfg.writingToolsIconEnabled, lettersUppercase, density, state);
                    }
                    break;
                }

                case KIND_CHIP: {
                    if (t.tag.contains(".bg-chip-item-suggestion") && v.getWidth() <= 56 * density
                            && v.getWidth() > 0 && v.getHeight() >= 30 * density) {
                        applyGlassKey(v, CouiGlassKeyDrawable.ROLE_CIRCLE_PILL,
                                palette.circlePillFill, palette.modifierActivatedFill,
                                999f, circleLine, circleGlow, palette, density, state);
                        break;
                    }
                    boolean isTextEdit = t.tag.startsWith(".keyboard-textediting-")
                            || t.tag.startsWith(".background.text-editing-");
                    boolean isTextEditFn = t.tag.startsWith(".keyboard-textediting-function-btn-bg")
                            || t.tag.startsWith(".background.text-editing-selected-key");
                    float chipRadius = (t.tag.startsWith(".translate.language.")
                            || t.tag.startsWith(".expression-search-box"))
                            ? 999f
                            : (isTextEdit ? keyRadiusPx : Math.max(keyRadiusPx, 16f * density));
                    int chipFill = isTextEdit
                            ? (isTextEditFn ? palette.modifierKeyFill : palette.letterKeyFill)
                            : palette.chipFill;
                    applyGlassKey(v, CouiGlassKeyDrawable.ROLE_CHIP,
                            chipFill, palette.modifierActivatedFill,
                            chipRadius,
                            isTextEdit ? keyLine : keyLine * 0.9f,
                            isTextEdit ? keyGlow : keyGlow * 0.85f,
                            palette, density, state);
                    styleKeyContent(v, false, forceTextColors, lettersUppercase, cfg, keyTypeface,
                            palette.primaryText, palette.secondaryText, density, state);
                    break;
                }

                case KIND_SELECTABLE_CIRCLE: {
                    View pillTarget = resolveCirclePillTarget(v, t.tag, density);
                    if (isAlreadyClaimedPillChain(pillTarget, claimedPillHosts)) {
                        if (v != pillTarget) {
                            clearAllBackgroundAndForeground(v, state);
                        }
                        break;
                    }
                    claimedPillHosts.put(pillTarget, Boolean.TRUE);
                    clearToolbarNestedDrawables(pillTarget, t.tag, state);
                    applyGlassKey(pillTarget, CouiGlassKeyDrawable.ROLE_CIRCLE_PILL,
                            Color.TRANSPARENT, palette.selectedFill,
                            999f, circleLine, circleGlow, palette, density, state);
                    boolean active = pillTarget.isSelected() || pillTarget.isActivated()
                            || v.isSelected() || v.isActivated()
                            || (pillTarget.getParent() instanceof View p && (p.isSelected() || p.isActivated()));
                    if (pillTarget.getBackground() instanceof CouiGlassKeyDrawable glass) {
                        glass.setState(pillTarget.getDrawableState());
                        if (active) {
                            glass.setForceActivated(true);
                        }
                    }
                    tintSelectableTabContent(pillTarget, palette.selectedText, palette.tabText, state);
                    break;
                }

                case KIND_EXPRESSION_TAB: {
                    clearRedundantForeground(v, state);
                    float tabRadius = Math.max(keyRadiusPx, 14f * density);
                    applyGlassKey(v, CouiGlassKeyDrawable.ROLE_CHIP,
                            // ABC and Delete are actions and keep a key shape. The tabs between them don't.
                            t.tag.startsWith(".scrollable-expression-tab") ? Color.TRANSPARENT : palette.modifierKeyFill,
                            palette.selectedFill,
                            tabRadius, keyLine * 0.95f, keyGlow * 0.90f, palette, density, state);
                    tintSelectableTabContent(v, palette.selectedText, palette.tabText, state);
                    if (cfg.oppoIconsEnabled) {
                        applyOppoIconsInScope(v, iconColor, true, false, lettersUppercase, density, state);
                    }
                    break;
                }

                case KIND_MENU_PILL:
                    clearAllBackgroundAndForegroundForChildren(v, state);
                    applyGlassKey(v, CouiGlassKeyDrawable.ROLE_CHIP,
                            palette.chipFill, palette.modifierActivatedFill,
                            999f, keyLine * 0.95f, keyGlow * 0.90f, palette, density, state);
                    styleKeyContent(v, false, forceTextColors, lettersUppercase, cfg, keyTypeface,
                            palette.primaryText, palette.secondaryText, density, state);
                    break;

                case KIND_ACTION_KEY:
                    applyActionKey(v, keyRadiusPx, keyLine, keyGlow, actionLine, cfg, palette,
                            keyTypeface, density, state);
                    break;

                case KIND_ACTION_FG:
                    tintActionForeground(v, palette.enterForeground, cfg.oppoIconsEnabled,
                            keyTypeface, density, state);
                    break;
            }
        }
        liftPunctuation(state);
    }

    private static void applyRootTopBreathingRoom(View root, float density, SessionState state) {
        if (!state.originalPaddings.containsKey(root)) {
            state.originalPaddings.put(root, new Rect(
                    root.getPaddingLeft(), root.getPaddingTop(),
                    root.getPaddingRight(), root.getPaddingBottom()));
        }
        Rect orig = state.originalPaddings.get(root);
        if (orig == null) return;
        // Let the light bar paint the space above its controls during dictation.
        int padTop = state.ramblerActive ? orig.top : HeaderSpacing.root(orig.top, density);
        if (root.getPaddingTop() != padTop) {
            root.setPadding(orig.left, padTop, orig.right, orig.bottom);
            state.awaitingLayout = true;
        }
    }

    private static void tintConfirm(View view, int fill, int ink, SessionState state) {
        String tag = view.getTag() instanceof String value ? value : "";
        // The disc is an ImageView, a plain container or a self-painted pulse, depending on the voice layout.
        if (tag.startsWith(".voice-active-mic-circle")) {
            state.voiceStyles.pulse(view, fill);
        } else if (tag.startsWith(".background-icon")) {
            if (view instanceof ImageView image) state.voiceStyles.tint(image, fill);
            else if (view.getBackground() != null) state.voiceStyles.disc(view, fill);
        } else if (view instanceof ImageView image && tag.startsWith(".icon.for-header-icon.for-mic")) {
            state.voiceStyles.tint(image, ink);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) tintConfirm(group.getChildAt(i), fill, ink, state);
        }
    }

    /** Gboard inflates the disc after the bar appears and themes it again, both without a layout pass. */
    private static boolean confirmTintLost(View view, VoiceStyles styles) {
        String tag = view.getTag() instanceof String value ? value : "";
        if (tag.startsWith(".voice-active-mic-circle")) {
            if (!styles.pulseSeen.containsKey(view)) return true;
        } else if (tag.startsWith(".background-icon")) {
            if (view instanceof ImageView image) {
                if (image.getImageTintList() != styles.installed.get(image)) return true;
            } else if (view.getBackground() != null
                    && VoiceStyles.discTarget(view).getColorFilter() != styles.installedDiscs.get(view)) return true;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (confirmTintLost(group.getChildAt(i), styles)) return true;
            }
        }
        return false;
    }

    private static final class VoiceStyles {
        final Map<ImageView, ColorStateList> original = new IdentityHashMap<>();
        final Map<ImageView, ColorStateList> installed = new IdentityHashMap<>();
        final Map<View, android.graphics.ColorFilter> discs = new IdentityHashMap<>();
        final Map<View, android.graphics.ColorFilter> installedDiscs = new IdentityHashMap<>();
        final Map<View, int[]> pulses = new IdentityHashMap<>();
        final Map<View, Boolean> pulseSeen = new IdentityHashMap<>();
        final Map<View, android.graphics.Paint> pulsePaints = new IdentityHashMap<>();

        void tint(ImageView image, int color) {
            original.put(image, image.getImageTintList());
            ColorStateList tint = ColorStateList.valueOf(color);
            installed.put(image, tint);
            image.setImageTintList(tint);
        }

        /** Gboard wraps the disc and colors the inner drawable with a filter, which overrides any tint. */
        static Drawable discTarget(View view) {
            Drawable background = view.getBackground();
            return background instanceof DrawableWrapper wrapper && wrapper.getDrawable() != null
                    ? wrapper.getDrawable() : background;
        }

        void disc(View view, int color) {
            Drawable target = discTarget(view);
            if (target == null) return;
            discs.put(view, target.getColorFilter());
            android.graphics.ColorFilter filter =
                    new android.graphics.PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN);
            installedDiscs.put(view, filter);
            target.setColorFilter(filter);
            view.invalidate();
        }

        /** Gboard's pulse keeps its color in a private Paint and only offers a setter. */
        void pulse(View view, int color) {
            pulseSeen.put(view, true);
            for (java.lang.reflect.Field field : view.getClass().getDeclaredFields()) {
                if (field.getType() != android.graphics.Paint.class) continue;
                try {
                    field.setAccessible(true);
                    if (field.get(view) instanceof android.graphics.Paint paint) {
                        pulses.put(view, new int[]{paint.getColor(), color});
                        pulsePaints.put(view, paint);
                        view.setBackgroundColor(color);
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
                return;
            }
        }

        void restore() {
            for (Map.Entry<ImageView, ColorStateList> entry : original.entrySet()) {
                ImageView image = entry.getKey();
                if (image.getImageTintList() == installed.get(image)) image.setImageTintList(entry.getValue());
            }
            original.clear();
            installed.clear();
            for (Map.Entry<View, android.graphics.ColorFilter> entry : discs.entrySet()) {
                View view = entry.getKey();
                Drawable target = discTarget(view);
                if (target != null && target.getColorFilter() == installedDiscs.get(view)) {
                    target.setColorFilter(entry.getValue());
                    view.invalidate();
                }
            }
            discs.clear();
            installedDiscs.clear();
            for (Map.Entry<View, int[]> entry : pulses.entrySet()) {
                View view = entry.getKey();
                if (pulsePaints.get(view).getColor() == entry.getValue()[1]) {
                    view.setBackgroundColor(entry.getValue()[0]);
                }
            }
            pulses.clear();
            pulseSeen.clear();
            pulsePaints.clear();
        }
    }

    private static void updateRamblerState(View header, SessionState state) {
        state.voiceStyles.restore();
        View host = RamblerCompat.findLightBarHost(header);
        boolean session = RamblerCompat.isSessionVisible(header);
        state.ramblerActive = session || host != null;
        state.lightBarHost = host != null ? new WeakReference<>(host) : null;
        View confirm = session ? RamblerCompat.findConfirmSlot(header) : null;
        state.ramblerConfirmSlot = confirm != null ? new WeakReference<>(confirm) : null;
    }

    private static void moveHeaderPaddingToHost(
            View header, View host, Rect headerOriginal,
            int left, int top, int right, int bottom, SessionState state) {
        View padded = state.paddedHost != null ? state.paddedHost.get() : null;
        if (padded != host) {
            restoreHostPadding(state);
            state.paddedHost = new WeakReference<>(host);
            state.paddedHostOriginal = new Rect(host.getPaddingLeft(), host.getPaddingTop(),
                    host.getPaddingRight(), host.getPaddingBottom());
        }
        Rect own = state.paddedHostOriginal;
        boolean moved = setPaddingIfChanged(header, headerOriginal.left, headerOriginal.top,
                headerOriginal.right, headerOriginal.bottom);
        moved |= setPaddingIfChanged(host,
                own.left + left - headerOriginal.left,
                own.top + top - headerOriginal.top,
                own.right + right - headerOriginal.right,
                own.bottom + bottom - headerOriginal.bottom);
        if (moved && header.isLayoutRequested()) state.awaitingLayout = true;
    }

    /**
     * Gboard gives the toolbar row a fixed height, so padding alone squeezes and clips the round
     * buttons. While dictating, the row takes over the space the panel gives up above it.
     */
    private static void growHeaderForLightBar(View root, View header, float density, SessionState state) {
        Rect rootOriginal = state.originalPaddings.get(root);
        int extra = !state.ramblerActive || rootOriginal == null ? 0
                : HeaderSpacing.voiceGrowth(rootOriginal.top, density);
        if (extra <= 0) {
            restoreHeaderHeights(state);
            return;
        }
        // Every fixed-height container around the row has to grow, or the outer one clips it.
        View current = header;
        while (current != null && current != root) {
            ViewGroup.LayoutParams params = current.getLayoutParams();
            if (params != null && params.height > 0) {
                int[] heights = state.grownHeights.get(current);
                if (heights == null || params.height != heights[1]) {
                    heights = new int[]{params.height, params.height + extra};
                    state.grownHeights.put(current, heights);
                    params.height = heights[1];
                    current.setLayoutParams(params);
                    state.awaitingLayout = true;
                }
            }
            current = current.getParent() instanceof View parent ? parent : null;
        }
    }

    private static void restoreHeaderHeights(SessionState state) {
        if (state.grownHeights.isEmpty()) return;
        for (Map.Entry<View, int[]> entry : state.grownHeights.entrySet()) {
            View view = entry.getKey();
            ViewGroup.LayoutParams params = view.getLayoutParams();
            // Leave the row alone if Gboard gave it a new height in the meantime.
            if (params != null && params.height == entry.getValue()[1]) {
                params.height = entry.getValue()[0];
                view.setLayoutParams(params);
                state.awaitingLayout = true;
            }
        }
        state.grownHeights.clear();
    }

    private static void restoreHostPadding(SessionState state) {
        View host = state.paddedHost != null ? state.paddedHost.get() : null;
        Rect own = state.paddedHostOriginal;
        state.paddedHost = null;
        state.paddedHostOriginal = null;
        if (host != null && own != null) {
            setPaddingIfChanged(host, own.left, own.top, own.right, own.bottom);
        }
    }

    private static boolean setPaddingIfChanged(View view, int left, int top, int right, int bottom) {
        if (view.getPaddingLeft() != left || view.getPaddingTop() != top
                || view.getPaddingRight() != right || view.getPaddingBottom() != bottom) {
            view.setPadding(left, top, right, bottom);
            return true;
        }
        return false;
    }

    private static void clearRamblerState(SessionState state) {
        state.voiceStyles.restore();
        restoreHostPadding(state);
        restoreHeaderHeights(state);
        state.ramblerActive = false;
        state.lightBarHost = null;
        state.ramblerConfirmSlot = null;
    }

    /** Puts Gboard's own drawables back on a button that was styled before Rambler took it over. */
    private static void releaseToGboard(View view, int themeTint, SessionState state) {
        Drawable background = view.getBackground();
        if (background instanceof CouiGlassKeyDrawable glass) {
            view.setBackground(glass.getOriginal());
        } else if (background instanceof ColorDrawable cd && cd.getColor() == Color.TRANSPARENT
                && state.replacedBackgrounds.get(view) != null) {
            view.setBackground(state.replacedBackgrounds.get(view));
        }
        state.replacedBackgrounds.remove(view);
        Drawable foreground = state.replacedForegrounds.remove(view);
        if (foreground != null && view.getForeground() == null) {
            view.setForeground(foreground);
        }
        if (view instanceof ImageView img) {
            Drawable icon = state.replacedIconDrawables.remove(img);
            boolean tinted = state.originalImageTints.containsKey(img);
            ColorStateList tint = state.originalImageTints.remove(img);
            if (img.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable) {
                img.setImageDrawable(icon);
            }
            if (tinted) {
                img.clearColorFilter();
                // Gboard reuses the mic's view for the check mark and may have tinted it already.
                ColorStateList current = img.getImageTintList();
                if (current == null || current.getDefaultColor() == themeTint) {
                    img.setImageTintList(tint);
                }
            }
        } else if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                releaseToGboard(group.getChildAt(i), themeTint, state);
            }
        }
    }

    private static void applyHeaderPadding(View root, View header, int sidePaddingDp, float density, SessionState state) {
        if (!state.originalPaddings.containsKey(header)) {
            state.originalPaddings.put(header, new Rect(
                    header.getPaddingLeft(), header.getPaddingTop(),
                    header.getPaddingRight(), header.getPaddingBottom()));
        }
        Rect orig = state.originalPaddings.get(header);
        if (orig == null) return;
        Rect rootPadding = state.originalPaddings.get(root);
        HeaderSpacing spacing = new HeaderSpacing(density, rootPadding == null ? 0 : rootPadding.top,
                orig.top, orig.bottom, state.ramblerActive);
        int padTop = spacing.top;
        int padBot = spacing.bottom;
        int desiredSide = Math.round(Math.max(0, sidePaddingDp) * density);
        // Discs sit slightly inside their slots. Pull the ends out so they line up with the key edges.
        int padH = Math.max(0, Math.max(orig.left, desiredSide) - Math.round(0.4f * density));
        int padR = Math.max(0, Math.max(orig.right, desiredSide) - Math.round(0.75f * density));
        View host = state.lightBarHost != null ? state.lightBarHost.get() : null;
        if (host != null && host != header) {
            // Rambler's bar is the host's background. Backgrounds paint under their own padding, so
            // moving the spacing onto the host lets the bar reach the edges without moving buttons.
            moveHeaderPaddingToHost(header, host, orig, padH, padTop, padR, padBot, state);
            return;
        }
        restoreHostPadding(state);
        if (header.getPaddingTop() != padTop || header.getPaddingBottom() != padBot
                || header.getPaddingLeft() != padH || header.getPaddingRight() != padR) {
            header.setPadding(padH, padTop, padR, padBot);
            state.awaitingLayout = true;
        }
        if (header instanceof ViewGroup vg) {
            vg.setClipToPadding(false);
            vg.setClipChildren(false);
        }
    }

    /**
     * Applies user-configurable left/right side margins to .keyboard-body-area cleanly
     * without altering vertical key row spacing.
     */
    private static void applyBodySidePadding(SessionState state, int sidePaddingDp, float density) {
        int extraSidePx = Math.round(Math.max(0, sidePaddingDp) * density);
        for (int i = 0, n = state.bodyAreas.size(); i < n; i++) {
            View body = state.bodyAreas.get(i).get();
            if (body == null || !body.isAttachedToWindow()) continue;
            if (!state.originalPaddings.containsKey(body)) {
                state.originalPaddings.put(body, new Rect(
                        body.getPaddingLeft(), body.getPaddingTop(),
                        body.getPaddingRight(), body.getPaddingBottom()));
            }
            Rect orig = state.originalPaddings.get(body);
            if (orig == null) continue;
            int padL = orig.left + extraSidePx;
            int padR = orig.right + extraSidePx;
            if (body.getPaddingLeft() != padL || body.getPaddingRight() != padR || body.getPaddingTop() != orig.top) {
                body.setPadding(padL, orig.top, padR, orig.bottom);
                state.awaitingLayout = true;
            }
        }
    }

    private static void configureAccessPointsBarAlignment(
            ViewGroup bar,
            boolean rightAlign,
            float density,
            SessionState state) {
        bar.setClipChildren(false);
        bar.setClipToPadding(false);

        if (state.observedBar != bar || state.barLayoutListener == null || state.barRightAligned != rightAlign) {
            state.barRightAligned = rightAlign;
            removeBarLayoutListener(state);
            View.OnLayoutChangeListener listener = (v, l, t, r, b, ol, ot, or, ob) -> {
                if (v instanceof ViewGroup vg) {
                    layoutToolbar(vg, rightAlign, density);
                }
            };
            bar.addOnLayoutChangeListener(listener);
            state.observedBar = bar;
            state.barLayoutListener = listener;
        }
        layoutToolbar(bar, rightAlign, density);
    }

    private static void layoutToolbar(ViewGroup bar, boolean rightAlign, float density) {
        int barW = bar.getWidth();
        int barH = bar.getHeight();
        if (barW <= 0 || barH <= 0) return;

        List<View> items = new ArrayList<>(6);
        for (int i = 0, c = bar.getChildCount(); i < c; i++) {
            View child = bar.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getWidth() <= 0) continue;
            // Do not interfere while user is dragging an item or when an expanded text label is shown
            if (Math.abs(child.getTranslationX()) > 1f || Math.abs(child.getTranslationY()) > 1f) {
                return;
            }
            if (hasVisibleExpandLabel(child)) {
                return;
            }
            String cls = child.getClass().getName();
            if (cls.endsWith("SoftKeyView") || child.isClickable()) {
                items.add(child);
            }
        }
        int count = items.size();
        if (count == 0) return;

        // Sort by existing left edge so user's custom drag order is always preserved
        Collections.sort(items, (a, b) -> Integer.compare(a.getLeft(), b.getLeft()));

        int slotW = Math.round(48f * density);
        int availW = barW - bar.getPaddingLeft() - bar.getPaddingRight();
        if (count * slotW > availW) {
            slotW = Math.max(Math.round(48f * density), availW / count);
        }
        if (slotW * count > availW) return;
        int rightEdge = barW - bar.getPaddingRight() - Math.round(3f * density);
        int startX = Math.max(bar.getPaddingLeft(), rightEdge - count * slotW);
        // Spread evenly between the tools button and the mic, whose centers sit half a button outside the bar.
        float edge = 21f * density;
        float pitch = (barW + 2 * edge) / (count + 1);
        boolean spread = !rightAlign && pitch >= slotW;

        for (int i = 0; i < count; i++) {
            View child = items.get(i);
            int targetL = spread ? Math.round((i + 1) * pitch - edge - slotW / 2f) : startX + i * slotW;
            int targetR = targetL + slotW;
            int targetT = child.getTop();
            int targetB = child.getBottom();
            int childH = Math.max(1, targetB - targetT);
            if (child.getLeft() != targetL || child.getRight() != targetR) {
                child.measure(
                        View.MeasureSpec.makeMeasureSpec(slotW, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(childH, View.MeasureSpec.EXACTLY));
                child.layout(targetL, targetT, targetR, targetB);
            }
        }
    }

    private static boolean hasVisibleExpandLabel(View view) {
        Object tag = view.getTag();
        if (tag instanceof String s && s.contains(".label.access-point-item") && view.getVisibility() == View.VISIBLE) {
            if (view instanceof TextView tv && tv.getText() != null && tv.getText().length() > 0) {
                return true;
            }
        }
        if (view instanceof ViewGroup vg) {
            for (int i = 0, c = vg.getChildCount(); i < c; i++) {
                if (hasVisibleExpandLabel(vg.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static void removeBarLayoutListener(SessionState state) {
        if (state.observedBar != null && state.barLayoutListener != null) {
            try {
                state.observedBar.removeOnLayoutChangeListener(state.barLayoutListener);
            } catch (Throwable ignored) {
            }
        }
        state.observedBar = null;
        state.barLayoutListener = null;
    }

    private static boolean isAlreadyClaimedPillChain(View candidate, Map<View, Boolean> claimed) {
        if (claimed.containsKey(candidate)) return true;
        // Check ancestors up to 4 levels
        android.view.ViewParent p = candidate.getParent();
        for (int i = 0; i < 4 && p instanceof View pv; i++) {
            if (claimed.containsKey(pv)) return true;
            p = pv.getParent();
        }
        // Check if any already-claimed pill is a descendant of candidate
        for (View existing : claimed.keySet()) {
            if (isDescendantOf(existing, candidate)) return true;
        }
        return false;
    }

    private static void clearAllBackgroundAndForeground(View v, SessionState state) {
        Drawable bg = v.getBackground();
        if (bg != null && !RamblerCompat.isLiveAnimation(bg)
                && !(bg instanceof ColorDrawable cd && cd.getColor() == Color.TRANSPARENT)) {
            if (bg instanceof CouiGlassKeyDrawable glass) {
                if (!state.replacedBackgrounds.containsKey(v)) {
                    state.replacedBackgrounds.put(v, glass.getOriginal());
                }
            } else if (!state.replacedBackgrounds.containsKey(v)) {
                state.replacedBackgrounds.put(v, bg);
            }
            v.setBackgroundColor(Color.TRANSPARENT);
        }
        clearRedundantForeground(v, state);
    }

    /**
     * Clears nested Gboard ripple/circle backgrounds and foregrounds inside toolbar buttons
     * so only a single circular glass pill is rendered per button.
     */
    private static void clearToolbarNestedDrawables(View pillTarget, String sourceTag, SessionState state) {
        clearRedundantForeground(pillTarget, state);

        // If this is the Mic button (.background-icon.for-mic), clear sibling .item-ripple foreground
        if (sourceTag.startsWith(".background-icon.for-mic") && pillTarget.getParent() instanceof ViewGroup parent) {
            clearAllBackgroundAndForeground(parent, state);
            for (int i = 0, c = parent.getChildCount(); i < c; i++) {
                View sib = parent.getChildAt(i);
                if (sib == pillTarget) continue;
                Object st = sib.getTag();
                if (st instanceof String s && s.contains(".item-ripple")) {
                    clearAllBackgroundAndForeground(sib, state);
                }
            }
        }

        // Clear nested child backgrounds/foregrounds inside the pill slot.
        if (pillTarget instanceof ViewGroup vg) {
            clearChildContainerDrawables(vg, state);
        }

        // Also clear any duplicate background on an immediate non-bar parent wrapper inside AccessPointsBar
        if (pillTarget.getParent() instanceof View parent) {
            String pCls = parent.getClass().getName();
            if (pCls.endsWith(".AccessPointsBarItemSoftKeyView")) {
                clearAllBackgroundAndForeground(parent, state);
            }
        }
    }

    private static void clearChildContainerDrawables(ViewGroup group, SessionState state) {
        for (int i = 0, c = group.getChildCount(); i < c; i++) {
            View child = group.getChildAt(i);
            Object rawTag = child.getTag();
            String tag = rawTag instanceof String s ? s : "";
            if (tag.contains(".for-voice-animation") || tag.contains(".for-voice-ring")) {
                continue;
            }
            clearAllBackgroundAndForeground(child, state);
            if (child instanceof ViewGroup sub) {
                clearChildContainerDrawables(sub, state);
            }
        }
    }

    private static void clearRedundantBackground(View v, SessionState state) {
        Drawable bg = v.getBackground();
        if (bg == null || RamblerCompat.isLiveAnimation(bg)) return;
        if (bg instanceof CouiGlassKeyDrawable || bg instanceof CouiActionKeyDrawable) return;
        if (bg instanceof ColorDrawable cd && cd.getColor() == Color.TRANSPARENT) return;
        if (!state.replacedBackgrounds.containsKey(v)) {
            state.replacedBackgrounds.put(v, bg);
        }
        v.setBackgroundColor(Color.TRANSPARENT);
    }

    private static void clearRedundantForeground(View v, SessionState state) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        Drawable fg = v.getForeground();
        if (fg == null) return;
        if (!state.replacedForegrounds.containsKey(v)) {
            state.replacedForegrounds.put(v, fg);
        }
        v.setForeground(null);
    }

    private static void makeInnerSurfaceTransparent(View v, SessionState state) {
        Drawable bg = v.getBackground();
        if (bg == null || RamblerCompat.isLiveAnimation(bg)) return;
        if (bg instanceof ColorDrawable cd && cd.getColor() == Color.TRANSPARENT) return;
        if (!state.originalSurfaceBackgrounds.containsKey(v)) {
            state.originalSurfaceBackgrounds.put(v, bg);
        }
        v.setBackgroundColor(Color.TRANSPARENT);
    }

    private static void applyGlassKey(
            View view,
            int role,
            int fillArgb,
            int activatedFillArgb,
            float radiusPx,
            float lineAlpha,
            float innerGlowAlpha,
            ColorOs17Palette palette,
            float density,
            SessionState state) {
        Drawable current = view.getBackground();
        if (view.getVisibility() != View.VISIBLE || view.getWidth() <= 0 || view.getHeight() <= 0
                || RamblerCompat.isLiveAnimation(current)) {
            return;
        }
        boolean isPrimaryKey = (role == CouiGlassKeyDrawable.ROLE_LETTER
                || role == CouiGlassKeyDrawable.ROLE_MODIFIER
                || role == CouiGlassKeyDrawable.ROLE_SPACE
                || role == CouiGlassKeyDrawable.ROLE_CIRCLE_PILL);
        if (current == null && !isPrimaryKey) {
            return;
        }

        CouiGlassKeyDrawable glass;
        if (current instanceof CouiGlassKeyDrawable existing) {
            glass = existing;
        } else {
            Rect visualInset = extractVisualInset(current, role, density);
            if (role == CouiGlassKeyDrawable.ROLE_LETTER
                    || role == CouiGlassKeyDrawable.ROLE_MODIFIER
                    || role == CouiGlassKeyDrawable.ROLE_SPACE) {
                // Uniform horizontal key spacing across letters, spacebar, and modifiers.
                normalizeKeyVisualInset(visualInset, view, role, density);
            } else if (role == CouiGlassKeyDrawable.ROLE_CHIP && visualInset.isEmpty()) {
                int p = Math.round(3.5f * density);
                visualInset.set(p, p, p, p);
            }
            Rect pad = new Rect();
            boolean hasPad = current != null && current.getPadding(pad);
            glass = new CouiGlassKeyDrawable(current, role, density, visualInset, pad, hasPad);
            state.replacedBackgrounds.put(view, current);
            view.setBackground(glass);
        }

        // Clear Gboard's Material backgroundTintList so it does not paint an opaque veil over glass.
        clearBackgroundTint(view, state);

        // Remove Gboard's rectangular foreground ripple overlay so spotlight and neighbor glow read cleanly.
        if (role == CouiGlassKeyDrawable.ROLE_LETTER
                || role == CouiGlassKeyDrawable.ROLE_MODIFIER
                || role == CouiGlassKeyDrawable.ROLE_SPACE) {
            clearRedundantForeground(view, state);
        }

        glass.setLiquid(palette.liquid);
        glass.updateStyle(
                fillArgb,
                activatedFillArgb,
                radiusPx,
                lineAlpha,
                innerGlowAlpha,
                palette.dark,
                palette.keyShadowColor,
                palette.configVersion);
    }

    /**
     * Preserves Gboard's native vertical insets (keeping Enter aligned with the bottom row,
     * spacebar full-height, and labels vertically centered) while normalizing horizontal gaps
     * and widening the Shift-to-Z and M-to-Backspace breathing gap.
     */
    private static void normalizeKeyVisualInset(Rect inset, View view, int role, float density) {
        if (role == CouiGlassKeyDrawable.ROLE_SPACE) {
            // Gboard's .space_bar already has ~3dp horizontal margin inside its SoftKeyView slot;
            // adding uniformH on top doubled the gap next to Emoji and Period (~23px vs 14px).
            inset.left = 0;
            inset.right = 0;
            return;
        }
        int uniformH = Math.round(2.65f * density);
        inset.left = uniformH;
        inset.right = uniformH;
        // Preserve Gboard's extracted vertical insets; only supply a safe fallback if empty
        if (inset.top == 0 && inset.bottom == 0 && role != CouiGlassKeyDrawable.ROLE_SPACE) {
            int fallbackV = Math.round(4.8f * density);
            inset.top = fallbackV;
            inset.bottom = fallbackV;
        }

        if (role == CouiGlassKeyDrawable.ROLE_MODIFIER && view != null) {
            Object rawTag = view.getTag();
            String tag = rawTag instanceof String s ? s : "";
            String desc = resolveKeyContentDescription(view);
            int extraGap = Math.round(5.3f * density); // 2x total gap between Shift<->Z & M<->Backspace
            if (tag.contains(".for-capslock-key") || tag.contains(".for-shift-key")
                    || desc.contains("shift") || desc.contains("caps")) {
                inset.right += extraGap;
            } else if (desc.contains("delete") || desc.contains("backspace")) {
                inset.left += extraGap;
            }
        }
    }

    private static void clearBackgroundTint(View view, SessionState state) {
        ColorStateList tint = view.getBackgroundTintList();
        if (tint != null) {
            if (!state.originalBackgroundTints.containsKey(view)) {
                state.originalBackgroundTints.put(view, tint);
            }
            view.setBackgroundTintList(null);
        }
    }

    private static void applyActionKey(
            View view,
            float radiusPx,
            float keyLineAlpha,
            float keyGlowAlpha,
            float actionLineAlpha,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            Typeface keyTypeface,
            float density,
            SessionState state) {
        boolean matchNormalKeys = cfg.enterAccentMode == ColorOs17Prefs.ACCENT_MATCH_KEYS;
        clearRedundantForeground(view, state);
        clearBackgroundTint(view, state);

        if (matchNormalKeys) {
            // Render Enter/Search in normal key glass while preserving its native inset bounds.
            if (view instanceof ImageView img && img.getDrawable() != null) {
                Drawable currentImg = img.getDrawable();
                CouiGlassKeyDrawable glass;
                if (currentImg instanceof CouiGlassKeyDrawable existing) {
                    glass = existing;
                } else {
                    Drawable orig = (currentImg instanceof CouiActionKeyDrawable act)
                            ? act.getOriginal() : currentImg;
                    Rect visualInset = extractVisualInset(orig, CouiGlassKeyDrawable.ROLE_LETTER, density);
                    Rect pad = new Rect();
                    boolean hasPad = orig != null && orig.getPadding(pad);
                    glass = new CouiGlassKeyDrawable(
                            orig, CouiGlassKeyDrawable.ROLE_LETTER, density, visualInset, pad, hasPad);
                    if (!state.replacedImageDrawables.containsKey(img)) {
                        state.replacedImageDrawables.put(img, orig);
                    }
                    img.setImageDrawable(glass);
                    img.setScaleType(ImageView.ScaleType.FIT_XY);
                }
                glass.setLiquid(palette.liquid);
                glass.updateStyle(
                        palette.letterKeyFill,
                        palette.modifierActivatedFill,
                        radiusPx,
                        keyLineAlpha,
                        keyGlowAlpha,
                        palette.dark,
                        palette.keyShadowColor,
                        palette.configVersion);
            } else {
                Drawable currentBg = view.getBackground();
                if (currentBg == null) return;
                CouiGlassKeyDrawable glass;
                if (currentBg instanceof CouiGlassKeyDrawable existing) {
                    glass = existing;
                } else {
                    Drawable orig = (currentBg instanceof CouiActionKeyDrawable act)
                            ? act.getOriginal() : currentBg;
                    Rect visualInset = extractVisualInset(orig, CouiGlassKeyDrawable.ROLE_LETTER, density);
                    Rect pad = new Rect();
                    boolean hasPad = orig != null && orig.getPadding(pad);
                    glass = new CouiGlassKeyDrawable(
                            orig, CouiGlassKeyDrawable.ROLE_LETTER, density, visualInset, pad, hasPad);
                    if (!state.replacedBackgrounds.containsKey(view)) {
                        state.replacedBackgrounds.put(view, orig);
                    }
                    view.setBackground(glass);
                }
                glass.setLiquid(palette.liquid);
                glass.updateStyle(
                        palette.letterKeyFill,
                        palette.modifierActivatedFill,
                        radiusPx,
                        keyLineAlpha,
                        keyGlowAlpha,
                        palette.dark,
                        palette.keyShadowColor,
                        palette.configVersion);
            }
        } else if (view instanceof ImageView img && img.getDrawable() != null) {
            Drawable currentImg = img.getDrawable();
            CouiActionKeyDrawable action;
            if (currentImg instanceof CouiActionKeyDrawable existing) {
                action = existing;
            } else {
                Drawable orig = (currentImg instanceof CouiGlassKeyDrawable gl)
                        ? gl.getOriginal() : currentImg;
                Rect visualInset = extractVisualInset(orig, CouiGlassKeyDrawable.ROLE_LETTER, density);
                Rect pad = new Rect();
                boolean hasPad = orig != null && orig.getPadding(pad);
                action = new CouiActionKeyDrawable(orig, density, visualInset, pad, hasPad);
                if (!state.replacedImageDrawables.containsKey(img)) {
                    state.replacedImageDrawables.put(img, orig);
                }
                img.setImageDrawable(action);
                img.setScaleType(ImageView.ScaleType.FIT_XY);
            }
            action.setLiquid(palette.liquid);
            action.updateStyle(
                    palette.enterAccent,
                    PILL_RADIUS,
                    actionLineAlpha,
                    palette.dark,
                    palette.configVersion);
            if (view.getBackground() != null && !(view.getBackground() instanceof ColorDrawable)) {
                state.replacedBackgrounds.putIfAbsent(view, view.getBackground());
                view.setBackground(null);
            }
        } else {
            Drawable currentBg = view.getBackground();
            if (currentBg == null) return;
            CouiActionKeyDrawable action;
            if (currentBg instanceof CouiActionKeyDrawable existing) {
                action = existing;
            } else {
                Drawable orig = (currentBg instanceof CouiGlassKeyDrawable gl)
                        ? gl.getOriginal() : currentBg;
                Rect visualInset = extractVisualInset(orig, CouiGlassKeyDrawable.ROLE_LETTER, density);
                Rect pad = new Rect();
                boolean hasPad = orig != null && orig.getPadding(pad);
                action = new CouiActionKeyDrawable(orig, density, visualInset, pad, hasPad);
                if (!state.replacedBackgrounds.containsKey(view)) {
                    state.replacedBackgrounds.put(view, orig);
                }
                view.setBackground(action);
            }
            action.setLiquid(palette.liquid);
            action.updateStyle(
                    palette.enterAccent,
                    PILL_RADIUS,
                    actionLineAlpha,
                    palette.dark,
                    palette.configVersion);
        }

        // Also style foreground icon/label inside the Enter SoftKeyView
        if (view instanceof ViewGroup vg) {
            for (int i = 0, c = vg.getChildCount(); i < c; i++) {
                tintActionForeground(vg.getChildAt(i), palette.enterForeground,
                        cfg.oppoIconsEnabled, keyTypeface, density, state);
            }
        }
        if (view.getParent() instanceof ViewGroup parent) {
            for (int i = 0, c = parent.getChildCount(); i < c; i++) {
                View sibling = parent.getChildAt(i);
                if (sibling != view) {
                    tintActionForeground(sibling, palette.enterForeground,
                            cfg.oppoIconsEnabled, keyTypeface, density, state);
                }
            }
        }
    }

    private static void tintActionForeground(
            View view,
            int fgColor,
            boolean oppoIconsEnabled,
            Typeface typeface,
            float density,
            SessionState state) {
        if (view instanceof TextView tv) {
            tv.setTextColor(fgColor);
            applyKeyTypeface(tv, typeface, state);
        } else if (view instanceof ImageView img) {
            Object tag = view.getTag();
            if (tag instanceof String s && s.contains(".background-icon")) return;
            Drawable d = img.getDrawable();
            if (d instanceof CouiActionKeyDrawable || d instanceof CouiGlassKeyDrawable) return;
            if (oppoIconsEnabled && tryApplyActionIcon(img, fgColor, density, state)) {
                return;
            }
            img.setImageTintList(ColorStateList.valueOf(fgColor));
            img.setColorFilter(fgColor, PorterDuff.Mode.SRC_IN);
        } else if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                tintActionForeground(group.getChildAt(i), fgColor, oppoIconsEnabled,
                        typeface, density, state);
            }
        }
    }

    private static boolean tryApplyActionIcon(
            ImageView img,
            int fgColor,
            float density,
            SessionState state) {
        String desc = resolveKeyContentDescription(img);
        int iconType = 0;
        float sizeDp = 24f;
        if (desc.contains("search")) {
            iconType = CouiVectorIcons.ICON_SEARCH;
        } else if (desc.contains("done")) {
            iconType = CouiVectorIcons.ICON_DONE;
        } else if (desc.contains("next") || desc.equals("go")) {
            iconType = CouiVectorIcons.ICON_NEXT;
        } else if (desc.contains("enter") || desc.contains("return")
                || desc.contains("newline") || desc.contains("new line") || desc.contains("line")) {
            iconType = CouiVectorIcons.ICON_RETURN;
        }
        if (iconType == 0) return false;

        state.actionIconCanary = new WeakReference<>(img);
        Drawable cur = img.getDrawable();
        if (cur instanceof CouiVectorIcons.CouiIconDrawable existing && existing.getIconType() == iconType) {
            existing.setIconColor(fgColor);
            img.clearColorFilter();
            img.setImageTintList(null);
            return true;
        }
        if (!state.replacedIconDrawables.containsKey(img)) {
            state.replacedIconDrawables.put(img, cur);
        }
        if (!state.originalImageTints.containsKey(img)) {
            state.originalImageTints.put(img, img.getImageTintList());
        }
        img.clearColorFilter();
        img.setImageTintList(null);
        img.setImageDrawable(CouiVectorIcons.create(iconType, density, fgColor, sizeDp * 1.22f));
        return true;
    }

    private static View resolveCirclePillTarget(View iconOrPill, String tag, float density) {
        // Canonicalize pinned toolbar items onto AccessPointsBarItemSoftKeyView so nested
        // shapes cannot stack inside the same button.
        View scan = iconOrPill;
        for (int depth = 0; depth < 4 && scan != null; depth++) {
            if (scan.getClass().getName().endsWith(".AccessPointsBarItemSoftKeyView")) {
                return scan;
            }
            if (scan.getParent() instanceof View pv) {
                scan = pv;
            } else {
                break;
            }
        }
        if (tag.startsWith(".background-icon.for-mic") || tag.startsWith(".background-icon.for-sticky-mic")
                || tag.equals(".keyboard-device-intelligence-action-icon")) {
            // Promote mic pill to its outer FrameLayout slot so it matches the 43.5dp toolbar circles.
            if (iconOrPill.getParent() instanceof View parent) {
                int pw = parent.getWidth();
                int ph = parent.getHeight();
                int maxSlot = Math.round(64f * density);
                if (pw > 0 && ph > 0 && pw <= maxSlot && ph <= maxSlot
                        && Math.min(pw, ph) > Math.min(iconOrPill.getWidth(), iconOrPill.getHeight())) {
                    return parent;
                }
            }
            return iconOrPill;
        }
        if (!tag.startsWith(".icon.for-access-point-icon")
                && !tag.startsWith(".icon.for-category-key")) {
            return iconOrPill;
        }
        int minSlot = Math.round(34f * density);
        int maxSlotW = Math.round(80f * density);
        int maxSlotH = Math.round(64f * density);
        View best = iconOrPill;
        View cur = iconOrPill;
        for (int depth = 0; depth < 3; depth++) {
            if (!(cur.getParent() instanceof View parent)) break;
            Object pTag = parent.getTag();
            if (pTag instanceof String s && isInnerSurfaceTag(s)) break;
            int pw = parent.getWidth();
            int ph = parent.getHeight();
            if (pw > maxSlotW || ph > maxSlotH) break;
            if (parent instanceof ViewGroup vg && countVisibleChildren(vg) > 2) break;
            if (Math.min(pw, ph) >= minSlot) {
                best = parent;
                if (Math.min(pw, ph) >= Math.round(38f * density)) {
                    break;
                }
            }
            cur = parent;
        }
        return best;
    }

    private static int countVisibleChildren(ViewGroup group) {
        int visible = 0;
        for (int i = 0, c = group.getChildCount(); i < c; i++) {
            if (group.getChildAt(i).getVisibility() == View.VISIBLE) visible++;
        }
        return visible;
    }

    private static void tintSelectableTabContent(View root, int activeColor, int inactiveColor, SessionState state) {
        ColorStateList csl = new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_selected},
                        new int[]{android.R.attr.state_activated},
                        new int[]{}
                },
                new int[]{activeColor, activeColor, inactiveColor}
        );
        applySelectableTintRecursive(root, csl, state);
    }

    private static void applySelectableTintRecursive(View v, ColorStateList csl, SessionState state) {
        if (v instanceof ImageView iv) {
            if (!state.originalImageTints.containsKey(iv)) {
                state.originalImageTints.put(iv, iv.getImageTintList());
            }
            iv.setImageTintList(csl);
        } else if (v instanceof TextView tv) {
            if (!state.originalTextColors.containsKey(tv)) {
                state.originalTextColors.put(tv, tv.getTextColors());
            }
            tv.setTextColor(csl);
        }
        if (v instanceof ViewGroup vg) {
            for (int i = 0, c = vg.getChildCount(); i < c; i++) {
                applySelectableTintRecursive(vg.getChildAt(i), csl, state);
            }
        }
    }

    private static void styleKeyContent(
            View keyBgView,
            boolean isSpaceBar,
            boolean forceTextColors,
            boolean lettersUppercase,
            ColorOs17Prefs.Config cfg,
            Typeface keyTypeface,
            int primaryColor,
            int secondaryColor,
            float density,
            SessionState state) {
        View scope = keyBgView;
        if (!isSoftKeyWrapper(scope)) {
            View cur = scope;
            for (int depth = 0; depth < 2; depth++) {
                if (cur.getParent() instanceof View parent) {
                    if (isSoftKeyWrapper(parent)) {
                        scope = parent;
                        break;
                    }
                    cur = parent;
                } else {
                    break;
                }
            }
        }
        styleKeyScopeRecursive(scope, keyBgView, isSpaceBar, forceTextColors, lettersUppercase, cfg,
                keyTypeface, primaryColor, secondaryColor, density, state);
        // Shift and Delete have a wider gap on one side, so their face is not centered in the slot.
        int shift = keyBgView.getBackground() instanceof CouiGlassKeyDrawable glass ? glass.getFaceOffsetX() : 0;
        centerOnKeyFace(scope, keyBgView, isSpaceBar, shift, state);
        TextView comma = findComma(scope);
        if (comma != null) state.commaHasHint = hasVisibleIcon(scope, keyBgView, isSpaceBar);
    }

    private static void centerOnKeyFace(
            View view, View keyBgView, boolean isSpaceBar, int shift, SessionState state) {
        if (view instanceof TextView || view instanceof ImageView) {
            String tag = view.getTag() instanceof String s ? s : "";
            if (view == keyBgView || (view instanceof ImageView img
                    && isBackgroundOrBorderImageView(img, false, tag, isSpaceBar))) return;
            Float original = state.contentOffsets.get(view);
            if (shift == 0 && original == null) return;
            if (original == null) {
                original = view.getTranslationX();
                state.contentOffsets.put(view, original);
            }
            view.setTranslationX(original + shift);
            if (shift == 0) state.contentOffsets.remove(view);
        } else if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                centerOnKeyFace(group.getChildAt(i), keyBgView, isSpaceBar, shift, state);
            }
        }
    }

    private static TextView findComma(View view) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView tv) return ",".contentEquals(tv.getText()) ? tv : null;
        if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                TextView found = findComma(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean hasVisibleIcon(View view, View keyBgView, boolean isSpaceBar) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (view instanceof ImageView img) {
            String tag = view.getTag() instanceof String s ? s : "";
            return view != keyBgView && img.getDrawable() != null && img.getHeight() > 0
                    && !isBackgroundOrBorderImageView(img, false, tag, isSpaceBar);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                if (hasVisibleIcon(group.getChildAt(i), keyBgView, isSpaceBar)) return true;
            }
        }
        return false;
    }

    /** An emoji hint above the comma needs room. The period follows so both keep one baseline. */
    private static void liftPunctuation(SessionState state) {
        for (Map.Entry<TextView, Float> entry : state.labelOffsets.entrySet()) {
            TextView label = entry.getKey();
            boolean atSign = "@".contentEquals(label.getText());
            // A dot sits lower than a comma. It has no hint above it, so it is centered on its own.
            boolean period = ".".contentEquals(label.getText());
            float lift = atSign ? 0.04f : period ? 0.42f : state.commaHasHint ? 0.16f : 0.38f;
            label.setTranslationY(entry.getValue() - label.getTextSize() * lift);
        }
    }

    private static void styleKeyScopeRecursive(
            View view,
            View keyBgView,
            boolean isSpaceBar,
            boolean forceTextColors,
            boolean lettersUppercase,
            ColorOs17Prefs.Config cfg,
            Typeface keyTypeface,
            int primaryColor,
            int secondaryColor,
            float density,
            SessionState state) {
        if (view == null || view.getVisibility() != View.VISIBLE) return;
        Object rawTag = view.getTag();
        String tag = rawTag instanceof String s ? s : "";
        if (tag.contains(".for-action-key")) return;

        if (view instanceof TextView tv) {
            boolean isSubLabel = tag.contains(".label.secondary") || tag.contains("sub_label");
            if (isSubLabel) {
                float targetAlpha = cfg.hideSubLabels ? 0f : 0.85f;
                if (Math.abs(tv.getAlpha() - targetAlpha) > 0.01f) {
                    tv.setAlpha(targetAlpha);
                }
                state.subLabelViews.put(tv, Boolean.TRUE);
            }

            if (keyTypeface != null) {
                applyKeyTypeface(tv, keyTypeface, state);
            }
            if (!isSubLabel) {
                applyKeyFontScale(tv, cfg.keyFontScalePct, state);
                boolean punctuation = ",".contentEquals(tv.getText()) || ".".contentEquals(tv.getText());
                boolean atSign = "@".contentEquals(tv.getText());
                if (punctuation || atSign) {
                    state.labelOffsets.putIfAbsent(tv, tv.getTranslationY());
                    tv.setScaleX(atSign ? 1f : 1.3f);
                    tv.setScaleY(atSign ? 1f : 1.3f);
                } else {
                    Float offset = state.labelOffsets.remove(tv);
                    if (offset != null) restoreLabel(tv, offset);
                }
            }
            if (forceTextColors) {
                int color = isSubLabel ? secondaryColor : primaryColor;
                if (!state.originalTextColors.containsKey(tv)) {
                    state.originalTextColors.put(tv, tv.getTextColors());
                }
                if (tv.getCurrentTextColor() != color) tv.setTextColor(color);
                if (tv instanceof EditText) {
                    if (!state.originalHintColors.containsKey(tv)) {
                        state.originalHintColors.put(tv, tv.getHintTextColors());
                    }
                    tv.setHintTextColor(secondaryColor);
                }
                if (tag.contains(".label.for-function-key")
                        || (state.tintCanary == null && !isSubLabel && tv.getText() != null && tv.getText().length() > 0)) {
                    state.tintCanary = new WeakReference<>(tv);
                }
            }
            boolean isScreenGlass = cfg.glass != null && cfg.glass.screen();
            if (cfg.glass != null && (!isSubLabel || isScreenGlass)) {
                if (!state.originalShadows.containsKey(tv)) {
                    state.originalShadows.put(tv, new ShadowSpec(
                            tv.getShadowRadius(), tv.getShadowDx(), tv.getShadowDy(), tv.getShadowColor()));
                }
                boolean whiteInk = cfg.glass.lightInk();
                if (isScreenGlass) {
                    float scale = isSubLabel ? 0.72f : 1.0f;
                    tv.setShadowLayer(
                            Math.max(0.9f, density * (whiteInk ? 0.95f : 0.80f) * scale),
                            0f,
                            density * (whiteInk ? 0.38f : 0.24f) * scale,
                            whiteInk ? 0xB8000000 : 0xB8FFFFFF);
                } else {
                    tv.setShadowLayer(
                            Math.max(0.8f, density * (whiteInk ? 0.78f : 0.55f)),
                            0f,
                            density * (whiteInk ? 0.42f : 0.18f),
                            whiteInk ? 0x77000000 : 0x66FFFFFF);
                }
            } else if (state.originalShadows.containsKey(tv)) {
                ShadowSpec orig = state.originalShadows.remove(tv);
                if (orig != null) tv.setShadowLayer(orig.radius, orig.dx, orig.dy, orig.color);
            }
        } else if (view instanceof ImageView img) {
            if (isBackgroundOrBorderImageView(img, view == keyBgView, tag, isSpaceBar)) {
                return;
            }
            // Swap native ColorOS 17 outline icons (Toolbox, Mic, Shift/Caps, Backspace, Emoji, Writing Tools)
            if ((cfg.oppoIconsEnabled || cfg.writingToolsIconEnabled)
                    && tryApplyOppoIcon(img, tag, primaryColor, cfg.oppoIconsEnabled,
                    cfg.writingToolsIconEnabled, lettersUppercase, density, state)) {
                return;
            }
            if (forceTextColors) {
                if (!state.originalImageTints.containsKey(img)) {
                    state.originalImageTints.put(img, img.getImageTintList());
                }
                img.setImageTintList(ColorStateList.valueOf(primaryColor));
                img.setColorFilter(primaryColor, PorterDuff.Mode.SRC_IN);
                if (tag.contains(".icon.for-function-key")) {
                    state.iconTintCanary = new WeakReference<>(img);
                }
            }
        } else if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                styleKeyScopeRecursive(group.getChildAt(i), keyBgView, isSpaceBar, forceTextColors,
                        lettersUppercase, cfg, keyTypeface, primaryColor, secondaryColor, density, state);
            }
        }
    }

    private static void applyKeyTypeface(TextView tv, Typeface tf, SessionState state) {
        if (tf == null) return;
        if (!state.originalTypefaces.containsKey(tv)) {
            state.originalTypefaces.put(tv, tv.getTypeface());
        }
        if (tv.getTypeface() != tf) {
            tv.setTypeface(tf);
        }
    }

    private static void restoreLabel(TextView label, float offset) {
        label.setTranslationY(offset);
        label.setScaleX(1f);
        label.setScaleY(1f);
    }

    private static void applyKeyFontScale(TextView tv, int scalePct, SessionState state) {
        if (scalePct == ColorOs17Prefs.DEFAULT_FONT_SCALE_PCT && !state.originalTextSizes.containsKey(tv)) {
            return;
        }
        if (!state.originalTextSizes.containsKey(tv)) {
            state.originalTextSizes.put(tv, tv.getTextSize());
        }
        Float origPx = state.originalTextSizes.get(tv);
        if (origPx == null || origPx <= 1f) return;
        float targetPx = origPx * (scalePct / 100f);
        if (Math.abs(tv.getTextSize() - targetPx) > 0.35f) {
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, targetPx);
        }
    }

    private static void applyOppoIconsInScope(
            View view,
            int iconColor,
            boolean oppoIconsEnabled,
            boolean writingToolsIcon,
            boolean lettersUppercase,
            float density,
            SessionState state) {
        if (view == null || view.getVisibility() != View.VISIBLE) return;
        if (view instanceof ImageView img) {
            Object rawTag = view.getTag();
            String tag = rawTag instanceof String s ? s : "";
            tryApplyOppoIcon(img, tag, iconColor, oppoIconsEnabled, writingToolsIcon,
                    lettersUppercase, density, state);
        } else if (view instanceof ViewGroup vg) {
            for (int i = 0, c = vg.getChildCount(); i < c; i++) {
                applyOppoIconsInScope(vg.getChildAt(i), iconColor, oppoIconsEnabled,
                        writingToolsIcon, lettersUppercase, density, state);
            }
        }
    }

    private static boolean detectLettersUppercase(SessionState state) {
        for (int i = 0, n = state.targets.size(); i < n; i++) {
            TaggedTarget t = state.targets.get(i);
            if (t.kind != KIND_LETTER_KEY) continue;
            View v = t.view.get();
            if (v == null || !v.isAttachedToWindow()) continue;
            TextView tv = findFirstPrimaryLetterTextView(v);
            if (tv != null) {
                state.letterCaseCanary = new WeakReference<>(tv);
                return isTextViewUppercase(tv);
            }
        }
        return false;
    }

    private static TextView findFirstPrimaryLetterTextView(View view) {
        if (view == null || view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView tv) {
            Object rawTag = tv.getTag();
            String tag = rawTag instanceof String s ? s : "";
            if (!tag.contains(".label.secondary") && !tag.contains("sub_label")) {
                CharSequence cs = tv.getText();
                if (cs != null && cs.length() == 1 && Character.isLetter(cs.charAt(0))) {
                    return tv;
                }
            }
            return null;
        }
        if (view instanceof ViewGroup vg) {
            for (int i = 0, c = vg.getChildCount(); i < c; i++) {
                TextView found = findFirstPrimaryLetterTextView(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean isTextViewUppercase(TextView tv) {
        CharSequence cs = tv.getText();
        if (cs == null || cs.length() == 0) return false;
        return Character.isUpperCase(cs.charAt(0));
    }

    private static boolean isWritingToolsIcon(ImageView img) {
        Object rawTag = img.getTag();
        String tag = rawTag instanceof String s ? s.toLowerCase(Locale.US) : "";
        if (tag.contains("background-icon") || tag.contains("chevron") || tag.contains("arrow")) {
            return false;
        }
        String desc = resolveKeyContentDescription(img);
        if (desc.contains("writing") || desc.contains("proofread") || desc.contains("rewrite")
                || tag.contains("jarvis") || tag.contains("writing_tools") || tag.contains("writing-tools")) {
            return true;
        }
        if (img.getParent() instanceof ViewGroup parent) {
            for (int i = 0, c = parent.getChildCount(); i < c; i++) {
                View sib = parent.getChildAt(i);
                if (sib instanceof TextView tv && tv.getText() != null) {
                    String txt = tv.getText().toString().toLowerCase(Locale.US);
                    if (txt.contains("writing") || txt.contains("proofread")) {
                        if (img.getLeft() <= parent.getWidth() / 2) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /**
     * Replaces Gboard's stock Material Toolbox, Mic, Emoji, 3-state Shift/CapsLock, Backspace,
     * and optional Writing Tools icons with pixel-calibrated ColorOS 17 vector drawables.
     */
    private static boolean tryApplyOppoIcon(
            ImageView img,
            String tag,
            int iconColor,
            boolean oppoIconsEnabled,
            boolean writingToolsIcon,
            boolean lettersUppercase,
            float density,
            SessionState state) {
        int iconType = 0;
        float sizeDp = 24f;

        if (writingToolsIcon && isWritingToolsIcon(img)) {
            iconType = CouiVectorIcons.ICON_WRITING_TOOLS;
        } else if (!oppoIconsEnabled) {
            return false;
        } else if (tag.contains(".icon.for-access-point-icon.entry")) {
            iconType = CouiVectorIcons.ICON_TOOLBOX;
            if (img.getContentDescription() == null) img.setContentDescription("Keyboard tools");
            if (Build.VERSION.SDK_INT >= 26 && img.getTooltipText() == null) {
                img.setTooltipText(img.getContentDescription());
            }
            state.entryIconCanary = new WeakReference<>(img);
        } else if (tag.startsWith(".icon.for-access-point-icon")) {
            String desc = resolveKeyContentDescription(img);
            if (desc.contains("clipboard")) iconType = CouiVectorIcons.ICON_CLIPBOARD;
            else if (desc.contains("sticker")) iconType = CouiVectorIcons.ICON_STICKER;
            else if (desc.contains("gif")) iconType = CouiVectorIcons.ICON_GIF;
        } else if (tag.contains(".icon.for-header-icon.for-mic")) {
            String desc = resolveKeyContentDescription(img);
            int[] loc = new int[2];
            img.getLocationOnScreen(loc);
            int screenW = img.getResources().getDisplayMetrics().widthPixels;
            boolean isLeftSide = loc[0] > 0 && screenW > 0 && loc[0] < (screenW / 2);
            if (isLeftSide || (state.ramblerActive && RamblerCompat.isInLeftSlot(img)) || desc.contains("close") || desc.contains("cancel") || desc.contains("dismiss")) {
                iconType = CouiVectorIcons.ICON_CLOSE;
            } else if (isActiveVoiceMicButton(img, tag, desc)) {
                Drawable orig = state.replacedIconDrawables.remove(img);
                ColorStateList originalTint = state.originalImageTints.remove(img);
                if (img.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable) {
                    img.setImageDrawable(orig);
                    img.clearColorFilter();
                    img.setImageTintList(originalTint);
                }
                return false;
            } else {
                iconType = CouiVectorIcons.ICON_MIC;
                state.micIconCanary = new WeakReference<>(img);
            }
        } else if (tag.contains(".for-capslock-key") || tag.contains(".for-shift-key")) {
            // 3-state Shift / Shifted / Caps Lock detection (layout tag + contentDescription + letter case)
            String desc = resolveKeyContentDescription(img);
            boolean parentCapsTag = false;
            boolean parentSelected = false;
            if (img.getParent() instanceof View parent) {
                Object pt = parent.getTag();
                if (pt instanceof String ps && ps.contains(".for-capslock-active")) {
                    parentCapsTag = true;
                }
                parentSelected = parent.isSelected();
            }
            boolean isCapsLocked = tag.contains(".for-capslock-active")
                    || parentCapsTag
                    || desc.contains("caps")
                    || desc.contains("lock")
                    || img.isSelected()
                    || parentSelected;
            boolean isShifted = lettersUppercase
                    || desc.contains("shift on")
                    || desc.contains("upper")
                    || img.isActivated();

            if (isCapsLocked) {
                iconType = CouiVectorIcons.ICON_SHIFT_LOCKED;
            } else if (isShifted) {
                iconType = CouiVectorIcons.ICON_SHIFT_ON;
            } else {
                iconType = CouiVectorIcons.ICON_SHIFT;
            }
            state.shiftIconCanary = new WeakReference<>(img);
        } else if (isNavBackIcon(img)) {
            iconType = CouiVectorIcons.ICON_BACK_ARROW;
        } else if (tag.contains(".icon.for-function-key")) {
            String desc = resolveKeyContentDescription(img);
            if (desc.contains("emoji") || desc.contains("emoticon") || desc.contains("smiley")) {
                iconType = CouiVectorIcons.ICON_EMOJI;
            } else if (desc.contains("delete") || desc.contains("backspace")) {
                iconType = CouiVectorIcons.ICON_BACKSPACE;
            } else {
                // Fallback identification for bottom-row Emoji key (.keytop.for-bottom-key without .dark)
                if (img.getParent() instanceof View parent) {
                    Object pt = parent.getTag();
                    if (pt instanceof String pTag
                            && pTag.equals(".keytop.for-bottom-key")
                            && img.getWidth() > 0 && img.getHeight() > 0) {
                        iconType = CouiVectorIcons.ICON_EMOJI;
                    }
                }
            }
        }

        if (iconType == 0) {
            if (tag.startsWith(".icon.for-access-point-icon") && !(img.getDrawable() == null)) {
                // A tool without a matching icon keeps Gboard's glyph, in the same ink as its neighbors.
                ColorStateList tint = img.getImageTintList();
                if (tint == null || tint.getDefaultColor() != iconColor) {
                    if (!state.originalImageTints.containsKey(img)) state.originalImageTints.put(img, tint);
                    img.setImageTintList(ColorStateList.valueOf(iconColor));
                }
            }
            return false;
        }

        Drawable cur = img.getDrawable();
        if (cur instanceof CouiVectorIcons.CouiIconDrawable existing && existing.getIconType() == iconType) {
            existing.setIconColor(iconColor);
            img.clearColorFilter();
            img.setImageTintList(null);
            return true;
        }

        if (!state.replacedIconDrawables.containsKey(img)) {
            state.replacedIconDrawables.put(img, cur);
        }
        if (!state.originalImageTints.containsKey(img)) {
            state.originalImageTints.put(img, img.getImageTintList());
        }
        // Shift and Delete sit on wide keys and need more presence than the toolbar icons.
        float drawnDp = iconType == CouiVectorIcons.ICON_SHIFT || iconType == CouiVectorIcons.ICON_SHIFT_ON
                || iconType == CouiVectorIcons.ICON_SHIFT_LOCKED || iconType == CouiVectorIcons.ICON_BACKSPACE
                ? sizeDp * 1.28f : sizeDp;
        CouiVectorIcons.CouiIconDrawable replacement = CouiVectorIcons.create(iconType, density, iconColor, drawnDp);
        img.clearColorFilter();
        img.setImageTintList(null);
        img.setImageDrawable(replacement);
        // Its box still has the size of Gboard's icon until the next layout.
        if (img.isLayoutRequested()) state.awaitingLayout = true;
        return true;
    }

    private static boolean isActiveVoiceMicButton(ImageView img, String tag, String desc) {
        if (tag.contains(".for-sticky-mic")
                || desc.contains("pause")
                || desc.contains("stop")
                || desc.contains("listening")) {
            return true;
        }
        View cur = img;
        for (int depth = 0; depth < 3 && cur != null; depth++) {
            if (cur.getParent() instanceof ViewGroup parent) {
                Object pt = parent.getTag();
                if (pt instanceof String ps && ps.contains(".for-sticky-mic")) {
                    return true;
                }
                for (int i = 0, c = parent.getChildCount(); i < c; i++) {
                    View sib = parent.getChildAt(i);
                    if (sib.getVisibility() != View.VISIBLE) continue;
                    Object st = sib.getTag();
                    if (st instanceof String s && (s.contains(".for-sticky-mic")
                            || s.contains(".voice-active-mic-circle")
                            || s.contains(".for-voice-ring")
                            || s.contains(".for-voice-animation"))) {
                        return true;
                    }
                }
                cur = parent;
            } else {
                break;
            }
        }
        return false;
    }

    private static boolean isNavBackIcon(ImageView img) {
        if (img.getParent() instanceof View parent) {
            Object pTag = parent.getTag();
            if (pTag instanceof String s
                    && (s.startsWith(".nav_back_key") || s.startsWith(".writing-tools-back-button"))) {
                String desc = resolveKeyContentDescription(img);
                if (desc.contains("back") || desc.contains("close")
                        || desc.contains("return") || desc.contains("exit")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Icons are recognized by Gboard's spoken labels, which follow the phone's language. */
    private static final String[][] LABEL_KEYWORDS = {
            {" clipboard", "zwischenablage", "presse-papiers"},
            {" sticker", "autocollant"},
            {" emoji", "émoticône"},
            {" globe", "sprache", "langue"},
            {" delete", "löschen", "rücktaste", "supprimer", "effacer", "retour arrière"},
            {" search", "suche", "recherch"},
            {" done", "fertig", "terminé"},
            {" next", "weiter", "nächste", "suivant"},
            {" enter", "eingabetaste", "entrée", "neue zeile", "nouvelle ligne"},
            {" close", "schließen", "abbrechen", "fermer", "annuler"},
            {" caps", "feststell", "verr. maj", "verrouillage des majuscules"},
    };

    private static boolean isBottomFunctionKey(View view) {
        String desc = resolveKeyContentDescription(view);
        if (desc.contains("emoji") || desc.contains("emoticon") || desc.contains("smiley")
                || desc.contains("globe") || desc.contains("language") || desc.contains("switch")) {
            return true;
        }
        return hasFunctionIconWithoutDigit(view);
    }

    private static boolean hasFunctionIconWithoutDigit(View view) {
        if (!(view instanceof ViewGroup group)) return false;
        boolean foundIcon = false;
        for (int i = 0, c = group.getChildCount(); i < c; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof TextView tv) {
                CharSequence t = tv.getText();
                if (t != null && t.length() > 0) return false;
            } else if (child instanceof ImageView) {
                Object ct = child.getTag();
                if (ct instanceof String s && s.contains(".icon.for-function-key")) {
                    foundIcon = true;
                }
            } else if (child instanceof ViewGroup sub) {
                if (hasFunctionIconWithoutDigit(sub)) foundIcon = true;
            }
        }
        return foundIcon;
    }

    private static String withEnglishKeyword(String label) {
        for (String[] entry : LABEL_KEYWORDS) {
            for (int i = 1; i < entry.length; i++) {
                if (label.contains(entry[i])) return label + entry[0];
            }
        }
        return label;
    }

    private static String resolveKeyContentDescription(View view) {
        View cur = view;
        for (int depth = 0; depth < 3 && cur != null; depth++) {
            CharSequence cd = cur.getContentDescription();
            if (cd != null && cd.length() > 0) {
                return withEnglishKeyword(cd.toString().toLowerCase(Locale.ROOT));
            }
            if (cur.getParent() instanceof View parent) {
                cur = parent;
            } else {
                break;
            }
        }
        return "";
    }

    private static boolean isBackgroundOrBorderImageView(
            ImageView img,
            boolean isKeyBgTarget,
            String tag,
            boolean isSpaceBar) {
        Drawable d = img.getDrawable();
        if (d == null || d instanceof CouiActionKeyDrawable || d instanceof CouiGlassKeyDrawable) {
            return true;
        }
        if (tag.contains(".background-icon") || tag.contains(".space_bar") || tag.contains(".keytop")
                || tag.contains(".for-voice-animation") || tag.contains(".for-voice-ring")) {
            return true;
        }
        if (isKeyBgTarget && !tag.contains(".icon")) {
            return true;
        }
        if (isSpaceBar && img.getHeight() > 0 && img.getWidth() > img.getHeight() * 1.6f) {
            return true;
        }
        return false;
    }

    private static void styleHeaderDescendants(
            View view,
            boolean forceTextColors,
            boolean oppoIconsEnabled,
            boolean writingToolsIcon,
            boolean lettersUppercase,
            Typeface keyTypeface,
            int primaryColor,
            int secondaryColor,
            float density,
            SessionState state) {
        if (view == null || view.getVisibility() != View.VISIBLE) return;
        if (state.ramblerConfirmSlot != null && state.ramblerConfirmSlot.get() == view) return;
        Object rawTag = view.getTag();
        String tag = rawTag instanceof String s ? s : "";
        if (tag.contains(".for-action-key")) return;
        if (view instanceof TextView tv) {
            if (keyTypeface != null) {
                applyKeyTypeface(tv, keyTypeface, state);
            }
            if (forceTextColors) {
                if (!state.originalTextColors.containsKey(tv)) {
                    state.originalTextColors.put(tv, tv.getTextColors());
                }
                tv.setTextColor(primaryColor);
                if (tv instanceof EditText) {
                    if (!state.originalHintColors.containsKey(tv)) {
                        state.originalHintColors.put(tv, tv.getHintTextColors());
                    }
                    tv.setHintTextColor(secondaryColor);
                }
            }
            if (state.palette != null && state.palette.liquid) {
                boolean whiteInk = GlassTone.isLight(primaryColor);
                if (!state.originalShadows.containsKey(tv)) {
                    state.originalShadows.put(tv, new ShadowSpec(
                            tv.getShadowRadius(), tv.getShadowDx(), tv.getShadowDy(), tv.getShadowColor()));
                }
                tv.setShadowLayer(
                        Math.max(0.85f, density * (whiteInk ? 0.85f : 0.70f)),
                        0f,
                        density * (whiteInk ? 0.34f : 0.20f),
                        whiteInk ? 0xA8000000 : 0xA8FFFFFF);
            }
        } else if (view instanceof ImageView img) {
            if ((oppoIconsEnabled || writingToolsIcon)
                    && tryApplyOppoIcon(img, tag, primaryColor, oppoIconsEnabled,
                    writingToolsIcon, lettersUppercase, density, state)) {
                return;
            }
            if (forceTextColors && !isBackgroundOrBorderImageView(img, false, tag, false)) {
                if (!state.originalImageTints.containsKey(img)) {
                    state.originalImageTints.put(img, img.getImageTintList());
                }
                img.setImageTintList(ColorStateList.valueOf(primaryColor));
                img.setColorFilter(primaryColor, PorterDuff.Mode.SRC_IN);
            }
        } else if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                styleHeaderDescendants(group.getChildAt(i), forceTextColors, oppoIconsEnabled,
                        writingToolsIcon, lettersUppercase, keyTypeface, primaryColor,
                        secondaryColor, density, state);
            }
        }
    }

    private static void restoreTintedViews(SessionState state) {
        if (!state.originalTextColors.isEmpty()) {
            for (Map.Entry<TextView, ColorStateList> e : state.originalTextColors.entrySet()) {
                try {
                    if (e.getValue() != null) {
                        e.getKey().setTextColor(e.getValue());
                    }
                } catch (Throwable ignored) {
                }
            }
            state.originalTextColors.clear();
        }
        if (!state.originalImageTints.isEmpty()) {
            Iterator<Map.Entry<ImageView, ColorStateList>> entries =
                    state.originalImageTints.entrySet().iterator();
            while (entries.hasNext()) {
                Map.Entry<ImageView, ColorStateList> e = entries.next();
                ImageView img = e.getKey();
                // A swapped icon still needs its tint for when Gboard's own drawable comes back.
                if (img.getDrawable() instanceof CouiVectorIcons.CouiIconDrawable) continue;
                try {
                    img.clearColorFilter();
                    img.setImageTintList(e.getValue());
                } catch (Throwable ignored) {
                }
                entries.remove();
            }
        }
    }

    private static void restoreCustomIcons(SessionState state) {
        if (!state.replacedIconDrawables.isEmpty()) {
            for (Map.Entry<ImageView, Drawable> e : state.replacedIconDrawables.entrySet()) {
                try {
                    e.getKey().setImageDrawable(e.getValue());
                } catch (Throwable ignored) {
                }
            }
            state.replacedIconDrawables.clear();
        }
    }

    private static void restoreTypefaces(SessionState state) {
        if (!state.originalTypefaces.isEmpty()) {
            for (Map.Entry<TextView, Typeface> e : state.originalTypefaces.entrySet()) {
                try {
                    e.getKey().setTypeface(e.getValue());
                } catch (Throwable ignored) {
                }
            }
            state.originalTypefaces.clear();
        }
    }

    private static Rect extractVisualInset(Drawable drawable, int role, float density) {
        Rect out = new Rect();
        Drawable cur = drawable;
        for (int depth = 0; depth < 8 && cur != null; depth++) {
            if (cur instanceof InsetDrawable inset) {
                Rect pad = new Rect();
                if (inset.getPadding(pad)) {
                    out.left += pad.left;
                    out.top += pad.top;
                    out.right += pad.right;
                    out.bottom += pad.bottom;
                }
                cur = inset.getDrawable();
            } else if (cur instanceof StateListDrawable sld) {
                cur = sld.getCurrent();
            } else if (cur instanceof RippleDrawable ripple) {
                Drawable bg = ripple.findDrawableByLayerId(android.R.id.background);
                if (bg == null || bg == cur) break;
                cur = bg;
            } else if (cur instanceof DrawableWrapper wrapper) {
                cur = wrapper.getDrawable();
            } else {
                break;
            }
        }
        if (role == CouiGlassKeyDrawable.ROLE_CIRCLE_PILL) {
            int p = Math.round(0.5f * density);
            out.set(p, p, p, p);
        }
        return out;
    }

    private static View findKeyboardRoot(View scope) {
        View docked = findVisibleByTag(scope, DOCKED_ROOT_TAG);
        return docked != null ? docked : findVisibleByTag(scope, FLOATING_ROOT_TAG);
    }

    private static View findVisibleByTag(View view, String expectedTag) {
        if (view == null) return null;
        if (expectedTag.equals(view.getTag())
                && view.getVisibility() == View.VISIBLE
                && view.getWidth() > 0 && view.getHeight() > 0) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                View match = findVisibleByTag(group.getChildAt(i), expectedTag);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static void scheduleHideGrace(View inputView, SessionState state) {
        state.hiding = true;
        cancelPendingCleanup(state);
        float scale = 1f;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                scale = android.animation.ValueAnimator.getDurationScale();
            }
        } catch (Throwable ignored) {
        }
        long delay = scale <= 0f ? 0L : Math.round(HIDE_GRACE_MS * scale);
        Runnable cleanup = () -> {
            state.hideCleanup = null;
            if (!state.hiding) return;
            if (inputView.isAttachedToWindow() && inputView.getWindowVisibility() == View.VISIBLE) {
                resumeStyling(inputView, state);
            } else {
                state.blurController.suspendForHide();
                detachPreDraw(state);
            }
        };
        state.hideCleanup = cleanup;
        if (delay <= 0L) {
            cleanup.run();
        } else {
            inputView.postDelayed(cleanup, delay);
        }
    }

    private static void cancelPendingCleanup(SessionState state) {
        if (state.hideCleanup != null && state.observedInputView != null) {
            state.observedInputView.removeCallbacks(state.hideCleanup);
        }
        state.hideCleanup = null;
    }

    private static void detachPreDraw(SessionState state) {
        if (state.vto != null) {
            try {
                if (state.vto.isAlive()) {
                    if (state.preDrawListener != null) {
                        state.vto.removeOnPreDrawListener(state.preDrawListener);
                    }
                    if (state.globalLayoutListener != null) {
                        state.vto.removeOnGlobalLayoutListener(state.globalLayoutListener);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        state.vto = null;
        state.preDrawListener = null;
        state.globalLayoutListener = null;
    }

    private static void restoreAllVisuals(SessionState state) {
        clearRamblerState(state);
        DampedSpringEngine.get().resetAll();
        removeBarLayoutListener(state);
        state.blurController.clearAll();
        state.labelOffsets.forEach(ColorOs17KeyboardRuntime::restoreLabel);
        state.labelOffsets.clear();
        state.contentOffsets.forEach(View::setTranslationX);
        state.contentOffsets.clear();
        state.commaHasHint = false;

        for (Map.Entry<View, Rect> e : state.originalPaddings.entrySet()) {
            try {
                Rect r = e.getValue();
                e.getKey().setPadding(r.left, r.top, r.right, r.bottom);
            } catch (Throwable ignored) {
            }
        }
        state.originalPaddings.clear();

        for (Map.Entry<View, Drawable> e : state.originalSurfaceBackgrounds.entrySet()) {
            try {
                if (RamblerCompat.isLiveAnimation(e.getKey().getBackground())) continue;
                e.getKey().setBackground(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.originalSurfaceBackgrounds.clear();

        for (Map.Entry<View, Drawable> e : state.replacedBackgrounds.entrySet()) {
            try {
                if (RamblerCompat.isLiveAnimation(e.getKey().getBackground())) continue;
                e.getKey().setBackground(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.replacedBackgrounds.clear();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            for (Map.Entry<View, Drawable> e : state.replacedForegrounds.entrySet()) {
                try {
                    e.getKey().setForeground(e.getValue());
                } catch (Throwable ignored) {
                }
            }
        }
        state.replacedForegrounds.clear();

        for (Map.Entry<ImageView, Drawable> e : state.clearedVoiceDiscs.entrySet()) {
            try {
                if (e.getKey().getDrawable() == null) {
                    e.getKey().setImageDrawable(e.getValue());
                }
            } catch (Throwable ignored) {
            }
        }
        state.clearedVoiceDiscs.clear();

        for (Map.Entry<ImageView, Drawable> e : state.replacedImageDrawables.entrySet()) {
            try {
                e.getKey().setImageDrawable(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.replacedImageDrawables.clear();

        for (Map.Entry<View, Float> e : state.originalAlphas.entrySet()) {
            try {
                e.getKey().setAlpha(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.originalAlphas.clear();

        for (Map.Entry<View, ColorStateList> e : state.originalBackgroundTints.entrySet()) {
            try {
                e.getKey().setBackgroundTintList(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.originalBackgroundTints.clear();

        for (TextView tv : state.subLabelViews.keySet()) {
            try {
                tv.setAlpha(1f);
            } catch (Throwable ignored) {
            }
        }
        state.subLabelViews.clear();

        for (Map.Entry<TextView, Float> e : state.originalTextSizes.entrySet()) {
            try {
                e.getKey().setTextSize(TypedValue.COMPLEX_UNIT_PX, e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.originalTextSizes.clear();

        for (Map.Entry<TextView, ShadowSpec> e : state.originalShadows.entrySet()) {
            try {
                ShadowSpec s = e.getValue();
                e.getKey().setShadowLayer(s.radius, s.dx, s.dy, s.color);
            } catch (Throwable ignored) {
            }
        }
        state.originalShadows.clear();

        for (Map.Entry<TextView, ColorStateList> e : state.originalHintColors.entrySet()) {
            try {
                if (e.getValue() != null) e.getKey().setHintTextColor(e.getValue());
            } catch (Throwable ignored) {
            }
        }
        state.originalHintColors.clear();

        restoreCustomIcons(state);
        restoreTypefaces(state);
        restoreTintedViews(state);

        state.tintCanary = null;
        state.iconTintCanary = null;
        state.micIconCanary = null;
        state.entryIconCanary = null;
        state.shiftIconCanary = null;
        View emojiList = state.emojiList != null ? state.emojiList.get() : null;
        if (emojiList != null) emojiList.setForeground(null);
        state.emojiList = null;
        state.actionIconCanary = null;
        state.letterCaseCanary = null;
        state.appliedLettersUppercase = false;
        state.targets.clear();
        state.wrapperClearTargets.clear();
        state.bodyAreas.clear();
    }

    private static void teardownSession(View inputView, SessionState state) {
        cancelPendingCleanup(state);
        detachPreDraw(state);
        if (state.layoutListener != null) {
            try {
                inputView.removeOnLayoutChangeListener(state.layoutListener);
            } catch (Throwable ignored) {
            }
            state.layoutListener = null;
        }
        // Gboard swaps input views inside one window and moves shared toolbar views across, so this
        // restore can undo the replacement's styling.
        SessionState live = activeSessionRef == null ? null : activeSessionRef.get();
        View liveView = live == null || live == state ? null : live.observedInputView;
        boolean replaced = liveView != null && liveView.isAttachedToWindow();
        restoreAllVisuals(state);
        if (replaced) {
            live.structureDirty = true;
            live.appliedConfigVersion = -1;
            liveView.invalidate();
        }
    }

    /** Restarts per-frame styling for a visible keyboard whose observers were dropped. */
    private static void resumeStyling(View inputView, SessionState state) {
        state.hiding = false;
        state.structureDirty = true;
        state.appliedConfigVersion = -1;
        installObservers(inputView, state);
        inputView.invalidate();
    }

    private static void logOnce(String where, Throwable failure) {
        if (LOGGED_FAILURES.add(where + failure.getClass().getName())) Log.w("ColorOs17", where, failure);
    }

    private static final class ShadowSpec {
        final float radius, dx, dy;
        final int color;

        ShadowSpec(float radius, float dx, float dy, int color) {
            this.radius = radius;
            this.dx = dx;
            this.dy = dy;
            this.color = color;
        }
    }

    private static final class TaggedTarget {
        final WeakReference<View> view;
        final String tag;
        final int kind;

        TaggedTarget(View view, String tag, int kind) {
            this.view = new WeakReference<>(view);
            this.tag = tag;
            this.kind = kind;
        }
    }

    private static final class SessionState {
        ColorOs17Palette palette;
        final ColorOs17BlurController blurController = new ColorOs17BlurController();
        final List<TaggedTarget> targets = new ArrayList<>(64);
        final List<WeakReference<View>> wrapperClearTargets = new ArrayList<>(8);
        final List<WeakReference<View>> bodyAreas = new ArrayList<>(4);
        final Map<View, Rect> originalPaddings = new IdentityHashMap<>();
        final Map<View, Float> originalAlphas = new IdentityHashMap<>();
        final Map<View, ColorStateList> originalBackgroundTints = new IdentityHashMap<>();
        final Map<View, Drawable> originalSurfaceBackgrounds = new IdentityHashMap<>();
        final Map<View, Drawable> replacedBackgrounds = new IdentityHashMap<>();
        final Map<View, Drawable> replacedForegrounds = new IdentityHashMap<>();
        final Map<ImageView, Drawable> clearedVoiceDiscs = new IdentityHashMap<>();
        final Map<ImageView, Drawable> replacedImageDrawables = new IdentityHashMap<>();
        final Map<ImageView, Drawable> replacedIconDrawables = new IdentityHashMap<>();
        final Map<TextView, ColorStateList> originalTextColors = new IdentityHashMap<>();
        final Map<ImageView, ColorStateList> originalImageTints = new IdentityHashMap<>();
        final Map<TextView, Typeface> originalTypefaces = new IdentityHashMap<>();
        final Map<TextView, Float> labelOffsets = new WeakHashMap<>();
        final Map<View, Float> contentOffsets = new WeakHashMap<>();
        final Map<View, int[]> grownHeights = new WeakHashMap<>();
        boolean commaHasHint;
        final Map<TextView, Float> originalTextSizes = new IdentityHashMap<>();
        final Map<TextView, ShadowSpec> originalShadows = new IdentityHashMap<>();
        final Map<TextView, ColorStateList> originalHintColors = new IdentityHashMap<>();
        boolean denseOverlayVisible;
        final Map<TextView, Boolean> subLabelViews = new IdentityHashMap<>();

        View observedInputView;
        ViewGroup observedBar;
        View.OnLayoutChangeListener barLayoutListener;
        WeakReference<ViewGroup> accessPointsBar;
        WeakReference<View> mainHeaderArea;

        ViewTreeObserver vto;
        ViewTreeObserver.OnPreDrawListener preDrawListener;
        ViewTreeObserver.OnGlobalLayoutListener globalLayoutListener;
        View.OnLayoutChangeListener layoutListener;
        WeakReference<View> keyboardRoot;
        WeakReference<TextView> tintCanary;
        WeakReference<ImageView> iconTintCanary;
        WeakReference<ImageView> micIconCanary;
        WeakReference<ImageView> entryIconCanary;
        WeakReference<ImageView> shiftIconCanary;
        WeakReference<View> emojiList;
        WeakReference<ImageView> actionIconCanary;
        WeakReference<TextView> letterCaseCanary;

        boolean structureDirty = true;
        final int[] location = new int[2];
        final VoiceStyles voiceStyles = new VoiceStyles();
        boolean barRightAligned;
        boolean ramblerActive;
        boolean awaitingLayout;
        WeakReference<View> lightBarHost;
        WeakReference<View> ramblerConfirmSlot;
        WeakReference<View> paddedHost;
        Rect paddedHostOriginal;
        boolean hiding;
        boolean wasApplied;
        boolean appliedLettersUppercase;
        Runnable hideCleanup;

        int appliedConfigVersion = -1;
        boolean appliedDark;
        int appliedAccent;
        int appliedEnterMode = -1;
        int appliedSidePaddingDp = -1;
        int appliedFontScalePct = -1;
        int appliedRootW = -1;
        int appliedRootH = -1;
    }
}
