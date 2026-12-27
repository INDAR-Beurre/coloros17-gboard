package dev.coloros17.gboard.extension.glass;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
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
 * Manages what lies behind Liquid Glass keys:
 * <ul>
 *   <li>{@link #LIVE}: real iOS 26-style live translucent backdrop blur over the app behind Gboard</li>
 *   <li>The 5 high-resolution 1200x960 Panta-Morphe WebP artworks (Citrus, Waves, Night, Petals, Dusk)</li>
 *   <li>Unlimited user-imported photos stored privately in app files, with per-picture saved settings</li>
 * </ul>
 */
public final class GlassPictures {
    private static final String TAG = "ColorOs17Glass";

    /** iOS 26-style real live backdrop blur behind floating specular liquid glass keys. */
    public static final String LIVE = "live";
    public static final String CITRUS = "citrus";
    public static final String WAVES = "waves";
    public static final String NIGHT = "night";
    public static final String PETALS = "petals";
    public static final String DUSK = "dusk";

    public static final String[] PRESETS = {LIVE, CITRUS, WAVES, NIGHT, PETALS, DUSK};
    public static final String[] PRESET_NAMES = {"Live Glass", "Citrus", "Waves", "Night", "Petals", "Dusk"};

    public static final String OWN_PREFIX = "own_";
    private static final String KEPT_PREFIX = "glass_kept_";
    private static final String ASSET_DIR = "coloros17/glass/";
    private static final int MAX_PHOTO_SIDE = 2400;

    private static final Map<String, Bitmap> THUMB_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, int[]> ACCENT_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> INK_CACHE = new ConcurrentHashMap<>();

    /** Keys saved per picture (so switching between Live Glass, Citrus, Night, and user photos keeps each look). */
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

    private GlassPictures() {
    }

    public static boolean isLive(String picture) {
        return LIVE.equals(picture);
    }

    public static boolean isOwn(String picture) {
        return picture != null && picture.startsWith(OWN_PREFIX);
    }

    public static File ownFile(Context context, String id) {
        return new File(context.getFilesDir(), "coloros17_" + id + ".jpg");
    }

    /** Migrates any single legacy v1.6.0 photo file into the multi-photo gallery. */
    private static void migrateLegacyPhotoIfNeeded(Context context, SharedPreferences prefs) {
        if (prefs == null) return;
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
        if (prefs == null) return out;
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

    /** All selectable pictures in display order: Live Glass, 5 Panta presets, then custom photos. */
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
            if (isLive(id)) return LIVE;
            for (String preset : PRESETS) if (preset.equals(id)) return id;
            if (isOwn(id) && ownFile(context, id).isFile()) return id;
        }
        // Migrate from v1.6.0 integer preference if present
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
     * {@code nextPicture}'s saved sliders if it was tuned before (Panta's Glass.change).
     */
    public static void switchPicture(Context context, String nextPicture) {
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        if (prefs == null || nextPicture == null || nextPicture.isEmpty()) return;
        String prev = resolve(context, prefs);
        SharedPreferences.Editor editor = prefs.edit();
        if (!prev.equals(nextPicture)) {
            editor.putString(KEPT_PREFIX + prev, serializePicturePrefs(prefs));
            String saved = prefs.getString(KEPT_PREFIX + nextPicture, null);
            if (saved == null) {
                for (String key : FRAMING_KEYS) editor.remove(key);
                editor.remove(ColorOs17Prefs.KEY_GLASS_ACCENT_COLOR);
            } else {
                for (String key : PER_PICTURE_INT_KEYS) editor.remove(key);
                for (String line : saved.split("\n")) {
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String k = line.substring(0, eq);
                    String v = line.substring(eq + 1);
                    try {
                        editor.putInt(k, Integer.parseInt(v));
                    } catch (NumberFormatException ignored) {
                    }
                }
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

    /** Resets all Liquid Glass optical/framing sliders for the active picture back to defaults. */
    public static void resetActivePicture(Context context) {
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        if (prefs == null) return;
        String current = resolve(context, prefs);
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : PER_PICTURE_INT_KEYS) editor.remove(key);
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

    /** Loads a preset WebP asset or user photo bounded to {@code maxSide}. Returns null for Live Glass. */
    public static Bitmap load(Context context, String picture, int maxSide) {
        if (context == null || picture == null || isLive(picture)) return null;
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

    /** Three harmonious vivid accents extracted from {@code picture}. */
    public static int[] proposeAccents(Context context, String picture, float dim) {
        if (isLive(picture)) {
            return new int[]{GlassTone.ACCENT_COLORS[4], GlassTone.ACCENT_COLORS[5], GlassTone.ACCENT_COLORS[3]};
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

    /** True if white letters let the glass stay clearer on {@code picture}. */
    public static boolean bestLightInk(Context context, String picture, float dim, boolean systemDark) {
        if (isLive(picture)) return systemDark;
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

    /** Renders a Panta-style miniature Liquid Glass preview card for settings carousels. */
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
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF r = new RectF(bounds);
        float round = 14f * density;
        if (selected) r.inset(2.5f * density, 2.5f * density);

        if (isLive(picture)) {
            int[] bg = darkUi
                    ? new int[]{0xFF1A2236, 0xFF283A5A, 0xFF141824}
                    : new int[]{0xFFE8F1FC, 0xFFD2E4FA, 0xFFF2F6FC};
            p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, bg, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, round, round, p);
            p.setShader(null);
        } else {
            Bitmap bmp = load(context, picture, 360);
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
                p.setColor(0xFF283044);
                c.drawRoundRect(r, round, round, p);
            }
        }

        // Clip mini glass keys & bottom label inside the rounded card
        Path clip = new Path();
        clip.addRoundRect(r, round, round, Path.Direction.CW);
        c.save();
        c.clipPath(clip);

        // 3 rows of mini liquid-glass keys
        float pad = 6f * density;
        float gap = 3f * density;
        float foot = 20f * density;
        float w = r.width() - pad * 2f;
        float kh = (r.height() - foot - pad - 2f * gap) / 3f;
        int cols = 6;
        float kw = (w - (cols - 1) * gap) / cols;
        for (int row = 0; row < 3; row++) {
            float y = r.top + pad + row * (kh + gap);
            for (int col = 0; col < cols; col++) {
                float x = r.left + pad + col * (kw + gap);
                RectF k = new RectF(x, y, x + kw, y + kh);
                float kr = Math.min(kw, kh) * 0.34f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(isLive(picture) && !darkUi ? 0x80FFFFFF : 0x42FFFFFF);
                c.drawRoundRect(k, kr, kr, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, 0.9f * density));
                p.setColor(0xB8FFFFFF);
                k.inset(0.5f * density, 0.5f * density);
                c.drawRoundRect(k, kr, kr, p);
            }
        }

        p.setStyle(Paint.Style.FILL);
        p.setColor(0x9E000000);
        c.drawRect(r.left, r.bottom - 19f * density, r.right, r.bottom, p);
        c.restore();

        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(11f * density);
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
}
