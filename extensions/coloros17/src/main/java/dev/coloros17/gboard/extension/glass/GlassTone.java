package dev.coloros17.gboard.extension.glass;

/** Color arithmetic for Liquid Glass. Free of Android classes so it can be unit tested. */
public final class GlassTone {
    /** Letters must stay readable on any picture; WCAG asks for 4.5:1 for normal text. */
    static final double READABLE = 4.5;

    private GlassTone() {
    }

    /** Average color of opaque pixels. */
    public static int mean(int[] pixels) {
        if (pixels.length == 0) return 0xFF808080;
        long r = 0, g = 0, b = 0;
        for (int p : pixels) {
            r += p >> 16 & 255;
            g += p >> 8 & 255;
            b += p & 255;
        }
        int n = pixels.length;
        return 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    /** White letters unless most of the picture is bright. */
    public static boolean wantsLightInk(int[] pixels) {
        int bright = 0;
        for (int p : pixels) if (luminance(p) > 0.36) bright++;
        return bright * 2 <= pixels.length;
    }

    /** The most vivid common hue of the picture, used for Enter. {@code fallback} for gray pictures. */
    public static int accent(int[] pixels, int fallback) {
        double[] weight = new double[24];
        float[][] sum = new float[24][3];
        for (int p : pixels) {
            int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
            int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
            float chroma = (max - min) / 255f;
            if (chroma < 0.16f) continue;
            int bin = Math.min(23, (int) (hue(r, g, b, max, min) / 15f));
            // Vivid colors count more than large pale areas.
            float w = chroma * chroma;
            weight[bin] += w;
            sum[bin][0] += r * w;
            sum[bin][1] += g * w;
            sum[bin][2] += b * w;
        }
        int best = -1;
        for (int i = 0; i < 24; i++) if (weight[i] > 0 && (best < 0 || weight[i] > weight[best])) best = i;
        if (best < 0 || weight[best] < pixels.length * 0.002) return fallback;
        return vivid(sum[best][0] / weight[best], sum[best][1] / weight[best], sum[best][2] / weight[best]);
    }

    private static float hue(int r, int g, int b, int max, int min) {
        float d = max - min;
        float h = max == r ? (g - b) / d : max == g ? 2 + (b - r) / d : 4 + (r - g) / d;
        return (h * 60 + 360) % 360;
    }

    private static int vivid(double r, double g, double b) {
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (max - min < 1) return 0xFF000000 | (int) r << 16 | (int) g << 8 | (int) b;
        double low = 38, high = 245;
        return 0xFF000000 | stretch(r, min, max, low, high) << 16
                | stretch(g, min, max, low, high) << 8 | stretch(b, min, max, low, high);
    }

    private static int stretch(double v, double min, double max, double low, double high) {
        return (int) Math.round(low + (v - min) / (max - min) * (high - low));
    }

    public static double luminance(int c) {
        return .2126 * linear(c >> 16 & 255) + .7152 * linear(c >> 8 & 255) + .0722 * linear(c & 255);
    }

    private static double linear(int v) {
        double x = v / 255.0;
        return x <= .04045 ? x / 12.92 : Math.pow((x + .055) / 1.055, 2.4);
    }

    public static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }

    /** {@code a} moved towards {@code b} by {@code t}; opaque. */
    public static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** {@code color} as an even surface that letters read on. */
    public static int readable(int color, boolean lightInk) {
        int ink = lightInk ? 0xFFFFFFFF : 0xFF14130F, to = lightInk ? 0xFF000000 : 0xFFFFFFFF;
        int out = color | 0xFF000000;
        for (int i = 0; i < 20 && contrast(ink, out) < READABLE; i++) out = mix(out, to, .1f);
        return out;
    }

    /** Box blur along rows and columns, three times: close to a Gaussian. Pixels are opaque. */
    static void blur(int[] px, int w, int h, int radius) {
        if (radius < 1) return;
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
                sr += p >> 16 & 255;
                sg += p >> 8 & 255;
                sb += p & 255;
            }
            for (int x = 0; x < w; x++) {
                b[x * h + y] = 0xFF000000 | sr / n << 16 | sg / n << 8 | sb / n;
                int in = a[o + Math.min(w - 1, x + r + 1)], out = a[o + Math.max(0, x - r)];
                sr += (in >> 16 & 255) - (out >> 16 & 255);
                sg += (in >> 8 & 255) - (out >> 8 & 255);
                sb += (in & 255) - (out & 255);
            }
        }
    }
}
