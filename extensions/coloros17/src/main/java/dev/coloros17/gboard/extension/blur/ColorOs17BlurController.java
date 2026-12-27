package dev.coloros17.gboard.extension.blur;

import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import dev.coloros17.gboard.extension.drawable.CouiPanelContourDrawable;
import dev.coloros17.gboard.extension.drawable.SafeBlurLayerDrawable;
import dev.coloros17.gboard.extension.glass.GlassGroundDrawable;
import dev.coloros17.gboard.extension.glass.GlassTone;
import dev.coloros17.gboard.extension.glass.LiquidGlass;
import dev.coloros17.gboard.extension.theme.ColorOs17Palette;
import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;

/**
 * Standalone + Coexistent ColorOS 17 Live Cross-Window Backdrop Blur, Live Silk Optical Sheet,
 * and Dual-Host (Android 14 + Android 15) Seamless Navigation Strip Controller.
 */
public final class ColorOs17BlurController {
    private static final String TAG = "ColorOs17Blur";
    private static final int MAX_BLUR_FAILURES = 3;

    private static final AtomicBoolean HIDDEN_API_ATTEMPTED = new AtomicBoolean();
    private static final AtomicInteger BLUR_FAILURES = new AtomicInteger();

    // Standard ColorOS 17 & Live Silk keyboard root state
    private View blurRoot;
    private Object blurWindowToken;
    private Drawable originalRootBackground;
    private ViewOutlineProvider originalRootOutlineProvider;
    private boolean originalRootClipToOutline;
    private SafeBlurLayerDrawable compositeBackground;
    private Drawable rawBlurDrawable;
    private GradientDrawable panelTintDrawable;
    private GlassGroundDrawable liveRootSheet;
    private boolean rootUsingLiveSheet;
    private int appliedBlurRadius = -1;
    private float appliedTopRadius = -1f;
    private float appliedBottomRadius = -1f;
    private int appliedPanelFill = 0;

    // Independent window navigation bar state save & restore
    private Window ownedWindow;
    private int savedNavColor, appliedNavColor;
    private boolean savedContrast;
    private boolean hasSavedAppearance;
    private int savedAppearanceBits;

    // Top luminous contour overlay on .keyboard-base-area
    private View contourHost;
    private CouiPanelContourDrawable panelContourOverlay;
    private final Rect contourBounds = new Rect();

    // Android 15+ padding strip overlay on InputView
    private View navInputView;
    private Object navWindowToken;
    private boolean navOriginalWillNotDraw;
    private SafeBlurLayerDrawable navOverlayDrawable;
    private Drawable navRawBlurDrawable;
    private ColorDrawable navTintDrawable;
    private GlassGroundDrawable navLiveSheet;
    private final Rect navBounds = new Rect();
    private int navBlurRadius = -1;
    private boolean navStripJoined;
    private int lastPadBottom = -1;

    // Android 14 and earlier DecorView navigationBarBackground host
    private View glassBarHost;
    private Drawable glassBarOriginal;
    private Drawable glassBarInstalled;
    private Drawable glassBarBlurDrawable;
    private GlassGroundDrawable glassBarGround;
    private int lastBarHeight = -1;
    private int lastBarTop = Integer.MIN_VALUE;

    // Opaque Picture / Optical Silk Liquid Glass state
    private GlassGroundDrawable picture, pictureStrip;
    private View pictureRoot;
    private Drawable pictureOriginal;
    private float calmTo;
    private float lastFootY = -1f;

    // Reusable window-coordinate scratch arrays (UI thread only)
    private final int[] rootLoc = new int[2];
    private final int[] inputLoc = new int[2];
    private final int[] barLoc = new int[2];

    private boolean coexistingWithExternalBlur;
    private boolean firstCommitScheduled;
    private boolean blurSupported;

    public boolean isCoexistingWithExternalBlur() {
        return coexistingWithExternalBlur;
    }

    /**
     * Returns false whenever Gboard, DecorView, or a configuration change replaced any owned
     * keyboard or navigation background, or changed blur/padding/bar geometry.
     */
    public boolean holds(View root) {
        if (coexistingWithExternalBlur) return true;
        if (root == null) return false;
        Drawable background = root.getBackground();

        // Validate navigation bar ownership (Android 14 DecorView bar)
        View bar = findBottomBar(root);
        if (glassBarHost != null) {
            if (bar != glassBarHost
                    || !glassBarHost.isAttachedToWindow()
                    || glassBarHost.getVisibility() != View.VISIBLE
                    || glassBarHost.getHeight() != lastBarHeight
                    || glassBarHost.getBackground() != glassBarInstalled) {
                return false;
            }
            glassBarHost.getLocationInWindow(barLoc);
            if (barLoc[1] != lastBarTop) return false;
        } else if ((picture != null || rootUsingLiveSheet) && bar != null && lastBarHeight == 0) {
            // A visible nav bar appeared after we thought there was none
            return false;
        }

        // Validate Android 15+ padding height
        if (navInputView != null) {
            if (!navInputView.isAttachedToWindow() || navInputView.getPaddingBottom() != lastPadBottom) {
                return false;
            }
        }

        if (picture != null) {
            return background == picture;
        }
        return background != null
                && (background == compositeBackground || background == panelTintDrawable || background == liveRootSheet)
                && blurSupported == isCrossWindowBlurSupported(root.getContext());
    }

    public static boolean isCrossWindowBlurSupported(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context == null) {
            return false;
        }
        try {
            WindowManager wm = context.getSystemService(WindowManager.class);
            return wm != null && wm.isCrossWindowBlurEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void ensureHiddenApiReady() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !HIDDEN_API_ATTEMPTED.compareAndSet(false, true)) return;
        try {
            HiddenApiBypass.addHiddenApiExemptions("L");
        } catch (Throwable failure) {
            Log.w(TAG, "HiddenApiBypass unavailable: " + failure.getClass().getSimpleName());
        }
    }

    /** Finds the window's bottom portrait navigation bar background view, if visible. */
    private static View findBottomBar(View root) {
        if (root == null) return null;
        View decor = root.getRootView();
        if (decor == null) return null;
        View bar = decor.findViewById(android.R.id.navigationBarBackground);
        if (bar == null
                || !bar.isAttachedToWindow()
                || bar.getVisibility() != View.VISIBLE
                || bar.getHeight() <= 0
                || bar.getWidth() <= bar.getHeight()) {
            return null;
        }
        return bar;
    }

    private int measureBottomStrip(View inputView, View root, boolean join, int[] outPadAndBar) {
        outPadAndBar[0] = 0; // effective pad height
        outPadAndBar[1] = 0; // bar visible? 1/0
        lastFootY = -1f;
        if (!join || root == null) {
            lastBarHeight = 0;
            lastPadBottom = 0;
            return 0;
        }
        root.getLocationInWindow(rootLoc);
        int rootBottom = rootLoc[1] + root.getHeight();
        int deepest = rootBottom;
        int firstFoot = Integer.MAX_VALUE;

        int pad = inputView == null ? 0
                : Math.max(0, Math.min(inputView.getPaddingBottom(), inputView.getHeight()));
        lastPadBottom = pad;
        if (pad > 0) {
            inputView.getLocationInWindow(inputLoc);
            int end = inputLoc[1] + inputView.getHeight();
            deepest = Math.max(deepest, end);
            firstFoot = Math.min(firstFoot, end - pad);
            outPadAndBar[0] = pad;
        }

        View bar = findBottomBar(root);
        if (bar != null) {
            bar.getLocationInWindow(barLoc);
            // Only treat bars positioned at or below the keyboard's lower half as bottom strips
            if (barLoc[1] >= rootLoc[1] + root.getHeight() / 2) {
                deepest = Math.max(deepest, barLoc[1] + bar.getHeight());
                firstFoot = Math.min(firstFoot, barLoc[1]);
                outPadAndBar[1] = 1;
                lastBarHeight = bar.getHeight();
                lastBarTop = barLoc[1];
            } else {
                lastBarHeight = 0;
            }
        } else {
            lastBarHeight = 0;
        }

        lastFootY = firstFoot == Integer.MAX_VALUE ? -1f : (firstFoot - rootLoc[1]);
        return Math.max(0, deepest - rootBottom);
    }

    public void apply(
            View inputView,
            View keyboardRoot,
            boolean isDocked,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            float density) {
        if (keyboardRoot == null || !keyboardRoot.isAttachedToWindow()) {
            return;
        }
        int w = keyboardRoot.getWidth();
        int h = keyboardRoot.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        if (palette.liquid && cfg.glass != null) {
            if (!cfg.glass.live()) {
                applyPicture(inputView, keyboardRoot, isDocked, cfg, palette, density);
                return;
            }
            applyLiveSilk(inputView, keyboardRoot, isDocked, cfg, palette, density);
            return;
        }

        // Standard ColorOS 17 frosted glass mode
        clearPicture();
        restoreGlassBar();
        if (rootUsingLiveSheet) {
            restoreRootBackgroundIfOwned();
            clearNavigationStrip();
        }

        Drawable currentBg = keyboardRoot.getBackground();
        boolean externalBlur = isExternalFrostedBackground(currentBg);
        coexistingWithExternalBlur = externalBlur;

        float configuredTopR = cfg.panelCornerDp * density;
        float topRadius = externalBlur
                ? resolveExistingTopRadius(currentBg, configuredTopR)
                : configuredTopR;

        Window window = resolveWindow(inputView);
        clearLegacyBlurBehind(window);

        blurSupported = isCrossWindowBlurSupported(keyboardRoot.getContext());
        boolean wantBlur = cfg.blurRadiusPx > 0
                && cfg.effectiveTier(keyboardRoot.getContext()) != ColorOs17Prefs.TIER_SOLID
                && blurSupported
                && BLUR_FAILURES.get() < MAX_BLUR_FAILURES;

        if (!externalBlur) {
            boolean join = isDocked && cfg.seamlessNavBar;
            int navigation = palette.panelFill | 0xff000000;
            boolean wantNav = join && inputView != null && inputView.getPaddingBottom() > 0;
            float bottomRadius = isDocked ? 0f : topRadius;

            navStripJoined = wantNav && wantBlur
                    && updateNavigationStrip(inputView, cfg.blurRadiusPx, palette.panelFill, false, density, palette.configVersion);
            if (!wantNav) clearNavigationStrip();
            else if (!navStripJoined) updateSolidNavigationStrip(inputView, navigation);
            if (join && window != null) {
                joinNavigation(window, navStripJoined ? Color.TRANSPARENT : navigation, !palette.dark);
            } else {
                restoreNavigation();
            }
            applyRootGlassBackground(keyboardRoot, wantBlur ? cfg.blurRadiusPx : 0,
                    topRadius, bottomRadius, palette.panelFill, false, density, palette.configVersion);
        } else {
            restoreRootBackgroundIfOwned();
            clearNavigationStrip();
            restoreNavigation();
        }

        updatePanelContourOverlay(keyboardRoot, w, h, topRadius, cfg, palette, density);
    }

    /**
     * Live Silk mode: real cross-window BackgroundBlurDrawable + continuous translucent Optical Silk
     * sheet across the keyboard root AND bottom navigation strip (both Android 14 bar & Android 15 padding).
     */
    private void applyLiveSilk(
            View inputView,
            View keyboardRoot,
            boolean isDocked,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            float density) {
        clearPicture();
        coexistingWithExternalBlur = false;

        Window window = resolveWindow(inputView);
        clearLegacyBlurBehind(window);

        int effectiveBlurRadius = cfg.glass.liveBlurPx();
        blurSupported = isCrossWindowBlurSupported(keyboardRoot.getContext());
        boolean wantBlur = effectiveBlurRadius > 0
                && cfg.effectiveTier(keyboardRoot.getContext()) != ColorOs17Prefs.TIER_SOLID
                && blurSupported
                && BLUR_FAILURES.get() < MAX_BLUR_FAILURES;

        boolean join = isDocked && cfg.seamlessNavBar;
        int[] padAndBar = new int[2];
        int under = measureBottomStrip(inputView, keyboardRoot, join, padAndBar);
        int pad = padAndBar[0];
        View bar = padAndBar[1] != 0 ? findBottomBar(keyboardRoot) : null;

        LiquidGlass.prepare(
                keyboardRoot.getContext(),
                keyboardRoot,
                under,
                lastFootY,
                cfg.effectiveGlass(keyboardRoot.getContext()),
                density,
                wantBlur);

        int fallback = (LiquidGlass.average() | 0xFF000000);
        float topRadius = cfg.panelCornerDp * density;
        float bottomRadius = isDocked ? 0f : topRadius;

        applyRootGlassBackground(
                keyboardRoot,
                wantBlur ? effectiveBlurRadius : 0,
                topRadius,
                bottomRadius,
                fallback,
                true,
                density,
                palette.configVersion);

        // Dual-host seamless bottom navigation strip without double-compositing overlap
        if (join && bar != null) {
            // Keep DecorView's color bar alive FIRST (setNavigationBarColor resets bar background),
            // then install our blurred + Live Silk sheet drawable directly on the bar.
            if (window != null) {
                joinNavigation(window, fallback, !palette.dark);
            }
            installLiveNavBar(bar, wantBlur ? effectiveBlurRadius : 0, fallback, density, palette.configVersion);
            if (pad > 0 && inputView != null) {
                int barTopInInput = barLoc[1] - inputLoc[1];
                int padTop = inputView.getHeight() - pad;
                int nonOverlapBottom = Math.min(inputView.getHeight(), barTopInInput);
                if (nonOverlapBottom > padTop) {
                    updateLivePaddingStrip(inputView, padTop, nonOverlapBottom,
                            wantBlur ? effectiveBlurRadius : 0, fallback, density, palette.configVersion);
                } else {
                    clearNavigationStrip();
                }
            } else {
                clearNavigationStrip();
            }
        } else if (join && pad > 0 && inputView != null) {
            restoreGlassBar();
            navStripJoined = updateNavigationStrip(
                    inputView,
                    wantBlur ? effectiveBlurRadius : 0,
                    fallback,
                    true,
                    density,
                    palette.configVersion);
            if (window != null) {
                joinNavigation(window, Color.TRANSPARENT, !palette.dark);
            }
        } else {
            restoreGlassBar();
            clearNavigationStrip();
            if (join && window != null) {
                joinNavigation(window, fallback, !palette.dark);
            } else {
                restoreNavigation();
            }
        }

        updatePanelContourOverlay(keyboardRoot, keyboardRoot.getWidth(), keyboardRoot.getHeight(),
                topRadius, cfg, palette, density);
    }

    /**
     * Opaque Picture & Optical Silk mode: refracting backdrop continues seamlessly through
     * Android 14's navigationBarBackground AND/OR Android 15's InputView bottom padding with AGSL mist.
     */
    private void applyPicture(
            View inputView,
            View root,
            boolean isDocked,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            float density) {
        if (picture == null || pictureRoot != root) {
            clearAll();
            pictureRoot = root;
            pictureOriginal = root.getBackground();
            originalRootOutlineProvider = root.getOutlineProvider();
            originalRootClipToOutline = root.getClipToOutline();
            picture = new GlassGroundDrawable(root, density, false);
        }
        coexistingWithExternalBlur = false;

        boolean join = isDocked && cfg.seamlessNavBar;
        int[] padAndBar = new int[2];
        int under = measureBottomStrip(inputView, root, join, padAndBar);
        int pad = padAndBar[0];
        View bar = padAndBar[1] != 0 ? findBottomBar(root) : null;

        LiquidGlass.prepare(
                root.getContext(),
                root,
                under,
                lastFootY,
                cfg.effectiveGlass(root.getContext()),
                density,
                false);

        int fallback = GlassTone.readable(LiquidGlass.average(), palette.dark);
        if (root.getBackground() != picture) {
            root.setBackground(picture);
        }
        picture.update(calmTo, fallback, palette.configVersion);

        // Android 14 window navigationBarBackground host
        Window window = resolveWindow(inputView);
        if (join && bar != null) {
            // Keep DecorView's color bar alive (never transparent when it's the host!)
            if (window != null) joinNavigation(window, fallback | 0xFF000000, !palette.dark);
            installPictureNavBar(bar, fallback, density, palette.configVersion);
            if (pad > 0 && inputView != null) {
                int padTop = inputView.getHeight() - pad;
                int nonOverlapBottom = Math.min(inputView.getHeight(), barLoc[1] - inputLoc[1]);
                if (nonOverlapBottom > padTop) {
                    updatePicturePaddingStrip(inputView, padTop, nonOverlapBottom, fallback, density, palette.configVersion);
                } else {
                    clearNavigationStrip();
                }
            } else {
                clearNavigationStrip();
            }
        } else if (join && pad > 0 && inputView != null) {
            restoreGlassBar();
            updatePicturePaddingStrip(inputView, inputView.getHeight() - pad, inputView.getHeight(),
                    fallback, density, palette.configVersion);
            if (window != null) joinNavigation(window, Color.TRANSPARENT, !palette.dark);
        } else {
            restoreGlassBar();
            clearNavigationStrip();
            if (join && window != null) joinNavigation(window, fallback | 0xFF000000, !palette.dark);
            else restoreNavigation();
        }

        float top = cfg.panelCornerDp * density, bottom = isDocked ? 0f : top;
        applyRoundedClipOutline(root, top, bottom);
        updatePanelContourOverlay(root, root.getWidth(), root.getHeight(), top, cfg, palette, density);
    }

    private void updatePicturePaddingStrip(
            View inputView, int top, int bottom, int fallback, float density, int version) {
        Rect next = new Rect(0, top, inputView.getWidth(), bottom);
        if (pictureStrip == null || navInputView != inputView) {
            clearNavigationStrip();
            navInputView = inputView;
            navOriginalWillNotDraw = inputView.willNotDraw();
            pictureStrip = new GlassGroundDrawable(inputView, density, false);
            inputView.getOverlay().add(pictureStrip);
        }
        if (!inputView.willNotDraw()) inputView.setWillNotDraw(true);
        pictureStrip.setBounds(next);
        pictureStrip.update(0f, fallback, version);
    }

    private void installPictureNavBar(View bar, int fallback, float density, int version) {
        if (bar != glassBarHost || glassBarGround == null || glassBarInstalled != glassBarGround) {
            restoreGlassBar();
            glassBarHost = bar;
            glassBarOriginal = bar.getBackground();
            glassBarGround = new GlassGroundDrawable(bar, density, false);
            glassBarInstalled = glassBarGround;
            bar.setBackground(glassBarInstalled);
        }
        glassBarGround.update(0f, fallback, version);
    }

    private void installLiveNavBar(View bar, int blurRadiusPx, int fallback, float density, int version) {
        boolean recreate = (bar != glassBarHost)
                || (glassBarGround == null)
                || (blurRadiusPx > 0 && glassBarBlurDrawable == null)
                || (blurRadiusPx <= 0 && glassBarBlurDrawable != null)
                || (bar.getBackground() != glassBarInstalled);
        if (recreate) {
            restoreGlassBar();
            glassBarHost = bar;
            glassBarOriginal = bar.getBackground();
            glassBarGround = new GlassGroundDrawable(bar, density, true);
            if (blurRadiusPx > 0) {
                Drawable blur = createBackgroundBlurDrawable(bar, blurRadiusPx, 0f, 0f, 0f, 0f);
                if (blur != null) {
                    glassBarBlurDrawable = blur;
                    SafeBlurLayerDrawable layer = new SafeBlurLayerDrawable(blur, glassBarGround);
                    layer.setBlurFailureListener(err -> {
                        BLUR_FAILURES.incrementAndGet();
                        bar.post(this::restoreGlassBar);
                    });
                    glassBarInstalled = layer;
                } else {
                    glassBarInstalled = glassBarGround;
                }
            } else {
                glassBarInstalled = glassBarGround;
            }
            bar.setBackground(glassBarInstalled);
            if (glassBarBlurDrawable != null) scheduleFirstBlurCommit(bar);
        } else if (glassBarBlurDrawable != null && blurRadiusPx > 0) {
            configureBlurDrawable(glassBarBlurDrawable, blurRadiusPx, 0f, 0f, 0f, 0f);
        }
        glassBarGround.update(0f, fallback, version);
    }

    private void restoreGlassBar() {
        if (glassBarHost != null) {
            try {
                if (glassBarHost.getBackground() == glassBarInstalled) {
                    glassBarHost.setBackground(glassBarOriginal);
                }
                glassBarHost.invalidate();
            } catch (Throwable ignored) {
            }
        }
        if (glassBarBlurDrawable != null) {
            try {
                glassBarBlurDrawable.setVisible(false, false);
            } catch (Throwable ignored) {
            }
        }
        glassBarHost = null;
        glassBarOriginal = null;
        glassBarInstalled = null;
        glassBarBlurDrawable = null;
        glassBarGround = null;
        lastBarHeight = -1;
        lastBarTop = Integer.MIN_VALUE;
    }

    /** How far down icons and suggestions lie on the picture itself, without a key under them. */
    public void setCalm(float to, boolean lightInk, int version) {
        calmTo = to;
        if (picture != null && pictureRoot != null) {
            LiquidGlass.setFootY(pictureRoot, lastFootY);
            int fb = GlassTone.readable(LiquidGlass.average(), lightInk);
            picture.update(to, fb, version);
            if (pictureStrip != null) pictureStrip.update(0f, fb, version);
            if (glassBarGround != null && !rootUsingLiveSheet) glassBarGround.update(0f, fb, version);
        }
    }

    private void clearPicture() {
        if (picture == null) return;
        View root = pictureRoot;
        restoreGlassBar();
        clearNavigationStrip();
        restoreNavigation();
        if (root != null) {
            if (root.getBackground() == picture) root.setBackground(pictureOriginal);
            if (root.getOutlineProvider() instanceof PanelClipOutlineProvider) {
                root.setOutlineProvider(originalRootOutlineProvider);
                root.setClipToOutline(originalRootClipToOutline);
            }
        }
        picture = null;
        pictureRoot = null;
        pictureOriginal = null;
        lastFootY = -1f;
        LiquidGlass.release();
    }

    private void clearLegacyBlurBehind(Window window) {
        if (window == null) return;
        try {
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp != null && (lp.flags & WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyRootGlassBackground(
            View root,
            int blurRadiusPx,
            float topRadius,
            float bottomRadius,
            int panelFill,
            boolean liveSheet,
            float density,
            int version) {
        Object token = root.getWindowToken();
        boolean rootChanged = (blurRoot != root)
                || (rootUsingLiveSheet != liveSheet)
                || (token != null && blurWindowToken != null && token != blurWindowToken)
                || (compositeBackground != null && root.getBackground() != compositeBackground);

        if (rootChanged) {
            restoreRootBackgroundIfOwned();
            blurRoot = root;
            blurWindowToken = token;
            rootUsingLiveSheet = liveSheet;
            originalRootBackground = root.getBackground();
            originalRootOutlineProvider = root.getOutlineProvider();
            originalRootClipToOutline = root.getClipToOutline();
            firstCommitScheduled = false;
        }

        Drawable topLayer;
        if (liveSheet) {
            if (liveRootSheet == null) {
                liveRootSheet = new GlassGroundDrawable(root, density, true);
            }
            liveRootSheet.setCornerRadii(topRadius, bottomRadius);
            liveRootSheet.update(0f, panelFill, version);
            topLayer = liveRootSheet;
        } else {
            if (panelTintDrawable == null) {
                panelTintDrawable = new GradientDrawable();
                panelTintDrawable.setShape(GradientDrawable.RECTANGLE);
            }
            if (appliedPanelFill != panelFill
                    || Math.abs(appliedTopRadius - topRadius) >= 0.25f
                    || Math.abs(appliedBottomRadius - bottomRadius) >= 0.25f) {
                panelTintDrawable.setColor(panelFill);
                panelTintDrawable.setCornerRadii(new float[]{
                        topRadius, topRadius,
                        topRadius, topRadius,
                        bottomRadius, bottomRadius,
                        bottomRadius, bottomRadius
                });
                appliedPanelFill = panelFill;
            }
            topLayer = panelTintDrawable;
        }

        if (blurRadiusPx > 0) {
            if (rawBlurDrawable == null) {
                rawBlurDrawable = createBackgroundBlurDrawable(root, blurRadiusPx,
                        topRadius, topRadius, bottomRadius, bottomRadius);
            }
            if (rawBlurDrawable != null) {
                if (compositeBackground == null) {
                    compositeBackground = new SafeBlurLayerDrawable(rawBlurDrawable, topLayer);
                    compositeBackground.setBlurFailureListener(err -> {
                        BLUR_FAILURES.incrementAndGet();
                        Log.w(TAG, "BackgroundBlurDrawable draw failed; falling back", err);
                        root.post(this::restoreRootBackgroundIfOwned);
                    });
                }
                if (appliedBlurRadius != blurRadiusPx
                        || Math.abs(appliedTopRadius - topRadius) >= 0.25f
                        || Math.abs(appliedBottomRadius - bottomRadius) >= 0.25f) {
                    configureBlurDrawable(rawBlurDrawable, blurRadiusPx,
                            topRadius, topRadius, bottomRadius, bottomRadius);
                    compositeBackground.setCornerRadii(topRadius, topRadius, bottomRadius, bottomRadius);
                    appliedBlurRadius = blurRadiusPx;
                    appliedTopRadius = topRadius;
                    appliedBottomRadius = bottomRadius;
                }
                if (root.getBackground() != compositeBackground) {
                    root.setBackground(compositeBackground);
                    scheduleFirstBlurCommit(root);
                }
            } else {
                if (root.getBackground() != topLayer) {
                    root.setBackground(topLayer);
                }
                appliedTopRadius = topRadius;
                appliedBottomRadius = bottomRadius;
            }
        } else {
            if (rawBlurDrawable != null) {
                try {
                    rawBlurDrawable.setVisible(false, false);
                } catch (Throwable ignored) {
                }
                rawBlurDrawable = null;
                compositeBackground = null;
                appliedBlurRadius = -1;
            }
            if (root.getBackground() != topLayer) {
                root.setBackground(topLayer);
            }
            appliedTopRadius = topRadius;
            appliedBottomRadius = bottomRadius;
        }

        applyRoundedClipOutline(root, topRadius, bottomRadius);
    }

    private void applyRoundedClipOutline(View root, float topRadius, float bottomRadius) {
        if (topRadius <= 0.5f && bottomRadius <= 0.5f) {
            if (root.getOutlineProvider() instanceof PanelClipOutlineProvider) {
                root.setOutlineProvider(originalRootOutlineProvider);
                root.setClipToOutline(originalRootClipToOutline);
            }
            return;
        }
        final float tr = topRadius;
        final float br = bottomRadius;
        if (!(root.getOutlineProvider() instanceof PanelClipOutlineProvider existing)
                || Math.abs(existing.topR - tr) >= 0.25f
                || Math.abs(existing.botR - br) >= 0.25f) {
            root.setOutlineProvider(new PanelClipOutlineProvider(tr, br));
            root.setClipToOutline(true);
            root.invalidateOutline();
        }
    }

    private void updatePanelContourOverlay(
            View root,
            int width,
            int height,
            float topRadius,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            float density) {
        boolean showTopGlow = cfg.contourEnabled && cfg.panelTopGlowEnabled
                && (palette.panelContourLineAlpha > 0.005f || palette.panelInnerGlowAlpha > 0.005f);

        if (!showTopGlow) {
            clearPanelContourOverlay();
            return;
        }
        if (contourHost != root || panelContourOverlay == null) {
            clearPanelContourOverlay();
            contourHost = root;
            panelContourOverlay = new CouiPanelContourDrawable(density);
            contourBounds.set(0, 0, width, height);
            panelContourOverlay.setBounds(contourBounds);
            root.getOverlay().add(panelContourOverlay);
        } else if (contourBounds.width() != width || contourBounds.height() != height) {
            contourBounds.set(0, 0, width, height);
            panelContourOverlay.setBounds(contourBounds);
        }
        panelContourOverlay.updateStyle(
                topRadius,
                palette.panelContourLineAlpha,
                palette.panelInnerGlowAlpha,
                palette.dark,
                true);
    }

    private boolean updateNavigationStrip(
            View inputView, int blurRadiusPx, int panelFill, boolean liveSheet, float density, int version) {
        int padBottom = inputView.getPaddingBottom();
        int h = inputView.getHeight();
        if (padBottom <= 0 || inputView.getWidth() <= 0 || h <= padBottom) {
            clearNavigationStrip();
            return false;
        }
        return updateLivePaddingStrip(inputView, h - padBottom, h, blurRadiusPx, panelFill, density, version, liveSheet);
    }

    private void updateLivePaddingStrip(
            View inputView, int top, int bottom, int blurRadiusPx, int panelFill, float density, int version) {
        updateLivePaddingStrip(inputView, top, bottom, blurRadiusPx, panelFill, density, version, true);
    }

    private boolean updateLivePaddingStrip(
            View inputView, int top, int bottom, int blurRadiusPx, int panelFill,
            float density, int version, boolean liveSheet) {
        try {
            int w = inputView.getWidth();
            if (w <= 0 || bottom <= top) {
                clearNavigationStrip();
                return false;
            }
            Object token = inputView.getWindowToken();
            boolean wantBlur = blurRadiusPx > 0;
            boolean recreate = (navInputView != inputView)
                    || (token != null && navWindowToken != null && token != navWindowToken)
                    || (liveSheet && navLiveSheet == null)
                    || (!liveSheet && navTintDrawable == null)
                    || (wantBlur && navRawBlurDrawable == null)
                    || (!wantBlur && navRawBlurDrawable != null);

            Rect next = new Rect(0, top, w, bottom);
            if (recreate) {
                clearNavigationStrip();
                Drawable blur = wantBlur ? createBackgroundBlurDrawable(inputView, blurRadiusPx, 0f, 0f, 0f, 0f) : null;
                if (!liveSheet && blur == null) return false;
                navInputView = inputView;
                navWindowToken = token;
                navOriginalWillNotDraw = inputView.willNotDraw();
                navRawBlurDrawable = blur;
                Drawable topLayer;
                if (liveSheet) {
                    navLiveSheet = new GlassGroundDrawable(inputView, density, true);
                    topLayer = navLiveSheet;
                } else {
                    navTintDrawable = new ColorDrawable(panelFill);
                    topLayer = navTintDrawable;
                }
                if (blur != null) {
                    navOverlayDrawable = new SafeBlurLayerDrawable(blur, topLayer);
                    navOverlayDrawable.setBlurFailureListener(err -> {
                        BLUR_FAILURES.incrementAndGet();
                        inputView.post(this::clearNavigationStrip);
                    });
                    navBounds.set(next);
                    navOverlayDrawable.setBounds(navBounds);
                    navBlurRadius = blurRadiusPx;
                    inputView.getOverlay().add(navOverlayDrawable);
                    scheduleFirstBlurCommit(inputView);
                } else {
                    navBounds.set(next);
                    topLayer.setBounds(navBounds);
                    inputView.getOverlay().add(topLayer);
                }
            }
            if (!inputView.willNotDraw()) {
                inputView.setWillNotDraw(true);
            }
            if (liveSheet && navLiveSheet != null) {
                navLiveSheet.update(0f, panelFill, version);
            } else if (navTintDrawable != null && navTintDrawable.getColor() != panelFill) {
                navTintDrawable.setColor(panelFill);
                if (navOverlayDrawable != null) navOverlayDrawable.invalidateSelf();
            }
            if (!navBounds.equals(next)) {
                navBounds.set(next);
                if (navOverlayDrawable != null) navOverlayDrawable.setBounds(navBounds);
                else if (navLiveSheet != null) navLiveSheet.setBounds(navBounds);
            }
            if (navRawBlurDrawable != null && navBlurRadius != blurRadiusPx && blurRadiusPx > 0) {
                configureBlurDrawable(navRawBlurDrawable, blurRadiusPx, 0f, 0f, 0f, 0f);
                navBlurRadius = blurRadiusPx;
            }
            return true;
        } catch (Throwable ignored) {
            clearNavigationStrip();
            return false;
        }
    }

    private void updateSolidNavigationStrip(View inputView, int panelFill) {
        try {
            int padBottom = inputView.getPaddingBottom();
            int w = inputView.getWidth();
            int h = inputView.getHeight();
            if (padBottom <= 0 || w <= 0 || h <= padBottom) return;
            Rect next = new Rect(0, h - padBottom, w, h);
            if (navInputView != inputView || navTintDrawable == null || navOverlayDrawable != null || navLiveSheet != null) {
                clearNavigationStrip();
                navInputView = inputView;
                navOriginalWillNotDraw = inputView.willNotDraw();
                navTintDrawable = new ColorDrawable(panelFill);
                navBounds.set(next);
                navTintDrawable.setBounds(navBounds);
                inputView.getOverlay().add(navTintDrawable);
            }
            if (!inputView.willNotDraw()) {
                inputView.setWillNotDraw(true);
            }
            if (navTintDrawable.getColor() != panelFill) {
                navTintDrawable.setColor(panelFill);
            }
            if (!navBounds.equals(next)) {
                navBounds.set(next);
                navTintDrawable.setBounds(navBounds);
            }
        } catch (Throwable ignored) {
        }
    }

    private void joinNavigation(Window window, int color, boolean lightIcons) {
        if (ownedWindow != window) {
            restoreNavigation();
            ownedWindow = window;
            savedNavColor = window.getNavigationBarColor();
            if (Build.VERSION.SDK_INT >= 29) savedContrast = window.isNavigationBarContrastEnforced();
            if (Build.VERSION.SDK_INT >= 30 && window.getInsetsController() != null) {
                savedAppearanceBits = window.getInsetsController().getSystemBarsAppearance()
                        & WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                hasSavedAppearance = true;
            } else {
                hasSavedAppearance = false;
            }
        }
        appliedNavColor = color;
        if (window.getNavigationBarColor() != color) window.setNavigationBarColor(color);
        if (Build.VERSION.SDK_INT >= 29 && window.isNavigationBarContrastEnforced()) {
            window.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30 && window.getInsetsController() != null) {
            int flag = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            int desired = lightIcons ? flag : 0;
            if ((window.getInsetsController().getSystemBarsAppearance() & flag) != desired) {
                window.getInsetsController().setSystemBarsAppearance(desired, flag);
            }
        }
    }

    private void restoreNavigation() {
        if (ownedWindow == null) return;
        try {
            if (ownedWindow.getNavigationBarColor() == appliedNavColor) {
                ownedWindow.setNavigationBarColor(savedNavColor);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                ownedWindow.setNavigationBarContrastEnforced(savedContrast);
            }
            if (hasSavedAppearance && Build.VERSION.SDK_INT >= 30 && ownedWindow.getInsetsController() != null) {
                ownedWindow.getInsetsController().setSystemBarsAppearance(
                        savedAppearanceBits, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        } catch (Throwable ignored) {
        }
        ownedWindow = null;
        hasSavedAppearance = false;
    }

    private void scheduleFirstBlurCommit(View view) {
        if (firstCommitScheduled || view == null) return;
        firstCommitScheduled = true;
        view.postOnAnimation(() -> {
            firstCommitScheduled = false;
            try {
                if (view.isAttachedToWindow()) {
                    view.invalidate();
                    View rootView = view.getRootView();
                    if (rootView != null) rootView.invalidate();
                }
            } catch (Throwable ignored) {
            }
        });
    }

    public void clearAll() {
        restoreGlassBar();
        restoreNavigation();
        clearPanelContourOverlay();
        clearPicture();
        clearNavigationStrip();
        restoreRootBackgroundIfOwned();
        coexistingWithExternalBlur = false;
    }

    private void clearPanelContourOverlay() {
        if (contourHost != null && panelContourOverlay != null) {
            try {
                contourHost.getOverlay().remove(panelContourOverlay);
            } catch (Throwable ignored) {
            }
        }
        contourHost = null;
        panelContourOverlay = null;
        contourBounds.setEmpty();
    }

    private void clearNavigationStrip() {
        if (navInputView != null) {
            try {
                if (pictureStrip != null) navInputView.getOverlay().remove(pictureStrip);
                if (navOverlayDrawable != null) navInputView.getOverlay().remove(navOverlayDrawable);
                if (navLiveSheet != null) navInputView.getOverlay().remove(navLiveSheet);
                if (navTintDrawable != null) navInputView.getOverlay().remove(navTintDrawable);
                navInputView.setWillNotDraw(navOriginalWillNotDraw);
                navInputView.invalidate();
            } catch (Throwable ignored) {
            }
        }
        if (navRawBlurDrawable != null) {
            try {
                navRawBlurDrawable.setVisible(false, false);
            } catch (Throwable ignored) {
            }
        }
        pictureStrip = null;
        navInputView = null;
        navWindowToken = null;
        navOverlayDrawable = null;
        navRawBlurDrawable = null;
        navTintDrawable = null;
        navLiveSheet = null;
        navBlurRadius = -1;
        navBounds.setEmpty();
        navStripJoined = false;
        lastPadBottom = -1;
    }

    private void restoreRootBackgroundIfOwned() {
        if (blurRoot != null) {
            try {
                Drawable current = blurRoot.getBackground();
                if (current == compositeBackground || current == panelTintDrawable || current == liveRootSheet) {
                    blurRoot.setBackground(originalRootBackground);
                }
                if (blurRoot.getOutlineProvider() instanceof PanelClipOutlineProvider) {
                    blurRoot.setOutlineProvider(originalRootOutlineProvider);
                    blurRoot.setClipToOutline(originalRootClipToOutline);
                    blurRoot.invalidateOutline();
                }
                blurRoot.invalidate();
            } catch (Throwable ignored) {
            }
        }
        if (rawBlurDrawable != null) {
            try {
                rawBlurDrawable.setVisible(false, false);
            } catch (Throwable ignored) {
            }
        }
        blurRoot = null;
        blurWindowToken = null;
        originalRootBackground = null;
        originalRootOutlineProvider = null;
        compositeBackground = null;
        rawBlurDrawable = null;
        panelTintDrawable = null;
        liveRootSheet = null;
        rootUsingLiveSheet = false;
        appliedBlurRadius = -1;
        appliedTopRadius = -1f;
        appliedBottomRadius = -1f;
        appliedPanelFill = 0;
    }

    private static Drawable createBackgroundBlurDrawable(
            View target, int radiusPx, float tl, float tr, float bl, float br) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || target == null) return null;
        try {
            ensureHiddenApiReady();
            Method getViewRoot = View.class.getDeclaredMethod("getViewRootImpl");
            getViewRoot.setAccessible(true);
            Object viewRoot = getViewRoot.invoke(target);
            if (viewRoot == null) return null;
            Method create = viewRoot.getClass().getDeclaredMethod("createBackgroundBlurDrawable");
            create.setAccessible(true);
            Object obj = create.invoke(viewRoot);
            if (!(obj instanceof Drawable drawable)) return null;
            configureBlurDrawable(drawable, radiusPx, tl, tr, bl, br);
            drawable.setVisible(true, false);
            return drawable;
        } catch (Throwable err) {
            Log.w(TAG, "createBackgroundBlurDrawable unavailable: " + err.getClass().getSimpleName());
            return null;
        }
    }

    private static void configureBlurDrawable(
            Drawable drawable, int radiusPx, float tl, float tr, float bl, float br) {
        if (drawable == null) return;
        try {
            Method setRadius = drawable.getClass().getDeclaredMethod("setBlurRadius", int.class);
            setRadius.setAccessible(true);
            setRadius.invoke(drawable, radiusPx);
            try {
                Method setCorners = drawable.getClass().getDeclaredMethod(
                        "setCornerRadius", float.class, float.class, float.class, float.class);
                setCorners.setAccessible(true);
                setCorners.invoke(drawable, tl, tr, bl, br);
            } catch (NoSuchMethodException fallback) {
                Method setCorner = drawable.getClass().getDeclaredMethod("setCornerRadius", float.class);
                setCorner.setAccessible(true);
                setCorner.invoke(drawable, tl);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isExternalFrostedBackground(Drawable bg) {
        if (bg == null) return false;
        String name = bg.getClass().getName();
        return name.contains("GboardFrostedGlass") || name.contains("ThemeBlurBackground");
    }

    private static float resolveExistingTopRadius(Drawable bg, float fallback) {
        Drawable current = bg;
        for (int i = 0; i < 6 && current instanceof DrawableWrapper wrapper; i++) {
            current = wrapper.getDrawable();
        }
        if (current instanceof GradientDrawable gd) {
            try {
                float[] radii = gd.getCornerRadii();
                if (radii != null && radii.length >= 2 && radii[0] > 0f) {
                    return radii[0];
                }
                float r = gd.getCornerRadius();
                if (r > 0f) return r;
            } catch (Throwable ignored) {
            }
        }
        return fallback;
    }

    public static Window resolveWindow(View view) {
        if (view == null) return null;
        try {
            Context ctx = view.getContext();
            while (ctx instanceof ContextWrapper wrapper && ctx != wrapper.getBaseContext()) {
                if (ctx instanceof InputMethodService ims) {
                    Dialog dialog = ims.getWindow();
                    return dialog != null ? dialog.getWindow() : null;
                }
                ctx = wrapper.getBaseContext();
            }
            if (ctx instanceof InputMethodService ims) {
                Dialog dialog = ims.getWindow();
                return dialog != null ? dialog.getWindow() : null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static final class PanelClipOutlineProvider extends ViewOutlineProvider {
        final float topR;
        final float botR;

        PanelClipOutlineProvider(float topR, float botR) {
            this.topR = topR;
            this.botR = botR;
        }

        @Override
        public void getOutline(View view, Outline outline) {
            int w = view.getWidth();
            int h = view.getHeight();
            if (w <= 0 || h <= 0) {
                outline.setEmpty();
                return;
            }
            if (Math.abs(topR - botR) < 0.5f) {
                outline.setRoundRect(0, 0, w, h, topR);
            } else if (botR <= 0.5f) {
                outline.setRoundRect(0, 0, w, h + Math.round(topR), topR);
            } else {
                outline.setRoundRect(0, 0, w, h, topR);
            }
        }
    }
}
