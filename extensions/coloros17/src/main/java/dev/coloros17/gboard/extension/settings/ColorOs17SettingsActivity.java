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
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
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
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsetsController;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import dev.coloros17.gboard.extension.drawable.CouiGlassKeyDrawable;
import dev.coloros17.gboard.extension.drawable.CouiVectorIcons;
import dev.coloros17.gboard.extension.glass.GlassPictures;
import dev.coloros17.gboard.extension.motion.OplusHaptics;
import dev.coloros17.gboard.extension.offline.OfflineSettings;
import dev.coloros17.gboard.extension.theme.ColorOs17Palette;
import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;
import dev.coloros17.gboard.extension.theme.CouiTypefaceLoader;
import dev.coloros17.gboard.extension.theme.HctColorUtil;

/**
 * Unified "UI & Patches" Settings hub for Gboard with a 3-way keyboard UI switcher
 * (Default Gboard UI, ColorOS 17 UI, Liquid Glass) and structured sub-settings pages
 * covering visual styling, Rambler voice typing, offline speech packs, clipboard, and patches.
 */
public final class ColorOs17SettingsActivity extends Activity {
    private static final int PAGE_HOME = 0;
    private static final int PAGE_LIQUID_GLASS = 1;
    private static final int PAGE_COLOROS = 2;
    private static final int PAGE_COLORS = 3;
    private static final int PAGE_LAYOUT = 4;
    private static final int PAGE_MOTION = 5;
    private static final int PAGE_VOICE = 6;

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

    private static final int[] CUSTOM_SWATCHES = {
            0xFFFF2E93, // Rose Pink
            0xFF0080FF, // ColorOS Blue
            0xFF8B5CF6, // Electric Violet
            0xFF00C27A, // Emerald
            0xFFFF9800, // Warm Amber
            0xFFFF453A  // Crimson Coral
    };

    private final Map<String, Bitmap> previewCache = new HashMap<>();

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

    private LinearLayout rootLayout;
    private ScrollView scrollView;
    private LinearLayout contentColumn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            currentPage = savedInstanceState.getInt(STATE_PAGE, PAGE_HOME);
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
        buildUi(0);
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !(backInvokedCallback instanceof OnBackInvokedCallback cb)) {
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
                SharedPreferences sp = ColorOs17Prefs.prefs(app);
                if (sp != null) {
                    sp.edit()
                            .putInt(ColorOs17Prefs.KEY_UI_STYLE, ColorOs17Prefs.UI_GLASS)
                            .putBoolean(ColorOs17Prefs.KEY_ENABLED, true)
                            .apply();
                }
                ColorOs17Prefs.notifyChanged();
                runOnUiThread(() -> {
                    importingPhoto = false;
                    previewCache.remove("photo");
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Liquid Glass photo updated", Toast.LENGTH_SHORT).show();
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
        }, "GlassPhotoImport").start();
    }

    private void navigateTo(int page) {
        currentPage = page;
        buildUi(0);
    }

    private void rebuildUi(boolean preserveScroll) {
        int scrollY = preserveScroll && scrollView != null ? scrollView.getScrollY() : 0;
        buildUi(scrollY);
    }

    private void buildUi(int restoreScrollY) {
        ColorOs17Prefs.Config cfg = ColorOs17Prefs.snapshot(this);
        ColorOs17Palette palette = ColorOs17Palette.resolve(this, cfg);
        boolean systemDark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        uiDark = cfg.uiStyle() == ColorOs17Prefs.UI_COLOROS ? palette.dark : systemDark;
        accentColor = cfg.uiStyle() == ColorOs17Prefs.UI_GBOARD
                ? (uiDark ? HctColorUtil.COUI_BLUE_DARK : HctColorUtil.COUI_BLUE_LIGHT)
                : palette.enterAccent;

        int pageBg = uiDark ? 0xFF000000 : 0xFFF2F3F6;
        int primaryText = uiDark ? 0xF2FFFFFF : 0xEB000000;

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(pageBg);
        rootLayout.setFitsSystemWindows(true);

        // Top bar
        LinearLayout topBarWrap = new LinearLayout(this);
        topBarWrap.setOrientation(LinearLayout.VERTICAL);
        topBarWrap.setPadding(dp(INSET), dp(SMALL), dp(INSET), dp(SMALL));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout backBtn = new FrameLayout(this);
        CouiGlassKeyDrawable backGlass = new CouiGlassKeyDrawable(
                null, CouiGlassKeyDrawable.ROLE_CIRCLE_PILL, density, null, null, false);
        backGlass.updateStyle(
                uiDark ? 0xFF1F1F23 : 0xF5FFFFFF,
                uiDark ? 0xFF2D2D31 : 0xFFE6E8EC,
                999f,
                uiDark ? 0.115f : 0.62f,
                uiDark ? 0.055f : 0.11f,
                uiDark,
                uiDark ? 0x30000000 : 0x16000000,
                cfg.version);
        backBtn.setBackground(backGlass);
        ImageView backIcon = new ImageView(this);
        backIcon.setImageDrawable(CouiVectorIcons.create(CouiVectorIcons.ICON_BACK_ARROW, density, primaryText, 25.5f));
        backIcon.setScaleType(ImageView.ScaleType.CENTER);
        backBtn.addView(backIcon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> {
            if (currentPage != PAGE_HOME) navigateTo(PAGE_HOME);
            else finish();
        });
        topBar.addView(backBtn, new LinearLayout.LayoutParams(dp(TARGET), dp(TARGET)));

        TextView title = new TextView(this);
        title.setText(pageTitle(currentPage));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        title.setTextColor(primaryText);
        title.setTypeface(fontSemiBold);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginStart(dp(MEDIUM));
        topBar.addView(title, titleLp);

        if (currentPage == PAGE_HOME) {
            TextView resetBtn = new TextView(this);
            resetBtn.setText("Reset");
            resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            resetBtn.setTypeface(fontMedium);
            resetBtn.setTextColor(primaryText);
            resetBtn.setGravity(Gravity.CENTER);
            resetBtn.setMinWidth(dp(78));
            resetBtn.setPadding(dp(INSET), 0, dp(INSET), 0);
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
            resetBtn.setOnClickListener(v -> confirmReset());
            topBar.addView(resetBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(TARGET)));
        }

        topBarWrap.addView(topBar);
        rootLayout.addView(topBarWrap);

        scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);

        contentColumn = new LinearLayout(this);
        contentColumn.setOrientation(LinearLayout.VERTICAL);
        contentColumn.setPadding(dp(INSET), dp(6), dp(INSET), dp(TARGET));
        scrollView.addView(contentColumn, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rootLayout.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        offlineSettings = null;
        populateCurrentPage(cfg);

        setContentView(rootLayout);
        configureSystemBars(pageBg, !uiDark);
        syncBackCallback(currentPage != PAGE_HOME);
        if (restoreScrollY > 0) {
            scrollView.post(() -> scrollView.scrollTo(0, restoreScrollY));
        }
    }

    private String pageTitle(int page) {
        switch (page) {
            case PAGE_LIQUID_GLASS: return "Liquid Glass";
            case PAGE_COLOROS: return "ColorOS 17 UI";
            case PAGE_COLORS: return "Colors & Rambler";
            case PAGE_LAYOUT: return "Keys, Font & Layout";
            case PAGE_MOTION: return "Motion & Haptics";
            case PAGE_VOICE: return "Voice & Rambler";
            case PAGE_HOME:
            default: return "UI & Patches";
        }
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("Reset settings?")
                .setMessage("Restore the keyboard UI, glass options, colors, and motion settings to their defaults.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> {
                    ColorOs17Prefs.resetDefaults(this);
                    Toast.makeText(this, "Settings reset to defaults", Toast.LENGTH_SHORT).show();
                    rebuildUi(false);
                })
                .show();
    }

    private void populateCurrentPage(ColorOs17Prefs.Config cfg) {
        contentColumn.removeAllViews();
        switch (currentPage) {
            case PAGE_LIQUID_GLASS:
                populateLiquidGlassPage(cfg);
                break;
            case PAGE_COLOROS:
                populateColorOsPage(cfg);
                break;
            case PAGE_COLORS:
                populateColorsPage(cfg);
                break;
            case PAGE_LAYOUT:
                populateLayoutPage(cfg);
                break;
            case PAGE_MOTION:
                populateMotionPage(cfg);
                break;
            case PAGE_VOICE:
                populateVoicePage();
                break;
            case PAGE_HOME:
            default:
                populateHomePage(cfg);
                break;
        }
    }

    // ---------------------------------------------------------------- Home page

    private void populateHomePage(ColorOs17Prefs.Config cfg) {
        addTryKeyboardField();

        // 1. Big 3-way Keyboard UI selector (exact requested order)
        addSectionHeader("Keyboard UI");
        LinearLayout uiCard = addGroupCard();
        int style = cfg.uiStyle();

        addUiOptionRow(uiCard,
                ColorOs17Prefs.UI_GBOARD,
                style == ColorOs17Prefs.UI_GBOARD,
                "Default Gboard UI",
                "Stock Google keyboard look. Rambler and patches stay on.",
                0xFF5F6368, 0xFF9AA0A6, "G");
        addDivider(uiCard);
        addUiOptionRow(uiCard,
                ColorOs17Prefs.UI_COLOROS,
                style == ColorOs17Prefs.UI_COLOROS,
                "ColorOS 17 UI",
                "Frosted backdrop blur, contour glow, and OPPO style.",
                0xFF1E7BFF, 0xFF5AB0FF, "17");
        addDivider(uiCard);
        addUiOptionRow(uiCard,
                ColorOs17Prefs.UI_GLASS,
                style == ColorOs17Prefs.UI_GLASS,
                "Liquid Glass",
                "Refractive glass keys for all languages with Rambler.",
                0xFF7B4BFF, 0xFF2FE3C2, "LG");

        // 2. Big visual & behavior sub-settings
        addSectionHeader("Customize");
        LinearLayout customCard = addGroupCard();

        addBigSubSettingRow(customCard,
                "Liquid Glass",
                liquidGlassSummary(cfg),
                0xFF7B4BFF, 0xFF2FE3C2, "LG",
                style == ColorOs17Prefs.UI_GLASS ? "Active" : null,
                () -> navigateTo(PAGE_LIQUID_GLASS));
        addDivider(customCard);
        addBigSubSettingRow(customCard,
                "ColorOS 17 Appearance",
                colorOsSummary(cfg),
                0xFF1E7BFF, 0xFF42A5FF, "OS",
                style == ColorOs17Prefs.UI_COLOROS ? "Active" : null,
                () -> navigateTo(PAGE_COLOROS));
        addDivider(customCard);
        addBigSubSettingRow(customCard,
                "Colors & Rambler Bar",
                colorsSummary(cfg),
                0xFFFF4D8D, 0xFFFF9A4A, "CLR",
                null,
                () -> navigateTo(PAGE_COLORS));
        addDivider(customCard);
        addBigSubSettingRow(customCard,
                "Keys, Font & Layout",
                layoutSummary(cfg),
                0xFF5865F2, 0xFF8B95FF, "Aa",
                null,
                () -> navigateTo(PAGE_LAYOUT));
        addDivider(customCard);
        addBigSubSettingRow(customCard,
                "Motion, Popups & Haptics",
                motionSummary(cfg),
                0xFF0FA583, 0xFF39D9A9, "FX",
                null,
                () -> navigateTo(PAGE_MOTION));

        // 3. Big Voice, Clipboard & Patches sub-settings
        addSectionHeader("Voice & Patches");
        LinearLayout patchesCard = addGroupCard();

        addBigSubSettingRow(patchesCard,
                "Voice Typing & Rambler",
                voiceSummary(),
                0xFF0080FF, 0xFF38C9FF, "MIC",
                null,
                () -> navigateTo(PAGE_VOICE));

        if (hasGboardPatchesSettings()) {
            addDivider(patchesCard);
            addBigSubSettingRow(patchesCard,
                    "Clipboard Enhancements",
                    "Retention time, item count, preview lines, character limit.",
                    0xFFFF8A00, 0xFFFFB84D, "CLP",
                    null,
                    () -> launchGboardPatches(FEATURE_CLIPBOARD));
            addDivider(patchesCard);
            addBigSubSettingRow(patchesCard,
                    "All Extra Patches & Backup",
                    "Advanced voice options, language models, tools, backup & about.",
                    0xFF6366F1, 0xFFA855F7, "ALL",
                    null,
                    () -> launchGboardPatches());
        }
    }

    // ---------------------------------------------------------------- Liquid Glass page

    private void populateLiquidGlassPage(ColorOs17Prefs.Config cfg) {
        addTryKeyboardField();

        if (cfg.uiStyle() != ColorOs17Prefs.UI_GLASS) {
            addQuickSwitchBanner(
                    "Liquid Glass is not active yet",
                    "Turn on Liquid Glass to see refraction on every key.",
                    "Use Liquid Glass",
                    () -> setUiStyle(ColorOs17Prefs.UI_GLASS));
        }

        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        int selectedPicture = sp == null ? GlassPictures.AURORA
                : GlassPictures.resolve(sp, sp.getInt(ColorOs17Prefs.KEY_GLASS_PICTURE, GlassPictures.AURORA));
        boolean hasPhoto = sp != null && sp.getInt(ColorOs17Prefs.KEY_GLASS_PHOTO_STAMP, 0) > 0;
        int photoStamp = sp == null ? 0 : sp.getInt(ColorOs17Prefs.KEY_GLASS_PHOTO_STAMP, 0);

        addSectionHeader("Background picture");
        LinearLayout picCard = addGroupCard();
        addGlassPictureGrid(picCard, selectedPicture, hasPhoto, photoStamp);
        addDivider(picCard);
        addActionRow(picCard,
                hasPhoto ? "Choose a different photo" : "Choose a photo from your device",
                "Uses any wallpaper or picture behind the glass keys.",
                this::openPhotoPicker);

        addSectionHeader("Glass optics");
        LinearLayout opticsCard = addGroupCard();
        int bendPct = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_BEND
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_BEND, ColorOs17Prefs.DEFAULT_GLASS_BEND), 0, 200);
        int frostPct = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_FROST
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_FROST, ColorOs17Prefs.DEFAULT_GLASS_FROST), 0, 100);
        int shinePct = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_SHINE
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_SHINE, ColorOs17Prefs.DEFAULT_GLASS_SHINE), 0, 200);
        int inkMode = sp == null ? ColorOs17Prefs.INK_AUTO
                : clamp(sp.getInt(ColorOs17Prefs.KEY_GLASS_INK, ColorOs17Prefs.INK_AUTO),
                        ColorOs17Prefs.INK_AUTO, ColorOs17Prefs.INK_BLACK);

        addSliderRow(opticsCard, "Refraction bend", 0, 200, bendPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_BEND, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Glass frost", 0, 100, frostPct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_FROST, val, false));
        addDivider(opticsCard);
        addSliderRow(opticsCard, "Edge shine", 0, 200, shinePct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_GLASS_SHINE, val, false));
        addDivider(opticsCard);
        addSegmentRow(opticsCard, "Key text color",
                new String[]{"Auto", "White", "Black"},
                inkMode,
                idx -> saveInt(ColorOs17Prefs.KEY_GLASS_INK, idx, false));

        addSectionHeader("Quality & shape");
        LinearLayout shapeCard = addGroupCard();
        addSegmentRow(shapeCard, "Effects quality",
                new String[]{"Full", "Balanced", "Solid"},
                cfg.visualTier,
                idx -> saveInt(ColorOs17Prefs.KEY_VISUAL_TIER, idx, false));
        addDivider(shapeCard);
        addSliderRow(shapeCard, "Key corner radius", 4, 18, cfg.keyCornerDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_KEY_CORNER_DP, val, false));
        addDivider(shapeCard);
        addSliderRow(shapeCard, "Panel top corner radius", 0, 36, cfg.panelCornerDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_PANEL_CORNER_DP, val, false));
        addDivider(shapeCard);
        addSwitchRow(shapeCard, "Seamless navigation bar",
                "Extend the picture behind the navigation bar.",
                cfg.seamlessNavBar, v -> saveBool(ColorOs17Prefs.KEY_SEAMLESS_NAV, v, false));
    }

    private void addGlassPictureGrid(LinearLayout card, int selectedPicture, boolean hasPhoto, int photoStamp) {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(MEDIUM), dp(MEDIUM), dp(MEDIUM), dp(MEDIUM));

        int totalItems = GlassPictures.NAMES.length + 1; // 6 scenes + Your photo
        for (int i = 0; i < totalItems; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rowLp.topMargin = dp(10);

            row.addView(buildPictureTile(i, selectedPicture, hasPhoto, photoStamp), tileParams(true));
            if (i + 1 < totalItems) {
                row.addView(buildPictureTile(i + 1, selectedPicture, hasPhoto, photoStamp), tileParams(false));
            } else {
                row.addView(new View(this), tileParams(false));
            }
            grid.addView(row, rowLp);
        }
        card.addView(grid);
    }

    private LinearLayout.LayoutParams tileParams(boolean start) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(96), 1f);
        if (start) lp.setMarginEnd(dp(5));
        else lp.setMarginStart(dp(5));
        return lp;
    }

    private View buildPictureTile(int index, int selectedPicture, boolean hasPhoto, int photoStamp) {
        boolean isPhotoTile = index == GlassPictures.NAMES.length;
        int pictureId = isPhotoTile ? GlassPictures.PHOTO : index;
        boolean selected = selectedPicture == pictureId;
        String label = isPhotoTile ? "Your photo" : GlassPictures.NAMES[index];

        FrameLayout tile = new FrameLayout(this);
        tile.setClipToOutline(true);
        tile.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(16));
            }
        });

        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (isPhotoTile && !hasPhoto) {
            GradientDrawable emptyBg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    uiDark ? new int[]{0xFF232530, 0xFF171820} : new int[]{0xFFE6EAF2, 0xFFD9E1EE});
            preview.setBackground(emptyBg);
        } else {
            String cacheKey = isPhotoTile ? ("photo_" + photoStamp) : ("scene_" + index);
            Bitmap bmp = previewCache.get(cacheKey);
            if (bmp == null) {
                bmp = Bitmap.createBitmap(180, 108, Bitmap.Config.ARGB_8888);
                GlassPictures.paint(this, pictureId, bmp);
                previewCache.put(cacheKey, bmp);
            }
            preview.setImageDrawable(new BitmapDrawable(getResources(), bmp));
        }
        tile.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Simulated mini glass key pills in the preview
        if (!isPhotoTile || hasPhoto) {
            LinearLayout keyRow = new LinearLayout(this);
            keyRow.setOrientation(LinearLayout.HORIZONTAL);
            keyRow.setGravity(Gravity.CENTER);
            keyRow.setPadding(dp(12), dp(14), dp(12), dp(28));
            for (int k = 0; k < 3; k++) {
                View pill = new View(this);
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.RECTANGLE);
                gd.setCornerRadius(dp(7));
                gd.setColor(0x38FFFFFF);
                gd.setStroke(Math.max(1, dp(0.9f)), 0x99FFFFFF);
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(24), 1f);
                if (k > 0) plp.setMarginStart(dp(5));
                keyRow.addView(pill, plp);
            }
            tile.addView(keyRow, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Bottom caption scrim (only over real artwork/photo, never over empty photo placeholder)
        if (!isPhotoTile || hasPhoto) {
            GradientDrawable scrim = new GradientDrawable(
                    GradientDrawable.Orientation.BOTTOM_TOP,
                    new int[]{0xAA000000, 0x00000000});
            View scrimView = new View(this);
            scrimView.setBackground(scrim);
            FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
            scrimLp.gravity = Gravity.BOTTOM;
            tile.addView(scrimView, scrimLp);

            TextView nameView = new TextView(this);
            nameView.setText(selected ? label + "  ✓" : label);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            nameView.setTypeface(fontSemiBold);
            nameView.setTextColor(0xFFFFFFFF);
            nameView.setPadding(dp(10), 0, dp(10), dp(7));
            FrameLayout.LayoutParams nameLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nameLp.gravity = Gravity.BOTTOM;
            tile.addView(nameView, nameLp);
        } else {
            LinearLayout placeholder = new LinearLayout(this);
            placeholder.setOrientation(LinearLayout.VERTICAL);
            placeholder.setGravity(Gravity.CENTER);
            TextView plus = new TextView(this);
            plus.setText("+");
            plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
            plus.setTypeface(fontMedium);
            plus.setTextColor(accentColor);
            placeholder.addView(plus);

            TextView nameView = new TextView(this);
            nameView.setText(label);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            nameView.setTypeface(fontSemiBold);
            nameView.setTextColor(uiDark ? 0xCCFFFFFF : 0xB8000000);
            placeholder.addView(nameView);

            tile.addView(placeholder, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Selection ring overlay
        View border = new View(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.RECTANGLE);
        ring.setCornerRadius(dp(16));
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(selected ? dp(2.5f) : Math.max(1, dp(0.8f)),
                selected ? accentColor : (uiDark ? 0x33FFFFFF : 0x1F000000));
        border.setBackground(ring);
        tile.addView(border, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        tile.setOnClickListener(v -> {
            if (isPhotoTile && !hasPhoto) {
                openPhotoPicker();
                return;
            }
            SharedPreferences sp = ColorOs17Prefs.prefs(this);
            if (sp != null) {
                sp.edit()
                        .putInt(ColorOs17Prefs.KEY_GLASS_PICTURE, pictureId)
                        .putInt(ColorOs17Prefs.KEY_UI_STYLE, ColorOs17Prefs.UI_GLASS)
                        .putBoolean(ColorOs17Prefs.KEY_ENABLED, true)
                        .apply();
                ColorOs17Prefs.notifyChanged();
            }
            rebuildUi(true);
        });
        return tile;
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

    // ---------------------------------------------------------------- ColorOS 17 page

    private void populateColorOsPage(ColorOs17Prefs.Config cfg) {
        addTryKeyboardField();

        if (cfg.uiStyle() != ColorOs17Prefs.UI_COLOROS) {
            addQuickSwitchBanner(
                    "ColorOS 17 UI is not active yet",
                    "Switch to ColorOS 17 UI to apply frosted blur and contour glow.",
                    "Use ColorOS 17 UI",
                    () -> setUiStyle(ColorOs17Prefs.UI_COLOROS));
        }

        addSectionHeader("Appearance");
        LinearLayout appCard = addGroupCard();
        addSegmentRow(appCard, "Effects",
                new String[]{"Full", "Balanced", "Solid"},
                cfg.visualTier, idx -> saveInt(ColorOs17Prefs.KEY_VISUAL_TIER, idx, true));
        addDivider(appCard);
        addSegmentRow(appCard, "Theme",
                new String[]{"Auto", "Dark", "Light"},
                cfg.themeMode, idx -> saveInt(ColorOs17Prefs.KEY_THEME_MODE, idx, true));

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
        addDivider(glassCard);
        addSliderRow(glassCard, "Key corner radius", 4, 18, cfg.keyCornerDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_KEY_CORNER_DP, val, false));
        addDivider(glassCard);
        addSliderRow(glassCard, "Panel top corner radius", 0, 36, cfg.panelCornerDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_PANEL_CORNER_DP, val, false));
        addDivider(glassCard);
        addSwitchRow(glassCard, "Seamless navigation bar",
                "Extend the panel below the keys.",
                cfg.seamlessNavBar, v -> saveBool(ColorOs17Prefs.KEY_SEAMLESS_NAV, v, false));

        addSectionHeader("Lighting");
        LinearLayout contourCard = addGroupCard();
        addSwitchRow(contourCard, "Contour glow",
                "Light the edges of the glass.",
                cfg.contourEnabled, v -> saveBool(ColorOs17Prefs.KEY_CONTOUR_ENABLED, v, false));
        addDivider(contourCard);
        addSliderRow(contourCard, "Contour intensity", 0, 100, cfg.contourIntensity, "%",
                val -> saveInt(ColorOs17Prefs.KEY_CONTOUR_INTENSITY, val, false));
        addDivider(contourCard);
        addSwitchRow(contourCard, "Panel edge",
                "Highlight the top of the keyboard.",
                cfg.panelTopGlowEnabled, v -> saveBool(ColorOs17Prefs.KEY_PANEL_TOP_GLOW, v, false));
        addDivider(contourCard);
        addSwitchRow(contourCard, "Key and toolbar edges",
                "Highlight individual buttons.",
                cfg.keyContourEnabled, v -> saveBool(ColorOs17Prefs.KEY_KEY_CONTOUR, v, false));
    }

    // ---------------------------------------------------------------- Colors & Rambler page

    private void populateColorsPage(ColorOs17Prefs.Config cfg) {
        addTryKeyboardField();

        boolean liquid = cfg.uiStyle() == ColorOs17Prefs.UI_GLASS;
        addSectionHeader("Enter & search button");
        LinearLayout enterCard = addGroupCard();
        boolean colorfulEnter = cfg.enterAccentMode != ColorOs17Prefs.ACCENT_MATCH_KEYS;
        addSwitchRow(enterCard, "Accent the action key",
                "Use color for Enter and Search.",
                colorfulEnter, v -> saveInt(ColorOs17Prefs.KEY_ENTER_ACCENT_MODE,
                        v ? (liquid ? ColorOs17Prefs.ACCENT_MONET : ColorOs17Prefs.ACCENT_COUI_BLUE)
                                : ColorOs17Prefs.ACCENT_MATCH_KEYS, true));
        addDivider(enterCard);
        addSegmentRow(enterCard, "Accent source",
                new String[]{liquid ? "Picture" : "Monet", "Normal", "Blue", "Rose", "Custom"},
                mapAccentToSegment(cfg.enterAccentMode),
                idx -> saveInt(ColorOs17Prefs.KEY_ENTER_ACCENT_MODE, mapSegmentToAccent(idx), true));
        addDivider(enterCard);
        addSwatchRow(enterCard, cfg.enterCustomColor, false);
        if (!liquid) {
            addDivider(enterCard);
            addSwitchRow(enterCard, "ColorOS vibrancy boost",
                    "Make the wallpaper accent more vivid.",
                    cfg.enterMonetBoost, v -> saveBool(ColorOs17Prefs.KEY_ENTER_MONET_BOOST, v, true));
        }

        addSectionHeader("Rambler voice light bar");
        LinearLayout ramblerCard = addGroupCard();
        addSegmentRow(ramblerCard, "Light bar color",
                new String[]{"Blue", "Enter", "Wallpaper", "Custom"}, cfg.ramblerMode,
                idx -> saveInt(ColorOs17Prefs.KEY_RAMBLER_MODE, idx, true));
        if (cfg.ramblerMode == ColorOs17Prefs.BAR_CUSTOM) {
            addDivider(ramblerCard);
            addSwatchRow(ramblerCard, cfg.ramblerColor, true);
        }
    }

    // ---------------------------------------------------------------- Keys, Font & Layout page

    private void populateLayoutPage(ColorOs17Prefs.Config cfg) {
        addTryKeyboardField();

        addSectionHeader("Typography & icons");
        LinearLayout styleCard = addGroupCard();
        addSwitchRow(styleCard, "OPPO Sans",
                "Use the ColorOS font on keys.",
                cfg.oppoFontEnabled, v -> saveBool(ColorOs17Prefs.KEY_OPPO_FONT, v, false));
        addDivider(styleCard);
        addSliderRow(styleCard, "Key font size", 80, 130, cfg.keyFontScalePct, "%",
                val -> saveInt(ColorOs17Prefs.KEY_FONT_SCALE_PCT, val, false));
        addDivider(styleCard);
        addSwitchRow(styleCard, "ColorOS 17 icons",
                "Match toolbar and function keys.",
                cfg.oppoIconsEnabled, v -> saveBool(ColorOs17Prefs.KEY_OPPO_ICONS, v, false));
        addDivider(styleCard);
        addSwitchRow(styleCard, "Writing tools icon",
                "Use the matching outline pencil.",
                cfg.writingToolsIconEnabled, v -> saveBool(ColorOs17Prefs.KEY_WRITING_TOOLS_ICON, v, false));

        addSectionHeader("Layout");
        LinearLayout layoutCard = addGroupCard();
        addSwitchRow(layoutCard, "Hide top-row number hints",
                "Hold a letter to type a number.",
                cfg.hideSubLabels, v -> saveBool(ColorOs17Prefs.KEY_HIDE_SUB_LABELS, v, false));
        addDivider(layoutCard);
        addSwitchRow(layoutCard, "Align tools to the right",
                "Group pinned tools beside the microphone.",
                cfg.rightAlignToolbar, v -> saveBool(ColorOs17Prefs.KEY_RIGHT_ALIGN_TOOLBAR, v, false));
        addDivider(layoutCard);
        addSliderRow(layoutCard, "Side margin", 0, 24, cfg.sidePaddingDp, "dp",
                val -> saveInt(ColorOs17Prefs.KEY_SIDE_PADDING_DP, val, false));
    }

    // ---------------------------------------------------------------- Motion & Haptics page

    private void populateMotionPage(ColorOs17Prefs.Config cfg) {
        addTryKeyboardField();

        addSectionHeader("Popups & glow");
        LinearLayout glowCard = addGroupCard();
        addSegmentRow(glowCard, "Key press popups",
                new String[]{"Glass", "Gboard"},
                cfg.popupMode == ColorOs17Prefs.POPUP_STOCK ? 1 : 0,
                idx -> saveInt(ColorOs17Prefs.KEY_POPUP_MODE,
                        idx == 1 ? ColorOs17Prefs.POPUP_STOCK : ColorOs17Prefs.POPUP_GLASS, false));
        addDivider(glowCard);
        addSwitchRow(glowCard, "Nearby keys",
                "Light nearby keys as you type.",
                cfg.neighborGlowEnabled, v -> saveBool(ColorOs17Prefs.KEY_NEIGHBOR_GLOW, v, false));
        addDivider(glowCard);
        addSwitchRow(glowCard, "Touch light",
                "Follow your finger with a soft glow.",
                cfg.spotlightEnabled, v -> saveBool(ColorOs17Prefs.KEY_SPOTLIGHT, v, false));

        addSectionHeader("Motion, haptics & battery");
        LinearLayout motionCard = addGroupCard();
        addSwitchRow(motionCard, "Key motion",
                "Gently press and release each key.",
                cfg.springPressEnabled, v -> saveBool(ColorOs17Prefs.KEY_SPRING_PRESS, v, false));
        addDivider(motionCard);
        addSegmentRow(motionCard, "Spring feel",
                new String[]{"Subtle", "Normal", "Bouncy"},
                cfg.springStrength, idx -> saveInt(ColorOs17Prefs.KEY_SPRING_STRENGTH, idx, false));
        addDivider(motionCard);
        boolean oplusSupported = OplusHaptics.isSupported(this);
        addSwitchRow(motionCard, "OPPO haptics",
                oplusSupported
                        ? "Feel a tick on each tap."
                        : "Unavailable on this device.",
                cfg.oplusHapticsEnabled, v -> saveBool(ColorOs17Prefs.KEY_OPLUS_HAPTICS, v, false));
        addDivider(motionCard);
        addSwitchRow(motionCard, "Save power",
                "Reduce effects in battery saver.",
                cfg.respectPowerMode, v -> saveBool(ColorOs17Prefs.KEY_RESPECT_POWER_MODE, v, false));
    }

    // ---------------------------------------------------------------- Voice & Rambler page

    private void populateVoicePage() {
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
        addActionRow(barCard,
                "Customize light bar color",
                "Match your Enter key, wallpaper, blue, or a custom color.",
                () -> navigateTo(PAGE_COLORS));
    }

    // ---------------------------------------------------------------- Summaries

    private String liquidGlassSummary(ColorOs17Prefs.Config cfg) {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        int pic = sp == null ? GlassPictures.AURORA
                : GlassPictures.resolve(sp, sp.getInt(ColorOs17Prefs.KEY_GLASS_PICTURE, GlassPictures.AURORA));
        String picName = pic == GlassPictures.PHOTO ? "Your photo" : GlassPictures.NAMES[pic];
        int ink = sp == null ? ColorOs17Prefs.INK_AUTO : sp.getInt(ColorOs17Prefs.KEY_GLASS_INK, ColorOs17Prefs.INK_AUTO);
        String inkName = ink == ColorOs17Prefs.INK_WHITE ? "White text"
                : ink == ColorOs17Prefs.INK_BLACK ? "Black text" : "Auto text";
        int bend = sp == null ? ColorOs17Prefs.DEFAULT_GLASS_BEND
                : sp.getInt(ColorOs17Prefs.KEY_GLASS_BEND, ColorOs17Prefs.DEFAULT_GLASS_BEND);
        return picName + " · " + inkName + " · " + bend + "% bend";
    }

    private String colorOsSummary(ColorOs17Prefs.Config cfg) {
        SharedPreferences sp = ColorOs17Prefs.prefs(this);
        int storedTheme = sp == null ? cfg.themeMode : sp.getInt(ColorOs17Prefs.KEY_THEME_MODE, ColorOs17Prefs.THEME_AUTO);
        String theme = storedTheme == ColorOs17Prefs.THEME_DARK ? "Dark"
                : storedTheme == ColorOs17Prefs.THEME_LIGHT ? "Light" : "Auto";
        String tier = cfg.visualTier == ColorOs17Prefs.TIER_SOLID ? "Solid"
                : cfg.visualTier == ColorOs17Prefs.TIER_BALANCED ? "Balanced" : "Full";
        return theme + " theme · " + tier + " · " + cfg.blurRadiusPx + "px blur";
    }

    private String colorsSummary(ColorOs17Prefs.Config cfg) {
        boolean liquid = cfg.uiStyle() == ColorOs17Prefs.UI_GLASS;
        String enter;
        switch (cfg.enterAccentMode) {
            case ColorOs17Prefs.ACCENT_MATCH_KEYS: enter = "Match keys"; break;
            case ColorOs17Prefs.ACCENT_COUI_BLUE: enter = "Blue"; break;
            case ColorOs17Prefs.ACCENT_ROSE_PINK: enter = "Rose"; break;
            case ColorOs17Prefs.ACCENT_CUSTOM: enter = "Custom"; break;
            default: enter = liquid ? "Picture" : "Monet"; break;
        }
        String bar;
        switch (cfg.ramblerMode) {
            case ColorOs17Prefs.BAR_ENTER: bar = "Enter"; break;
            case ColorOs17Prefs.BAR_WALLPAPER: bar = "Wallpaper"; break;
            case ColorOs17Prefs.BAR_CUSTOM: bar = "Custom"; break;
            default: bar = "Blue"; break;
        }
        return "Enter: " + enter + " · Light bar: " + bar;
    }

    private String layoutSummary(ColorOs17Prefs.Config cfg) {
        String font = cfg.oppoFontEnabled ? "OPPO Sans " + cfg.keyFontScalePct + "%" : "Gboard font " + cfg.keyFontScalePct + "%";
        return font + (cfg.oppoIconsEnabled ? " · ColorOS icons" : " · Gboard icons");
    }

    private String motionSummary(ColorOs17Prefs.Config cfg) {
        String popup = cfg.popupMode == ColorOs17Prefs.POPUP_STOCK ? "Gboard popups" : "Glass popups";
        String spring = !cfg.springPressEnabled ? "Motion off"
                : cfg.springStrength == ColorOs17Prefs.SPRING_SUBTLE ? "Subtle spring"
                : cfg.springStrength == ColorOs17Prefs.SPRING_BOUNCY ? "Bouncy spring" : "Normal spring";
        return popup + " · " + spring;
    }

    private String voiceSummary() {
        return OfflineSettings.summary(this);
    }

    // ---------------------------------------------------------------- GboardPatches bridge

    private boolean hasGboardPatchesSettings() {
        try {
            Intent intent = new Intent().setClassName(getPackageName(), PATCHES_ACTIVITY);
            return getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
                    || getPackageManager().resolveActivity(intent, 0) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void launchGboardPatches(String... featureClassPath) {
        try {
            Intent intent = new Intent().setClassName(getPackageName(), PATCHES_ACTIVITY);
            if (featureClassPath != null && featureClassPath.length > 0) {
                intent.putStringArrayListExtra(PATCHES_NAV_EXTRA,
                        new ArrayList<>(Arrays.asList(featureClassPath)));
            }
            startActivity(intent);
        } catch (Throwable e) {
            Toast.makeText(this, "Patches screen is unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------------------------------------------------------- UI building blocks

    private void addTryKeyboardField() {
        EditText testInput = new EditText(this);
        testInput.setHint("Try the keyboard here…");
        testInput.setHintTextColor(uiDark ? 0x66FFFFFF : 0x66000000);
        testInput.setTextColor(uiDark ? 0xF0FFFFFF : 0xEB000000);
        testInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        testInput.setTypeface(fontRegular);
        testInput.setSingleLine(true);
        testInput.setMinHeight(dp(TARGET));
        testInput.setInputType(InputType.TYPE_CLASS_TEXT);
        testInput.setPadding(dp(INSET), dp(MEDIUM), dp(INSET), dp(MEDIUM));
        testInput.setBackground(makeSquircle(uiDark ? 0xFF1A1A1E : 0xFFFFFFFF, dp(LARGE)));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.bottomMargin = dp(4);
        contentColumn.addView(testInput, inputLp);
    }

    private void addQuickSwitchBanner(String titleText, String subtitleText, String buttonText, Runnable onSwitch) {
        LinearLayout card = addGroupCard();
        LinearLayout.LayoutParams cardLp = (LinearLayout.LayoutParams) card.getLayoutParams();
        cardLp.topMargin = dp(MEDIUM);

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
            String badgeLabel) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(16), dp(INSET), dp(16));

        row.addView(makeBadge(badgeStart, badgeEnd, badgeLabel, 44));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        t.setTypeface(selected ? fontSemiBold : fontMedium);
        t.setTextColor(uiDark ? 0xF2FFFFFF : 0xEB000000);
        texts.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitleText);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        s.setTypeface(fontRegular);
        s.setTextColor(uiDark ? 0x8CFFFFFF : 0x80000000);
        s.setPadding(0, dp(3), 0, 0);
        texts.addView(s);

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(14));
        tlp.setMarginEnd(dp(12));
        row.addView(texts, tlp);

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
        row.setPadding(dp(INSET), dp(16), dp(INSET), dp(16));

        row.addView(makeBadge(badgeStart, badgeEnd, badgeLabel, 44));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);

        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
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
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
            s.setTypeface(fontRegular);
            s.setTextColor(uiDark ? 0x8AFFFFFF : 0x80000000);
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
        chevron.setTextColor(uiDark ? 0x55FFFFFF : 0x45000000);
        row.addView(chevron);

        row.setOnClickListener(v -> onClick.run());
        card.addView(row);
    }

    private void addActionRow(LinearLayout card, String titleText, String subtitleText, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(15), dp(INSET), dp(15));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(fontMedium);
        t.setTextColor(accentColor);
        texts.addView(t);

        if (subtitleText != null && !subtitleText.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitleText);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setTypeface(fontRegular);
            s.setTextColor(uiDark ? 0x85FFFFFF : 0x80000000);
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
        }

        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        chevron.setTextColor(uiDark ? 0x55FFFFFF : 0x45000000);
        row.addView(chevron);

        row.setOnClickListener(v -> onClick.run());
        card.addView(row);
    }

    private View makeBadge(int startColor, int endColor, String text, int sizeDp) {
        TextView badge = new TextView(this);
        badge.setText(text);
        badge.setGravity(Gravity.CENTER);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, text.length() > 2 ? 11.5f : 14f);
        badge.setTypeface(fontSemiBold);
        badge.setTextColor(0xFFFFFFFF);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        bg.setCornerRadius(dp(13));
        badge.setBackground(bg);
        return badgeWithSize(badge, dp(sizeDp));
    }

    private View badgeWithSize(View v, int sizePx) {
        v.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        return v;
    }

    private View makeRadioIndicator(boolean selected) {
        FrameLayout ring = new FrameLayout(this);
        GradientDrawable outer = new GradientDrawable();
        outer.setShape(GradientDrawable.OVAL);
        if (selected) {
            outer.setColor(accentColor);
        } else {
            outer.setColor(Color.TRANSPARENT);
            outer.setStroke(dp(1.8f), uiDark ? 0x4DFFFFFF : 0x38000000);
        }
        ring.setBackground(outer);
        if (selected) {
            TextView check = new TextView(this);
            check.setText("✓");
            check.setGravity(Gravity.CENTER);
            check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            check.setTypeface(fontSemiBold);
            check.setTextColor(HctColorUtil.contrastForeground(accentColor));
            ring.addView(check, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        ring.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        return ring;
    }

    private int mapAccentToSegment(int mode) {
        switch (mode) {
            case ColorOs17Prefs.ACCENT_MATCH_KEYS: return 1;
            case ColorOs17Prefs.ACCENT_COUI_BLUE: return 2;
            case ColorOs17Prefs.ACCENT_ROSE_PINK: return 3;
            case ColorOs17Prefs.ACCENT_EMERALD:
            case ColorOs17Prefs.ACCENT_AMBER:
            case ColorOs17Prefs.ACCENT_CUSTOM: return 4;
            case ColorOs17Prefs.ACCENT_MONET:
            default: return 0;
        }
    }

    private int mapSegmentToAccent(int seg) {
        switch (seg) {
            case 1: return ColorOs17Prefs.ACCENT_MATCH_KEYS;
            case 2: return ColorOs17Prefs.ACCENT_COUI_BLUE;
            case 3: return ColorOs17Prefs.ACCENT_ROSE_PINK;
            case 4: return ColorOs17Prefs.ACCENT_CUSTOM;
            case 0:
            default: return ColorOs17Prefs.ACCENT_MONET;
        }
    }

    private void addSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(fontSemiBold);
        tv.setTextColor(uiDark ? 0x8AFFFFFF : 0x8A000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(INSET);
        lp.bottomMargin = dp(SMALL);
        lp.setMarginStart(dp(INSET));
        contentColumn.addView(tv, lp);
    }

    private LinearLayout addGroupCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeSquircle(uiDark ? 0xFF1A1A1E : 0xFFFFFFFF, dp(LARGE)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        contentColumn.addView(card, lp);
        return card;
    }

    private void addDivider(LinearLayout card) {
        View div = new View(this);
        div.setBackgroundColor(uiDark ? 0x1AFFFFFF : 0x12000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f)));
        lp.setMarginStart(dp(INSET));
        lp.setMarginEnd(dp(INSET));
        card.addView(div, lp);
    }

    private void addSwitchRow(LinearLayout card, String title, String subtitle, boolean checked, BoolCallback onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(INSET), dp(INSET), dp(INSET), dp(INSET));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        t.setTypeface(fontRegular);
        t.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            s.setTypeface(fontRegular);
            s.setTextColor(uiDark ? 0x80FFFFFF : 0x80000000);
            s.setPadding(0, dp(TINY), 0, 0);
            texts.addView(s);
        }

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginEnd(dp(INSET));
        row.addView(texts, textLp);

        CouiSwitchView sw = new CouiSwitchView(this, checked, accentColor, uiDark);
        row.addView(sw, new LinearLayout.LayoutParams(dp(TARGET), dp(28)));

        View.OnClickListener toggle = v -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next, true);
            onChange.onValue(next);
        };
        row.setOnClickListener(toggle);
        sw.setOnClickListener(toggle);

        card.addView(row);
    }

    private void addSegmentRow(
            LinearLayout card,
            String title,
            String[] labels,
            int selectedIndex,
            IntCallback onChange) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(INSET), dp(MEDIUM), dp(INSET), dp(INSET));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        t.setTypeface(fontRegular);
        t.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        wrap.addView(t);

        LinearLayout segBar = new LinearLayout(this);
        segBar.setOrientation(LinearLayout.HORIZONTAL);
        segBar.setBackground(makeSquircle(uiDark ? 0xFF28282C : 0xFFECEEF1, dp(LARGE)));
        segBar.setPadding(dp(TINY), dp(TINY), dp(TINY), dp(TINY));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(11);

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
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, labels.length > 4 ? 11.8f : 13f);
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
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(INSET), dp(MEDIUM), dp(INSET), dp(MEDIUM));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        t.setTypeface(fontRegular);
        t.setTextColor(uiDark ? 0xE6FFFFFF : 0xE6000000);
        header.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueLabel = new TextView(this);
        valueLabel.setText(current + unit);
        valueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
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
        sb.setThumbOffset(dp(11));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = min + progress;
                valueLabel.setText(val + unit);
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
            window.setNavigationBarColor(bgColor);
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

    private interface BoolCallback {
        void onValue(boolean value);
    }

    private interface IntCallback {
        void onValue(int value);
    }
}
