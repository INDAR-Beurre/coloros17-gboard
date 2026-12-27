package dev.coloros17.gboard.extension.settings;

import static dev.coloros17.gboard.extension.theme.Spacing.*;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.List;

import dev.coloros17.gboard.extension.blur.ColorOs17BlurController;
import dev.coloros17.gboard.extension.drawable.CouiGlassKeyDrawable;
import dev.coloros17.gboard.extension.drawable.CouiVectorIcons;
import dev.coloros17.gboard.extension.glass.GlassPictures;
import dev.coloros17.gboard.extension.glass.GlassTone;
import dev.coloros17.gboard.extension.glass.ScreenGlassStyle;
import dev.coloros17.gboard.extension.motion.OplusHaptics;
import dev.coloros17.gboard.extension.offline.OfflineSettings;
import dev.coloros17.gboard.extension.theme.ColorOs17Palette;
import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;
import dev.coloros17.gboard.extension.theme.CouiTypefaceLoader;
import dev.coloros17.gboard.extension.theme.HctColorUtil;

/**
 * Unified "UI & Patches" Settings hub for Gboard with a 3-way keyboard theme switcher
 * (Default Gboard UI, ColorOS 17 UI, Liquid Glass) and a full dedicated settings screen
 * for each theme, plus Voice / Rambler, Clipboard, and Extra Patches.
 *
 * <p>Liquid Glass settings mirror Panta-Morphe's GlassActivity controls (per-picture saved
 * framing, Clear/Hybrid/Frosted optical presets, refraction bend, rim bevel, blur, chromatic
 * fringe, milk, vibrancy, dome magnification, specular shine, press glow, press pull, top/bottom
 * AGSL mist & fade, popup mist/blur, 10 letter inks + signed glass tone, picture-extracted
 * harmonious accents, and iOS 26-style Live Glass backdrop controls) with a pinned live keyboard
 * preview bar so every slider updates the visible keyboard immediately.
 */
public final class ColorOs17SettingsActivity extends Activity {
    private static final int PAGE_HOME = 0;
    private static final int PAGE_LIQUID_GLASS = 1;
    private static final int PAGE_COLOROS = 2;
    private static final int PAGE_DEFAULT_GBOARD = 3;
    private static final int PAGE_VOICE = 4;

    private static final String STATE_PAGE = "ui_patches_page";
    private static final int PICK_GLASS_PHOTO = 0x4718;

    private static final String PATCHES_ACTIVITY =
            "dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsActivity";
    private static final String PATCHES_NAV_EXTRA =
            "dev.jason.gboardpatches.extension.extra.PATCHES_NAVIGATION_PATH";
    private static final String FEATURE_AI_VOICE_GROUP =
            "dev.jason.gboardpatches.extension.keyboard.GboardAiVoiceSettingsGroupFeature";
    private static final String FEATURE_ADVANCED_VOICE =
            "dev.jason.gboardpatches.extension.advancedvoice.GboardAdvancedVoiceSettingsFeature";
    private static final String FEATURE_CLIPBOARD =
            "dev.jason.gboardpatches.extension.clipboard.GboardClipboardSettingsFeature";

    private static final String[] GLASS_KIND_NAMES = {"Clear", "Hybrid", "Frosted"};

    private static final int[] CUSTOM_SWATCHES = {
            0xFFFF2E93, // Rose Pink
            0xFF0080FF, // ColorOS Blue
            0xFF8B5CF6, // Electric Violet
            0xFF00C27A, // Emerald
            0xFFFF9800, // Warm Amber
            0xFFFF453A  // Crimson Coral
    };

    private OfflineSettings offlineSettings;
    private int currentPage = PAGE_HOME;
    private boolean importingPhoto;
    private Object backInvokedCallback;
    private boolean backCallbackRegistered;

    private float density;
    private boolean uiDark;
    private int accentColor;
    private Typeface fontRegular;
    private Typeface fontMedium;
    private Typeface fontSemiBold;

    private FrameLayout windowContainer;
    private ScreenPreviewBackdropView previewBackdrop;
    private LinearLayout rootLayout;
    private FrameLayout topBarHost;
    private ScrollView scrollView;
    private LinearLayout contentColumn;
    private LinearLayout pinnedInputHost;
    private EditText pinnedInput;
    private boolean screenPreviewActive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            currentPage = savedInstanceState.getInt(STATE_PAGE, PAGE_HOME);
        }
        Window win = getWindow();
        if (win != null) {
            win.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                            | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }
        density = getResources().getDisplayMetrics().density;
        fontRegular = CouiTypefaceLoader.getKeyTypeface();
        fontMedium = CouiTypefaceLoader.getUiMedium();
        fontSemiBold = CouiTypefaceLoader.getUiSemiBold();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback = (OnBackInvokedCallback) () -> {
                if (currentPage != PAGE_HOME) {
                    navigateTo(PAGE_HOME);
                } else {
                    finish();
                }
            };
        }
        initShell();
        renderCurrentPage(0);
    }

    @Override
    protected void onDestroy() {
        syncBackCallback(false);
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PAGE, currentPage);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentPage == PAGE_HOME && contentColumn != null) {
            rebuildUi(true);
        }
    }

    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (currentPage != PAGE_HOME) {
            navigateTo(PAGE_HOME);
        } else {
            super.onBackPressed();
        }
    }

    private void syncBackCallback(boolean intercept) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || !(backInvokedCallback instanceof OnBackInvokedCallback cb)) {
            return;
        }
        try {
            if (intercept && !backCallbackRegistered) {
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
                backCallbackRegistered = true;
            } else if (!intercept && backCallbackRegistered) {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(cb);
                backCallbackRegistered = false;
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_GLASS_PHOTO) {
            if (result == RESULT_OK && data != null && data.getData() != null) {
                importGlassPhoto(data.getData());
            }
            return;
        }
        if (offlineSettings != null) {
            offlineSettings.onActivityResult(request, result, data);
        }
    }

    private void importGlassPhoto(Uri uri) {
        if (importingPhoto) return;
        importingPhoto = true;
        Toast.makeText(this, "Preparing photo…", Toast.LENGTH_SHORT).show();
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                GlassPictures.importPhoto(app, uri);
                runOnUiThread(() -> {
                    importingPhoto = false;
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Photo added to Liquid Glass", Toast.LENGTH_SHORT).show();
                        rebuildUi(true);
                    }
                });
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> {
                    importingPhoto = false;
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Could not load that image", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }, "glass-photo-import").start();
    }

    private void navigateTo(int page) {
        currentPage = page;
        renderCurrentPage(0);
    }

    private void rebuildUi(boolean preserveScroll) {
        int scrollY = (preserveScroll && scrollView != null) ? scrollView.getScrollY() : 0;
        renderCurrentPage(scrollY);
    }

    private void initShell() {
        windowContainer = new FrameLayout(this);

        previewBackdrop = new ScreenPreviewBackdropView(this, density);
        previewBackdrop.setVisibility(View.GONE);
        windowContainer.addView(previewBackdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setFitsSystemWindows(true);

        topBarHost = new FrameLayout(this);
        rootLayout.addView(topBarHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);

        contentColumn = new LinearLayout(this);
        contentColumn.setOrientation(LinearLayout.VERTICAL);
        contentColumn.setPadding(dp(INSET), dp(6), dp(INSET), dp(20));
        scrollView.addView(contentColumn, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rootLayout.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Persistent pinned live keyboard input bar (stays focused across UI rebuilds!)
        pinnedInputHost = new LinearLayout(this);
        pinnedInputHost.setOrientation(LinearLayout.VERTICAL);
        pinnedInputHost.setPadding(dp(INSET), dp(8), dp(INSET), dp(10));

        pinnedInput = new EditText(this);
        pinnedInput.setHint("Try the keyboard here…");
        pinnedInput.setSingleLine(true);
        pinnedInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pinnedInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        pinnedInput.setTypeface(fontRegular);
        pinnedInput.setPadding(dp(16), dp(11), dp(16), dp(11));
        pinnedInputHost.addView(pinnedInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rootLayout.addView(pinnedInputHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        windowContainer.addView(rootLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowContainer.setOnApplyWindowInsetsListener((v, insets) -> {
                if (screenPreviewActive) {
                    android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                    android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                    int bottomPad = Math.max(bars.bottom, ime.bottom);
                    rootLayout.setPadding(bars.left, bars.top, bars.right, bottomPad);
                    previewBackdrop.setImeBottomPx(ime.bottom);
                    return WindowInsets.CONSUMED;
                }
                rootLayout.setPadding(0, 0, 0, 0);
                return v.onApplyWindowInsets(insets);
            });
        }

        setContentView(windowContainer);
    }

    private void renderCurrentPage(int restoreScrollY) {
        ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(this);
        boolean systemDark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        uiDark = systemDark;
        if (cfg.uiStyle() == ColorOs17Prefs.UI_COLOROS) {
            uiDark = cfg.themeMode == ColorOs17Prefs.THEME_AUTO
                    ? systemDark
                    : (cfg.themeMode == ColorOs17Prefs.THEME_DARK);
        }
        ColorOs17Palette palette = ColorOs17Palette.resolve(this, cfg);
        accentColor = (palette.enterAccent & 0x00FFFFFF) == 0 ? 0xFF0080FF : (palette.enterAccent | 0xFF000000);

        int pageBg = uiDark ? 0xFF000000 : 0xFFF2F3F5;
        SharedPreferences spPreview = ColorOs17Prefs.prefs(this);
        String activeGlassPic = GlassPictures.resolve(this, spPreview);
        int previewMode = spPreview == null ? ColorOs17Prefs.PREVIEW_BG_COLOR
                : clamp(spPreview.getInt(ColorOs17Prefs.KEY_SCREEN_PREVIEW_BG, ColorOs17Prefs.PREVIEW_BG_COLOR),
                ColorOs17Prefs.PREVIEW_BG_COLOR, ColorOs17Prefs.PREVIEW_BG_PLAIN);
        boolean wantScreenPreview = currentPage == PAGE_LIQUID_GLASS
                && GlassPictures.isScreen(activeGlassPic)
                && previewMode != ColorOs17Prefs.PREVIEW_BG_PLAIN
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
        applyScreenPreviewWindowMode(wantScreenPreview, previewMode, pageBg);
        if (wantScreenPreview) {
            rootLayout.setBackgroundColor(Color.TRANSPARENT);
            topBarHost.setBackgroundColor(pageBg);
            scrollView.setBackgroundColor(pageBg);
        } else {
            rootLayout.setBackgroundColor(pageBg);
            topBarHost.setBackgroundColor(Color.TRANSPARENT);
            scrollView.setBackgroundColor(Color.TRANSPARENT);
        }

        // Rebuild top bar
        topBarHost.removeAllViews();
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(MEDIUM), dp(14), dp(INSET), dp(MEDIUM));

        ImageView backBtn = new ImageView(this);
        backBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        backBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        backBtn.setImageDrawable(CouiVectorIcons.create(
                CouiVectorIcons.ICON_BACK_ARROW, density, uiDark ? 0xE6FFFFFF : 0xE6000000, 22f));
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> {
            if (currentPage != PAGE_HOME) {
                navigateTo(PAGE_HOME);
            } else {
                finish();
            }
        });
        topBar.addView(backBtn, new LinearLayout.LayoutParams(dp(TARGET), dp(TARGET)));

        TextView title = new TextView(this);
        title.setText(pageTitle(currentPage));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(fontSemiBold);
        title.setTextColor(uiDark ? 0xF2FFFFFF : 0xEB000000);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginStart(dp(SMALL));
        titleLp.setMarginEnd(dp(SMALL));
        topBar.addView(title, titleLp);

        if (currentPage == PAGE_HOME || currentPage == PAGE_LIQUID_GLASS || currentPage == PAGE_COLOROS) {
            TextView resetBtn = new TextView(this);
            resetBtn.setText("Reset");
            resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            resetBtn.setTypeface(fontMedium);
            resetBtn.setTextColor(uiDark ? 0xCCFFFFFF : 0xB8000000);
            resetBtn.setGravity(Gravity.CENTER);
            resetBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
            CouiGlassKeyDrawable resetGlass = new CouiGlassKeyDrawable(
                    null, CouiGlassKeyDrawable.ROLE_CHIP, density, null, null, false);
            resetGlass.updateStyle(
                    uiDark ? 0xFF1F1F23 : 0xF5FFFFFF,
                    uiDark ? 0xFF2D2D31 : 0xFFE6E8EC,
                    dp(LARGE),
                    uiDark ? 0.115f : 0.58f,
                    uiDark ? 0.055f : 0.10f,
                    uiDark,
                    uiDark ? 0x26000000 : 0x12000000,
                    cfg.version);
            resetBtn.setBackground(resetGlass);
            if (currentPage == PAGE_LIQUID_GLASS) {
                resetBtn.setOnClickListener(v -> confirmResetActiveGlass());
            } else {
                resetBtn.setOnClickListener(v -> confirmResetAll());
            }
            topBar.addView(resetBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(TARGET)));
        }
        topBarHost.addView(topBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Style persistent pinned keyboard test bar
        boolean showPinnedBar = currentPage != PAGE_VOICE;
        pinnedInputHost.setVisibility(showPinnedBar ? View.VISIBLE : View.GONE);
        if (showPinnedBar) {
            pinnedInputHost.setBackgroundColor(uiDark ? 0xFF0A0A0D : 0xFFE9ECF0);
            pinnedInput.setTextColor(uiDark ? 0xF2FFFFFF : 0xEB000000);
            pinnedInput.setHintTextColor(uiDark ? 0x73FFFFFF : 0x6E000000);
            GradientDrawable fieldBg = makeSquircle(uiDark ? 0xFF1C1C20 : 0xFFFFFFFF, dp(16));
            fieldBg.setStroke(Math.max(1, dp(1)), uiDark ? 0x29FFFFFF : 0x1A000000);
            pinnedInput.setBackground(fieldBg);
        }

        offlineSettings = null;
        contentColumn.removeAllViews();
        populateCurrentPage(cfg);

        configureSystemBars(pageBg, !uiDark);
        syncBackCallback(currentPage != PAGE_HOME);
        if (restoreScrollY > 0) {
            scrollView.post(() -> scrollView.scrollTo(0, restoreScrollY));
        } else {
            scrollView.post(() -> scrollView.scrollTo(0, 0));
        }
    }

    private String pageTitle(int page) {
        switch (page) {
            case PAGE_LIQUID_GLASS: return "Liquid Glass";
            case PAGE_COLOROS: return "ColorOS 17 UI";
            case PAGE_DEFAULT_GBOARD: return "Default Gboard UI";
            case PAGE_VOICE: return "Voice & Rambler";
            case PAGE_HOME:
            default: return "UI & Patches";
        }
    }

    private void confirmResetAll() {
        new AlertDialog.Builder(this)
                .setTitle("Reset all UI settings?")
                .setMessage("Restore the keyboard UI, Liquid Glass options, ColorOS 17 blur, colors, and motion settings to their defaults.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> {
                    ColorOs17Prefs.resetDefaults(this);
                    Toast.makeText(this, "Settings reset to defaults", Toast.LENGTH_SHORT).show();
                    rebuildUi(false);
                })
                .show();
    }

    private void confirmResetActiveGlass() {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        String activeId = GlassPictures.resolve(this, sp);
        String name = GlassPictures.displayName(this, activeId);
        new AlertDialog.Builder(this)
                .setTitle("Reset " + name + "?")
                .setMessage("Restore all Liquid Glass optics, framing, mist, ink, and accent settings for " + name + " back to defaults.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> {
                    GlassPictures.resetActivePicture(this);
                    Toast.makeText(this, name + " reset to defaults", Toast.LENGTH_SHORT).show();
                    rebuildUi(true);
                })
                .show();
    }

    private void populateCurrentPage(ColorOs17Prefs.Config cfg) {
        switch (currentPage) {
            case PAGE_LIQUID_GLASS:
                populateLiquidGlassPage(cfg);
                break;
            case PAGE_COLOROS:
                populateColorOsPage(cfg);
                break;
            case PAGE_DEFAULT_GBOARD:
                populateDefaultGboardPage(cfg);
                break;
            case PAGE_VOICE:
                populateVoicePage(cfg);
                break;
            case PAGE_HOME:
            default:
                populateHomePage(cfg);
                break;
        }
    }

    // ---------------------------------------------------------------- Home page

    private void populateHomePage(ColorOs17Prefs.Config cfg) {
        int style = cfg.uiStyle();

        // 1. 3-way Keyboard UI selector with dedicated Edit button on every theme
        addSectionHeader("Keyboard UI");
        LinearLayout uiCard = addGroupCard();

        addUiOptionRow(uiCard,
                ColorOs17Prefs.UI_GBOARD,
                style == ColorOs17Prefs.UI_GBOARD,
                "Default Gboard UI",
                "Stock Google keyboard look. Rambler and patches stay on.",
                0xFF5F6368, 0xFF9AA0A6, "G",
                PAGE_DEFAULT_GBOARD);
        addDivider(uiCard);
        addUiOptionRow(uiCard,
                ColorOs17Prefs.UI_COLOROS,
                style == ColorOs17Prefs.UI_COLOROS,
                "ColorOS 17 UI",
                "Frosted backdrop blur, luminous rim glow, and OPPO style.",
                0xFF1E7BFF, 0xFF5AB0FF, "17",
                PAGE_COLOROS);
        addDivider(uiCard);
        addUiOptionRow(uiCard,
                ColorOs17Prefs.UI_GLASS,
                style == ColorOs17Prefs.UI_GLASS,
                "Liquid Glass",
                "iOS 26 live glass & Panta refractive lens for all languages.",
                0xFF7B4BFF, 0xFF2FE3C2, "LG",
                PAGE_LIQUID_GLASS);

        // 2. Dedicated full Theme Settings screens
        addSectionHeader("Theme settings");
        LinearLayout themesCard = addGroupCard();

        addBigSubSettingRow(themesCard,
                "Liquid Glass settings",
                liquidGlassSummary(),
                0xFF7B4BFF, 0xFF2FE3C2, "LG",
                style == ColorOs17Prefs.UI_GLASS ? "Active" : null,
                () -> navigateTo(PAGE_LIQUID_GLASS));
        addDivider(themesCard);
        addBigSubSettingRow(themesCard,
                "ColorOS 17 UI settings",
                colorOsSummary(cfg),
                0xFF1E7BFF, 0xFF5AB0FF, "17",
                style == ColorOs17Prefs.UI_COLOROS ? "Active" : null,
                () -> navigateTo(PAGE_COLOROS));
        addDivider(themesCard);
        addBigSubSettingRow(themesCard,
                "Default Gboard settings",
                "Stock Gboard appearance, themes, and active add-ons.",
                0xFF5F6368, 0xFF9AA0A6, "G",
                style == ColorOs17Prefs.UI_GBOARD ? "Active" : null,
                () -> navigateTo(PAGE_DEFAULT_GBOARD));

        // 3. Voice, Clipboard & Patches
        addSectionHeader("Voice & patches");
        LinearLayout patchesCard = addGroupCard();

        addBigSubSettingRow(patchesCard,
                "Voice typing & Rambler",
                voiceSummary(cfg),
                0xFF2965DB, 0xFF5E9BFF, "MIC",
                null,
                () -> navigateTo(PAGE_VOICE));

        if (hasGboardPatchesSettings()) {
            addDivider(patchesCard);
            addBigSubSettingRow(patchesCard,
                    "Clipboard enhancements",
                    "Extended history, retention, and pin behavior.",
                    0xFF00A870, 0xFF39D99B, "CB",
                    null,
                    () -> launchGboardPatches(FEATURE_CLIPBOARD));
            addDivider(patchesCard);
            addBigSubSettingRow(patchesCard,
                    "All extra patches & backup",
                    "Full Gboard Patches controls, flags, and import/export.",
                    0xFF6B5B95, 0xFFA28FD0, "GP",
                    null,
                    this::launchGboardPatches);
        }
    }

    // ---------------------------------------------------------------- Liquid Glass dedicated screen

    private void populateLiquidGlassPage(ColorOs17Prefs.Config cfg) {
        if (cfg.uiStyle() != ColorOs17Prefs.UI_GLASS) {
            addQuickSwitchBanner(
                    "Liquid Glass is not active yet",
                    "Switch to Liquid Glass to preview real-time changes below.",
                    "Use Liquid Glass",
                    () -> setUiStyle(ColorOs17Prefs.UI_GLASS));
        }

        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        String activePicture = GlassPictures.resolve(this, sp);
        boolean isScreen = GlassPictures.isScreen(activePicture);
        boolean isLive = GlassPictures.isLive(activePicture);
        boolean isField = GlassPictures.isField(activePicture);
        boolean isThemeAware = GlassPictures.isThemeAware(activePicture);
        int kind = sp == null ? ColorOs17Prefs.GLASS_KIND_CLEAR
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_KIND, ColorOs17Prefs.GLASS_KIND_CLEAR),
                ColorOs17Prefs.GLASS_KIND_CLEAR, ColorOs17Prefs.GLASS_KIND_FROSTED);
        int dimPct = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_DIM
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_DIM, ColorOs17Prefs.DEFAULT_GLASS_DIM), 0, 80);
        int appearTheme = sp == null ? ColorOs17Prefs.THEME_AUTO
                : clamp(sp.getInt(isScreen ? ColorOs17Prefs.KEY_SCREEN_THEME : ColorOs17Prefs.KEY_GLASS_LIVE_THEME,
                ColorOs17Prefs.THEME_AUTO), ColorOs17Prefs.THEME_AUTO, ColorOs17Prefs.THEME_LIGHT);
        boolean systemDark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean appearanceDark = appearTheme == ColorOs17Prefs.THEME_AUTO ? systemDark
                : (appearTheme == ColorOs17Prefs.THEME_DARK);

        // 1. Backdrop & Wallpaper Carousel (Screen Glass first, then Optical Silk, Panta artworks + custom photos)
        addSectionHeader("Backdrop & silk field");
        LinearLayout picCard = addGroupCard();
        addGlassPictureCarousel(picCard, activePicture);
        String backdropCaption;
        if (isScreen) {
            int sBlur = sp == null ? ScreenGlassStyle.DEFAULT_BLUR_PX
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_BLUR, ScreenGlassStyle.DEFAULT_BLUR_PX),
                    ScreenGlassStyle.MIN_BLUR_PX, ScreenGlassStyle.MAX_BLUR_PX);
            boolean blurAvailable = ColorOs17BlurController.isCrossWindowBlurSupported(this);
            if (sBlur == 0) {
                backdropCaption = "The app behind your keyboard is visible without blur.";
            } else if (!blurAvailable) {
                backdropCaption = "Screen blur is currently unavailable (for example under Battery Saver). A stronger frost keeps the keyboard readable.";
            } else {
                backdropCaption = "See the blurred app through clear keys. Adjust Reflection bend below, or choose Amber Sky to refract a detailed background.";
            }
        } else if (GlassPictures.SKY.equals(activePicture)) {
            backdropCaption = "Each key bends a sharp reflection of golden leaves and blue sky. Choose Clear for the most detail.";
        } else if (isLive) {
            backdropCaption = "Live Silk blends real cross-window app blur with sculpted silk light folds that every key bends via Snell's law.";
        } else if (isField) {
            backdropCaption = "Minimal optical silk light folds engineered to make every glass edge visibly bend light without busy photos. Each preset saves its own tuning.";
        } else {
            backdropCaption = "Refracts the selected high-resolution wallpaper through every key's curved edge. Each picture remembers its own settings.";
        }
        addCaptionRow(picCard, backdropCaption);
        if (GlassPictures.isOwn(activePicture)) {
            addDivider(picCard);
            addActionRow(picCard,
                    "Remove this custom photo",
                    "Delete " + GlassPictures.displayName(this, activePicture) + " and switch back.",
                    () -> confirmDeletePhoto(activePicture));
        }

        if (isScreen) {
            populateScreenGlassControls(sp, cfg, appearanceDark, appearTheme);
            // Shared Shape, Keys, Typography & Motion cards
            addShapeAndKeysSection(cfg, true);
            addMotionAndHapticsSection(cfg);
            return;
        }

        // 2. Live Backdrop / Theme Appearance OR Picture Framing
        if (isLive) {
            addSectionHeader("Live Silk backdrop (iOS 26)");
            LinearLayout liveCard = addGroupCard();
            int liveBlur = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_LIVE_BLUR
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_LIVE_BLUR, ColorOs17Prefs.DEFAULT_GLASS_LIVE_BLUR), 0, 96);
            int liveTint = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_LIVE_TINT
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_LIVE_TINT, ColorOs17Prefs.DEFAULT_GLASS_LIVE_TINT), 0, 80);

            addSegmentRow(liveCard, "Live Silk appearance",
                    new String[]{"Auto", "Dark", "Light"},
                    appearTheme, idx -> saveInt(ColorOs17Prefs.KEY_GLASS_LIVE_THEME, idx, true));
            addDivider(liveCard);
            addSliderRow(liveCard, "Live backdrop blur", 0, 96, liveBlur, "px",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_LIVE_BLUR, val, false));
            addDivider(liveCard);
            addSliderRow(liveCard, "Optical silk intensity", 0, 80, liveTint, "%",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_LIVE_TINT, val, false));
        } else {
            if (isThemeAware) {
                addSectionHeader("Silk appearance");
                LinearLayout appearCard = addGroupCard();
                addSegmentRow(appearCard, "Monet Silk appearance",
                        new String[]{"Auto", "Dark", "Light"},
                        appearTheme, idx -> saveInt(ColorOs17Prefs.KEY_GLASS_LIVE_THEME, idx, true));
            }
            addSectionHeader(isField ? "Silk framing" : "Picture framing");
            LinearLayout frameCard = addGroupCard();
            int zoom = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_ZOOM
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_ZOOM, ColorOs17Prefs.DEFAULT_GLASS_ZOOM), 100, 300);
            int posX = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_POS
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_X, ColorOs17Prefs.DEFAULT_GLASS_POS), 0, 100);
            int posY = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_POS
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_Y, ColorOs17Prefs.DEFAULT_GLASS_POS), 0, 100);

            addSliderRow(frameCard, isField ? "Silk zoom" : "Picture zoom", 100, 300, zoom, "%",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_ZOOM, val, false));
            addDivider(frameCard);
            addSliderRow(frameCard, "Horizontal position", 0, 100, posX, "%",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_X, val, false));
            addDivider(frameCard);
            addSliderRow(frameCard, "Vertical position", 0, 100, posY, "%",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_Y, val, false));
            addDivider(frameCard);
            addSliderRow(frameCard, "Background dim", 0, 80, dimPct, "%",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_DIM, val, false));
        }

        // 3. Glass Style & Optics (Clear / Hybrid / Frosted + every Snell optical slider for ALL modes)
        addSectionHeader("Glass style & optics");
        LinearLayout opticsCard = addGroupCard();

        addSegmentRow(opticsCard, "Glass preset", GLASS_KIND_NAMES, kind, idx -> {
            ColorOs17Prefs.applyGlassKindPreset(this, idx);
            rebuildUi(true);
        });

        int bend = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_BEND_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_BEND, ColorOs17Prefs.DEFAULT_GLASS_BEND_BY_KIND[kind]), 0, 200);
        int rim = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_RIM_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_RIM, ColorOs17Prefs.DEFAULT_GLASS_RIM_BY_KIND[kind]), 30, 200);
        int blur = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_BLUR_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_BLUR, ColorOs17Prefs.DEFAULT_GLASS_BLUR_BY_KIND[kind]), 0, 100);
        int fringe = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_FRINGE_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_FRINGE, ColorOs17Prefs.DEFAULT_GLASS_FRINGE_BY_KIND[kind]), 0, 100);
        int frost = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_FROST_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_FROST, ColorOs17Prefs.DEFAULT_GLASS_FROST_BY_KIND[kind]), 0, 80);
        int vibrancy = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_VIBRANCY_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_VIBRANCY, ColorOs17Prefs.DEFAULT_GLASS_VIBRANCY_BY_KIND[kind]), 50, 180);
        int magnify = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_MAGNIFY_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_MAGNIFY, ColorOs17Prefs.DEFAULT_GLASS_MAGNIFY_BY_KIND[kind]), 0, 15);
        int shine = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_SHINE_BY_KIND[kind]
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_SHINE, ColorOs17Prefs.DEFAULT_GLASS_SHINE_BY_KIND[kind]), 0, 200);
        int glow = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_GLOW
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_GLOW, ColorOs17Prefs.DEFAULT_GLASS_GLOW), 0, 200);
        int pull = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_PULL
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_PULL, ColorOs17Prefs.DEFAULT_GLASS_PULL), 0, 200);

        addDivider(opticsCard);
        addSliderRow(opticsCard, "Refraction bend", 0, 200, bend, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_BEND, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Rim bevel width", 30, 200, rim, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_RIM, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Glass blur", 0, 100, blur, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_BLUR, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Chromatic fringe", 0, 100, fringe, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_FRINGE, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Glass vibrancy", 50, 180, vibrancy, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_VIBRANCY, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Dome magnification", 0, 15, magnify, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_MAGNIFY, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, isLive ? "Key glass veil" : "Minimum glass milk", 0, 80, frost, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_FROST, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Edge specular shine", 0, 200, shine, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_SHINE, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Key press glow", 0, 200, glow, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_GLOW, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Motion & press pull", 0, 200, pull, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_PULL, val, false));

        // 4. Text & Glass Color (Auto / White / Black / Custom with 10 letter inks + signed glass tone)
        addSectionHeader("Text & glass color");
        LinearLayout inkCard = addGroupCard();
        int inkMode = sp == null ? ColorOs17Prefs.INK_AUTO
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_INK, ColorOs17Prefs.INK_AUTO),
                ColorOs17Prefs.INK_AUTO, ColorOs17Prefs.INK_CUSTOM);
        addSegmentRow(inkCard, "Letter ink",
                new String[]{"Auto", "White", "Black", "Custom"},
                inkMode, idx -> saveInt(ColorOs17Prefs.KEY_GLASS_INK, idx, true));

        if (inkMode == ColorOs17Prefs.INK_CUSTOM) {
            addDivider(inkCard);
            int letterIdx = sp == null ? 1
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_LETTER, 1), 0, GlassTone.LETTER_INKS.length - 1);
            addLetterInkPicker(inkCard, letterIdx);
            addDivider(inkCard);
            int tone = sp == null ? 0
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_TONE, 0), -100, 100);
            addSignedSliderRow(inkCard, "Glass tone (Dark ↔ Clear ↔ White)", -100, 100, tone,
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_TONE, val, false));
        }

        // 5. Accent Color & Rambler Light Bar
        addSectionHeader("Accent & Rambler bar");
        LinearLayout accentCard = addGroupCard();
        int storedGlassAccent = sp == null ? 0 : sp.getInt(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR, 0);
        int[] proposed = GlassPictures.proposeAccents(this, activePicture, dimPct / 100f, appearanceDark);
        addGlassAccentPicker(accentCard, storedGlassAccent, proposed, isLive);
        addDivider(accentCard);
        addRamblerBarControls(accentCard, cfg);

        // 6. Top Bar, Bottom Strip & Popups (Picture mode mist controls)
        if (!isLive) {
            addSectionHeader("Top bar, bottom strip & popups");
            LinearLayout mistCard = addGroupCard();
            int topMist = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_TOP_MIST
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_TOP_MIST, ColorOs17Prefs.DEFAULT_GLASS_TOP_MIST), 0, 28);
            int topFade = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_TOP_FADE
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_TOP_FADE, ColorOs17Prefs.DEFAULT_GLASS_TOP_FADE), 0, 90);
            int lowMist = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_LOW_MIST
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_LOW_MIST, ColorOs17Prefs.DEFAULT_GLASS_LOW_MIST), 0, 28);
            int lowFade = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_LOW_FADE
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_LOW_FADE, ColorOs17Prefs.DEFAULT_GLASS_LOW_FADE), 0, 90);
            int popMist = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_POP_MIST
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_POP_MIST, ColorOs17Prefs.DEFAULT_GLASS_POP_MIST), 0, 28);
            int popBlur = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_POP_BLUR
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_POP_BLUR, ColorOs17Prefs.DEFAULT_GLASS_POP_BLUR), 0, 28);

            addSliderRow(mistCard, "Top bar mist blur", 0, 28, topMist, "dp",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_TOP_MIST, val, false));
            addDivider(mistCard);
            addSliderRow(mistCard, "Top bar fade height", 0, 90, topFade, "dp",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_TOP_FADE, val, false));
            addDivider(mistCard);
            addSliderRow(mistCard, "Bottom nav mist blur", 0, 28, lowMist, "dp",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_LOW_MIST, val, false));
            addDivider(mistCard);
            addSliderRow(mistCard, "Bottom nav fade height", 0, 90, lowFade, "dp",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_LOW_FADE, val, false));
            addDivider(mistCard);
            addSliderRow(mistCard, "Popup background blur", 0, 28, popMist, "dp",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_POP_MIST, val, false));
            addDivider(mistCard);
            addSliderRow(mistCard, "Popup lens blur", 0, 28, popBlur, "dp",
                    val -> saveInt(ColorOs17Prefs.KEY_GLASS_POP_BLUR, val, false));
        }

        // 7. Shared Shape, Keys, Typography & Motion cards
        addShapeAndKeysSection(cfg, true);
        addMotionAndHapticsSection(cfg);
    }

    /** Dedicated Screen Glass settings sections (zero irrelevant wallpaper/silk controls). */
    private void populateScreenGlassControls(
            SharedPreferences sp, ColorOs17Prefs.Config cfg, boolean appearanceDark, int appearTheme) {
        int blurPx = sp == null ? ScreenGlassStyle.DEFAULT_BLUR_PX
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_BLUR, ScreenGlassStyle.DEFAULT_BLUR_PX),
                ScreenGlassStyle.MIN_BLUR_PX, ScreenGlassStyle.MAX_BLUR_PX);
        int rawPanel = sp == null ? ScreenGlassStyle.DEFAULT_PANEL_AUTO
                : sp.getInt(ColorOs17Prefs.KEY_SCREEN_PANEL, ScreenGlassStyle.DEFAULT_PANEL_AUTO);
        int panelPct = rawPanel < 0
                ? (appearanceDark ? ScreenGlassStyle.DEFAULT_PANEL_DARK_PCT : ScreenGlassStyle.DEFAULT_PANEL_LIGHT_PCT)
                : clamp(rawPanel, ScreenGlassStyle.MIN_PANEL_PCT, ScreenGlassStyle.MAX_PANEL_PCT);
        int keysPct = sp == null ? ScreenGlassStyle.DEFAULT_KEY_OPACITY_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_KEYS, ScreenGlassStyle.DEFAULT_KEY_OPACITY_PCT),
                ScreenGlassStyle.MIN_KEY_PCT, ScreenGlassStyle.MAX_KEY_PCT);
        int bevelPct = sp == null ? ScreenGlassStyle.DEFAULT_BEVEL_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_BEVEL, ScreenGlassStyle.DEFAULT_BEVEL_PCT),
                ScreenGlassStyle.MIN_BEVEL_PCT, ScreenGlassStyle.MAX_BEVEL_PCT);
        int shinePct = sp == null ? ScreenGlassStyle.DEFAULT_SHINE_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_SHINE, ScreenGlassStyle.DEFAULT_SHINE_PCT),
                ScreenGlassStyle.MIN_SHINE_PCT, ScreenGlassStyle.MAX_SHINE_PCT);
        int prismPct = sp == null ? ScreenGlassStyle.DEFAULT_PRISM_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_PRISM, ScreenGlassStyle.DEFAULT_PRISM_PCT),
                ScreenGlassStyle.MIN_PRISM_PCT, ScreenGlassStyle.MAX_PRISM_PCT);
        int shadowPct = sp == null ? ScreenGlassStyle.DEFAULT_SHADOW_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_SHADOW, ScreenGlassStyle.DEFAULT_SHADOW_PCT),
                ScreenGlassStyle.MIN_SHADOW_PCT, ScreenGlassStyle.MAX_SHADOW_PCT);
        int pressPct = sp == null ? ScreenGlassStyle.DEFAULT_PRESS_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_PRESS, ScreenGlassStyle.DEFAULT_PRESS_PCT),
                ScreenGlassStyle.MIN_PRESS_PCT, ScreenGlassStyle.MAX_PRESS_PCT);
        int rawHeader = sp == null ? ScreenGlassStyle.DEFAULT_HEADER_AUTO
                : sp.getInt(ColorOs17Prefs.KEY_SCREEN_HEADER, ScreenGlassStyle.DEFAULT_HEADER_AUTO);
        int headerPct = rawHeader < 0
                ? (appearanceDark ? ScreenGlassStyle.DEFAULT_HEADER_DARK_PCT : ScreenGlassStyle.DEFAULT_HEADER_LIGHT_PCT)
                : clamp(rawHeader, ScreenGlassStyle.MIN_HEADER_PCT, ScreenGlassStyle.MAX_HEADER_PCT);
        int fadeDp = sp == null ? ScreenGlassStyle.DEFAULT_FADE_DP
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_FADE, ScreenGlassStyle.DEFAULT_FADE_DP),
                ScreenGlassStyle.MIN_FADE_DP, ScreenGlassStyle.MAX_FADE_DP);
        int densePct = sp == null ? ScreenGlassStyle.DEFAULT_DENSE_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_DENSE, ScreenGlassStyle.DEFAULT_DENSE_PCT),
                ScreenGlassStyle.MIN_DENSE_PCT, ScreenGlassStyle.MAX_DENSE_PCT);
        int actionPct = sp == null ? ScreenGlassStyle.DEFAULT_ACTION_PCT
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_ACTION, ScreenGlassStyle.DEFAULT_ACTION_PCT),
                ScreenGlassStyle.MIN_ACTION_PCT, ScreenGlassStyle.MAX_ACTION_PCT);
        boolean enhancedRead = sp != null && sp.contains(ColorOs17Prefs.KEY_SCREEN_CONTRAST)
                ? sp.getBoolean(ColorOs17Prefs.KEY_SCREEN_CONTRAST, false)
                : ColorOs17Prefs.isHighTextContrastActive(this);
        int previewBg = sp == null ? ColorOs17Prefs.PREVIEW_BG_COLOR
                : clamp(sp.getInt(ColorOs17Prefs.KEY_SCREEN_PREVIEW_BG, ColorOs17Prefs.PREVIEW_BG_COLOR),
                ColorOs17Prefs.PREVIEW_BG_COLOR, ColorOs17Prefs.PREVIEW_BG_PLAIN);

        // 2. Live screen blur & transparency
        addSectionHeader("Live screen blur");
        LinearLayout blurCard = addGroupCard();
        addSegmentRow(blurCard, "Appearance",
                new String[]{"Auto", "Dark", "Light"},
                appearTheme, idx -> saveInt(ColorOs17Prefs.KEY_SCREEN_THEME, idx, true));
        addDivider(blurCard);
        addSegmentRow(blurCard, "Preview background",
                new String[]{"Color", "White", "Black", "Plain"},
                previewBg, idx -> saveInt(ColorOs17Prefs.KEY_SCREEN_PREVIEW_BG, idx, true));
        addDivider(blurCard);
        addSliderRow(blurCard, "Screen blur", ScreenGlassStyle.MIN_BLUR_PX, ScreenGlassStyle.MAX_BLUR_PX, blurPx, "px",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_BLUR, val, false));
        addDivider(blurCard);
        addSliderRow(blurCard, "Panel frost", ScreenGlassStyle.MIN_PANEL_PCT, ScreenGlassStyle.MAX_PANEL_PCT, panelPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_PANEL, val, false));
        addDivider(blurCard);
        addSliderRow(blurCard, "Key glass opacity", ScreenGlassStyle.MIN_KEY_PCT, ScreenGlassStyle.MAX_KEY_PCT, keysPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_KEYS, val, false));
        addDivider(blurCard);
        addSwitchRow(blurCard, "Enhanced readability",
                "Adds a soft compact contrast backing directly behind each letter while keeping glass edges clear.",
                enhancedRead, val -> saveBool(ColorOs17Prefs.KEY_SCREEN_CONTRAST, val, false));

        // 3. Glass optics & reflections
        addSectionHeader("Glass optics & lighting");
        LinearLayout opticsCard = addGroupCard();
        int bend = sp == null ? ScreenGlassStyle.DEFAULT_BEND_PCT
                : sp.getInt(ColorOs17Prefs.KEY_SCREEN_BEND, ScreenGlassStyle.DEFAULT_BEND_PCT);
        addSliderRow(opticsCard, "Reflection bend", 0, ScreenGlassStyle.MAX_BEND_PCT,
                clamp(bend, 0, ScreenGlassStyle.MAX_BEND_PCT), "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_BEND, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Bevel width", ScreenGlassStyle.MIN_BEVEL_PCT, ScreenGlassStyle.MAX_BEVEL_PCT, bevelPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_BEVEL, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Edge shine", ScreenGlassStyle.MIN_SHINE_PCT, ScreenGlassStyle.MAX_SHINE_PCT, shinePct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_SHINE, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Prism shimmer", ScreenGlassStyle.MIN_PRISM_PCT, ScreenGlassStyle.MAX_PRISM_PCT, prismPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_PRISM, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Shadow depth", ScreenGlassStyle.MIN_SHADOW_PCT, ScreenGlassStyle.MAX_SHADOW_PCT, shadowPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_SHADOW, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Press light", ScreenGlassStyle.MIN_PRESS_PCT, ScreenGlassStyle.MAX_PRESS_PCT, pressPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_PRESS, val, false));

        addDivider(opticsCard);
        int pull = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_PULL
                : sp.getInt(ColorOs17Prefs.KEY_SCREEN_PULL, ColorOs17Prefs.DEFAULT_GLASS_PULL);
        addSliderRow(opticsCard, "Motion & press pull", 0, 200, clamp(pull, 0, 200), "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_PULL, val, false));

        // 4. Toolbar, dense panels & Enter jewel
        addSectionHeader("Toolbar, panels & Enter key");
        LinearLayout panelCard = addGroupCard();
        addSliderRow(panelCard, "Toolbar frost", ScreenGlassStyle.MIN_HEADER_PCT, ScreenGlassStyle.MAX_HEADER_PCT, headerPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_HEADER, val, false));
        addDivider(panelCard);
        addSliderRow(panelCard, "Toolbar fade", ScreenGlassStyle.MIN_FADE_DP, ScreenGlassStyle.MAX_FADE_DP, fadeDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_FADE, val, false));
        addDivider(panelCard);
        addSliderRow(panelCard, "Dense panel frost", ScreenGlassStyle.MIN_DENSE_PCT, ScreenGlassStyle.MAX_DENSE_PCT, densePct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_DENSE, val, false));
        addDivider(panelCard);
        addSliderRow(panelCard, "Enter jewel opacity", ScreenGlassStyle.MIN_ACTION_PCT, ScreenGlassStyle.MAX_ACTION_PCT, actionPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_SCREEN_ACTION, val, false));

        // 5. Letter ink
        addSectionHeader("Letter ink");
        LinearLayout inkCard = addGroupCard();
        int inkMode = sp == null ? ColorOs17Prefs.INK_AUTO
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_INK, ColorOs17Prefs.INK_AUTO),
                ColorOs17Prefs.INK_AUTO, ColorOs17Prefs.INK_CUSTOM);
        addSegmentRow(inkCard, "Letter ink",
                new String[]{"Auto", "White", "Black", "Custom"},
                inkMode, idx -> saveInt(ColorOs17Prefs.KEY_GLASS_INK, idx, true));
        if (inkMode == ColorOs17Prefs.INK_CUSTOM) {
            addDivider(inkCard);
            int letterIdx = sp == null ? 1
                    : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_LETTER, 1), 0, GlassTone.LETTER_INKS.length - 1);
            addLetterInkPicker(inkCard, letterIdx);
        }

        // 6. Accent & Rambler bar
        addSectionHeader("Accent & Rambler bar");
        LinearLayout accentCard = addGroupCard();
        int storedGlassAccent = sp == null ? 0 : sp.getInt(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR, 0);
        int[] proposed = GlassPictures.proposeAccents(this, GlassPictures.SCREEN, 0f, appearanceDark);
        addGlassAccentPicker(accentCard, storedGlassAccent, proposed, true);
        addDivider(accentCard);
        addRamblerBarControls(accentCard, cfg);
    }

    private void applyScreenPreviewWindowMode(boolean enable, int previewMode, int pageBg) {
        Window win = getWindow();
        if (previewBackdrop != null) {
            previewBackdrop.setMode(previewMode);
            previewBackdrop.setVisibility(enable ? View.VISIBLE : View.GONE);
        }
        if (enable == screenPreviewActive) {
            return;
        }
        screenPreviewActive = enable;
        if (win == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                if (enable) {
                    win.setDecorFitsSystemWindows(false);
                    win.setSoftInputMode(
                            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED);
                    rootLayout.setFitsSystemWindows(false);
                    windowContainer.requestApplyInsets();
                } else {
                    win.setDecorFitsSystemWindows(true);
                    win.setSoftInputMode(
                            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED);
                    rootLayout.setPadding(0, 0, 0, 0);
                    rootLayout.setFitsSystemWindows(true);
                    windowContainer.requestApplyInsets();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void addGlassPictureCarousel(LinearLayout card, String activePicture) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_ALWAYS);

        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setPadding(dp(INSET), dp(INSET), dp(INSET), dp(10));

        List<String> all = GlassPictures.allPictures(this);
        int cardW = dp(116);
        int cardH = dp(82);

        for (String picId : all) {
            boolean selected = picId.equals(activePicture);
            String label = GlassPictures.displayName(this, picId);
            GlassCardView tile = new GlassCardView(this, picId, label, selected, accentColor, uiDark, density);
            tile.setContentDescription(label);
            tile.setSelected(selected);
            if (selected) {
                // Keep the active background visible when the page rebuilds.
                tile.post(() -> hsv.scrollTo(tile.getLeft() + (tile.getWidth() - hsv.getWidth()) / 2, 0));
            }
            tile.setOnClickListener(v -> {
                GlassPictures.switchPicture(this, picId);
                rebuildUi(true);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, cardH);
            lp.setMarginEnd(dp(10));
            strip.addView(tile, lp);
        }

        // "+ Add photo" card
        LinearLayout addTile = new LinearLayout(this);
        addTile.setOrientation(LinearLayout.VERTICAL);
        addTile.setGravity(Gravity.CENTER);
        GradientDrawable addBg = makeSquircle(uiDark ? 0xFF23232A : 0xFFEFF1F5, dp(14));
        addBg.setStroke(Math.max(1, dp(1.2f)), uiDark ? 0x3DFFFFFF : 0x26000000);
        addTile.setBackground(addBg);

        TextView plus = new TextView(this);
        plus.setText("+");
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        plus.setTypeface(fontMedium);
        plus.setTextColor(accentColor);
        addTile.addView(plus);

        TextView addLbl = new TextView(this);
        addLbl.setText("Add photo");
        addLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        addLbl.setTypeface(fontSemiBold);
        addLbl.setTextColor(uiDark ? 0xCCFFFFFF : 0xB8000000);
        addTile.addView(addLbl);

        addTile.setOnClickListener(v -> openPhotoPicker());
        strip.addView(addTile, new LinearLayout.LayoutParams(cardW, cardH));

        hsv.addView(strip, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(hsv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void confirmDeletePhoto(String photoId) {
        String name = GlassPictures.displayName(this, photoId);
        new AlertDialog.Builder(this)
                .setTitle("Remove " + name + "?")
                .setMessage("This deletes the imported copy from Gboard and resets its saved tuning.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (d, w) -> {
                    GlassPictures.deletePhoto(this, photoId);
                    Toast.makeText(this, name + " removed", Toast.LENGTH_SHORT).show();
                    rebuildUi(true);
                })
                .show();
    }

    private void openPhotoPicker() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            startActivityForResult(pick, PICK_GLASS_PHOTO);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No photo picker available", Toast.LENGTH_SHORT).show();
        }
    }

    private void addLetterInkPicker(LinearLayout card, int selectedIdx) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(INSET), dp(MEDIUM), dp(INSET), dp(MEDIUM));

        TextView label = new TextView(this);
        label.setText("Letter color");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        label.setTypeface(fontRegular);
        label.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        wrap.addView(label);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, dp(2));

        for (int i = 0; i < GlassTone.LETTER_INKS.length; i++) {
            final int idx = i;
            row.addView(makeLabeledColorDot(
                    GlassTone.LETTER_INKS[i],
                    GlassTone.LETTER_NAMES[i],
                    i == selectedIdx,
                    null,
                    () -> saveInt(ColorOs17Prefs.KEY_GLASS_LETTER, idx, true)));
        }
        hsv.addView(row);
        wrap.addView(hsv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(wrap);
    }

    private void addGlassAccentPicker(LinearLayout card, int storedAccent, int[] proposed, boolean isLive) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(INSET), dp(MEDIUM), dp(INSET), dp(MEDIUM));

        TextView label = new TextView(this);
        label.setText("Enter & accent color");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        label.setTypeface(fontRegular);
        label.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        wrap.addView(label);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, dp(2));

        int autoColor = isLive
                ? (HctColorUtil.enhanceColorOsAccent(HctColorUtil.readSystemMonetAccent(this, uiDark), uiDark) | 0xFF000000)
                : (proposed[0] | 0xFF000000);
        row.addView(makeLabeledColorDot(autoColor, "Auto", storedAccent == 0, "A",
                () -> saveInt(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR, 0, true)));

        if (!isLive) {
            if (proposed.length > 1) {
                int p2 = proposed[1] | 0xFF000000;
                row.addView(makeLabeledColorDot(p2, "Pick 2", storedAccent == p2, null,
                        () -> saveInt(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR, p2, true)));
            }
            if (proposed.length > 2) {
                int p3 = proposed[2] | 0xFF000000;
                row.addView(makeLabeledColorDot(p3, "Pick 3", storedAccent == p3, null,
                        () -> saveInt(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR, p3, true)));
            }
        }

        row.addView(makeLabeledColorDot(
                uiDark ? 0xFF3A3C44 : 0xFFD9DCE2,
                "Glass",
                storedAccent == ColorOs17Prefs.GLASS_ACCENT_MATCH_KEYS,
                "G",
                () -> saveInt(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR,
                        ColorOs17Prefs.GLASS_ACCENT_MATCH_KEYS, true)));

        for (int i = 0; i < GlassTone.ACCENT_COLORS.length; i++) {
            int col = GlassTone.ACCENT_COLORS[i] | 0xFF000000;
            row.addView(makeLabeledColorDot(col, GlassTone.ACCENT_NAMES[i], storedAccent == col, null,
                    () -> saveInt(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR, col, true)));
        }

        hsv.addView(row);
        wrap.addView(hsv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(wrap);
    }

    private View makeLabeledColorDot(int color, String name, boolean selected, String glyph, Runnable onClick) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(4));
        item.setLayoutParams(lp);

        TextView dot = new TextView(this);
        dot.setGravity(Gravity.CENTER);
        if (glyph != null) {
            dot.setText(glyph);
            dot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            dot.setTypeface(fontSemiBold);
            dot.setTextColor(HctColorUtil.contrastForeground(color));
        }
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        if (selected) {
            gd.setStroke(dp(3), uiDark ? 0xFFFFFFFF : 0xFF141414);
        } else {
            gd.setStroke(Math.max(1, dp(1)), uiDark ? 0x44FFFFFF : 0x26000000);
        }
        dot.setBackground(gd);
        item.addView(dot, new LinearLayout.LayoutParams(dp(34), dp(34)));

        TextView lbl = new TextView(this);
        lbl.setText(name);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        lbl.setTypeface(selected ? fontSemiBold : fontRegular);
        lbl.setTextColor(selected ? (uiDark ? 0xF5FFFFFF : 0xF0000000) : (uiDark ? 0x99FFFFFF : 0x8C000000));
        lbl.setSingleLine(true);
        lbl.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(5);
        item.addView(lbl, llp);

        item.setOnClickListener(v -> onClick.run());
        return item;
    }

    // ---------------------------------------------------------------- ColorOS 17 dedicated screen

    private void populateColorOsPage(ColorOs17Prefs.Config cfg) {
        if (cfg.uiStyle() != ColorOs17Prefs.UI_COLOROS) {
            addQuickSwitchBanner(
                    "ColorOS 17 UI is not active yet",
                    "Switch to ColorOS 17 UI to apply frosted blur and contour glow.",
                    "Use ColorOS 17 UI",
                    () -> setUiStyle(ColorOs17Prefs.UI_COLOROS));
        }

        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        int storedTheme = sp == null ? cfg.themeMode
                : clamp(sp.getInt(ColorOs17Prefs.KEY_THEME_MODE, ColorOs17Prefs.THEME_AUTO),
                ColorOs17Prefs.THEME_AUTO, ColorOs17Prefs.THEME_LIGHT);

        addSectionHeader("Appearance");
        LinearLayout appCard = addGroupCard();
        addSegmentRow(appCard, "Effects quality",
                new String[]{"Full", "Balanced", "Solid"},
                cfg.visualTier, idx -> saveInt(ColorOs17Prefs.KEY_VISUAL_TIER, idx, true));
        addDivider(appCard);
        addSegmentRow(appCard, "Theme",
                new String[]{"Auto", "Dark", "Light"},
                storedTheme, idx -> saveInt(ColorOs17Prefs.KEY_THEME_MODE, idx, true));

        addSectionHeader("Frosted glass & blur");
        LinearLayout glassCard = addGroupCard();
        addSliderRow(glassCard, "Backdrop blur radius", 0, 96, cfg.blurRadiusPx, "px",
                val -> saveInt(ColorOs17Prefs.KEY_BLUR_RADIUS, val, false));
        addDivider(glassCard);
        int panelOpDisplay = cfg.panelOpacity < 0 ? (uiDark ? 66 : 78) : cfg.panelOpacity;
        addSliderRow(glassCard, "Panel opacity", 15, 95, panelOpDisplay, "%",
                val -> saveInt(ColorOs17Prefs.KEY_PANEL_OPACITY, val, false));
        addDivider(glassCard);
        int keyOpDisplay = cfg.keyOpacity < 0 ? (uiDark ? 14 : 89) : cfg.keyOpacity;
        addSliderRow(glassCard, "Keycap glass opacity", 8, 95, keyOpDisplay, "%",
                val -> saveInt(ColorOs17Prefs.KEY_KEY_OPACITY, val, false));

        addSectionHeader("Luminous lighting");
        LinearLayout lightCard = addGroupCard();
        addSwitchRow(lightCard, "Luminous lighting",
                "Soft light along key edges and the top border.",
                cfg.contourEnabled, v -> saveBool(ColorOs17Prefs.KEY_CONTOUR_ENABLED, v, false));
        addDivider(lightCard);
        addSliderRow(lightCard, "Lighting intensity", 0, 100, cfg.contourIntensity, "%",
                val -> saveInt(ColorOs17Prefs.KEY_CONTOUR_INTENSITY, val, false));
        addDivider(lightCard);
        addSwitchRow(lightCard, "Top edge glow",
                "Subtle light along the top of the keyboard.",
                cfg.panelTopGlowEnabled, v -> saveBool(ColorOs17Prefs.KEY_PANEL_TOP_GLOW, v, false));
        addDivider(lightCard);
        addSwitchRow(lightCard, "Key outline",
                "Crisp highlight along each key.",
                cfg.keyContourEnabled, v -> saveBool(ColorOs17Prefs.KEY_KEY_CONTOUR, v, false));

        addSectionHeader("Enter & Rambler colors");
        LinearLayout colorCard = addGroupCard();
        addSegmentRow(colorCard, "Enter key color",
                new String[]{"Wallpaper", "Blue", "Pink", "Emerald", "Amber", "Custom", "Keys"},
                cfg.enterAccentMode, idx -> saveInt(ColorOs17Prefs.KEY_ENTER_ACCENT_MODE, idx, true));
        if (cfg.enterAccentMode == ColorOs17Prefs.ACCENT_CUSTOM) {
            addDivider(colorCard);
            addSwatchRow(colorCard, cfg.enterCustomColor, false);
        }
        addDivider(colorCard);
        addSwitchRow(colorCard, "ColorOS accent tuning",
                "Make wallpaper colors pop on the Enter key.",
                cfg.enterMonetBoost, v -> saveBool(ColorOs17Prefs.KEY_ENTER_MONET_BOOST, v, true));
        addDivider(colorCard);
        addRamblerBarControls(colorCard, cfg);

        addShapeAndKeysSection(cfg, false);
        addMotionAndHapticsSection(cfg);
    }

    // ---------------------------------------------------------------- Default Gboard dedicated screen

    private void populateDefaultGboardPage(ColorOs17Prefs.Config cfg) {
        if (cfg.uiStyle() != ColorOs17Prefs.UI_GBOARD) {
            addQuickSwitchBanner(
                    "Default Gboard UI is not active yet",
                    "Switch to Default Gboard UI to use stock Google styling.",
                    "Use Default Gboard",
                    () -> setUiStyle(ColorOs17Prefs.UI_GBOARD));
        }

        addSectionHeader("Stock Gboard theme");
        LinearLayout stockCard = addGroupCard();
        addCaptionRow(stockCard,
                "Default Gboard UI leaves Gboard's own theme engine untouched while keeping Rambler voice typing, offline speech packs, clipboard enhancements, and your other patches running.");
        addDivider(stockCard);
        addActionRow(stockCard,
                "Open Gboard's built-in Theme settings",
                "Pick Google Material You, colors, or key borders in Gboard Settings.",
                this::openNativeGboardSettings);

        addSectionHeader("Active add-ons");
        LinearLayout addonsCard = addGroupCard();
        addBigSubSettingRow(addonsCard,
                "Voice typing & Rambler",
                voiceSummary(cfg),
                0xFF2965DB, 0xFF5E9BFF, "MIC",
                null,
                () -> navigateTo(PAGE_VOICE));
        if (hasGboardPatchesSettings()) {
            addDivider(addonsCard);
            addBigSubSettingRow(addonsCard,
                    "Clipboard enhancements",
                    "Extended history, retention, and pin behavior.",
                    0xFF00A870, 0xFF39D99B, "CB",
                    null,
                    () -> launchGboardPatches(FEATURE_CLIPBOARD));
            addDivider(addonsCard);
            addBigSubSettingRow(addonsCard,
                    "All extra patches & backup",
                    "Manage every Morphe patch and backup your preferences.",
                    0xFF6B5B95, 0xFFA28FD0, "GP",
                    null,
                    this::launchGboardPatches);
        }
    }

    private void openNativeGboardSettings() {
        String[] candidates = {
                "com.google.android.apps.inputmethod.libs.theme.listing.ThemeListingActivity",
                "com.android.inputmethod.latin.settings.SettingsActivity"
        };
        for (String cls : candidates) {
            Intent intent = new Intent();
            intent.setClassName(getPackageName(), cls);
            if (getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                try {
                    startActivity(intent);
                    return;
                } catch (RuntimeException ignored) {
                }
            }
        }
        Toast.makeText(this, "Open Gboard Settings → Theme to customize stock themes", Toast.LENGTH_SHORT).show();
        finish();
    }

    // ---------------------------------------------------------------- Voice & Rambler screen

    private void populateVoicePage(ColorOs17Prefs.Config cfg) {
        addSectionHeader("Offline Rambler");
        offlineSettings = new OfflineSettings(this, addGroupCard(), uiDark,
                uiDark ? 0xff9bc5ff : 0xff1854a3);

        if (hasGboardPatchesSettings()) {
            addSectionHeader("Rambler voice options");
            LinearLayout ramblerCard = addGroupCard();
            addBigSubSettingRow(ramblerCard,
                    "Advanced Voice Typing (Rambler)",
                    "Auto-stop timer, punctuation, speech services, and diagnostics.",
                    0xFF2965DB, 0xFF5E9BFF, "RV",
                    null,
                    () -> launchGboardPatches(FEATURE_AI_VOICE_GROUP, FEATURE_ADVANCED_VOICE));
        }

        addSectionHeader("Rambler light bar");
        LinearLayout barCard = addGroupCard();
        addRamblerBarControls(barCard, cfg);
    }

    // ---------------------------------------------------------------- Shared theme sections

    private void addRamblerBarControls(LinearLayout card, ColorOs17Prefs.Config cfg) {
        if (cfg.glass != null) {
            addSwitchRow(card, "Match Rambler to glass",
                    cfg.glass.screen() ? "Translucent light lets the app colors show through."
                            : "Use the current background for the voice bar, sparkles and check mark.",
                    cfg.ramblerMode == ColorOs17Prefs.BAR_GLASS,
                    enabled -> saveBool(ColorOs17Prefs.KEY_MATCH_GLASS, enabled, true));
            if (cfg.ramblerMode == ColorOs17Prefs.BAR_GLASS) return;
            addDivider(card);
        }
        addSegmentRow(card, "Rambler light bar",
                new String[]{"Blue", "Enter", "Wallpaper", "Custom"},
                cfg.ramblerMode, idx -> saveInt(ColorOs17Prefs.KEY_RAMBLER_MODE, idx, true));
        if (cfg.ramblerMode == ColorOs17Prefs.BAR_CUSTOM) {
            addDivider(card);
            addSwatchRow(card, cfg.ramblerColor, true);
        }
    }

    private void addShapeAndKeysSection(ColorOs17Prefs.Config cfg, boolean includeQualityTier) {
        addSectionHeader("Shape, keys & typography");
        LinearLayout card = addGroupCard();
        if (includeQualityTier) {
            addSegmentRow(card, "Effects quality",
                    new String[]{"Full", "Balanced", "Solid"},
                    cfg.visualTier, idx -> saveInt(ColorOs17Prefs.KEY_VISUAL_TIER, idx, true));
            addDivider(card);
        }
        addSliderRow(card, "Key corner radius", 4, 24, cfg.keyCornerDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_KEY_CORNER_DP, val, false));
        addDivider(card);
        addSliderRow(card, "Panel top corner radius", 0, 36, cfg.panelCornerDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_PANEL_CORNER_DP, val, false));
        addDivider(card);
        addSwitchRow(card, "Seamless navigation bar",
                "Extend keyboard glass behind the bottom bar.",
                cfg.seamlessNavBar, v -> saveBool(ColorOs17Prefs.KEY_SEAMLESS_NAV, v, false));
        addDivider(card);
        addSliderRow(card, "Side margin", 0, 24, cfg.sidePaddingDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_SIDE_PADDING_DP, val, false));
        addDivider(card);
        addSwitchRow(card, "OPPO Sans",
                "Use OPPO Sans on keys and toolbar.",
                cfg.oppoFontEnabled, v -> saveBool(ColorOs17Prefs.KEY_OPPO_FONT, v, false));
        addDivider(card);
        addSliderRow(card, "Key font size", 80, 130, cfg.keyFontScalePct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_FONT_SCALE_PCT, val, false));
        addDivider(card);
        addSwitchRow(card, "Custom outline icons",
                "Clean vector Shift, Delete, Enter, and toolbar icons.",
                cfg.oppoIconsEnabled, v -> saveBool(ColorOs17Prefs.KEY_OPPO_ICONS, v, false));
        addDivider(card);
        addSwitchRow(card, "Writing tools icon",
                "Color gradient on the AI Proofread / Writing Tools button.",
                cfg.writingToolsIconEnabled, v -> saveBool(ColorOs17Prefs.KEY_WRITING_TOOLS_ICON, v, false));
        addDivider(card);
        addSwitchRow(card, "Hide top-row number hints",
                "Keep the small corner numbers off letter keys.",
                cfg.hideSubLabels, v -> saveBool(ColorOs17Prefs.KEY_HIDE_SUB_LABELS, v, false));
        addDivider(card);
        addSwitchRow(card, "Align tools to the right",
                "Place toolbar icons on the right side.",
                cfg.rightAlignToolbar, v -> saveBool(ColorOs17Prefs.KEY_RIGHT_ALIGN_TOOLBAR, v, false));
    }

    private void addMotionAndHapticsSection(ColorOs17Prefs.Config cfg) {
        addSectionHeader("Motion, popups & haptics");
        LinearLayout card = addGroupCard();
        addSegmentRow(card, "Key press popups",
                new String[]{"Glass", "Gboard"},
                cfg.popupMode == ColorOs17Prefs.POPUP_STOCK ? 1 : 0,
                idx -> saveInt(ColorOs17Prefs.KEY_POPUP_MODE,
                        idx == 1 ? ColorOs17Prefs.POPUP_STOCK : ColorOs17Prefs.POPUP_GLASS, false));
        addDivider(card);
        addSwitchRow(card, "Nearby keys",
                "Light nearby keys as you type.",
                cfg.neighborGlowEnabled, v -> saveBool(ColorOs17Prefs.KEY_NEIGHBOR_GLOW, v, false));
        addDivider(card);
        addSwitchRow(card, "Touch light",
                "Follow your finger with a soft glow.",
                cfg.spotlightEnabled, v -> saveBool(ColorOs17Prefs.KEY_SPOTLIGHT, v, false));
        addDivider(card);
        addSwitchRow(card, "Key motion",
                "Gently press and release each key.",
                cfg.springPressEnabled, v -> saveBool(ColorOs17Prefs.KEY_SPRING_PRESS, v, false));
        addDivider(card);
        addSegmentRow(card, "Spring feel",
                new String[]{"Subtle", "Normal", "Bouncy"},
                cfg.springStrength, idx -> saveInt(ColorOs17Prefs.KEY_SPRING_STRENGTH, idx, false));
        addDivider(card);
        boolean oplusSupported = OplusHaptics.isSupported(this);
        addSwitchRow(card, "OPPO haptics",
                oplusSupported ? "Feel a crisp tick on each tap." : "Unavailable on this device.",
                cfg.oplusHapticsEnabled, v -> saveBool(ColorOs17Prefs.KEY_OPLUS_HAPTICS, v, false));
        addDivider(card);
        addSwitchRow(card, "Save power",
                "Simplify effects when battery saver is active.",
                cfg.respectPowerMode, v -> saveBool(ColorOs17Prefs.KEY_RESPECT_POWER_MODE, v, false));
    }

    // ---------------------------------------------------------------- Summaries

    private String liquidGlassSummary() {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        String pic = GlassPictures.resolve(this, sp);
        String picName = GlassPictures.displayName(this, pic);
        int kind = sp == null ? ColorOs17Prefs.GLASS_KIND_CLEAR
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_KIND, ColorOs17Prefs.GLASS_KIND_CLEAR),
                ColorOs17Prefs.GLASS_KIND_CLEAR, ColorOs17Prefs.GLASS_KIND_FROSTED);
        int ink = sp == null ? ColorOs17Prefs.INK_AUTO
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_INK, ColorOs17Prefs.INK_AUTO),
                ColorOs17Prefs.INK_AUTO, ColorOs17Prefs.INK_CUSTOM);
        String inkName = ink == ColorOs17Prefs.INK_WHITE ? "White ink"
                : ink == ColorOs17Prefs.INK_BLACK ? "Black ink"
                : ink == ColorOs17Prefs.INK_CUSTOM ? "Custom ink" : "Auto ink";
        return picName + " · " + GLASS_KIND_NAMES[kind] + " · " + inkName;
    }

    private String colorOsSummary(ColorOs17Prefs.Config cfg) {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        int storedTheme = sp == null ? cfg.themeMode
                : sp.getInt(ColorOs17Prefs.KEY_THEME_MODE, ColorOs17Prefs.THEME_AUTO);
        String theme = storedTheme == ColorOs17Prefs.THEME_DARK ? "Dark"
                : storedTheme == ColorOs17Prefs.THEME_LIGHT ? "Light" : "Auto";
        String tier = cfg.visualTier == ColorOs17Prefs.TIER_SOLID ? "Solid"
                : cfg.visualTier == ColorOs17Prefs.TIER_BALANCED ? "Balanced" : "Full";
        return theme + " · " + tier + " · " + cfg.blurRadiusPx + "px blur";
    }

    private String voiceSummary(ColorOs17Prefs.Config cfg) {
        String bar = cfg.ramblerMode == ColorOs17Prefs.BAR_GLASS ? "Glass bar"
                : cfg.ramblerMode == ColorOs17Prefs.BAR_ENTER ? "Enter bar"
                : cfg.ramblerMode == ColorOs17Prefs.BAR_WALLPAPER ? "Wallpaper bar"
                : cfg.ramblerMode == ColorOs17Prefs.BAR_CUSTOM ? "Custom bar" : "Blue bar";
        return OfflineSettings.summary(this) + " · " + bar;
    }

    // ---------------------------------------------------------------- Gboard Patches launch

    private boolean hasGboardPatchesSettings() {
        Intent intent = new Intent();
        intent.setClassName(getPackageName(), PATCHES_ACTIVITY);
        return getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null;
    }

    private void launchGboardPatches(String... navigationPath) {
        Intent intent = new Intent();
        intent.setClassName(getPackageName(), PATCHES_ACTIVITY);
        if (navigationPath != null && navigationPath.length > 0) {
            intent.putStringArrayListExtra(PATCHES_NAV_EXTRA,
                    new java.util.ArrayList<>(java.util.Arrays.asList(navigationPath)));
        }
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            Toast.makeText(this, "Could not open Gboard Patches", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------------------------------------------------------- UI Components

    private void addQuickSwitchBanner(String titleText, String subtitleText, String buttonText, Runnable onSwitch) {
        LinearLayout card = addGroupCard();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(14), dp(INSET), dp(14));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        t.setTypeface(fontSemiBold);
        t.setTextColor(uiDark ? 0xF2FFFFFF : 0xEB000000);
        texts.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitleText);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        s.setTypeface(fontRegular);
        s.setTextColor(uiDark ? 0x99FFFFFF : 0x8C000000);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginEnd(dp(MEDIUM));
        row.addView(texts, tlp);

        TextView btn = new TextView(this);
        btn.setText(buttonText);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btn.setTypeface(fontSemiBold);
        btn.setTextColor(HctColorUtil.contrastForeground(accentColor));
        btn.setPadding(dp(14), dp(9), dp(14), dp(9));
        btn.setBackground(makeSquircle(accentColor, dp(999)));
        btn.setOnClickListener(v -> onSwitch.run());
        row.addView(btn);

        card.addView(row);
    }

    private void addUiOptionRow(
            LinearLayout card,
            int uiStyle,
            boolean selected,
            String titleText,
            String subtitleText,
            int badgeStart,
            int badgeEnd,
            String badgeLabel,
            int targetPage) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(14), dp(INSET), dp(14));

        row.addView(makeBadge(badgeStart, badgeEnd, badgeLabel, 44));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        t.setTypeface(selected ? fontSemiBold : fontMedium);
        t.setTextColor(uiDark ? 0xF2FFFFFF : 0xEB000000);
        texts.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitleText);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
        s.setTypeface(fontRegular);
        s.setTextColor(uiDark ? 0x8CFFFFFF : 0x80000000);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(12));
        tlp.setMarginEnd(dp(8));
        row.addView(texts, tlp);

        // Quick "Edit ›" pill directly into this theme's dedicated settings screen
        TextView editBtn = new TextView(this);
        editBtn.setText("Edit ›");
        editBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        editBtn.setTypeface(fontSemiBold);
        editBtn.setTextColor(selected ? accentColor : (uiDark ? 0xCCFFFFFF : 0xB8000000));
        editBtn.setPadding(dp(11), dp(6), dp(11), dp(6));
        editBtn.setBackground(makeSquircle(uiDark ? 0xFF28282E : 0xFFECEEF2, dp(999)));
        editBtn.setOnClickListener(v -> navigateTo(targetPage));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.setMarginEnd(dp(10));
        row.addView(editBtn, elp);

        row.addView(makeRadioIndicator(selected));
        row.setOnClickListener(v -> setUiStyle(uiStyle));
        card.addView(row);
    }

    private void setUiStyle(int uiStyle) {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        if (sp == null) return;
        sp.edit()
                .putInt(ColorOs17Prefs.KEY_UI_STYLE, uiStyle)
                .putBoolean(ColorOs17Prefs.KEY_ENABLED, uiStyle != ColorOs17Prefs.UI_GBOARD)
                .apply();
        ColorOs17Prefs.notifyChanged();
        rebuildUi(true);
    }

    private void addBigSubSettingRow(
            LinearLayout card,
            String titleText,
            String subtitleText,
            int badgeStart,
            int badgeEnd,
            String badgeLabel,
            String pillTag,
            Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(15), dp(INSET), dp(15));

        row.addView(makeBadge(badgeStart, badgeEnd, badgeLabel, 44));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);

        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        t.setTypeface(fontMedium);
        t.setTextColor(uiDark ? 0xF2FFFFFF : 0xEB000000);
        titleLine.addView(t);

        if (pillTag != null) {
            TextView pill = new TextView(this);
            pill.setText(pillTag);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            pill.setTypeface(fontSemiBold);
            pill.setTextColor(HctColorUtil.contrastForeground(accentColor));
            pill.setPadding(dp(8), dp(2), dp(8), dp(2));
            pill.setBackground(makeSquircle(accentColor, dp(999)));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.setMarginStart(dp(8));
            titleLine.addView(pill, plp);
        }
        texts.addView(titleLine);

        if (subtitleText != null && !subtitleText.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitleText);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setTypeface(fontRegular);
            s.setTextColor(uiDark ? 0x8CFFFFFF : 0x80000000);
            s.setPadding(0, dp(3), 0, 0);
            texts.addView(s);
        }

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(14));
        tlp.setMarginEnd(dp(10));
        row.addView(texts, tlp);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        chevron.setTypeface(fontRegular);
        chevron.setTextColor(uiDark ? 0x66FFFFFF : 0x59000000);
        row.addView(chevron);

        row.setOnClickListener(v -> onClick.run());
        card.addView(row);
    }

    private void addCaptionRow(LinearLayout card, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(fontRegular);
        tv.setTextColor(uiDark ? 0x8CFFFFFF : 0x80000000);
        tv.setPadding(dp(INSET), dp(4), dp(INSET), dp(14));
        card.addView(tv);
    }

    private View makeBadge(int startColor, int endColor, String label, int sizeDp) {
        TextView badge = new TextView(this);
        badge.setText(label);
        badge.setGravity(Gravity.CENTER);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, label.length() >= 3 ? 11.5f : 14f);
        badge.setTypeface(fontSemiBold);
        badge.setTextColor(0xFFFFFFFF);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        bg.setCornerRadius(dp(14));
        badge.setBackground(bg);
        badge.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return badge;
    }

    private View makeRadioIndicator(boolean selected) {
        FrameLayout ring = new FrameLayout(this);
        GradientDrawable outer = new GradientDrawable();
        outer.setShape(GradientDrawable.OVAL);
        outer.setColor(selected ? accentColor : Color.TRANSPARENT);
        outer.setStroke(dp(2), selected ? accentColor : (uiDark ? 0x55FFFFFF : 0x44000000));
        ring.setBackground(outer);
        if (selected) {
            View inner = new View(this);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(HctColorUtil.contrastForeground(accentColor));
            inner.setBackground(dot);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(8), dp(8));
            ilp.gravity = Gravity.CENTER;
            ring.addView(inner, ilp);
        }
        ring.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        return ring;
    }

    private void addActionRow(LinearLayout card, String title, String subtitle, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(14), dp(INSET), dp(14));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(fontMedium);
        t.setTextColor(uiDark ? 0xF2FFFFFF : 0xEB000000);
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setTypeface(fontRegular);
            s.setTextColor(uiDark ? 0x8CFFFFFF : 0x80000000);
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
        }

        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        chevron.setTextColor(uiDark ? 0x66FFFFFF : 0x59000000);
        row.addView(chevron);

        row.setOnClickListener(v -> onClick.run());
        card.addView(row);
    }

    private void addSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(fontSemiBold);
        tv.setTextColor(uiDark ? 0x80FFFFFF : 0x73000000);
        tv.setPadding(dp(14), dp(18), dp(14), dp(8));
        contentColumn.addView(tv);
    }

    private LinearLayout addGroupCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeSquircle(uiDark ? 0xFF17171A : 0xFFFFFFFF, dp(22)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        contentColumn.addView(card, lp);
        return card;
    }

    private void addDivider(LinearLayout card) {
        View line = new View(this);
        line.setBackgroundColor(uiDark ? 0x16FFFFFF : 0x0F000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.setMarginStart(dp(INSET));
        lp.setMarginEnd(dp(INSET));
        card.addView(line, lp);
    }

    private void addSwitchRow(LinearLayout card, String title, String subtitle, boolean checked, BoolCallback onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(14), dp(INSET), dp(14));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(fontRegular);
        t.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
            s.setTypeface(fontRegular);
            s.setTextColor(uiDark ? 0x80FFFFFF : 0x80000000);
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
        }

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginEnd(dp(14));
        row.addView(texts, textLp);

        CouiSwitchView sw = new CouiSwitchView(this, checked, accentColor, uiDark);
        row.addView(sw, new LinearLayout.LayoutParams(dp(46), dp(26)));

        row.setOnClickListener(v -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next, true);
            onChange.onValue(next);
        });
        card.addView(row);
    }

    private void addSegmentRow(LinearLayout card, String title, String[] labels, int selectedIndex, IntCallback onChange) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(INSET), dp(14), dp(INSET), dp(14));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(fontRegular);
        t.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        wrap.addView(t);

        LinearLayout segBar = new LinearLayout(this);
        segBar.setOrientation(LinearLayout.HORIZONTAL);
        segBar.setBackground(makeSquircle(uiDark ? 0xFF28282C : 0xFFECEEF1, dp(LARGE)));
        segBar.setPadding(dp(TINY), dp(TINY), dp(TINY), dp(TINY));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(10);

        final TextView[] buttons = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView btn = new TextView(this);
            btn.setText(labels[i]);
            btn.setGravity(Gravity.CENTER);
            btn.setSingleLine(true);
            if (Build.VERSION.SDK_INT >= 26) {
                btn.setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1, TypedValue.COMPLEX_UNIT_SP);
            }
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, labels.length > 4 ? 11.5f : 13f);
            btn.setPadding(dp(labels.length > 4 ? 3 : 6), dp(9), dp(labels.length > 4 ? 3 : 6), dp(9));
            styleSegmentButton(btn, i == selectedIndex);
            btn.setOnClickListener(v -> {
                for (int j = 0; j < buttons.length; j++) {
                    styleSegmentButton(buttons[j], j == idx);
                }
                onChange.onValue(idx);
            });
            buttons[i] = btn;
            segBar.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        wrap.addView(segBar, barLp);
        card.addView(wrap);
    }

    private void styleSegmentButton(TextView btn, boolean selected) {
        if (selected) {
            btn.setBackground(makeSquircle(accentColor, dp(13)));
            btn.setTextColor(HctColorUtil.contrastForeground(accentColor));
            btn.setTypeface(fontMedium);
        } else {
            btn.setBackground(null);
            btn.setTextColor(uiDark ? 0xB8FFFFFF : 0xB8000000);
            btn.setTypeface(fontRegular);
        }
    }

    private void addSliderRow(
            LinearLayout card,
            String title,
            int min,
            int max,
            int current,
            String unit,
            IntCallback onChange) {
        addFormattedSliderRow(card, title, min, max, current, v -> v + unit, onChange);
    }

    private void addSignedSliderRow(
            LinearLayout card,
            String title,
            int min,
            int max,
            int current,
            IntCallback onChange) {
        addFormattedSliderRow(card, title, min, max, current, v -> {
            if (v == 0) return "Clear";
            return (v > 0 ? "White +" : "Dark ") + Math.abs(v) + "%";
        }, onChange);
    }

    private void addFormattedSliderRow(
            LinearLayout card,
            String title,
            int min,
            int max,
            int current,
            ValueFormatter formatter,
            IntCallback onChange) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(INSET), dp(12), dp(INSET), dp(12));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(fontRegular);
        t.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        header.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueLabel = new TextView(this);
        valueLabel.setText(formatter.format(current));
        valueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        valueLabel.setTypeface(fontMedium);
        valueLabel.setTextColor(uiDark ? 0x99FFFFFF : 0x99000000);
        header.addView(valueLabel);
        wrap.addView(header);

        SeekBar sb = new SeekBar(this);
        sb.setMax(Math.max(1, max - min));
        sb.setProgress(Math.max(0, Math.min(max - min, current - min)));
        sb.setSplitTrack(false);
        sb.setPadding(dp(11), dp(TINY), dp(11), dp(TINY));

        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setShape(GradientDrawable.RECTANGLE);
        trackBg.setCornerRadius(dp(6));
        trackBg.setColor(uiDark ? 0x2EFFFFFF : 0x1F000000);
        trackBg.setSize(-1, dp(6));

        GradientDrawable trackFill = new GradientDrawable();
        trackFill.setShape(GradientDrawable.RECTANGLE);
        trackFill.setCornerRadius(dp(6));
        trackFill.setColor(accentColor);
        trackFill.setSize(-1, dp(6));

        ClipDrawable progressClip = new ClipDrawable(trackFill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{trackBg, progressClip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        layers.setLayerGravity(0, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        layers.setLayerGravity(1, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        layers.setLayerHeight(0, dp(6));
        layers.setLayerHeight(1, dp(6));
        sb.setProgressDrawable(layers);

        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(0xFFFFFFFF);
        thumb.setStroke(dp(1.5f), uiDark ? 0x26000000 : 0x1A000000);
        thumb.setSize(dp(22), dp(22));
        sb.setThumb(thumb);

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = min + progress;
                valueLabel.setText(formatter.format(val));
                if (fromUser) {
                    onChange.onValue(val);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(SMALL);
        wrap.addView(sb, sbLp);

        card.addView(wrap);
    }

    private void addSwatchRow(LinearLayout card, int selectedColor, boolean rambler) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(INSET), dp(MEDIUM), dp(INSET), dp(INSET));

        TextView label = new TextView(this);
        label.setText("Custom color swatches");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        label.setTypeface(fontRegular);
        label.setTextColor(uiDark ? 0xA8FFFFFF : 0xA8000000);
        wrap.addView(label);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(MEDIUM);

        for (int color : CUSTOM_SWATCHES) {
            View dot = new View(this);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(color);
            if ((color & 0xFFFFFF) == (selectedColor & 0xFFFFFF)) {
                gd.setStroke(dp(3), uiDark ? 0xFFFFFFFF : 0xFF1A1A1A);
            }
            dot.setBackground(gd);
            dot.setOnClickListener(v -> {
                SharedPreferences sp = ColorOs17Prefs.prefs(this);
                if (sp == null) return;
                if (rambler) {
                    sp.edit()
                            .putInt(ColorOs17Prefs.KEY_RAMBLER_MODE, ColorOs17Prefs.BAR_CUSTOM)
                            .putInt(ColorOs17Prefs.KEY_RAMBLER_COLOR, color)
                            .apply();
                } else {
                    sp.edit()
                            .putInt(ColorOs17Prefs.KEY_ENTER_ACCENT_MODE, ColorOs17Prefs.ACCENT_CUSTOM)
                            .putInt(ColorOs17Prefs.KEY_ENTER_CUSTOM_COLOR, color)
                            .apply();
                }
                ColorOs17Prefs.notifyChanged();
                rebuildUi(true);
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(34), dp(34));
            dlp.setMarginEnd(dp(MEDIUM));
            row.addView(dot, dlp);
        }

        wrap.addView(row, rowLp);
        card.addView(wrap);
    }

    private void saveBool(String key, boolean value, boolean rebuild) {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        if (sp == null) return;
        sp.edit().putBoolean(key, value).apply();
        ColorOs17Prefs.notifyChanged();
        if (rebuild) {
            rebuildUi(true);
        }
    }

    private void saveInt(String key, int value, boolean rebuild) {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        if (sp == null) return;
        sp.edit().putInt(key, value).apply();
        ColorOs17Prefs.notifyChanged();
        if (rebuild) {
            rebuildUi(true);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private GradientDrawable makeSquircle(int fillColor, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private void configureSystemBars(int bgColor, boolean lightIcons) {
        try {
            Window window = getWindow();
            if (window == null) return;
            window.setBackgroundDrawable(new ColorDrawable(bgColor));
            window.setStatusBarColor(bgColor);
            window.setNavigationBarColor(screenPreviewActive ? Color.TRANSPARENT : bgColor);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.setNavigationBarContrastEnforced(!screenPreviewActive);
            }
            View decor = window.peekDecorView();
            if (decor == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController ctrl = decor.getWindowInsetsController();
                if (ctrl != null) {
                    int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ctrl.setSystemBarsAppearance(lightIcons ? flags : 0, flags);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Renders a Panta-style miniature glass keyboard preview card. */
    private static final class GlassCardView extends View {
        private final String pictureId;
        private final String label;
        private final boolean selected;
        private final int accentColor;
        private final boolean darkUi;
        private final float density;
        private final RectF bounds = new RectF();

        GlassCardView(Context ctx, String pictureId, String label, boolean selected,
                      int accentColor, boolean darkUi, float density) {
            super(ctx);
            this.pictureId = pictureId;
            this.label = label;
            this.selected = selected;
            this.accentColor = accentColor;
            this.darkUi = darkUi;
            this.density = density;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            bounds.set(0f, 0f, w, h);
            GlassPictures.drawCard(canvas, getContext(), pictureId, label, bounds,
                    selected, accentColor, darkUi, density);
        }
    }

    private static final class CouiSwitchView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final int onTrackColor;
        private final int offTrackColor;

        private boolean checked;
        private float progress;
        private android.animation.ValueAnimator animator;

        CouiSwitchView(Activity ctx, boolean initialChecked, int accentColor, boolean dark) {
            super(ctx);
            this.checked = initialChecked;
            this.progress = initialChecked ? 1f : 0f;
            this.onTrackColor = accentColor;
            this.offTrackColor = dark ? 0x3DFFFFFF : 0x26000000;
            thumbPaint.setColor(0xFFFFFFFF);
            thumbPaint.setShadowLayer(4f, 0f, 1.5f, 0x28000000);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        boolean isChecked() {
            return checked;
        }

        void setChecked(boolean value, boolean animate) {
            if (animator != null) animator.cancel();
            this.checked = value;
            float target = value ? 1f : 0f;
            if (!animate) {
                this.progress = target;
                invalidate();
                return;
            }
            android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofFloat(progress, target);
            animator = anim;
            anim.setDuration(160L);
            anim.setInterpolator(new android.view.animation.DecelerateInterpolator(2f));
            anim.addUpdateListener(a -> {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (animator != null) animator.cancel();
            progress = checked ? 1f : 0f;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float r = h * 0.5f;
            trackRect.set(0f, 0f, w, h);
            trackPaint.setColor(blendArgb(offTrackColor, onTrackColor, progress));
            canvas.drawRoundRect(trackRect, r, r, trackPaint);

            float pad = h * 0.12f;
            float thumbR = (h - pad * 2f) * 0.5f;
            float minCx = pad + thumbR;
            float maxCx = w - pad - thumbR;
            float cx = minCx + (maxCx - minCx) * progress;
            canvas.drawCircle(cx, h * 0.5f, thumbR, thumbPaint);
        }

        private static int blendArgb(int c0, int c1, float t) {
            float inv = 1f - t;
            int a = Math.round(Color.alpha(c0) * inv + Color.alpha(c1) * t);
            int r = Math.round(Color.red(c0) * inv + Color.red(c1) * t);
            int g = Math.round(Color.green(c0) * inv + Color.green(c1) * t);
            int b = Math.round(Color.blue(c0) * inv + Color.blue(c1) * t);
            return Color.argb(a, r, g, b);
        }
    }

    /**
     * Full-window preview backdrop belonging strictly to the Settings Activity underneath the IME
     * window so the user immediately sees real live cross-window blur through Screen Glass while
     * dragging sliders. Never painted into Gboard's own keyboard renderer.
     */
    private static final class ScreenPreviewBackdropView extends View {
        private final float density;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int mode = ColorOs17Prefs.PREVIEW_BG_COLOR;
        private int imeBottomPx;

        ScreenPreviewBackdropView(Context ctx, float density) {
            super(ctx);
            this.density = density;
        }

        void setMode(int mode) {
            if (this.mode != mode) {
                this.mode = mode;
                invalidate();
            }
        }

        void setImeBottomPx(int imeBottomPx) {
            if (this.imeBottomPx != imeBottomPx) {
                this.imeBottomPx = imeBottomPx;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (mode == ColorOs17Prefs.PREVIEW_BG_WHITE) {
                canvas.drawColor(0xFFFFFFFF);
                paint.setColor(0xFFF0F3F8);
                float top = h - Math.max(h * 0.45f, imeBottomPx);
                rect.set(16f * density, top + 20f * density, w - 16f * density, top + 96f * density);
                canvas.drawRoundRect(rect, 22f * density, 22f * density, paint);
                return;
            }
            if (mode == ColorOs17Prefs.PREVIEW_BG_BLACK) {
                canvas.drawColor(0xFF000000);
                paint.setColor(0xFF141820);
                float top = h - Math.max(h * 0.45f, imeBottomPx);
                rect.set(16f * density, top + 20f * density, w - 16f * density, top + 96f * density);
                canvas.drawRoundRect(rect, 22f * density, 22f * density, paint);
                return;
            }

            // Rich Color preview: large 72-160 dp shapes in the IME region so their structure survives 32px blur
            canvas.drawColor(0xFF131926);
            float regionH = imeBottomPx > 80 * density ? imeBottomPx : h * 0.46f;
            float baseTop = h - regionH;

            // Coral circular avatar (left-upper)
            paint.setColor(0xFFFF6450);
            float avR = 46f * density;
            canvas.drawCircle(56f * density, baseTop + 56f * density, avR, paint);

            // Large cobalt rounded chat bubble (right-upper)
            paint.setColor(0xFF2872FF);
            rect.set(w * 0.34f, baseTop + 18f * density, w - 16f * density, baseTop + 114f * density);
            canvas.drawRoundRect(rect, 28f * density, 28f * density, paint);

            // Mint row card (left-middle)
            paint.setColor(0xFF22CFA0);
            rect.set(16f * density, baseTop + 124f * density, w * 0.58f, baseTop + 208f * density);
            canvas.drawRoundRect(rect, 26f * density, 26f * density, paint);

            // Soft violet card (right-middle/lower)
            paint.setColor(0xFF9160FF);
            rect.set(w * 0.50f, baseTop + 150f * density, w - 16f * density, baseTop + 266f * density);
            canvas.drawRoundRect(rect, 28f * density, 28f * density, paint);

            // Warm amber pill (lower-left, extending toward the nav bar)
            paint.setColor(0xFFFFA834);
            rect.set(22f * density, baseTop + 226f * density, w * 0.52f, h - 18f * density);
            canvas.drawRoundRect(rect, 26f * density, 26f * density, paint);

            // Neutral text-like bars across bubbles for spatial contrast
            paint.setColor(0x55FFFFFF);
            rect.set(w * 0.40f, baseTop + 44f * density, w - 38f * density, baseTop + 58f * density);
            canvas.drawRoundRect(rect, 7f * density, 7f * density, paint);
            rect.set(w * 0.40f, baseTop + 70f * density, w - 76f * density, baseTop + 84f * density);
            canvas.drawRoundRect(rect, 7f * density, 7f * density, paint);
        }
    }

    private interface BoolCallback {
        void onValue(boolean value);
    }

    private interface IntCallback {
        void onValue(int value);
    }

    private interface ValueFormatter {
        String format(int value);
    }
}
