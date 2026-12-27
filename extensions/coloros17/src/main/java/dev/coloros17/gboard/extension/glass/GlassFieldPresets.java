package dev.coloros17.gboard.extension.glass;

/**
 * Pure-Java 3-scale Optical Silk Field generator designed specifically to accentuate
 * cubic-superellipse Snell's-law Liquid Glass refraction without noisy clipart or photos.
 *
 * <p>Generates three coherent spatial scales calibrated to keyboard key pitch:
 * <ul>
 *   <li>Broad luminous waves (~4.5-key pitch) for macroscopic depth</li>
 *   <li>Curved silk highlights paired with adjacent troughs (~1.8-key pitch) so key edges visibly fold light</li>
 *   <li>Fine secondary caustic threads (~0.91-key pitch) that bend cleanly across rounded corners</li>
 * </ul>
 * Free of Android framework classes so every preset and pixel formula can be unit tested directly.
 */
public final class GlassFieldPresets {
    public static final String LIVE = "live";
    public static final String OBSIDIAN = "obsidian";
    public static final String SILVER = "silver";
    public static final String MONET = "monet";
    public static final String SKY = "amber_sky";
    public static final String AMBER = "amber";
    public static final String AURORA = "aurora";
    public static final String CHAMPAGNE = "champagne";

    public static final class Spec {
        public final int low;
        public final int mid;
        public final int high;
        public final float angle;
        public final float phase;
        public final float strength;
        public final boolean amber;
        public final boolean lightInk;
        public final int[] accents;

        public Spec(int low, int mid, int high, float angle, float phase, float strength,
                    boolean amber, boolean lightInk, int[] accents) {
            this.low = low;
            this.mid = mid;
            this.high = high;
            this.angle = angle;
            this.phase = phase;
            this.strength = strength;
            this.amber = amber;
            this.lightInk = lightInk;
            this.accents = accents;
        }
    }

    private static final Spec LIVE_DARK = new Spec(
            0xFF0B101B, 0xFF263144, 0xFF617A92, 0.83f, 0.70f, 0.90f, false, true,
            new int[]{0xFF3E8BFF, 0xFF22B5C7, 0xFF8A6BFF});

    private static final Spec LIVE_LIGHT = new Spec(
            0xFF8494AD, 0xFFC2CEDC, 0xFFFBFDFF, 0.83f, 0.70f, 0.95f, false, false,
            new int[]{0xFF246BFD, 0xFF1898D8, 0xFF6E5AE6});

    private static final Spec OBSIDIAN_SPEC = new Spec(
            0xFF080D16, 0xFF233044, 0xFF647D92, 0.83f, 0.70f, 1.00f, false, true,
            new int[]{0xFF3882FF, 0xFF28B5D8, 0xFF8669F5});

    private static final Spec SILVER_SPEC = new Spec(
            0xFF8D9BAE, 0xFFCBD4E0, 0xFFFCFDFF, 0.68f, 1.40f, 1.00f, false, false,
            new int[]{0xFF2F74F0, 0xFF2A9D8F, 0xFF6C5CE7});

    private static final Spec SKY_SPEC = new Spec(
            0xFF24100B, 0xFF85410A, 0xFFFFB732, 0f, 0f, 1f, false, true,
            new int[]{0xFFBC500C, 0xFFF09825, 0xFF537FAB});

    private static final Spec AMBER_SPEC = new Spec(
            0xFF291411, 0xFF764014, 0xFFC07929, 0.83f, 0.70f, 1.00f, true, true,
            new int[]{0xFFE06614, 0xFFD98B24, 0xFF3A7CA5});

    private static final Spec AURORA_SPEC = new Spec(
            0xFF060C1D, 0xFF16354B, 0xFF458D91, 1.04f, 2.10f, 1.08f, false, true,
            new int[]{0xFF1FA6A0, 0xFF2F88F0, 0xFF7B6AF0});

    private static final Spec CHAMPAGNE_SPEC = new Spec(
            0xFFA89C89, 0xFFDDD2BF, 0xFFFFF8EC, 0.64f, 2.60f, 0.87f, false, false,
            new int[]{0xFFC96F28, 0xFF8C5E3C, 0xFF3A7D7C});

    private GlassFieldPresets() {
    }

    public static boolean isField(String id) {
        return LIVE.equals(id)
                || OBSIDIAN.equals(id)
                || SILVER.equals(id)
                || MONET.equals(id)
                || SKY.equals(id)
                || AMBER.equals(id)
                || AURORA.equals(id)
                || CHAMPAGNE.equals(id);
    }

    public static boolean isThemeAware(String id) {
        return LIVE.equals(id) || MONET.equals(id);
    }

    public static Spec resolve(String id, boolean darkTheme, int accent1, int accent3) {
        if (LIVE.equals(id)) {
            return darkTheme ? LIVE_DARK : LIVE_LIGHT;
        }
        if (OBSIDIAN.equals(id)) {
            return OBSIDIAN_SPEC;
        }
        if (SILVER.equals(id)) {
            return SILVER_SPEC;
        }
        if (MONET.equals(id)) {
            int a1 = (accent1 | 0xFF000000);
            int a3 = (accent3 | 0xFF000000);
            if (darkTheme) {
                int low = GlassTone.mix(0xFF080D16, a1, 0.09f);
                int mid = GlassTone.mix(0xFF202839, a1, 0.22f);
                int high = GlassTone.mix(0xFF698199, a3, 0.24f);
                return new Spec(low, mid, high, 0.91f, 0.20f, 0.94f, false, true,
                        new int[]{a1, a3, 0xFF2F7BFF});
            } else {
                int low = GlassTone.mix(0xFF8F9DAF, a3, 0.14f);
                int mid = GlassTone.mix(0xFFCCD6E0, a1, 0.13f);
                int high = GlassTone.mix(0xFFFBFCFF, a1, 0.05f);
                return new Spec(low, mid, high, 0.91f, 0.20f, 0.94f, false, false,
                        new int[]{a1, a3, 0xFF2F7BFF});
            }
        }
        if (SKY.equals(id)) return SKY_SPEC;
        if (AMBER.equals(id)) {
            return AMBER_SPEC;
        }
        if (AURORA.equals(id)) {
            return AURORA_SPEC;
        }
        if (CHAMPAGNE.equals(id)) {
            return CHAMPAGNE_SPEC;
        }
        return darkTheme ? LIVE_DARK : LIVE_LIGHT;
    }

    /**
     * Renders the 3-scale Optical Silk Field into an opaque ARGB pixel array of size {@code w * h}.
     *
     * @param pitchPx horizontal key spacing in this pixel grid (typically {@code w / 10f})
     * @param zoom    1.0..3.0 framing zoom
     * @param panX    0.0..1.0 horizontal pan
     * @param panY    0.0..1.0 vertical pan
     * @param dim     0.0..0.8 darkening overlay
     */
    public static int[] renderPixels(int w, int h, float pitchPx, Spec spec,
                                     float zoom, float panX, float panY, float dim) {
        if (spec == SKY_SPEC) return AmberSky.render(w, h, zoom, panX, panY, dim);
        int[] out = new int[w * h];
        float invW = 1f / Math.max(1, w);
        float invH = 1f / Math.max(1, h);
        float invPitch = 1f / Math.max(1f, pitchPx);
        float nx = (float) Math.cos(spec.angle);
        float ny = (float) Math.sin(spec.angle);
        float phase = spec.phase;
        float strength = spec.strength;
        boolean amber = spec.amber;

        float lr = ((spec.low >> 16) & 255) / 255f;
        float lg = ((spec.low >> 8) & 255) / 255f;
        float lb = (spec.low & 255) / 255f;
        float mr = ((spec.mid >> 16) & 255) / 255f;
        float mg = ((spec.mid >> 8) & 255) / 255f;
        float mb = (spec.mid & 255) / 255f;
        float hr = ((spec.high >> 16) & 255) / 255f;
        float hg = ((spec.high >> 8) & 255) / 255f;
        float hb = (spec.high & 255) / 255f;

        float zScale = 1f / Math.max(1f, zoom);
        float offX = (1f - zScale) * panX * w;
        float offY = (1f - zScale) * panY * h;
        float dimKeep = 1f - Math.max(0f, Math.min(0.85f, dim));

        // Precompute amber window & bokeh centers in pitch-normalized coordinates
        float winCx = 0.39f * w;
        float winCy = 0.22f * h;
        float b1x = 0.17f * w * invPitch, b1y = 0.72f * h * invPitch;
        float b2x = 0.77f * w * invPitch, b2y = 0.28f * h * invPitch;
        float b3x = 0.64f * w * invPitch, b3y = 0.80f * h * invPitch;

        for (int py = 0; py < h; py++) {
            float y = py * zScale + offY;
            float uy = y * invH;
            float sy = y * invPitch;
            float jy = uy - 0.18f;
            float jy2 = jy * jy;
            int rowOff = py * w;
            for (int px = 0; px < w; px++) {
                float x = px * zScale + offX;
                float ux = x * invW;
                float sx = x * invPitch;

                float a = sx * nx + sy * ny;
                float b = -sx * ny + sy * nx;

                float wave = a
                        + 0.34f * (float) Math.sin(0.91f * b + phase)
                        + 0.12f * (float) Math.sin(1.71f * b - 0.51f * a);

                float broad = 0.5f + 0.5f * (float) Math.cos(1.39f * wave + phase);
                float baseArg = 3.47f * wave + 0.58f * (float) Math.sin(0.93f * a) + phase;
                float fine = crest(baseArg + 1.20f);
                float notch = crest(baseArg + 2.22f);

                float jx = ux - 0.35f;
                float pool = (float) Math.exp(-(jx * jx + jy2) * 6.4f);
                float line = crest(6.91f * wave - 0.44f * b + phase);

                float v = 0.29f + 0.26f * broad + 0.16f * pool
                        + strength * (0.38f * fine - 0.31f * notch + 0.145f * line);
                if (v < 0f) v = 0f;
                else if (v > 1f) v = 1f;

                float r, g, bl;
                if (v <= 0.5f) {
                    float t = v * 2f;
                    r = lr + (mr - lr) * t;
                    g = lg + (mg - lg) * t;
                    bl = lb + (mb - lb) * t;
                } else {
                    float t = (v - 0.5f) * 2f;
                    r = mr + (hr - mr) * t;
                    g = mg + (hg - mg) * t;
                    bl = mb + (hb - mb) * t;
                }

                if (amber) {
                    float tx = (x - winCx) * invPitch;
                    float ty = (y - winCy) * invPitch * 0.80f;
                    float dist = (float) Math.sqrt(tx * tx + ty * ty);
                    float win = 1f - smoothstep(1.28f, 1.87f, dist);
                    if (win > 0.001f) {
                        float wr = 0.13f + (0.35f - 0.13f) * v;
                        float wg = 0.21f + (0.50f - 0.21f) * v;
                        float wb = 0.31f + (0.64f - 0.31f) * v;
                        r += (wr - r) * win;
                        g += (wg - g) * win;
                        bl += (wb - bl) * win;
                    }
                    float bokeh = disk(sx, sy, b1x, b1y, 0.37f)
                            + disk(sx, sy, b2x, b2y, 0.53f)
                            + disk(sx, sy, b3x, b3y, 0.24f);
                    if (bokeh > 0.001f) {
                        float k = 0.28f * Math.min(1f, bokeh);
                        r += (1.00f - r) * k;
                        g += (0.72f - g) * k;
                        bl += (0.31f - bl) * k;
                    }
                }

                r *= dimKeep;
                g *= dimKeep;
                bl *= dimKeep;

                int ri = Math.max(0, Math.min(255, Math.round(r * 255f)));
                int gi = Math.max(0, Math.min(255, Math.round(g * 255f)));
                int bi = Math.max(0, Math.min(255, Math.round(bl * 255f)));
                out[rowOff + px] = 0xFF000000 | (ri << 16) | (gi << 8) | bi;
            }
        }
        return out;
    }

    private static float crest(float x) {
        float f = 0.5f + 0.5f * (float) Math.cos(x);
        f *= f;
        f *= f;
        return f * f;
    }

    private static float disk(float sx, float sy, float cx, float cy, float radius) {
        float dx = sx - cx;
        float dy = sy - cy;
        float d = (float) Math.sqrt(dx * dx + dy * dy) / radius;
        return 1f - smoothstep(0.45f, 1.55f, d);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = (x - edge0) / (edge1 - edge0);
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        return t * t * (3f - 2f * t);
    }
}
