package dev.coloros17.gboard.extension.glass;

import java.util.Arrays;

/**
 * Color, contrast, accent proposal, and blur arithmetic for Liquid Glass.
 * Free of Android framework classes so every formula can be unit tested directly.
 *
 * <p>Contrast-adaptive milk calculation, hue-based accent proposals, and ink selection follow
 * Panta-Morphe's Glass.java (GPL-3.0, github.com/nanbeimerco/Panta-Morphe).
 */
public final class GlassTone {
    /** Minimum WCAG contrast for crisp letters on refracted glass. */
    public static final double READABLE = 4.8;

    /** Curated letter ink options (matching Panta-Morphe's 10 letter inks). */
    public static final String[] LETTER_NAMES = {
            "Black", "White", "Navy", "Brown", "Forest",
            "Wine", "Cream", "Sky", "Sakura", "Lime"
    };
    public static final int[] LETTER_INKS = {
            0xFF14130F, 0xFFFFFFFF, 0xFF12264F, 0xFF4A2A12, 0xFF0F3B2A,
            0xFF5C1224, 0xFFFFF1CF, 0xFFCDE9FF, 0xFFFFD9E4, 0xFFE3F7C0
    };

    /** Curated vivid accent swatches (matching Panta-Morphe's 8 accents). */
    public static final String[] ACCENT_NAMES = {
            "Orange", "Red", "Pink", "Purple", "Blue", "Sky", "Teal", "Green"
    };
    public static final int[] ACCENT_COLORS = {
            0xFFFF7A1F, 0xFFF0443E, 0xFFEE4C93, 0xFF9A5CF5,
            0xFF2F7BFF, 0xFF18A8E8, 0xFF12A594, 0xFF3DAA4B
    };

    private GlassTone() {
    }

    /** Average color of opaque pixels. */
    public static int mean(int[] pixels) {
        if (pixels == null || pixels.length == 0) return 0xFF1E222B;
        long r = 0, g = 0, b = 0;
        for (int p : pixels) {
            r += (p >> 16) & 255;
            g += (p >> 8) & 255;
            b += p & 255;
        }
        int n = pixels.length;
        return 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    /** True if {@code color} is light enough to sit on dark smoked glass. */
    public static boolean isLight(int color) {
        return luminance(color) > 0.35;
    }

    /** What is mixed into plain glass so letters read cleanly: deep obsidian for light ink, white for dark ink. */
    public static int milkColor(boolean lightInk) {
        return lightInk ? 0xFF0C0D12 : 0xFFFFFFFF;
    }

    /** White letters unless most of the picture is bright. */
    public static boolean wantsLightInk(int[] pixels) {
        if (pixels == null || pixels.length == 0) return true;
        int bright = 0;
        for (int p : pixels) if (luminance(p) > 0.36) bright++;
        return bright * 2 <= pixels.length;
    }

    /**
     * Picks white or black letters by whichever needs LESS milk across a 6x5 key grid,
     * keeping the Liquid Glass as crystal-clear as possible (Panta's bestInk).
     */
    public static boolean wantsLightInkForGlass(int[] pixels, int w, int h) {
        if (pixels == null || pixels.length < w * h || w < 6 || h < 5) {
            return wantsLightInk(pixels);
        }
        float darkNeed = 0f, lightNeed = 0f;
        float cw = w / 6f, ch = h / 5f;
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 6; x++) {
                float l = x * cw, t = y * ch;
                darkNeed += milkFor(pixels, w, h, l, t, l + cw, t + ch, LETTER_INKS[0], 0f);
                lightNeed += milkFor(pixels, w, h, l, t, l + cw, t + ch, LETTER_INKS[1], 0f);
            }
        }
        return lightNeed < darkNeed;
    }

    /**
     * Minimum milk opacity (at least {@code least}) needed over rectangle [l, t, r, b] in grid {@code px}
     * so letters of {@code ink} pass WCAG readability against the 5th/95th percentile worst pixels
     * behind the center of the key.
     */
    public static float milkFor(int[] px, int w, int h, float l, float t, float r, float b, int ink, float least) {
        if (px == null || w <= 0 || h <= 0 || px.length < w * h) return Math.max(least, 0.24f);
        int worst = worstPixel(px, w, h, l, t, r, b, ink);
        int milk = milkColor(isLight(ink));
        float a = Math.max(0f, Math.min(0.92f, least));
        while (a < 0.92f && contrast(ink, mix(worst, milk, a)) < READABLE) {
            a = Math.min(0.92f, a + 0.04f);
        }
        return a;
    }

    /** Same as {@link #milkFor} for wide keys (like spacebar): worst of horizontal segments. */
    public static float milkForLong(int[] px, int w, int h, float l, float t, float r, float b, int ink, float least) {
        float bw = Math.max(1f, r - l), bh = Math.max(1f, b - t);
        int segments = Math.max(1, Math.min(8, Math.round(bw / bh / 1.5f)));
        float most = least;
        for (int i = 0; i < segments; i++) {
            float sl = l + bw * i / segments;
            float sr = l + bw * (i + 1) / segments;
            most = Math.max(most, milkFor(px, w, h, sl, t, sr, b, ink, least));
        }
        return most;
    }

    private static int worstPixel(int[] px, int w, int h, float l, float t, float r, float b, int ink) {
        int x0 = (int) Math.floor(l + (r - l) * 0.16f);
        int x1 = (int) Math.ceil(l + (r - l) * 0.84f);
        int y0 = (int) Math.floor(t + (b - t) * 0.16f);
        int y1 = (int) Math.ceil(t + (b - t) * 0.84f);
        if (x1 < x0) x1 = x0;
        if (y1 < y0) y1 = y0;
        // Guard against huge loops on weird bounds
        int stepX = Math.max(1, (x1 - x0 + 1) / 16);
        int stepY = Math.max(1, (y1 - y0 + 1) / 12);
        int count = ((x1 - x0) / stepX + 1) * ((y1 - y0) / stepY + 1);
        double[] lum = new double[count];
        int[] col = new int[count];
        int at = 0;
        for (int y = y0; y <= y1; y += stepY) {
            int my = mirror(y, h) * w;
            for (int x = x0; x <= x1; x += stepX) {
                int c = px[my + mirror(x, w)];
                col[at] = c;
                lum[at] = luminance(c);
                at++;
            }
        }
        if (at == 0) return px[0];
        double[] sorted = Arrays.copyOf(lum, at);
        Arrays.sort(sorted);
        double target = sorted[isLight(ink) ? Math.min(at - 1, (int) (at * 0.95)) : (int) (at * 0.05)];
        for (int i = 0; i < at; i++) {
            if (lum[i] == target) return col[i];
        }
        return col[0];
    }

    /**
     * Per-tile readability tint map for the top/bottom ground mist shader (dilated by 1 tile so
     * icons and suggestions sit on an even, readable mist).
     */
    public static int[] tintMap(int[] px, int w, int h, int ink) {
        int milk = milkColor(isLight(ink));
        float[] need = new float[w * h];
        for (int i = 0; i < w * h; i++) {
            float a = 0f;
            while (a < 0.92f && contrast(ink, mix(px[i], milk, a)) < READABLE) {
                a = Math.min(0.92f, a + 0.04f);
            }
            need[i] = a;
        }
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float a = 0f;
                for (int dy = -1; dy <= 1; dy++) {
                    int ny = Math.max(0, Math.min(h - 1, y + dy));
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = Math.max(0, Math.min(w - 1, x + dx));
                        a = Math.max(a, need[ny * w + nx]);
                    }
                }
                out[y * w + x] = (milk & 0x00FFFFFF) | (Math.round(a * 255f) << 24);
            }
        }
        return out;
    }

    /** Mirror coordinate wrapping matching Android's {@code Shader.TileMode.MIRROR}. */
    public static int mirror(int v, int n) {
        if (n <= 1) return 0;
        int m = Math.floorMod(v, 2 * n);
        return m < n ? m : 2 * n - 1 - m;
    }

    /**
     * Proposes 3 harmonious, vivid accents extracted from {@code pixels} (at least 36° apart),
     * matching Panta-Morphe's {@code Glass.propose}.
     */
    public static int[] proposeAccents(int[] pixels) {
        if (pixels == null || pixels.length == 0) {
            return new int[]{ACCENT_COLORS[0], ACCENT_COLORS[4], ACCENT_COLORS[6]};
        }
        int avg = mean(pixels);
        int bins = 36;
        float[] count = new float[bins];
        float[] vivid = new float[bins];
        float[] sat = new float[bins];
        float[] hsl = new float[3];
        for (int p : pixels) {
            int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
            float chroma = (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b))) / 255f;
            if (chroma < 0.14f) continue;
            toHsl(p, hsl);
            int k = Math.min(bins - 1, Math.max(0, (int) (hsl[0] / 10f)));
            count[k]++;
            vivid[k] += chroma;
            sat[k] += hsl[1];
        }
        float[] score = new float[bins];
        float[] hue = new float[bins];
        int[] color = new int[bins];
        int ar = (avg >> 16) & 255, ag = (avg >> 8) & 255, ab = avg & 255;
        for (int k = 0; k < bins; k++) {
            int prev = (k + bins - 1) % bins, next = (k + 1) % bins;
            float m = count[prev] + count[k] + count[next];
            if (m < pixels.length * 0.015f) continue;
            hue[k] = ((k + 0.5f + (count[next] - count[prev]) / m) * 10f + 360f) % 360f;
            if (hue[k] > 38f && hue[k] < 68f) hue[k] = 28f;
            float s = Math.max(0.72f, Math.min(0.92f, (sat[prev] + sat[k] + sat[next]) / m));
            color[k] = fromHsl(hue[k], s, 0.54f);
            int dr = ((color[k] >> 16) & 255) - ar;
            int dg = ((color[k] >> 8) & 255) - ag;
            int db = (color[k] & 255) - ab;
            float far = (float) Math.sqrt(dr * dr + dg * dg + db * db) / 255f;
            score[k] = (float) Math.sqrt(m / pixels.length) * (vivid[prev] + vivid[k] + vivid[next]) / m * (0.3f + far);
        }
        int[] out = new int[3];
        float[] taken = new float[3];
        int found = 0;
        while (found < 3) {
            int best = -1;
            for (int k = 0; k < bins; k++) {
                if (score[k] <= 0f) continue;
                boolean apart = true;
                for (int i = 0; i < found; i++) {
                    if (hueApart(hue[k], taken[i]) < 36f) {
                        apart = false;
                        break;
                    }
                }
                if (apart && (best < 0 || score[k] > score[best])) best = k;
            }
            if (best < 0) break;
            taken[found] = hue[best];
            out[found++] = color[best];
        }
        if (found == 0) {
            return new int[]{ACCENT_COLORS[4], ACCENT_COLORS[0], ACCENT_COLORS[6]};
        }
        for (int turn = 180; found < 3; turn -= 60) {
            float h = (taken[0] + turn + 360f) % 360f;
            if (h > 38f && h < 68f) h = 28f;
            boolean apart = true;
            for (int i = 0; i < found; i++) {
                if (hueApart(h, taken[i]) < 20f) apart = false;
            }
            if (!apart && turn > 0) continue;
            taken[found] = h;
            out[found++] = fromHsl(h, 0.78f, 0.54f);
        }
        return out;
    }

    /** Primary dominant vivid hue (returns {@code fallback} on near-gray pictures). */
    public static int accent(int[] pixels, int fallback) {
        if (pixels == null || pixels.length == 0) return fallback;
        boolean anyVivid = false;
        for (int p : pixels) {
            int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
            if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) >= 38) {
                anyVivid = true;
                break;
            }
        }
        if (!anyVivid) return fallback;
        return proposeAccents(pixels)[0];
    }

    private static float hueApart(float a, float b) {
        float d = Math.abs(a - b) % 360f;
        return Math.min(d, 360f - d);
    }

    static void toHsl(int color, float[] out) {
        float r = ((color >> 16) & 255) / 255f;
        float g = ((color >> 8) & 255) / 255f;
        float b = (color & 255) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float l = (max + min) * 0.5f;
        float h = 0f, s = 0f;
        if (d > 1e-5f) {
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) h = (g - b) / d + (g < b ? 6f : 0f);
            else if (max == g) h = (b - r) / d + 2f;
            else h = (r - g) / d + 4f;
            h *= 60f;
        }
        out[0] = h;
        out[1] = s;
        out[2] = l;
    }

    static int fromHsl(float h, float s, float l) {
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float x = c * (1f - Math.abs(((h / 60f) % 2f) - 1f));
        float m = l - c * 0.5f;
        float r, g, b;
        if (h < 60f) { r = c; g = x; b = 0f; }
        else if (h < 120f) { r = x; g = c; b = 0f; }
        else if (h < 180f) { r = 0f; g = c; b = x; }
        else if (h < 240f) { r = 0f; g = x; b = c; }
        else if (h < 300f) { r = x; g = 0f; b = c; }
        else { r = c; g = 0f; b = x; }
        int ri = Math.max(0, Math.min(255, Math.round((r + m) * 255f)));
        int gi = Math.max(0, Math.min(255, Math.round((g + m) * 255f)));
        int bi = Math.max(0, Math.min(255, Math.round((b + m) * 255f)));
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }

    public static double luminance(int c) {
        return 0.2126 * linear((c >> 16) & 255)
                + 0.7152 * linear((c >> 8) & 255)
                + 0.0722 * linear(c & 255);
    }

    private static double linear(int v) {
        double x = v / 255.0;
        return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
    }

    public static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    /** {@code a} moved towards {@code b} by {@code t}; opaque. */
    public static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** {@code color} adjusted toward dark/light so letters stay readable on it. */
    public static int readable(int color, boolean lightInk) {
        int ink = lightInk ? 0xFFFFFFFF : 0xFF14130F;
        int to = lightInk ? 0xFF000000 : 0xFFFFFFFF;
        int out = color | 0xFF000000;
        for (int i = 0; i < 20 && contrast(ink, out) < READABLE; i++) out = mix(out, to, 0.1f);
        return out;
    }

    /** Box blur along rows and columns, three times (close to Gaussian). Pixels are opaque. */
    static void blur(int[] px, int w, int h, int radius) {
        if (radius < 1 || w <= 1 || h <= 1) return;
        int[] to = new int[px.length];
        for (int i = 0; i < 3; i++) {
            blurTurned(px, to, w, h, radius);
            blurTurned(to, px, h, w, radius);
        }
    }

    private static void blurTurned(int[] a, int[] b, int w, int h, int r) {
        int n = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int o = y * w, sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int p = a[o + Math.max(0, Math.min(w - 1, i))];
                sr += (p >> 16) & 255;
                sg += (p >> 8) & 255;
                sb += p & 255;
            }
            for (int x = 0; x < w; x++) {
                b[x * h + y] = 0xFF000000 | ((sr / n) << 16) | ((sg / n) << 8) | (sb / n);
                int in = a[o + Math.min(w - 1, x + r + 1)];
                int out = a[o + Math.max(0, x - r)];
                sr += ((in >> 16) & 255) - ((out >> 16) & 255);
                sg += ((in >> 8) & 255) - ((out >> 8) & 255);
                sb += (in & 255) - (out & 255);
            }
        }
    }
}
