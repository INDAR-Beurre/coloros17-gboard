package dev.coloros17.gboard.extension.motion;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import java.util.WeakHashMap;

import dev.coloros17.gboard.extension.drawable.CouiGlassKeyDrawable;
import dev.coloros17.gboard.extension.theme.ColorOs17Palette;
import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;
import dev.coloros17.gboard.extension.theme.CouiTypefaceLoader;

/**
 * Bytecode hook entry points invoked from Gboard popup views:
 * - POPUP_GLASS ("Minimal Monochrome"): clean, understated monochrome rounded surface with crisp
 *   pure-white/ink typography, subtle rim & zero purple Material tint.
 * - POPUP_STOCK ("Stock Gboard"): restores Gboard's native popup appearance cleanly.
 */
public final class ColorOs17PopupRuntime {
    private static final Interpolator MINIMAL_POP_INTERPOLATOR = new PathInterpolator(0.20f, 0.90f, 0.30f, 1.0f);
    private static final long REVEAL_MS = 105L;
    private static final long MENU_OPEN_MS = 110L;
    private static final long MENU_CLOSE_MS = 50L;
    private static final WeakHashMap<View, Boolean> SHOWING = new WeakHashMap<>();
    private static final View.OnAttachStateChangeListener DETACH = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) {
            view.removeOnAttachStateChangeListener(this);
            hide(view);
        }
    };

    private ColorOs17PopupRuntime() {}

    public static void onPopupAttached(View view) {
        if (view == null) return;
        view.removeOnAttachStateChangeListener(DETACH);
        view.addOnAttachStateChangeListener(DETACH);
        if (view.getVisibility() == View.VISIBLE) show(view);
    }

    public static void onPopupVisibilityChanged(View view, int visibility) {
        if (view == null) return;
        if (visibility != View.VISIBLE) hide(view);
        else if (view.isAttachedToWindow()) show(view);
    }

    /**
     * Gboard grows the long-press menu from a tiny see-through thumbnail, so the keys and suggestions
     * show through it. Keep it solid and near full size, and let it leave as fast as the dimming does.
     */
    public static Animator tuneMenu(Animator animator, View menu, boolean opening) {
        try {
            if (!(animator instanceof AnimatorSet set) || !ColorOs17Prefs.isUserUnlocked(menu.getContext())) {
                return animator;
            }
            ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(menu.getContext());
            if (!cfg.enabled || cfg.popupMode == ColorOs17Prefs.POPUP_STOCK) return animator;
            for (Animator child : set.getChildAnimations()) {
                if (!(child instanceof ObjectAnimator property)) continue;
                boolean alpha = "alpha".equals(property.getPropertyName());
                if (opening) property.setFloatValues(alpha ? 1f : 0.88f, 1f);
                else property.setFloatValues(1f, alpha ? 0f : 0.96f);
                property.setDuration(opening ? MENU_OPEN_MS : MENU_CLOSE_MS);
            }
        } catch (RuntimeException ignored) {
        }
        return animator;
    }

    private static void hide(View view) {
        if (SHOWING.remove(view) == Boolean.TRUE) {
            view.animate().cancel();
            view.setScaleX(1f);
            view.setScaleY(1f);
            view.setTranslationY(0f);
            view.setAlpha(1f);
        }
    }

    private static void show(View popupView) {
        try {
            if (SHOWING.containsKey(popupView)) return;
            Context context = popupView.getContext();
            if (!ColorOs17Prefs.isUserUnlocked(context)) return;

            ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(context);
            if (!cfg.enabled || cfg.popupMode == ColorOs17Prefs.POPUP_STOCK) {
                restorePopupTree(popupView);
                return;
            }

            ColorOs17Palette palette = ColorOs17Palette.resolve(context, cfg);
            float density = context.getResources().getDisplayMetrics().density;
            float radiusPx = Math.max(cfg.keyCornerDp + 2f, 13f) * density;
            Typeface tf = cfg.oppoFontEnabled ? CouiTypefaceLoader.getKeyTypeface() : null;

            stylePopupTree(popupView, palette, cfg, tf, density, radiusPx, false);

            boolean animate = cfg.effectiveSpring(context);
            SHOWING.put(popupView, animate);
            if (animate) {
                popupView.animate().cancel();
                int w = popupView.getWidth();
                int h = popupView.getHeight();
                if (w > 0 && h > 0) {
                    popupView.setPivotX(w * 0.5f);
                    popupView.setPivotY(h);
                } else {
                    popupView.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                        @Override
                        public void onLayoutChange(View v, int l, int t, int r, int b,
                                int ol, int ot, int or, int ob) {
                            int nw = r - l;
                            int nh = b - t;
                            if (nw > 0 && nh > 0) {
                                v.removeOnLayoutChangeListener(this);
                                v.setPivotX(nw * 0.5f);
                                v.setPivotY(nh);
                            }
                        }
                    });
                }
                popupView.setScaleX(0.92f);
                popupView.setScaleY(0.92f);
                popupView.setTranslationY(4f * density);
                // Stay opaque: a fading bubble shows the keys and toolbar behind it.
                popupView.setAlpha(1f);
                popupView.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .translationY(0f)
                        .setDuration(REVEAL_MS)
                        .setInterpolator(MINIMAL_POP_INTERPOLATOR)
                        .start();
            } else {
                popupView.setScaleX(1f);
                popupView.setScaleY(1f);
                popupView.setTranslationY(0f);
                popupView.setAlpha(1f);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restorePopupTree(View view) {
        if (view == null) return;
        Drawable bg = view.getBackground();
        if (bg instanceof CouiGlassKeyDrawable glass) {
            view.setBackground(glass.getOriginal());
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                restorePopupTree(group.getChildAt(i));
            }
        }
    }

    private static void stylePopupTree(
            View view,
            ColorOs17Palette palette,
            ColorOs17Prefs.Config cfg,
            Typeface tf,
            float density,
            float radiusPx,
            boolean bodyStyled) {
        if (view == null) return;
        Drawable bg = view.getBackground();
        Object rawTag = view.getTag();
        String tag = rawTag instanceof String ? (String) rawTag : "";

        boolean isScreenGlass = cfg.glass != null && cfg.glass.screen();
        boolean isPopupBubble = bg != null && (tag.contains(".popup") || view instanceof ViewGroup);
        boolean nextBodyStyled = bodyStyled;
        if (isPopupBubble && !tag.contains(".popup-highlight") && !(isScreenGlass && bodyStyled)) {
            nextBodyStyled = true;
            // Strip Material tint & circular outline clip so the clean monochrome rounded card renders purely
            view.setBackgroundTintList(null);
            view.setClipToOutline(false);
            // A real shadow: one drawn into the background is cut off square at the view's edge.
            view.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            view.setElevation(3f * density);
            view.setStateListAnimator(null);

            CouiGlassKeyDrawable glass;
            if (bg instanceof CouiGlassKeyDrawable existing) {
                glass = existing;
            } else {
                Rect pad = new Rect();
                boolean hasPad = bg.getPadding(pad);
                glass = new CouiGlassKeyDrawable(
                        bg, CouiGlassKeyDrawable.ROLE_POPUP, density, null, pad, hasPad);
                view.setBackground(glass);
            }

            // Pure minimal monochrome surface (zero wallpaper/purple color cast)
            int monoFill = palette.liquid ? palette.popupFill : palette.dark ? 0xF2232326 : 0xFAFFFFFF;
            int monoActive = palette.liquid ? palette.modifierActivatedFill : palette.dark ? 0xFF3A3A3E : 0xFFE5E6E8;
            glass.setLiquid(palette.liquid);
            float lineAlpha = cfg.contourEnabled && cfg.keyContourEnabled
                    ? (palette.dark ? palette.keyContourLineAlpha * 0.85f : 0.25f)
                    : 0f;
            float glowAlpha = cfg.contourEnabled && cfg.keyContourEnabled
                    ? (palette.dark ? palette.keyInnerGlowAlpha * 0.65f : 0.04f)
                    : 0f;

            glass.updateStyle(
                    monoFill,
                    monoActive,
                    radiusPx,
                    lineAlpha,
                    glowAlpha,
                    palette.dark,
                    palette.keyShadowColor,
                    palette.configVersion);
        }

        if (view instanceof TextView tv) {
            if (tf != null && tv.getTypeface() != tf) {
                tv.setTypeface(tf);
            }
            // Crisp glyph (honors custom Liquid Glass letter color, or monochrome in ColorOS 17)
            tv.setTextColor(palette.liquid ? palette.primaryText : (palette.dark ? 0xF5FFFFFF : 0xE6000000));
        }

        if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                stylePopupTree(group.getChildAt(i), palette, cfg, tf, density, radiusPx, nextBodyStyled);
            }
        }
    }
}
