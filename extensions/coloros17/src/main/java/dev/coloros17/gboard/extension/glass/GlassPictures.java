package dev.coloros17.gboard.extension.glass;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;

/**
 * What lies behind the glass keys: a scene drawn by code, or the user's own photo.
 *
 * <p>Android never shows a keyboard the pixels of the app behind it, so glass that really bends
 * its background needs a picture of its own.
 */
public final class GlassPictures {
    public static final int PHOTO = 100;
    public static final int AURORA = 0, SUNSET = 1, OCEAN = 2, CITY = 3, AUTUMN = 4, BLOOM = 5, MINT = 6;
    public static final String[] NAMES = {"Aurora", "Sunset", "Ocean", "City", "Autumn", "Bloom", "Mint"};

    private static final boolean[] LIGHT_INK = {true, true, true, true, true, false, false};
    private static final int[] ACCENTS = {
            0xFF8B6CFF, 0xFFFF7A1F, 0xFF1E9BFF, 0xFFFF4D8D, 0xFFE86A1F, 0xFFF0528F, 0xFF0FA583};
    private static final int MAX_PHOTO_SIDE = 1440;
    private static final String TAG = "ColorOs17Glass";

    private GlassPictures() {
    }

    /** A picture that can be shown now: a removed photo falls back to the first scene. */
    public static int resolve(SharedPreferences prefs, int picture) {
        if (picture == PHOTO) return prefs.getInt(ColorOs17Prefs.KEY_GLASS_PHOTO_STAMP, 0) > 0 ? PHOTO : AURORA;
        return picture >= 0 && picture < NAMES.length ? picture : AURORA;
    }

    public static boolean lightInk(SharedPreferences prefs, int picture) {
        return picture == PHOTO ? prefs.getBoolean(ColorOs17Prefs.KEY_GLASS_PHOTO_LIGHT_INK, true)
                : LIGHT_INK[picture];
    }

    public static int accent(SharedPreferences prefs, int picture) {
        return picture == PHOTO ? prefs.getInt(ColorOs17Prefs.KEY_GLASS_PHOTO_ACCENT, ACCENTS[AURORA])
                : ACCENTS[picture];
    }

    private static File photoFile(Context context) {
        return new File(context.getFilesDir(), "coloros17_glass_photo.jpg");
    }

    /** Copies the photo at a bounded size and reads its colors. Not for the main thread. */
    public static void importPhoto(Context context, Uri uri) throws IOException {
        Bitmap photo = decode(context, uri);
        if (photo == null) throw new IOException("Unreadable image");
        File target = photoFile(context), part = new File(target.getPath() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            if (!photo.compress(Bitmap.CompressFormat.JPEG, 90, out)) throw new IOException("Could not save");
        }
        if (!part.renameTo(target)) throw new IOException("Could not save");
        // The keyboard shows a wide strip from the middle.
        int cropHeight = Math.min(photo.getHeight(), Math.max(1, Math.round(photo.getWidth() * 0.8f)));
        Bitmap crop = Bitmap.createBitmap(photo, 0, (photo.getHeight() - cropHeight) / 2, photo.getWidth(), cropHeight);
        int[] px = new int[48 * 40];
        Bitmap.createScaledBitmap(crop, 48, 40, true).getPixels(px, 0, 48, 0, 0, 48, 40);
        SharedPreferences prefs = ColorOs17Prefs.prefs(context);
        if (prefs == null) throw new IOException("Storage is locked");
        prefs.edit()
                .putInt(ColorOs17Prefs.KEY_GLASS_PHOTO_STAMP, (int) (System.currentTimeMillis() / 1000 & 0x7FFFFFFF))
                .putBoolean(ColorOs17Prefs.KEY_GLASS_PHOTO_LIGHT_INK, GlassTone.wantsLightInk(px))
                .putInt(ColorOs17Prefs.KEY_GLASS_PHOTO_ACCENT, GlassTone.accent(px, ACCENTS[AURORA]))
                .putInt(ColorOs17Prefs.KEY_GLASS_PICTURE, PHOTO)
                .apply();
    }

    private static Bitmap decode(Context context, Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri),
                    (decoder, info, source) -> {
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        float s = Math.min(1f, MAX_PHOTO_SIDE / (float) Math.max(w, h));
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

    /** Fills {@code target} with the picture, cropped like a wallpaper. */
    public static void paint(Context context, int picture, Bitmap target) {
        Canvas canvas = new Canvas(target);
        float w = target.getWidth(), h = target.getHeight();
        if (picture == PHOTO) {
            Bitmap photo = null;
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                String path = photoFile(context).getPath();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(path, options);
                options.inSampleSize = 1;
                while (options.outWidth / (options.inSampleSize * 2) >= w
                        && options.outHeight / (options.inSampleSize * 2) >= h) options.inSampleSize *= 2;
                options.inJustDecodeBounds = false;
                photo = BitmapFactory.decodeFile(path, options);
            } catch (RuntimeException | OutOfMemoryError failure) {
                Log.w(TAG, "photo", failure);
            }
            if (photo != null) {
                float s = Math.max(w / photo.getWidth(), h / photo.getHeight());
                Matrix m = new Matrix();
                m.setScale(s, s);
                m.postTranslate((w - photo.getWidth() * s) / 2, (h - photo.getHeight() * s) / 2);
                canvas.drawBitmap(photo, m, new Paint(Paint.FILTER_BITMAP_FLAG));
                return;
            }
            picture = AURORA;
        }
        switch (picture) {
            case SUNSET -> sunset(canvas, w, h);
            case OCEAN -> ocean(canvas, w, h);
            case CITY -> city(canvas, w, h);
            case AUTUMN -> autumn(canvas, w, h);
            case BLOOM -> bloom(canvas, w, h);
            case MINT -> mint(canvas, w, h);
            default -> aurora(canvas, w, h);
        }
    }

    // The scenes mix soft color with some crisp lines: glass only shows its bend where something crosses its edge.

    private static void aurora(Canvas c, float w, float h) {
        vertical(c, w, h, 0xFF0B1030, 0xFF1B1550, 0xFF3A1D5E);
        glow(c, w * .16f, h * .28f, w * .55f, 0xB020C7B5);
        glow(c, w * .82f, h * .20f, w * .60f, 0xB0784BFF);
        glow(c, w * .60f, h * .95f, w * .62f, 0xB0E0458F);
        ribbon(c, w, h, .22f, .16f, 1.15f, .3f, h * .13f, 0xCC2FE3C2, 0xCC6E7BFF);
        ribbon(c, w, h, .50f, .14f, .95f, 2.1f, h * .15f, 0xB88C5BFF, 0xB8FF5FA8);
        ribbon(c, w, h, .78f, .12f, 1.30f, 4.0f, h * .11f, 0xB0FF7A9C, 0xB03FD0E6);
        Random random = new Random(17);
        Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 46; i++) {
            star.setColor(0xFFFFFF | (90 + random.nextInt(150)) << 24);
            c.drawCircle(random.nextFloat() * w, random.nextFloat() * h, w * (.0012f + random.nextFloat() * .0022f), star);
        }
    }

    private static void sunset(Canvas c, float w, float h) {
        vertical(c, w, h, 0xFF4A2C7E, 0xFFE2517A, 0xFFFF9A4A);
        glow(c, w * .68f, h * .40f, w * .50f, 0xD0FFD08A);
        Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG);
        sun.setColor(0xFFFFE3A6);
        c.drawCircle(w * .68f, h * .40f, h * .15f, sun);
        wave(c, w, h, .56f, .050f, 1.2f, .4f, 0xFFC0407E);
        wave(c, w, h, .67f, .055f, 1.6f, 2.0f, 0xFF8E2F78);
        wave(c, w, h, .79f, .050f, 1.1f, 3.4f, 0xFF5B2468);
        wave(c, w, h, .90f, .040f, 1.9f, 5.0f, 0xFF35184E);
    }

    private static void ocean(Canvas c, float w, float h) {
        vertical(c, w, h, 0xFF56C8F2, 0xFF1C74D4, 0xFF0A2C72);
        int[] water = {0xFF43B6EE, 0xFF2D9AE4, 0xFF1F7FD6, 0xFF1866BF, 0xFF1250A2, 0xFF0D3C84, 0xFF0A2C68};
        for (int i = 0; i < water.length; i++) {
            float at = .10f + i * .135f;
            wave(c, w, h, at, .035f, 1.5f + i * .12f, i * 1.7f, water[i]);
            crest(c, w, h, at, .035f, 1.5f + i * .12f, i * 1.7f, 0xB8E8F8FF);
        }
    }

    private static void city(Canvas c, float w, float h) {
        vertical(c, w, h, 0xFF0A0D1E, 0xFF171433, 0xFF2A1638);
        int[] lights = {0xFFFFB03A, 0xFFFF4D8D, 0xFF39B8FF, 0xFFFFE08A, 0xFF9A6BFF, 0xFF3BE0B0};
        Random random = new Random(5);
        Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, w * .0028f));
        for (int i = 0; i < 44; i++) {
            int color = lights[random.nextInt(lights.length)] & 0xFFFFFF;
            float x = random.nextFloat() * w, y = random.nextFloat() * h, r = w * (.018f + random.nextFloat() * .055f);
            disc.setColor(color | (60 + random.nextInt(110)) << 24);
            rim.setColor(color | 0xC8000000);
            c.drawCircle(x, y, r, disc);
            c.drawCircle(x, y, r, rim);
        }
    }

    private static void autumn(Canvas c, float w, float h) {
        vertical(c, w, h, 0xFF2B4C7E, 0xFF6B421B, 0xFF3E1F0D);
        glow(c, w * .34f, h * .18f, w * .45f, 0xD084C2FF);
        glow(c, w * .72f, h * .38f, w * .52f, 0xD8FF9B26);
        glow(c, w * .22f, h * .72f, w * .55f, 0xC8E05A14);
        int[] foliage = {0xD8F59E0B, 0xD8EA580C, 0xD8FBBF24, 0xD0B45309, 0xC8DC2626, 0xC078350F};
        Random random = new Random(29);
        Paint leaf = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(1f, w * .0025f));
        for (int i = 0; i < 64; i++) {
            float x = random.nextFloat() * w;
            float y = h * (.14f + random.nextFloat() * .88f);
            float rx = w * (.022f + random.nextFloat() * .055f);
            float ry = rx * (.48f + random.nextFloat() * .35f);
            int color = foliage[random.nextInt(foliage.length)];
            leaf.setColor(color);
            edge.setColor((color & 0xFFFFFF) | 0x80000000);
            c.save();
            c.translate(x, y);
            c.rotate(random.nextFloat() * 360f);
            c.drawOval(-rx, -ry, rx, ry, leaf);
            c.drawOval(-rx, -ry, rx, ry, edge);
            c.restore();
        }
    }

    private static void bloom(Canvas c, float w, float h) {
        vertical(c, w, h, 0xFFFFE9EE, 0xFFFFD3DF, 0xFFFFE3CC);
        int[] petals = {0x9EFF8FB4, 0x9EFFB18F, 0x9EF7A3E0, 0x9EFFC2D3};
        Random random = new Random(11);
        for (int i = 0; i < 9; i++) {
            float x = random.nextFloat() * w, y = random.nextFloat() * h, r = w * (.10f + random.nextFloat() * .09f);
            flower(c, x, y, r, random.nextFloat() * 72, petals[i % petals.length]);
        }
    }

    private static void mint(Canvas c, float w, float h) {
        vertical(c, w, h, 0xFFE9FFF5, 0xFFC9F3E4, 0xFFDDF0FF);
        int[] bands = {0xFFA8E9D0, 0xFFBFEFFF, 0xFFD9F7C4, 0xFF9FE0DA};
        for (int i = 0; i < bands.length; i++) {
            ribbon(c, w, h, .14f + i * .25f, .13f, 1.0f + i * .15f, i * 1.9f, h * .13f,
                    bands[i], bands[(i + 1) % bands.length]);
        }
    }

    private static void vertical(Canvas c, float w, float h, int... colors) {
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, w * .25f, h, colors, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
    }

    private static void glow(Canvas c, float x, float y, float r, int color) {
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(x, y, r, color, color & 0xFFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }

    private static Path sine(float w, float h, float at, float swing, float turns, float phase) {
        Path path = new Path();
        int steps = 48;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float y = h * (at + swing * (float) (Math.sin(phase + t * turns * Math.PI * 2)
                    + .35 * Math.sin(phase * 1.7 + t * turns * Math.PI * 4.3)));
            if (i == 0) path.moveTo(-w * .02f, y);
            else path.lineTo(w * (t * 1.04f - .02f), y);
        }
        return path;
    }

    private static void ribbon(Canvas c, float w, float h, float at, float swing, float turns, float phase,
            float thick, int from, int to) {
        Path path = sine(w, h, at, swing, turns, phase);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setShader(new LinearGradient(0, 0, w, 0, from, to, Shader.TileMode.CLAMP));
        p.setStrokeWidth(thick * 1.5f);
        p.setAlpha(110);
        p.setMaskFilter(new BlurMaskFilter(Math.max(1f, thick * .45f), BlurMaskFilter.Blur.NORMAL));
        c.drawPath(path, p);
        p.setMaskFilter(null);
        p.setAlpha(150);
        p.setStrokeWidth(thick * .62f);
        c.drawPath(path, p);
        p.setAlpha(230);
        p.setStrokeWidth(Math.max(1f, thick * .06f));
        c.drawPath(path, p);
    }

    private static void wave(Canvas c, float w, float h, float at, float swing, float turns, float phase, int color) {
        Path path = sine(w, h, at, swing, turns, phase);
        path.lineTo(w * 1.02f, h);
        path.lineTo(-w * .02f, h);
        path.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        c.drawPath(path, p);
    }

    private static void crest(Canvas c, float w, float h, float at, float swing, float turns, float phase, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, w * .004f));
        p.setColor(color);
        c.drawPath(sine(w, h, at, swing, turns, phase), p);
    }

    private static void flower(Canvas c, float x, float y, float r, float turn, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1f, r * .02f));
        line.setColor(0x90FFFFFF);
        c.save();
        c.translate(x, y);
        c.rotate(turn);
        for (int i = 0; i < 5; i++) {
            c.drawOval(-r * .36f, -r, r * .36f, -r * .08f, p);
            c.drawOval(-r * .36f, -r, r * .36f, -r * .08f, line);
            c.rotate(72);
        }
        p.setColor(0xFFFFF1C9);
        c.drawCircle(0, 0, r * .16f, p);
        c.restore();
    }
}
