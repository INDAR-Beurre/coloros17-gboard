package dev.coloros17.gboard.extension.glass;

/** Colors for the native Rambler animation. Computed once per rendered crop, never per frame. */
public record GlassVoicePalette(int glow, int body, int sparkle, int confirm) {
    // SurfaceFlinger composites live app pixels after the keyboard has drawn. Use a translucent
    // neutral glaze here so the colors underneath supply the hue, including on monochrome apps.
    private static final GlassVoicePalette DARK = new GlassVoicePalette(
            0xA6FFFFFF, 0x70445061, 0xFFFFFFFF, 0xFFE0E7EF);
    private static final GlassVoicePalette LIGHT = new GlassVoicePalette(
            0xBFFFFFFF, 0x7F8291A3, 0xFFFFFFFF, 0xFF334050);

    public static GlassVoicePalette screen(boolean dark) {
        return dark ? DARK : LIGHT;
    }

    public static GlassVoicePalette sample(int[] pixels, boolean dark) {
        if (pixels == null || pixels.length == 0) return screen(dark);
        // Keep the dominant family instead of averaging complementary colors into grey or
        // choosing an unrelated vivid Enter suggestion. Weight the brighter detail in dark scenes.
        int[] weights = new int[24];
        int total = 0;
        for (int color : pixels) {
            int bin = bin(color);
            if (bin < 0) continue;
            int weight = chroma(color);
            weights[bin] += weight;
            total += weight;
        }
        int base = GlassTone.mean(pixels);
        if (total > pixels.length * 5) {
            int peak = 0, best = 0;
            for (int i = 0; i < weights.length; ++i) {
                int score = 2 * weights[i] + weights[(i + 23) % 24] + weights[(i + 1) % 24];
                if (score > best) {
                    peak = i;
                    best = score;
                }
            }
            long r = 0, g = 0, b = 0, sum = 0;
            for (int color : pixels) {
                int bin = bin(color);
                if (bin < 0 || (bin - peak + 25) % 24 > 2) continue;
                long weight = chroma(color);
                r += weight * ((color >> 16) & 255);
                g += weight * ((color >> 8) & 255);
                b += weight * (color & 255);
                sum += weight;
            }
            base = 0xFF000000 | (int) (r / sum) << 16 | (int) (g / sum) << 8 | (int) (b / sum);
        }
        int max = Math.max(base >> 16 & 255, Math.max(base >> 8 & 255, base & 255));
        int body = max == 0 ? 0xFF606060 : scale(base, (dark ? 185f : 142f) / max);
        int glow = GlassTone.mix(body, 0xFFFFFFFF, dark ? 0.48f : 0.34f);
        int confirm = GlassTone.readable(body, true);
        return new GlassVoicePalette(glow, body, GlassTone.mix(glow, 0xFFFFFFFF, 0.75f), confirm);
    }

    private static int scale(int c, float gain) {
        return 0xFF000000 | Math.round((c >> 16 & 255) * gain) << 16
                | Math.round((c >> 8 & 255) * gain) << 8 | Math.round((c & 255) * gain);
    }

    private static int chroma(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }

    private static int bin(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int range = chroma(color);
        if (range < 15) return -1;
        int max = Math.max(r, Math.max(g, b));
        float sector = max == r ? (g - b) / (float) range
                : max == g ? 2f + (b - r) / (float) range : 4f + (r - g) / (float) range;
        return (Math.round(sector * 4f) + 24) % 24;
    }
}
