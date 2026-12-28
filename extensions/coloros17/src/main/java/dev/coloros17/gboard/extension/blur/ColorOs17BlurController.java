package dev.coloros17.gboard.extension.blur;

import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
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
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import dev.coloros17.gboard.extension.drawable.CouiPanelContourDrawable;
import dev.coloros17.gboard.extension.drawable.SafeBlurLayerDrawable;
import dev.coloros17.gboard.extension.geometry.RoundedCornerGeometry;
import dev.coloros17.gboard.extension.glass.GlassGroundDrawable;
import dev.coloros17.gboard.extension.glass.GlassTone;
import dev.coloros17.gboard.extension.glass.LiquidGlass;
import dev.coloros17.gboard.extension.glass.ScreenFrostDrawable;
import dev.coloros17.gboard.extension.glass.ScreenGlassStyle;
import dev.coloros17.gboard.extension.theme.ColorOs17Palette;
import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;

/**
 * Standalone + Coexistent Backdrop Blur & Seamless Dual-Host (Android 14 + Android 15+)
 * Navigation Strip Controller supporting:
 * <ul>
 *   <li><b>Screen Glass</b>: zero-bitmap true live display blur + ultra-translucent tint + localized header scrim + OEM public {@link ScreenFrostWindow} fallback</li>
 *   <li><b>Live Silk</b>: cross-window blur + continuous translucent Optical Silk sheet</li>
 *   <li><b>Picture &amp; Optical Silk</b>: refracting backdrop + dual-end AGSL mist</li>
 *   <li><b>ColorOS 17 UI</b>: standard frosted glass blur + luminous contour rim</li>
 * </ul>
 */
public final class ColorOs17BlurController {
    private static final String TAG = "ColorOs17Blur";
    private static final int MAX_BLUR_FAILURES_PER_TOKEN = 2;
    /** Android 14 DecorView keeps navigationBarBackground alive when alpha != 0. */
    private static final int NAV_BAR_SENTINEL_COLOR = 0x01000000;

    private static final int MODE_NONE = 0;
    private static final int MODE_STANDARD = 1;
    private static final int MODE_LIVE_SILK = 2;
    private static final int MODE_PICTURE = 3;
    private static final int MODE_SCREEN = 4;

    private static final AtomicBoolean HIDDEN_API_ATTEMPTED = new AtomicBoolean();

    private int appliedMode = MODE_NONE;
    private int blurFailuresForToken = 0;
    private Object failuresToken;

    // Root panel state (Standard, Live Silk, Screen Glass)
    private View blurRoot;
    private Object blurWindowToken;
    private Drawable originalRootBackground;
    private ViewOutlineProvider originalRootOutlineProvider;
    private boolean originalRootClipToOutline;
    private SafeBlurLayerDrawable compositeBackground;
    private Drawable rawBlurDrawable;
    private GradientDrawable panelTintDrawable;
    private GlassGroundDrawable liveRootSheet;
    private ScreenFrostDrawable screenRootFrost;
    private int appliedBlurRadius = -1;
    private float appliedTopRadius = -1f;
    private float appliedBottomRadius = -1f;
    private int appliedPanelFill = 0;
    private boolean primaryBlurWorking;

    // Secondary OEM public-API fallback blur window (used only when createBackgroundBlurDrawable fails)
    private ScreenFrostWindow frostWindow;
    private View frostWindowHost;
    private final Rect frostSlabRect = new Rect();
    private boolean usingFrostWindow;

    // Live cross-window blur capability listener (API 31+) & optional SurfaceChangedCallback
    private WindowManager blurListenerWm;
    private Consumer<Boolean> blurEnabledListener;
    private View surfaceCallbackHost;
    private Object surfaceCallbackViewRoot;
    private Object surfaceCallbackProxy;
    private boolean lastBlurEnabled;
    private boolean blurCapabilityDirty;

    // Independent window navigation bar state save & restore
    private Window ownedWindow;
    private int savedNavColor, appliedNavColor;
    private int savedNavDividerColor;
    private boolean hasSavedNavDivider;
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
    private ScreenFrostDrawable navScreenTint;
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
    private ScreenFrostDrawable glassBarScreenTint;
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
     * Returns false whenever Gboard, DecorView, system blur capability, or a configuration change
     * replaced any owned keyboard or navigation background, or changed geometry.
     */
    public boolean holds(View root) {
        if (coexistingWithExternalBlur) return true;
        if (root == null || appliedMode == MODE_NONE) return false;
        if (blurCapabilityDirty) return false;

        Drawable background = root.getBackground();

        // Validate Android 14 DecorView navigation bar ownership & geometry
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
        } else if ((appliedMode == MODE_PICTURE || appliedMode == MODE_LIVE_SILK || appliedMode == MODE_SCREEN)
                && bar != null && lastBarHeight == 0) {
            return false;
        }

        // Validate Android 15+ padding strip ownership & newly appeared padding
        if (navInputView != null) {
            if (!navInputView.isAttachedToWindow() || navInputView.getPaddingBottom() != lastPadBottom) {
                return false;
            }
        } else if (lastPadBottom == 0 && root.getParent() instanceof View parent
                && parent.getPaddingBottom() > 0 && appliedMode != MODE_NONE) {
            return false;
        }

        if (appliedMode == MODE_PICTURE) {
            return picture != null && background == picture;
        }
        if (appliedMode == MODE_SCREEN) {
            boolean ownsRoot = background != null
                    && (background == compositeBackground || background == screenRootFrost);
            return ownsRoot && blurSupported == isCrossWindowBlurSupported(root.getContext());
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
            lastBarTop = Integer.MIN_VALUE;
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
            if (barLoc[1] >= rootLoc[1] + root.getHeight() / 2) {
                deepest = Math.max(deepest, barLoc[1] + bar.getHeight());
                firstFoot = Math.min(firstFoot, barLoc[1]);
                outPadAndBar[1] = 1;
                lastBarHeight = bar.getHeight();
                lastBarTop = barLoc[1];
            } else {
                lastBarHeight = 0;
                lastBarTop = Integer.MIN_VALUE;
            }
        } else {
            lastBarHeight = 0;
            lastBarTop = Integer.MIN_VALUE;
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

        Object token = keyboardRoot.getWindowToken();
        if (token != failuresToken) {
            failuresToken = token;
            blurFailuresForToken = 0;
        }
        blurCapabilityDirty = false;

        if (palette.liquid && cfg.glass != null) {
            if (cfg.glass.screen()) {
                applyScreenGlass(inputView, keyboardRoot, isDocked, cfg, palette, density);
                return;
            }
            if (cfg.glass.live()) {
                applyLiveSilk(inputView, keyboardRoot, isDocked, cfg, palette, density);
                return;
            }
            applyPicture(inputView, keyboardRoot, isDocked, cfg, palette, density);
            return;
        }

        // Standard ColorOS 17 frosted glass mode
        if (appliedMode != MODE_STANDARD) {
            transitionOutOfPreviousMode();
            appliedMode = MODE_STANDARD;
        }
        closeFrostWindow();
        unregisterBlurListeners();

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
                && blurFailuresForToken < MAX_BLUR_FAILURES_PER_TOKEN;

        if (!externalBlur) {
            boolean join = isDocked && cfg.seamlessNavBar;
            int navigation = palette.panelFill | 0xff000000;
            boolean wantNav = join && inputView != null && inputView.getPaddingBottom() > 0;
            float bottomRadius = RoundedCornerGeometry.bottomRadius(isDocked, topRadius);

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
                    topRadius, bottomRadius, palette.panelFill, MODE_STANDARD, density, palette.configVersion);
        } else {
            restoreRootBackgroundIfOwned();
            clearNavigationStrip();
            restoreNavigation();
        }

        updatePanelContourOverlay(keyboardRoot, w, h, topRadius, cfg, palette, density);
    }

    /**
     * Screen Glass mode: zero-bitmap true display blur behind the keyboard and joined navigation
     * bar, ultra-translucent uniform panel frost + localized header scrim, and automatic fallback
     * to a bounded public {@link ScreenFrostWindow} or dense readable tint if blur is unavailable.
     */
    private void applyScreenGlass(
            View inputView,
            View keyboardRoot,
            boolean isDocked,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            float density) {
        if (appliedMode != MODE_SCREEN) {
            transitionOutOfPreviousMode();
            appliedMode = MODE_SCREEN;
        }
        coexistingWithExternalBlur = false;

        Window window = resolveWindow(inputView);
        clearLegacyBlurBehind(window);
        registerBlurListeners(keyboardRoot);

        LiquidGlass.Look effectiveLook = cfg.effectiveGlass(keyboardRoot.getContext());
        LiquidGlass.prepareScreen(keyboardRoot, effectiveLook);

        ScreenGlassStyle.Spec spec = effectiveLook.screenSpec() != null
                ? effectiveLook.screenSpec()
                : ScreenGlassStyle.Spec.defaults();
        boolean materialDark = effectiveLook.appearanceDark();
        boolean solidTier = effectiveLook.tier() == ColorOs17Prefs.TIER_SOLID;
        int requestedBlur = spec.blurPx;

        blurSupported = isCrossWindowBlurSupported(keyboardRoot.getContext());
        boolean wantBlur = requestedBlur > 0
                && !solidTier
                && blurSupported
                && blurFailuresForToken < MAX_BLUR_FAILURES_PER_TOKEN;

        boolean join = isDocked && cfg.seamlessNavBar;
        int[] padAndBar = new int[2];
        int under = measureBottomStrip(inputView, keyboardRoot, join, padAndBar);
        int pad = padAndBar[0];
        View bar = padAndBar[1] != 0 ? findBottomBar(keyboardRoot) : null;
        int measuredBarHeight = lastBarHeight;
        int measuredBarTop = lastBarTop;
        int measuredPadBottom = lastPadBottom;

        float topRadius = cfg.panelCornerDp * density;
        float bottomRadius = RoundedCornerGeometry.bottomRadius(isDocked, topRadius);

        // First resolve an optimistic tint, install root blur (measuring actual success), then
        // fallback to bounded public ScreenFrostWindow if hidden BackgroundBlurDrawable failed.
        int initialFill = ScreenGlassStyle.resolvePanelColor(
                materialDark, spec.panelPct, requestedBlur, wantBlur, solidTier);

        usingFrostWindow = false;
        if (wantBlur) {
            applyRootGlassBackground(keyboardRoot, requestedBlur, topRadius, bottomRadius,
                    initialFill, MODE_SCREEN, density, palette.configVersion);
            if (!primaryBlurWorking) {
                // Hidden BackgroundBlurDrawable unavailable on this device: try bounded public fallback.
                keyboardRoot.getLocationInWindow(rootLoc);
                frostSlabRect.set(
                        rootLoc[0],
                        rootLoc[1],
                        rootLoc[0] + keyboardRoot.getWidth(),
                        rootLoc[1] + keyboardRoot.getHeight() + under);
                if (frostWindow == null || frostWindowHost != keyboardRoot) {
                    closeFrostWindow();
                    frostWindowHost = keyboardRoot;
                    frostWindow = new ScreenFrostWindow(keyboardRoot, () -> {
                        blurCapabilityDirty = true;
                        keyboardRoot.invalidate();
                    });
                }
                usingFrostWindow = frostWindow.request(frostSlabRect, requestedBlur, topRadius, isDocked);
            } else {
                closeFrostWindow();
            }
        } else {
            closeFrostWindow();
            applyRootGlassBackground(keyboardRoot, 0, topRadius, bottomRadius,
                    initialFill, MODE_SCREEN, density, palette.configVersion);
        }

        boolean blurActuallyWorking = wantBlur && (primaryBlurWorking || usingFrostWindow);
        int panelFill = ScreenGlassStyle.resolvePanelColor(
                materialDark, spec.panelPct, requestedBlur, blurActuallyWorking, solidTier);
        if (screenRootFrost != null) {
            screenRootFrost.setBaseColor(panelFill);
        }

        // Exact non-overlapping dual-host seamless bottom navigation bar (zero double-compositing!)
        int navBlurPx = (wantBlur && primaryBlurWorking && !usingFrostWindow) ? requestedBlur : 0;
        if (join && bar != null) {
            // Keep Android 14 DecorView navigationBarBackground alive with 1/255 alpha sentinel FIRST,
            // and clear divider color so Android never wraps/casts over our custom background.
            if (window != null) {
                joinNavigation(window, NAV_BAR_SENTINEL_COLOR, !materialDark);
            }
            if (bar.isAttachedToWindow() && bar.getVisibility() == View.VISIBLE) {
                installScreenNavBar(bar, navBlurPx, panelFill);
                lastBarHeight = measuredBarHeight;
                lastBarTop = measuredBarTop;
            } else {
                restoreGlassBar();
            }
            // Only fill any non-overlapping gap between rootBottom and barTop
            if (pad > 0 && inputView != null) {
                int padStart = inputLoc[1] + inputView.getHeight() - pad;
                int padEnd = inputLoc[1] + inputView.getHeight();
                NavStripGeometry.Interval gap = NavStripGeometry.computePaddingStrip(
                        rootLoc[1] + keyboardRoot.getHeight(), padStart, padEnd, true, measuredBarTop, true);
                if (gap != null) {
                    updateScreenPaddingStrip(inputView, gap.start - inputLoc[1], gap.end - inputLoc[1],
                            navBlurPx, panelFill);
                    lastPadBottom = measuredPadBottom;
                } else {
                    clearNavigationStrip();
                    lastPadBottom = measuredPadBottom;
                }
            } else {
                clearNavigationStrip();
                lastPadBottom = measuredPadBottom;
            }
        } else if (join && pad > 0 && inputView != null) {
            restoreGlassBar();
            lastBarHeight = 0;
            lastBarTop = Integer.MIN_VALUE;
            int padStart = inputLoc[1] + inputView.getHeight() - pad;
            int padEnd = inputLoc[1] + inputView.getHeight();
            NavStripGeometry.Interval strip = NavStripGeometry.computePaddingStrip(
                    rootLoc[1] + keyboardRoot.getHeight(), padStart, padEnd, false, 0, true);
            if (strip != null) {
                updateScreenPaddingStrip(inputView, strip.start - inputLoc[1], strip.end - inputLoc[1],
                        navBlurPx, panelFill);
                lastPadBottom = measuredPadBottom;
                if (window != null) joinNavigation(window, Color.TRANSPARENT, !materialDark);
            } else {
                clearNavigationStrip();
                lastPadBottom = measuredPadBottom;
                if (window != null) joinNavigation(window, Color.TRANSPARENT, !materialDark);
            }
        } else {
            restoreGlassBar();
            clearNavigationStrip();
            lastBarHeight = 0;
            lastBarTop = Integer.MIN_VALUE;
            lastPadBottom = measuredPadBottom;
            if (join && window != null) {
                joinNavigation(window, panelFill, !materialDark);
            } else {
                restoreNavigation();
            }
        }

        updatePanelContourOverlay(keyboardRoot, keyboardRoot.getWidth(), keyboardRoot.getHeight(),
                topRadius, cfg, palette, density);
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
        if (appliedMode != MODE_LIVE_SILK) {
            transitionOutOfPreviousMode();
            appliedMode = MODE_LIVE_SILK;
        }
        closeFrostWindow();
        coexistingWithExternalBlur = false;

        Window window = resolveWindow(inputView);
        clearLegacyBlurBehind(window);
        registerBlurListeners(keyboardRoot);

        int effectiveBlurRadius = cfg.glass.liveBlurPx();
        blurSupported = isCrossWindowBlurSupported(keyboardRoot.getContext());
        boolean wantBlur = effectiveBlurRadius > 0
                && cfg.effectiveTier(keyboardRoot.getContext()) != ColorOs17Prefs.TIER_SOLID
                && blurSupported
                && blurFailuresForToken < MAX_BLUR_FAILURES_PER_TOKEN;

        boolean join = isDocked && cfg.seamlessNavBar;
        int[] padAndBar = new int[2];
        int under = measureBottomStrip(inputView, keyboardRoot, join, padAndBar);
        int pad = padAndBar[0];
        View bar = padAndBar[1] != 0 ? findBottomBar(keyboardRoot) : null;
        int measuredBarHeight = lastBarHeight;
        int measuredBarTop = lastBarTop;
        int measuredPadBottom = lastPadBottom;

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
        float bottomRadius = RoundedCornerGeometry.bottomRadius(isDocked, topRadius);

        applyRootGlassBackground(
                keyboardRoot,
                wantBlur ? effectiveBlurRadius : 0,
                topRadius,
                bottomRadius,
                fallback,
                MODE_LIVE_SILK,
                density,
                palette.configVersion);

        if (join && bar != null) {
            if (window != null) {
                joinNavigation(window, fallback, !palette.dark);
            }
            installLiveNavBar(bar, wantBlur ? effectiveBlurRadius : 0, fallback, density, palette.configVersion);
            lastBarHeight = measuredBarHeight;
            lastBarTop = measuredBarTop;
            if (pad > 0 && inputView != null) {
                int padStart = inputLoc[1] + inputView.getHeight() - pad;
                int padEnd = inputLoc[1] + inputView.getHeight();
                NavStripGeometry.Interval gap = NavStripGeometry.computePaddingStrip(
                        rootLoc[1] + keyboardRoot.getHeight(), padStart, padEnd, true, measuredBarTop, true);
                if (gap != null) {
                    updateLivePaddingStrip(inputView, gap.start - inputLoc[1], gap.end - inputLoc[1],
                            wantBlur ? effectiveBlurRadius : 0, fallback, density, palette.configVersion, true);
                    lastPadBottom = measuredPadBottom;
                } else {
                    clearNavigationStrip();
                    lastPadBottom = measuredPadBottom;
                }
            } else {
                clearNavigationStrip();
                lastPadBottom = measuredPadBottom;
            }
        } else if (join && pad > 0 && inputView != null) {
            restoreGlassBar();
            lastBarHeight = 0;
            lastBarTop = Integer.MIN_VALUE;
            navStripJoined = updateNavigationStrip(
                    inputView,
                    wantBlur ? effectiveBlurRadius : 0,
                    fallback,
                    true,
                    density,
                    palette.configVersion);
            lastPadBottom = measuredPadBottom;
            if (window != null) {
                joinNavigation(window, Color.TRANSPARENT, !palette.dark);
            }
        } else {
            restoreGlassBar();
            clearNavigationStrip();
            lastBarHeight = 0;
            lastBarTop = Integer.MIN_VALUE;
            lastPadBottom = measuredPadBottom;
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
     * Opaque Picture &amp; Optical Silk mode: refracting backdrop continues seamlessly through
     * Android 14's navigationBarBackground AND/OR Android 15's InputView bottom padding with AGSL mist.
     */
    private void applyPicture(
            View inputView,
            View root,
            boolean isDocked,
            ColorOs17Prefs.Config cfg,
            ColorOs17Palette palette,
            float density) {
        if (appliedMode != MODE_PICTURE || picture == null || pictureRoot != root) {
            transitionOutOfPreviousMode();
            appliedMode = MODE_PICTURE;
            pictureRoot = root;
            pictureOriginal = root.getBackground();
            originalRootOutlineProvider = root.getOutlineProvider();
            originalRootClipToOutline = root.getClipToOutline();
            picture = new GlassGroundDrawable(root, density, false);
        }
        closeFrostWindow();
        unregisterBlurListeners();
        coexistingWithExternalBlur = false;

        boolean join = isDocked && cfg.seamlessNavBar;
        int[] padAndBar = new int[2];
        int under = measureBottomStrip(inputView, root, join, padAndBar);
        int pad = padAndBar[0];
        View bar = padAndBar[1] != 0 ? findBottomBar(root) : null;
        int measuredBarHeight = lastBarHeight;
        int measuredBarTop = lastBarTop;
        int measuredPadBottom = lastPadBottom;
        float topRadius = cfg.panelCornerDp * density;
        float bottomRadius = RoundedCornerGeometry.bottomRadius(isDocked, topRadius);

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
        // Keep the drawable's own silhouette rounded as well as the View outline. Some Gboard
        // containers reset clipToOutline during layout, while the background drawable remains.
        picture.setCornerRadii(topRadius, bottomRadius);
        picture.update(calmTo, fallback, palette.configVersion);

        Window window = resolveWindow(inputView);
        if (join && bar != null) {
            if (window != null) joinNavigation(window, fallback | 0xFF000000, !palette.dark);
            installPictureNavBar(bar, fallback, density, palette.configVersion);
            lastBarHeight = measuredBarHeight;
            lastBarTop = measuredBarTop;
            if (pad > 0 && inputView != null) {
                int padStart = inputLoc[1] + inputView.getHeight() - pad;
                int padEnd = inputLoc[1] + inputView.getHeight();
                NavStripGeometry.Interval gap = NavStripGeometry.computePaddingStrip(
                        rootLoc[1] + root.getHeight(), padStart, padEnd, true, measuredBarTop, true);
                if (gap != null) {
                    updatePicturePaddingStrip(inputView, gap.start - inputLoc[1], gap.end - inputLoc[1],
                            fallback, density, palette.configVersion);
                    lastPadBottom = measuredPadBottom;
                } else {
                    clearNavigationStrip();
                    lastPadBottom = measuredPadBottom;
                }
            } else {
                clearNavigationStrip();
                lastPadBottom = measuredPadBottom;
            }
        } else if (join && pad > 0 && inputView != null) {
            restoreGlassBar();
            lastBarHeight = 0;
            lastBarTop = Integer.MIN_VALUE;
            updatePicturePaddingStrip(inputView, inputView.getHeight() - pad, inputView.getHeight(),
                    fallback, density, palette.configVersion);
            lastPadBottom = measuredPadBottom;
            if (window != null) joinNavigation(window, Color.TRANSPARENT, !palette.dark);
        } else {
            restoreGlassBar();
            clearNavigationStrip();
            lastBarHeight = 0;
            lastBarTop = Integer.MIN_VALUE;
            lastPadBottom = measuredPadBottom;
            if (join && window != null) joinNavigation(window, fallback | 0xFF000000, !palette.dark);
            else restoreNavigation();
        }

        applyRoundedClipOutline(root, topRadius, bottomRadius);
        updatePanelContourOverlay(root, root.getWidth(), root.getHeight(),
                topRadius, cfg, palette, density);
    }

    private void transitionOutOfPreviousMode() {
        closeFrostWindow();
        restoreGlassBar();
        clearNavigationStrip();
        restoreNavigation();
        clearPicture();
        restoreRootBackgroundIfOwned();
        appliedMode = MODE_NONE;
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
                        blurFailuresForToken++;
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

    /**
     * Installs uniform Screen Glass tint + live blur on Android 14's DecorView navigationBarBackground.
     * Uses {@link ScreenFrostDrawable} (not bare {@link ColorDrawable}) so DecorView cannot silently recolor it.
     */
    private void installScreenNavBar(View bar, int blurRadiusPx, int panelFill) {
        boolean recreate = (bar != glassBarHost)
                || (glassBarScreenTint == null)
                || (blurRadiusPx > 0 && glassBarBlurDrawable == null)
                || (blurRadiusPx <= 0 && glassBarBlurDrawable != null)
                || (bar.getBackground() != glassBarInstalled);
        if (recreate) {
            restoreGlassBar();
            glassBarHost = bar;
            glassBarOriginal = bar.getBackground();
            glassBarScreenTint = new ScreenFrostDrawable(panelFill);
            if (blurRadiusPx > 0) {
                Drawable blur = createBackgroundBlurDrawable(bar, blurRadiusPx, 0f, 0f, 0f, 0f);
                if (blur != null) {
                    glassBarBlurDrawable = blur;
                    SafeBlurLayerDrawable layer = new SafeBlurLayerDrawable(blur, glassBarScreenTint);
                    layer.setBlurFailureListener(err -> {
                        blurFailuresForToken++;
                        bar.post(this::restoreGlassBar);
                    });
                    glassBarInstalled = layer;
                } else {
                    glassBarInstalled = glassBarScreenTint;
                }
            } else {
                glassBarInstalled = glassBarScreenTint;
            }
            bar.setBackground(glassBarInstalled);
            if (glassBarBlurDrawable != null) scheduleFirstBlurCommit(bar);
        } else {
            if (glassBarBlurDrawable != null && blurRadiusPx > 0) {
                configureBlurDrawable(glassBarBlurDrawable, blurRadiusPx, 0f, 0f, 0f, 0f);
            }
            glassBarScreenTint.setBaseColor(panelFill);
        }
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
        glassBarScreenTint = null;
    }

    /** How far down icons and suggestions lie on the picture itself, without a key under them. */
    public void setCalm(float to, boolean lightInk, int version) {
        setCalm(to, lightInk, version, false, null, 3f);
    }

    /**
     * Updates localized header mist / scrim for both Picture/Optical Silk and Screen Glass modes
     * (including Rambler active header boost and Emoji/GIF/Clipboard/Toolbox dense pages).
     */
    public void setCalm(
            float to,
            boolean dark,
            int version,
            boolean ramblerActive,
            ColorOs17Prefs.Config cfg,
            float density) {
        calmTo = to;
        if (appliedMode == MODE_SCREEN && screenRootFrost != null) {
            ScreenGlassStyle.Spec spec = (cfg != null && cfg.glass != null && cfg.glass.screenSpec() != null)
                    ? cfg.glass.screenSpec()
                    : ScreenGlassStyle.Spec.defaults();
            boolean densePage = to >= GlassGroundDrawable.WHOLE * 0.5f;
            float scrimAlpha = ScreenGlassStyle.resolveScrimOpacity(dark, spec, densePage, ramblerActive);
            int scrimRgb = dark ? ScreenGlassStyle.PANEL_RGB_DARK : ScreenGlassStyle.PANEL_RGB_LIGHT;
            screenRootFrost.updateScrim(to, scrimRgb, scrimAlpha, spec.fadeDp * Math.max(1f, density));
            return;
        }
        if (picture != null && pictureRoot != null) {
            LiquidGlass.setFootY(pictureRoot, lastFootY);
            int fb = GlassTone.readable(LiquidGlass.average(), dark);
            picture.update(to, fb, version);
            if (pictureStrip != null) pictureStrip.update(0f, fb, version);
            if (glassBarGround != null && appliedMode == MODE_PICTURE) glassBarGround.update(0f, fb, version);
        }
    }

    private void clearPicture() {
        if (picture == null) return;
        View root = pictureRoot;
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
            int targetMode,
            float density,
            int version) {
        Object token = root.getWindowToken();
        boolean modeLayerMismatch = (targetMode == MODE_LIVE_SILK && liveRootSheet == null)
                || (targetMode == MODE_SCREEN && screenRootFrost == null)
                || (targetMode == MODE_STANDARD && panelTintDrawable == null);
        boolean rootChanged = (blurRoot != root)
                || modeLayerMismatch
                || (token != null && blurWindowToken != null && token != blurWindowToken)
                || (compositeBackground != null && root.getBackground() != compositeBackground);

        if (rootChanged) {
            restoreRootBackgroundIfOwned();
            blurRoot = root;
            blurWindowToken = token;
            originalRootBackground = root.getBackground();
            originalRootOutlineProvider = root.getOutlineProvider();
            originalRootClipToOutline = root.getClipToOutline();
            firstCommitScheduled = false;
        }

        // Cache the effective radii so a resize that changes the clamp refreshes the blur too.
        topRadius = RoundedCornerGeometry.clampRadius(root.getWidth(), root.getHeight(), topRadius);
        bottomRadius = RoundedCornerGeometry.clampRadius(root.getWidth(), root.getHeight(), bottomRadius);
        Drawable topLayer;
        if (targetMode == MODE_LIVE_SILK) {
            if (liveRootSheet == null) {
                liveRootSheet = new GlassGroundDrawable(root, density, true);
            }
            liveRootSheet.setCornerRadii(topRadius, bottomRadius);
            liveRootSheet.update(0f, panelFill, version);
            topLayer = liveRootSheet;
        } else if (targetMode == MODE_SCREEN) {
            if (screenRootFrost == null) {
                screenRootFrost = new ScreenFrostDrawable(panelFill);
            } else {
                screenRootFrost.setBaseColor(panelFill);
            }
            screenRootFrost.setCornerRadii(topRadius, bottomRadius);
            topLayer = screenRootFrost;
        } else {
            if (panelTintDrawable == null) {
                panelTintDrawable = new GradientDrawable();
                panelTintDrawable.setShape(GradientDrawable.RECTANGLE);
            }
            if (appliedPanelFill != panelFill
                    || Math.abs(appliedTopRadius - topRadius) >= 0.25f
                    || Math.abs(appliedBottomRadius - bottomRadius) >= 0.25f) {
                panelTintDrawable.setColor(panelFill);
                panelTintDrawable.setCornerRadii(RoundedCornerGeometry.radii(
                        root.getWidth(), root.getHeight(), topRadius, bottomRadius));
                appliedPanelFill = panelFill;
            }
            topLayer = panelTintDrawable;
        }

        primaryBlurWorking = false;
        if (blurRadiusPx > 0) {
            if (rawBlurDrawable == null) {
                rawBlurDrawable = createBackgroundBlurDrawable(root, blurRadiusPx,
                        topRadius, topRadius, bottomRadius, bottomRadius);
            }
            if (rawBlurDrawable != null) {
                if (compositeBackground == null || compositeBackground.getTintLayer() != topLayer) {
                    compositeBackground = new SafeBlurLayerDrawable(rawBlurDrawable, topLayer);
                    compositeBackground.setBlurFailureListener(err -> {
                        blurFailuresForToken++;
                        primaryBlurWorking = false;
                        blurCapabilityDirty = true;
                        Log.w(TAG, "BackgroundBlurDrawable draw failed; falling back", err);
                        root.post(this::restoreRootBackgroundIfOwned);
                    });
                }
                boolean configured = true;
                if (appliedBlurRadius != blurRadiusPx
                        || Math.abs(appliedTopRadius - topRadius) >= 0.25f
                        || Math.abs(appliedBottomRadius - bottomRadius) >= 0.25f) {
                    configured = configureBlurDrawable(rawBlurDrawable, blurRadiusPx,
                            topRadius, topRadius, bottomRadius, bottomRadius);
                    if (configured) {
                        compositeBackground.setCornerRadii(topRadius, topRadius, bottomRadius, bottomRadius);
                        appliedBlurRadius = blurRadiusPx;
                        appliedTopRadius = topRadius;
                        appliedBottomRadius = bottomRadius;
                    }
                }
                if (configured) {
                    primaryBlurWorking = true;
                    if (root.getBackground() != compositeBackground) {
                        root.setBackground(compositeBackground);
                        scheduleFirstBlurCommit(root);
                    }
                } else {
                    try {
                        rawBlurDrawable.setVisible(false, false);
                    } catch (Throwable ignored) {
                    }
                    rawBlurDrawable = null;
                    compositeBackground = null;
                    appliedBlurRadius = -1;
                    if (root.getBackground() != topLayer) {
                        root.setBackground(topLayer);
                    }
                    appliedTopRadius = topRadius;
                    appliedBottomRadius = bottomRadius;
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
        int width = root.getWidth();
        int height = root.getHeight();
        final float tr = RoundedCornerGeometry.clampRadius(width, height, topRadius);
        final float br = RoundedCornerGeometry.clampRadius(width, height, bottomRadius);
        if (tr <= 0.5f && br <= 0.5f) {
            if (root.getOutlineProvider() instanceof PanelClipOutlineProvider) {
                root.setOutlineProvider(originalRootOutlineProvider);
                root.setClipToOutline(originalRootClipToOutline);
            }
            return;
        }
        if (!(root.getOutlineProvider() instanceof PanelClipOutlineProvider existing)
                || Math.abs(existing.topR - tr) >= 0.25f
                || Math.abs(existing.botR - br) >= 0.25f) {
            root.setOutlineProvider(new PanelClipOutlineProvider(tr, br));
            root.setClipToOutline(true);
            root.invalidateOutline();
        } else if (!root.getClipToOutline()) {
            // Gboard can reset clipToOutline while retaining the provider instance.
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
                RoundedCornerGeometry.clampRadius(width, height, topRadius),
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

    private void updateScreenPaddingStrip(View inputView, int top, int bottom, int blurRadiusPx, int panelFill) {
        try {
            int w = inputView.getWidth();
            if (w <= 0 || bottom <= top) {
                clearNavigationStrip();
                return;
            }
            Object token = inputView.getWindowToken();
            boolean wantBlur = blurRadiusPx > 0;
            boolean recreate = (navInputView != inputView)
                    || (token != null && navWindowToken != null && token != navWindowToken)
                    || (navScreenTint == null)
                    || (wantBlur && navRawBlurDrawable == null)
                    || (!wantBlur && navRawBlurDrawable != null);

            Rect next = new Rect(0, top, w, bottom);
            if (recreate) {
                clearNavigationStrip();
                Drawable blur = wantBlur ? createBackgroundBlurDrawable(inputView, blurRadiusPx, 0f, 0f, 0f, 0f) : null;
                navInputView = inputView;
                navWindowToken = token;
                navOriginalWillNotDraw = inputView.willNotDraw();
                navRawBlurDrawable = blur;
                navScreenTint = new ScreenFrostDrawable(panelFill);
                if (blur != null) {
                    navOverlayDrawable = new SafeBlurLayerDrawable(blur, navScreenTint);
                    navOverlayDrawable.setBlurFailureListener(err -> {
                        blurFailuresForToken++;
                        inputView.post(this::clearNavigationStrip);
                    });
                    navBounds.set(next);
                    navOverlayDrawable.setBounds(navBounds);
                    navBlurRadius = blurRadiusPx;
                    inputView.getOverlay().add(navOverlayDrawable);
                    scheduleFirstBlurCommit(inputView);
                } else {
                    navBounds.set(next);
                    navScreenTint.setBounds(navBounds);
                    inputView.getOverlay().add(navScreenTint);
                }
            }
            if (!inputView.willNotDraw()) {
                inputView.setWillNotDraw(true);
            }
            navScreenTint.setBaseColor(panelFill);
            if (!navBounds.equals(next)) {
                navBounds.set(next);
                if (navOverlayDrawable != null) navOverlayDrawable.setBounds(navBounds);
                else navScreenTint.setBounds(navBounds);
            }
            if (navRawBlurDrawable != null && navBlurRadius != blurRadiusPx && blurRadiusPx > 0) {
                if (configureBlurDrawable(navRawBlurDrawable, blurRadiusPx, 0f, 0f, 0f, 0f)) {
                    navBlurRadius = blurRadiusPx;
                }
            }
        } catch (Throwable ignored) {
            clearNavigationStrip();
        }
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
                if (!liveSheet && wantBlur && blur == null) return false;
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
                        blurFailuresForToken++;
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
                else if (navTintDrawable != null) navTintDrawable.setBounds(navBounds);
            }
            if (navRawBlurDrawable != null && navBlurRadius != blurRadiusPx && blurRadiusPx > 0) {
                if (configureBlurDrawable(navRawBlurDrawable, blurRadiusPx, 0f, 0f, 0f, 0f)) {
                    navBlurRadius = blurRadiusPx;
                }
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
            if (navInputView != inputView || navTintDrawable == null || navOverlayDrawable != null
                    || navLiveSheet != null || navScreenTint != null) {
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
            if (Build.VERSION.SDK_INT >= 28) {
                savedNavDividerColor = window.getNavigationBarDividerColor();
                hasSavedNavDivider = true;
            } else {
                hasSavedNavDivider = false;
            }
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
        if (Build.VERSION.SDK_INT >= 28 && window.getNavigationBarDividerColor() != Color.TRANSPARENT) {
            window.setNavigationBarDividerColor(Color.TRANSPARENT);
        }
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
            if (hasSavedNavDivider && Build.VERSION.SDK_INT >= 28) {
                ownedWindow.setNavigationBarDividerColor(savedNavDividerColor);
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
        hasSavedNavDivider = false;
        hasSavedAppearance = false;
    }

    /**
     * Registers API 31+ {@link WindowManager#addCrossWindowBlurEnabledListener} + best-effort
     * {@code ViewRootImpl$SurfaceChangedCallback} so Battery Saver / dev-option blur toggles and
     * surface recreations immediately rebuild blur without restarting Gboard.
     */
    private void registerBlurListeners(View host) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || host == null) return;
        if (blurEnabledListener == null) {
            try {
                WindowManager wm = host.getContext().getSystemService(WindowManager.class);
                if (wm != null) {
                    lastBlurEnabled = wm.isCrossWindowBlurEnabled();
                    final View weakAnchor = host;
                    Consumer<Boolean> listener = enabled -> {
                        boolean next = Boolean.TRUE.equals(enabled);
                        if (next == lastBlurEnabled) return;
                        lastBlurEnabled = next;
                        blurFailuresForToken = 0;
                        blurCapabilityDirty = true;
                        resetRawBlurDrawables();
                        closeFrostWindow();
                        if (weakAnchor.isAttachedToWindow()) {
                            weakAnchor.invalidate();
                            View rv = weakAnchor.getRootView();
                            if (rv != null) rv.invalidate();
                        }
                    };
                    wm.addCrossWindowBlurEnabledListener(host.getContext().getMainExecutor(), listener);
                    blurListenerWm = wm;
                    blurEnabledListener = listener;
                }
            } catch (Throwable ignored) {
            }
        }
        if (surfaceCallbackProxy == null || surfaceCallbackHost != host) {
            unregisterSurfaceCallback();
            try {
                ensureHiddenApiReady();
                Object vri = View.class.getDeclaredMethod("getViewRootImpl").invoke(host);
                if (vri != null) {
                    Class<?> iface = Class.forName("android.view.ViewRootImpl$SurfaceChangedCallback");
                    Method add = vri.getClass().getDeclaredMethod("addSurfaceChangedCallback", iface);
                    add.setAccessible(true);
                    Object proxy = Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface},
                            (p, m, args) -> {
                                String name = m.getName();
                                if ("surfaceCreated".equals(name) || "surfaceReplaced".equals(name) || "surfaceDestroyed".equals(name)) {
                                    host.post(() -> {
                                        blurFailuresForToken = 0;
                                        blurCapabilityDirty = true;
                                        resetRawBlurDrawables();
                                        if (host.isAttachedToWindow()) host.invalidate();
                                    });
                                }
                                return null;
                            });
                    add.invoke(vri, proxy);
                    surfaceCallbackHost = host;
                    surfaceCallbackViewRoot = vri;
                    surfaceCallbackProxy = proxy;
                }
            } catch (Throwable ignored) {
                // Public lifecycle + cross-window listener remain authoritative if hidden callback unavailable.
            }
        }
    }

    private void unregisterBlurListeners() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurListenerWm != null && blurEnabledListener != null) {
            try {
                blurListenerWm.removeCrossWindowBlurEnabledListener(blurEnabledListener);
            } catch (Throwable ignored) {
            }
        }
        blurListenerWm = null;
        blurEnabledListener = null;
        unregisterSurfaceCallback();
    }

    private void unregisterSurfaceCallback() {
        if (surfaceCallbackViewRoot != null && surfaceCallbackProxy != null) {
            try {
                Class<?> iface = Class.forName("android.view.ViewRootImpl$SurfaceChangedCallback");
                Method rem = surfaceCallbackViewRoot.getClass().getDeclaredMethod("removeSurfaceChangedCallback", iface);
                rem.setAccessible(true);
                rem.invoke(surfaceCallbackViewRoot, surfaceCallbackProxy);
            } catch (Throwable ignored) {
            }
        }
        surfaceCallbackHost = null;
        surfaceCallbackViewRoot = null;
        surfaceCallbackProxy = null;
    }

    private void resetRawBlurDrawables() {
        if (rawBlurDrawable != null) {
            try {
                rawBlurDrawable.setVisible(false, false);
            } catch (Throwable ignored) {
            }
            rawBlurDrawable = null;
            compositeBackground = null;
            appliedBlurRadius = -1;
            primaryBlurWorking = false;
        }
        if (navRawBlurDrawable != null) {
            clearNavigationStrip();
        }
        if (glassBarBlurDrawable != null) {
            restoreGlassBar();
        }
    }

    private void closeFrostWindow() {
        usingFrostWindow = false;
        if (frostWindow != null) {
            frostWindow.close();
            frostWindow = null;
        }
        frostWindowHost = null;
    }

    /** Suspends transient Screen Glass blur resources (bounded fallback window & listeners) while IME is hidden. */
    public void suspendForHide() {
        closeFrostWindow();
        unregisterBlurListeners();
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
        closeFrostWindow();
        unregisterBlurListeners();
        restoreGlassBar();
        restoreNavigation();
        clearPanelContourOverlay();
        clearPicture();
        clearNavigationStrip();
        restoreRootBackgroundIfOwned();
        coexistingWithExternalBlur = false;
        appliedMode = MODE_NONE;
        lastBarHeight = -1;
        lastBarTop = Integer.MIN_VALUE;
        lastPadBottom = -1;
        blurCapabilityDirty = false;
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
                if (navScreenTint != null) navInputView.getOverlay().remove(navScreenTint);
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
        navScreenTint = null;
        navLiveSheet = null;
        navBlurRadius = -1;
        navBounds.setEmpty();
        navStripJoined = false;
    }

    private void restoreRootBackgroundIfOwned() {
        if (blurRoot != null) {
            try {
                Drawable current = blurRoot.getBackground();
                if (current == compositeBackground || current == panelTintDrawable
                        || current == liveRootSheet || current == screenRootFrost) {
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
        screenRootFrost = null;
        primaryBlurWorking = false;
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
            if (!configureBlurDrawable(drawable, radiusPx, tl, tr, bl, br)) {
                try {
                    drawable.setVisible(false, false);
                } catch (Throwable ignored) {
                }
                return null;
            }
            drawable.setVisible(true, false);
            return drawable;
        } catch (Throwable err) {
            Log.w(TAG, "createBackgroundBlurDrawable unavailable: " + err.getClass().getSimpleName());
            return null;
        }
    }

    private static boolean configureBlurDrawable(
            Drawable drawable, int radiusPx, float tl, float tr, float bl, float br) {
        if (drawable == null) return false;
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
            return true;
        } catch (Throwable err) {
            Log.w(TAG, "configureBlurDrawable failed: " + err.getClass().getSimpleName());
            return false;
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
            // Older Android versions cannot clip arbitrary paths. Keep the lower arc
            // below the view to preserve a straight edge on docked keyboards.
            if (Build.VERSION.SDK_INT < 33) {
                float radius = RoundedCornerGeometry.clampRadius(w, h, topR);
                int extra = botR <= 0.5f ? (int) Math.ceil(radius) : 0;
                outline.setRoundRect(0, 0, w, h + extra, radius);
                return;
            }
            Path outlinePath = new Path();
            outlinePath.addRoundRect(
                    new RectF(0f, 0f, w, h),
                    RoundedCornerGeometry.radii(w, h, topR, botR),
                    Path.Direction.CW);
            outline.setPath(outlinePath);
        }
    }
}
