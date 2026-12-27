package dev.coloros17.gboard.extension.glass;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;

/**
 * Manages every surface that lies behind Liquid Glass keys:
 * <ul>
 *   <li><b>Live Silk</b> ({@link #LIVE}): real live cross-window backdrop blur + sleek translucent
 *       optical silk light folds that every key bends via Snell's law</li>
 *   <li><b>6 curated Optical Silk backgrounds</b> ({@link #OBSIDIAN}, {@link #SILVER}, {@link #MONET},
 *       {@link #AMBER}, {@link #AURORA}, {@link #CHAMPAGNE}): clean, minimal architectural light fields
 *       engineered specifically to showcase crystal refraction without busy clipart</li>
 *   <li><b>5 Panta-Morphe WebP artworks</b> ({@link #CITRUS}, {@link #WAVES}, {@link #NIGHT},
 *       {@link #PETALS}, {@link #DUSK})</li>
 *   <li><b>Unlimited custom user photos</b> ({@code own_*}) with per-picture saved tuning</li>
 * </ul>
 */
public final class GlassPictures {
    private static final String TAG = "ColorOs17Glass";

    public static final String SCREEN = "screen";
    public static final String SKY = GlassFieldPresets.SKY;
    public static final String LIVE = GlassFieldPresets.LIVE;
    public static final String OBSIDIAN = GlassFieldPresets.OBSIDIAN;
    public static final String SILVER = GlassFieldPresets.SILVER;
    public static final String MONET = GlassFieldPresets.MONET;
    public static final String AMBER = GlassFieldPresets.AMBER;
    public static final String AURORA = GlassFieldPresets.AURORA;
    public static final String CHAMPAGNE = GlassFieldPresets.CHAMPAGNE;

    public static final String CITRUS = "citrus";
    public static final String WAVES = "waves";
    public static final String NIGHT = "night";
    public static final String PETALS = "petals";
    public static final String DUSK = "dusk";

    public static final String[] PRESETS = {
            SCREEN, SKY, LIVE, OBSIDIAN, SILVER, MONET, AMBER, AURORA, CHAMPAGNE,
            CITRUS, WAVES, NIGHT, PETALS, DUSK
    };
    public static final String[] PRESET_NAMES = {
            "Screen Glass", "Amber Sky", "Live Silk", "Obsidian Silk", "Studio Silver", "Monet Silk",
            "Amber Light", "Midnight Aurora", "Champagne",
            "Citrus", "Waves", "Night", "Petals", "Dusk"
    };

    public static final String OWN_PREFIX = "own_";
    private static final String KEPT_PREFIX = "glass_kept_";
    private static final String ASSET_DIR = "coloros17/glass/";
    private static final int MAX_PHOTO_SIDE = 2400;

    private static final Map<String, Bitmap> THUMB_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, int[]> ACCENT_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> INK_CACHE = new ConcurrentHashMap<>();

    /** Keys saved per picture so switching presets preserves each background's custom tuning. */
    private static final String[] PER_PICTURE_INT_KEYS = {
            ColorOs17Prefs.KEY_GLASS_KIND,
            ColorOs17Prefs.KEY_GLASS_ZOOM,
            ColorOs17Prefs.KEY_GLASS_X,
            ColorOs17Prefs.KEY_GLASS_Y,
            ColorOs17Prefs.KEY_GLASS_DIM,
            ColorOs17Prefs.KEY_GLASS_BEND,
            ColorOs17Prefs.KEY_GLASS_RIM,
            ColorOs17Prefs.KEY_GLASS_BLUR,
            ColorOs17Prefs.KEY_GLASS_FRINGE,
            ColorOs17Prefs.KEY_GLASS_FROST,
            ColorOs17Prefs.KEY_GLASS_VIBRANCY,
            ColorOs17Prefs.KEY_GLASS_MAGNIFY,
            ColorOs17Prefs.KEY_GLASS_SHINE,
            ColorOs17Prefs.KEY_GLASS_GLOW,
            ColorOs17Prefs.KEY_GLASS_PULL,
            ColorOs17Prefs.KEY_GLASS_TOP_MIST,
            ColorOs17Prefs.KEY_GLASS_TOP_FADE,
            ColorOs17Prefs.KEY_GLASS_LOW_MIST,
            ColorOs17Prefs.KEY_GLASS_LOW_FADE,
            ColorOs17Prefs.KEY_GLASS_POP_MIST,
            ColorOs17Prefs.KEY_GLASS_POP_BLUR,
            ColorOs17Prefs.KEY_GLASS_INK,
            ColorOs17Prefs.KEY_GLASS_LETTER,
            ColorOs17Prefs.KEY_GLASS_TONE,
            ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR,
            ColorOs17Prefs.KEY_GLASS_LIVE_BLUR,
            ColorOs17Prefs.KEY_GLASS_LIVE_TINT,
            ColorOs17Prefs.KEY_GLASS_LIVE_THEME
    };

    private static final String[] FRAMING_KEYS = {
            ColorOs17Prefs.KEY_GLASS_ZOOM,
            ColorOs17Prefs.KEY_GLASS_X,
            ColorOs17Prefs.KEY_GLASS_Y,
            ColorOs17Prefs.KEY_GLASS_DIM
    };

    /** Keys owned exclusively by Screen Glass (never leaked into Live Silk / Picture presets). */
    private static final String[] SCREEN_INT_KEYS = {
            ColorOs17Prefs.KEY_SCREEN_BLUR,
            ColorOs17Prefs.KEY_SCREEN_PANEL,
            ColorOs17Prefs.KEY_SCREEN_KEYS,
            ColorOs17Prefs.KEY_SCREEN_PULL,
            ColorOs17Prefs.KEY_SCREEN_BEND,
            ColorOs17Prefs.KEY_SCREEN_BEVEL,
            ColorOs17Prefs.KEY_SCREEN_SHINE,
            ColorOs17Prefs.KEY_SCREEN_PRISM,
            ColorOs17Prefs.KEY_SCREEN_SHADOW,
            ColorOs17Prefs.KEY_SCREEN_PRESS,
            ColorOs17Prefs.KEY_SCREEN_HEADER,
            ColorOs17Prefs.KEY_SCREEN_FADE,
            ColorOs17Prefs.KEY_SCREEN_DENSE,
            ColorOs17Prefs.KEY_SCREEN_ACTION,
            ColorOs17Prefs.KEY_SCREEN_THEME,
            ColorOs17Prefs.KEY_GLASS_INK,
            ColorOs17Prefs.KEY_GLASS_LETTER,
            ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR
    };

    private static final String[] SHARED_INK_ACCENT_KEYS = {
            ColorOs17Prefs.KEY_GLASS_INK,
            ColorOs17Prefs.KEY_GLASS_LETTER,
            ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR
    };

    private GlassPictures() {
    }

    public static boolean isScreen(String picture) {
        return SCREEN.equals(picture);
    }

    public static boolean isLive(String picture) {
        return LIVE.equals(picture);
    }

    public static boolean usesWindowBlur(String picture) {
        return isScreen(picture) || isLive(picture);
    }

    public static boolean isField(String picture) {
        return GlassFieldPresets.isField(picture);
    }

    public static boolean isThemeAware(String picture) {
        return isScreen(picture) || GlassFieldPresets.isThemeAware(picture);
    }

    public static boolean isOwn(String picture) {
        return picture != null && picture.startsWith(OWN_PREFIX);
    }

    public static File ownFile(Context context, String id) {
        return new File(context.getFilesDir(), "coloros17_" + id + ".jpg");
    }

    /** Reads Android 12+ Material You system accents (accent1, accent3) with refined fallbacks. */
    public static int[] readMonetPair(Context context) {
        int a1 = 0xFF4F6BD8;
        int a3 = 0xFF8C5FD0;
        if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                a1 = context.getColor(android.R.color.system_accent1_500);
                a3 = context.getColor(android.R.color.system_accent3_500);
            } catch (Throwable ignored) {
            }
        }
        return new int[]{boostSaturation(a1), boostSaturation(a3)};
    }

    private static int boostSaturation(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color | 0xFF000000, hsv);
        if (hsv[1] > 0.04f) hsv[1] = Math.max(0.45f, hsv[1]);
        hsv[2] = Math.max(0.72f, hsv[2]);
        return Color.HSVToColor(hsv);
    }

    /** Migrates any single legacy v1.6.0 photo file into the multi-photo gallery. */
    private static void migrateLegacyPhotoIfNeeded(Context context, SharedPreferences prefs) {
        if (prefs == null || context == null) return;
        File legacy = new File(context.getFilesDir(), "coloros17_glass_photo.jpg");
        if (!legacy.isFile()) return;
        String id = OWN_PREFIX + "legacy";
        File target = ownFile(context, id);
        if (!target.isFile() && !legacy.renameTo(target)) return;
        List<String> list = readOwnList(context, prefs);
        if (!list.contains(id)) {
            list.add(id);
            prefs.edit().putString(ColorOs17Prefs.KEY_GLASS_OWNS, String.join(",", list)).apply();
        }
    }

    private static List<String> readOwnList(Context context, SharedPreferences prefs) {
        List<String> out = new ArrayList<>();
        if (prefs == null || context == null) return out;
        String raw = prefs.getString(ColorOs17Prefs.KEY_GLASS_OWNS, "");
        if (raw == null || raw.isEmpty()) return out;
        for (String item : raw.split(",")) {
            if (!item.isEmpty() && ownFile(context, item).isFile()) {
                out.add(item);
            }
        }
        return out;
    }

    /** User-imported photos, oldest first. */
    public static List<String> owns(Context context) {
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        migrateLegacyPhotoIfNeeded(context, prefs);
        return readOwnList(context, prefs);
    }

    /** All selectable backgrounds in display order: Silk presets, Panta artworks, custom photos. */
    public static List<String> allPictures(Context context) {
        List<String> all = new ArrayList<>(Arrays.asList(PRESETS));
        all.addAll(owns(context));
        return all;
    }

    public static String displayName(Context context, String picture) {
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i].equals(picture)) return PRESET_NAMES[i];
        }
        List<String> ownList = owns(context);
        int idx = ownList.indexOf(picture);
        return "Photo " + (idx >= 0 ? idx + 1 : 1);
    }

    /** Resolves stored picture id (handling v1.6.0 integer prefs and deleted custom photos). */
    public static String resolve(Context context, SharedPreferences prefs) {
        if (prefs == null) return LIVE;
        migrateLegacyPhotoIfNeeded(context, prefs);
        String id = prefs.getString(ColorOs17Prefs.KEY_GLASS_PICTURE_ID, null);
        if (id != null && !id.isEmpty()) {
            for (String preset : PRESETS) if (preset.equals(id)) return id;
            if (isOwn(id) && context != null && ownFile(context, id).isFile()) return id;
        }
        if (prefs.contains(ColorOs17Prefs.KEY_GLASS_PICTURE)) {
            int legacy = prefs.getInt(ColorOs17Prefs.KEY_GLASS_PICTURE, -1);
            if (legacy == 100) {
                List<String> ownList = readOwnList(context, prefs);
                if (!ownList.isEmpty()) return ownList.get(ownList.size() - 1);
            }
        }
        return LIVE;
    }

    /**
     * Switches to {@code nextPicture}, preserving the current picture's sliders and restoring
     * {@code nextPicture}'s saved sliders if it was tuned before.
     */
    public static void switchPicture(Context context, String nextPicture) {
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        if (prefs == null || nextPicture == null || nextPicture.isEmpty()) return;
        String prev = resolve(context, prefs);
        SharedPreferences.Editor editor = prefs.edit();
        if (!prev.equals(nextPicture)) {
            boolean prevScreen = isScreen(prev);
            boolean nextScreen = isScreen(nextPicture);
            editor.putString(KEPT_PREFIX + prev, prevScreen
                    ? serializeScreenPrefs(prefs)
                    : serializePicturePrefs(prefs));
            String saved = prefs.getString(KEPT_PREFIX + nextPicture, null);
            if (nextScreen) {
                // Always clear shared ink/accent when entering an untuned Screen Glass preset
                // so Live Silk or photo overrides never leak into Screen Glass.
                if (saved == null) {
                    for (String key : SHARED_INK_ACCENT_KEYS) editor.remove(key);
                } else {
                    for (String key : SCREEN_INT_KEYS) editor.remove(key);
                    editor.remove(ColorOs17Prefs.KEY_SCREEN_CONTRAST);
                    restoreSerializedPrefs(editor, saved);
                }
            } else if (saved == null && SKY.equals(nextPicture)) {
                // Start with a clear lens even if the previous picture was frosted.
                for (String key : PER_PICTURE_INT_KEYS) editor.remove(key);
            } else if (saved == null) {
                for (String key : FRAMING_KEYS) editor.remove(key);
                editor.remove(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR);
                if (prevScreen) {
                    editor.remove(ColorOs17Prefs.KEY_GLASS_INK);
                    editor.remove(ColorOs17Prefs.KEY_GLASS_LETTER);
                }
            } else {
                for (String key : PER_PICTURE_INT_KEYS) editor.remove(key);
                restoreSerializedPrefs(editor, saved);
            }
        }
        editor.putString(ColorOs17Prefs.KEY_GLASS_PICTURE_ID, nextPicture);
        editor.putInt(ColorOs17Prefs.KEY_UI_STYLE, ColorOs17Prefs.UI_GLASS);
        editor.putBoolean(ColorOs17Prefs.KEY_ENABLED, true);
        editor.commit();
        ColorOs17Prefs.notifyChanged();
    }

    private static String serializePicturePrefs(SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder();
        for (String key : PER_PICTURE_INT_KEYS) {
            if (prefs.contains(key)) {
                sb.append(key).append('=').append(prefs.getInt(key, 0)).append('\n');
            }
        }
        return sb.toString();
    }

    private static String serializeScreenPrefs(SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder();
        for (String key : SCREEN_INT_KEYS) {
            if (prefs.contains(key)) {
                sb.append(key).append('=').append(prefs.getInt(key, 0)).append('\n');
            }
        }
        if (prefs.contains(ColorOs17Prefs.KEY_SCREEN_CONTRAST)) {
            sb.append(ColorOs17Prefs.KEY_SCREEN_CONTRAST).append('=')
                    .append(prefs.getBoolean(ColorOs17Prefs.KEY_SCREEN_CONTRAST, false) ? "true" : "false")
                    .append('\n');
        }
        return sb.toString();
    }

    private static void restoreSerializedPrefs(SharedPreferences.Editor editor, String saved) {
        for (String line : saved.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq);
            String v = line.substring(eq + 1);
            if (ColorOs17Prefs.KEY_SCREEN_CONTRAST.equals(k)) {
                editor.putBoolean(k, "true".equals(v) || "1".equals(v));
                continue;
            }
            try {
                editor.putInt(k, Integer.parseInt(v));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /** Resets all Liquid Glass optical/framing sliders for the active picture back to defaults. */
    public static void resetActivePicture(Context context) {
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        if (prefs == null) return;
        String current = resolve(context, prefs);
        SharedPreferences.Editor editor = prefs.edit();
        if (isScreen(current)) {
            for (String key : SCREEN_INT_KEYS) editor.remove(key);
            editor.remove(ColorOs17Prefs.KEY_SCREEN_CONTRAST);
        } else {
            for (String key : PER_PICTURE_INT_KEYS) editor.remove(key);
        }
        editor.remove(KEPT_PREFIX + current);
        editor.commit();
        ColorOs17Prefs.notifyChanged();
    }

    /** Copies a user photo at up to 2400px upright and activates it. Not for the main thread. */
    public static String importPhoto(Context context, Uri uri) throws IOException {
        Bitmap photo = decodeUri(context, uri);
        if (photo == null) throw new IOException("Unreadable image");
        String id = OWN_PREFIX + Long.toString(System.currentTimeMillis(), 36);
        File target = ownFile(context, id);
        File part = new File(target.getPath() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            if (!photo.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw new IOException("Could not save");
        }
        if (!part.renameTo(target)) throw new IOException("Could not save");
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        if (prefs == null) throw new IOException("Storage is locked");
        List<String> list = readOwnList(context, prefs);
        list.add(id);
        prefs.edit()
                .putString(ColorOs17Prefs.KEY_GLASS_OWNS, String.join(",", list))
                .putInt(ColorOs17Prefs.KEY_GLASS_PHOTO_STAMP, (int) (System.currentTimeMillis() / 1000 & 0x7FFFFFFF))
                .commit();
        THUMB_CACHE.remove(id);
        clearAnalysisCache(id);
        switchPicture(context, id);
        return id;
    }

    /** Deletes a custom user photo and its saved settings. */
    public static void deletePhoto(Context context, String id) {
        if (!isOwn(id)) return;
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        if (prefs == null) return;
        List<String> all = allPictures(context);
        int at = all.indexOf(id);
        if (id.equals(resolve(context, prefs))) {
            String fallback = at > 0 ? all.get(at - 1) : LIVE;
            switchPicture(context, fallback);
        }
        List<String> list = readOwnList(context, prefs);
        list.remove(id);
        prefs.edit()
                .putString(ColorOs17Prefs.KEY_GLASS_OWNS, String.join(",", list))
                .remove(KEPT_PREFIX + id)
                .commit();
        ownFile(context, id).delete();
        THUMB_CACHE.remove(id);
        clearAnalysisCache(id);
        ColorOs17Prefs.notifyChanged();
    }

    private static void clearAnalysisCache(String id) {
        ACCENT_CACHE.keySet().removeIf(k -> k.startsWith(id + "|"));
        INK_CACHE.keySet().removeIf(k -> k.startsWith(id + "|"));
    }

    private static Bitmap decodeUri(Context context, Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri),
                    (decoder, info, source) -> {
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        float s = Math.min(1f, MAX_PHOTO_SIDE / (float) Math.max(1, Math.max(w, h)));
                        decoder.setTargetSize(Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)));
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > MAX_PHOTO_SIDE) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(in, null, options);
        }
    }

    /** Renders a procedural Optical Silk preset at the requested size. */
    public static Bitmap renderFieldBitmap(Context context, String picture, boolean darkTheme,
                                           int w, int h, float pitchPx,
                                           float zoom, float panX, float panY, float dim) {
        int[] monet = readMonetPair(context);
        GlassFieldPresets.Spec spec = GlassFieldPresets.resolve(picture, darkTheme, monet[0], monet[1]);
        int[] px = GlassFieldPresets.renderPixels(w, h, pitchPx, spec, zoom, panX, panY, dim);
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Loads a preset WebP asset or user photo bounded to {@code maxSide}. Returns null for Screen Glass & fields. */
    public static Bitmap load(Context context, String picture, int maxSide) {
        if (context == null || picture == null || isScreen(picture) || isField(picture)) return null;
        if (maxSide <= 420) {
            Bitmap cached = THUMB_CACHE.get(picture);
            if (cached != null && !cached.isRecycled()) return cached;
        }
        Bitmap decoded = null;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            decodeStream(context, picture, opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / (opts.inSampleSize * 2) >= maxSide) {
                opts.inSampleSize *= 2;
            }
            opts.inJustDecodeBounds = false;
            decoded = decodeStream(context, picture, opts);
        } catch (Throwable failure) {
            Log.w(TAG, "load " + picture, failure);
        }
        if (decoded != null && maxSide <= 420) {
            THUMB_CACHE.put(picture, decoded);
        }
        return decoded;
    }

    private static Bitmap decodeStream(Context context, String picture, BitmapFactory.Options opts) throws IOException {
        if (isOwn(picture)) {
            File file = ownFile(context, picture);
            if (!file.isFile()) return null;
            return BitmapFactory.decodeFile(file.getPath(), opts);
        }
        try (InputStream in = context.getAssets().open(ASSET_DIR + picture + ".webp")) {
            return BitmapFactory.decodeStream(in, null, opts);
        }
    }

    /** Three harmonious vivid accents for {@code picture}. */
    public static int[] proposeAccents(Context context, String picture, float dim, boolean darkTheme) {
        if (isScreen(picture)) {
            int[] monet = readMonetPair(context);
            return new int[]{monet[0], darkTheme ? 0xFF3E8BFF : 0xFF246BFD, monet[1]};
        }
        if (isField(picture)) {
            int[] monet = readMonetPair(context);
            return GlassFieldPresets.resolve(picture, darkTheme, monet[0], monet[1]).accents;
        }
        String key = picture + "|" + Math.round(dim * 100);
        int[] cached = ACCENT_CACHE.get(key);
        if (cached != null) return cached;
        Bitmap src = load(context, picture, 220);
        int[] out;
        if (src == null) {
            out = new int[]{GlassTone.ACCENT_COLORS[0], GlassTone.ACCENT_COLORS[4], GlassTone.ACCENT_COLORS[6]};
        } else {
            Bitmap small = Bitmap.createScaledBitmap(src, 48, 40, true);
            int[] px = new int[48 * 40];
            small.getPixels(px, 0, 48, 0, 0, 48, 40);
            if (dim > 0.001f) {
                for (int i = 0; i < px.length; i++) px[i] = GlassTone.mix(px[i], 0xFF000000, dim);
            }
            out = GlassTone.proposeAccents(px);
        }
        ACCENT_CACHE.put(key, out);
        return out;
    }

    /** Overload kept for call sites that do not specify darkTheme explicitly. */
    public static int[] proposeAccents(Context context, String picture, float dim) {
        return proposeAccents(context, picture, dim, true);
    }

    /** True if white letters keep the glass clearer on {@code picture}. */
    public static boolean bestLightInk(Context context, String picture, float dim, boolean darkTheme) {
        if (isScreen(picture)) {
            return darkTheme;
        }
        if (isField(picture)) {
            int[] monet = readMonetPair(context);
            return GlassFieldPresets.resolve(picture, darkTheme, monet[0], monet[1]).lightInk;
        }
        String key = picture + "|" + Math.round(dim * 100);
        Boolean cached = INK_CACHE.get(key);
        if (cached != null) return cached;
        Bitmap src = load(context, picture, 220);
        boolean light;
        if (src == null) {
            light = true;
        } else {
            Bitmap small = Bitmap.createScaledBitmap(src, 48, 40, true);
            int[] px = new int[48 * 40];
            small.getPixels(px, 0, 48, 0, 0, 48, 40);
            if (dim > 0.001f) {
                for (int i = 0; i < px.length; i++) px[i] = GlassTone.mix(px[i], 0xFF000000, dim);
            }
            light = GlassTone.wantsLightInkForGlass(px, 48, 40);
        }
        INK_CACHE.put(key, light);
        return light;
    }

    private static Bitmap getFieldThumb(Context context, String picture, boolean darkUi) {
        int[] monet = readMonetPair(context);
        String key = "field_" + picture + "_" + (darkUi ? "d" : "l")
                + (MONET.equals(picture) ? ("_" + Integer.toHexString(monet[0]) + "_" + Integer.toHexString(monet[1])) : "");
        Bitmap cached = THUMB_CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap bmp = renderFieldBitmap(context, picture, darkUi, 192, 136, 22f, 1f, 0.5f, 0.5f, 0f);
        THUMB_CACHE.put(key, bmp);
        return bmp;
    }

    /** Renders a Panta-style miniature Liquid Glass preview card for the Settings carousel. */
    public static void drawCard(
            Canvas c,
            Context context,
            String picture,
            String label,
            RectF bounds,
            boolean selected,
            int accentColor,
            boolean darkUi,
            float density) {
        if (isScreen(picture)) {
            drawScreenCard(c, label, bounds, selected, accentColor, darkUi, density);
            return;
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF r = new RectF(bounds);
        float round = 14f * density;
        if (selected) r.inset(2.5f * density, 2.5f * density);

        Bitmap bmp = isField(picture)
                ? getFieldThumb(context, picture, darkUi)
                : load(context, picture, 360);
        if (bmp != null) {
            BitmapShader shader = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float s = Math.max(r.width() / bmp.getWidth(), r.height() / bmp.getHeight());
            Matrix m = new Matrix();
            m.setScale(s, s);
            m.postTranslate(r.centerX() - bmp.getWidth() * s * 0.5f, r.centerY() - bmp.getHeight() * s * 0.5f);
            shader.setLocalMatrix(m);
            p.setShader(shader);
            c.drawRoundRect(r, round, round, p);
            p.setShader(null);
        } else {
            p.setColor(0xFF1C2434);
            c.drawRoundRect(r, round, round, p);
        }

        // Clip mini glass keys & bottom label inside the rounded card
        Path clip = new Path();
        clip.addRoundRect(r, round, round, Path.Direction.CW);
        c.save();
        c.clipPath(clip);

        // 3 rows of ultra-clean translucent glass key pills
        float pad = 6f * density;
        float gap = 3f * density;
        float foot = 20f * density;
        float w = r.width() - pad * 2f;
        float kh = (r.height() - foot - pad - 2f * gap) / 3f;
        int cols = 6;
        float kw = (w - (cols - 1) * gap) / cols;
        boolean cardLightSurface = !bestLightInk(context, picture, 0f, darkUi);
        for (int row = 0; row < 3; row++) {
            float y = r.top + pad + row * (kh + gap);
            for (int col = 0; col < cols; col++) {
                float x = r.left + pad + col * (kw + gap);
                RectF k = new RectF(x, y, x + kw, y + kh);
                float kr = Math.min(kw, kh) * 0.34f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(cardLightSurface ? 0x48FFFFFF : 0x26FFFFFF);
                c.drawRoundRect(k, kr, kr, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, 0.75f * density));
                p.setColor(cardLightSurface ? 0xCCFFFFFF : 0x80FFFFFF);
                k.inset(0.4f * density, 0.4f * density);
                c.drawRoundRect(k, kr, kr, p);
            }
        }

        p.setStyle(Paint.Style.FILL);
        p.setColor(0xA8000000);
        c.drawRect(r.left, r.bottom - 19f * density, r.right, r.bottom, p);
        c.restore();

        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(10.5f * density);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(selected ? label + " ✓" : label, r.centerX(), r.bottom - 5.5f * density, p);

        if (selected) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f * density);
            p.setColor(accentColor);
            RectF ring = new RectF(bounds);
            ring.inset(1.2f * density, 1.2f * density);
            c.drawRoundRect(ring, round + density, round + density, p);
        }
    }

    /**
     * Renders the Screen Glass carousel thumbnail: sharp miniature app content at top transitioning
     * into softly diffused shapes visible straight through translucent glass keycaps + wide spacebar
     * and colored Enter jewel.
     */
    private static void drawScreenCard(
            Canvas c,
            String label,
            RectF bounds,
            boolean selected,
            int accentColor,
            boolean darkUi,
            float density) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF r = new RectF(bounds);
        float round = 14f * density;
        if (selected) r.inset(2.5f * density, 2.5f * density);

        Path clip = new Path();
        clip.addRoundRect(r, round, round, Path.Direction.CW);
        c.save();
        c.clipPath(clip);

        // App canvas behind the keyboard
        p.setStyle(Paint.Style.FILL);
        p.setColor(darkUi ? 0xFF101522 : 0xFFEEF3FA);
        c.drawRect(r, p);

        // Sharp upper app preview area (top ~36%): coral avatar + message bars + cobalt chat bubble
        float splitY = r.top + r.height() * 0.36f;
        float avR = 7.5f * density;
        p.setColor(0xFFFF6B57);
        c.drawCircle(r.left + 13f * density, r.top + 13f * density, avR, p);

        p.setColor(darkUi ? 0x66DCE6F8 : 0x5522304A);
        c.drawRoundRect(new RectF(r.left + 25f * density, r.top + 8f * density,
                r.left + 60f * density, r.top + 12f * density), 2f * density, 2f * density, p);
        c.drawRoundRect(new RectF(r.left + 25f * density, r.top + 15f * density,
                r.left + 50f * density, r.top + 19f * density), 2f * density, 2f * density, p);

        p.setColor(0xFF3A7BFF);
        c.drawRoundRect(new RectF(r.right - 46f * density, r.top + 9f * density,
                r.right - 7f * density, r.top + 24f * density), 7f * density, 7f * density, p);

        // Soft diffused colorful app blobs in the lower keyboard zone (simulating real 32px live blur)
        p.setColor(0x993678FF);
        c.drawCircle(r.left + r.width() * 0.24f, splitY + 18f * density, 22f * density, p);
        p.setColor(0x99FF6E5A);
        c.drawCircle(r.left + r.width() * 0.74f, splitY + 14f * density, 19f * density, p);
        p.setColor(0x882AD69C);
        c.drawCircle(r.left + r.width() * 0.50f, splitY + 32f * density, 20f * density, p);
        p.setColor(0x889B6BFF);
        c.drawCircle(r.left + r.width() * 0.84f, splitY + 34f * density, 16f * density, p);

        // Translucent frosted keyboard sheet spanning [splitY, r.bottom]
        RectF sheet = new RectF(r.left, splitY, r.right, r.bottom);
        p.setColor(darkUi ? 0x450E111A : 0x4CF4F7FC);
        c.drawRect(sheet, p);
        p.setColor(darkUi ? 0x55FFFFFF : 0xB8FFFFFF);
        c.drawRect(r.left, splitY, r.right, splitY + Math.max(1f, 0.8f * density), p);

        // Two rows of ultra-clear glass keys + bottom row with wide spacebar & colored Enter jewel
        float pad = 5.5f * density;
        float gap = 2.6f * density;
        float foot = 19f * density;
        float availH = Math.max(12f * density, r.bottom - foot - splitY - pad * 1.4f);
        float kh = (availH - gap) * 0.5f;
        float w = r.width() - pad * 2f;

        // Row 1: 6 transparent letter keys
        int cols = 6;
        float kw = (w - (cols - 1) * gap) / cols;
        float y0 = splitY + pad * 0.8f;
        for (int col = 0; col < cols; col++) {
            float x = r.left + pad + col * (kw + gap);
            drawMiniGlassPill(c, p, x, y0, kw, kh, darkUi ? 0x268999B3 : 0x33FFFFFF,
                    darkUi ? 0xB8FFFFFF : 0xE6FFFFFF, density);
        }

        // Row 2: modifier + wide spacebar + colored Enter jewel
        float y1 = y0 + kh + gap;
        float modW = kw * 1.25f;
        float enterW = kw * 1.45f;
        float spaceW = Math.max(kw, w - modW - enterW - gap * 2f);
        drawMiniGlassPill(c, p, r.left + pad, y1, modW, kh,
                darkUi ? 0x3A71819C : 0x4ADDE7F5, darkUi ? 0x99FFFFFF : 0xD8FFFFFF, density);
        drawMiniGlassPill(c, p, r.left + pad + modW + gap, y1, spaceW, kh,
                darkUi ? 0x3093A3BC : 0x40FFFFFF, darkUi ? 0xB8FFFFFF : 0xE6FFFFFF, density);
        drawMiniGlassPill(c, p, r.left + pad + modW + gap + spaceW + gap, y1, enterW, kh,
                (accentColor & 0x00FFFFFF) | 0x99000000, 0xCCFFFFFF, density);

        // Label footer
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xA8000000);
        c.drawRect(r.left, r.bottom - foot, r.right, r.bottom, p);
        c.restore();

        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(10.5f * density);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(selected ? label + " ✓" : label, r.centerX(), r.bottom - 5.5f * density, p);

        if (selected) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f * density);
            p.setColor(accentColor);
            RectF ring = new RectF(bounds);
            ring.inset(1.2f * density, 1.2f * density);
            c.drawRoundRect(ring, round + density, round + density, p);
        }
    }

    private static void drawMiniGlassPill(
            Canvas c, Paint p, float x, float y, float w, float h,
            int fillColor, int rimColor, float density) {
        RectF k = new RectF(x, y, x + w, y + h);
        float kr = Math.min(w, h) * 0.36f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(fillColor);
        c.drawRoundRect(k, kr, kr, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 0.75f * density));
        p.setColor(rimColor);
        k.inset(0.4f * density, 0.4f * density);
        c.drawRoundRect(k, kr, kr, p);
    }
}
