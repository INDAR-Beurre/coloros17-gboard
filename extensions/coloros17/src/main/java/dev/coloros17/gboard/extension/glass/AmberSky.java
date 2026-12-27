package dev.coloros17.gboard.extension.glass;

/** A deterministic autumn canopy. The lens and the defocused ground share the same scene. */
final class AmberSky {
    private AmberSky() {}

    static int[] render(int width, int height, float zoom, float panX, float panY, float dim) {
        int[] pixels = new int[width * height];
        float scale = 1f / Math.max(1f, zoom);
        float exposure = 1f - Math.max(0f, Math.min(0.85f, dim));
        for (int y = 0; y < height; ++y) {
            float v = y * scale / height + (1f - scale) * panY;
            for (int x = 0; x < width; ++x) {
                float u = x * scale / width + (1f - scale) * panX;
                float a = noise(u * 6f, v * 5f);
                float b = noise(18f * u + a, 14f * v + 2f * a);
                float c = noise(52f * u + 2f * b, 44f * v - a);
                float fleck = noise(147f * u + 1.6f * c, 126f * v + b);
                float detail = 0.42f * b + 0.33f * c + 0.25f * fleck - 0.5f;
                // A widening, ragged gap between two banks of backlit foliage.
                float edge = Math.abs(u - 0.375f - 0.055f * v) + v * v * 0.84f
                        + 0.18f * detail + 0.085f * (a - 0.5f);
                float sky = smooth(0.175f, 0.208f, 0.385f - edge);
                float sun = 1f - smooth(0.05f, 0.62f, Math.abs(u - 0.29f) + Math.abs(v - 0.51f) * 0.50f);
                float gold = 0.18f + sun * 0.36f + 0.46f * (a - 0.35f) + 1.14f * detail;
                gold += 0.27f * smooth(0.64f, 0.85f, fleck) * c;
                int leaf = gold < 0.5f ? mix(0x21100B, 0x8E4209, 2f * gold)
                        : mix(0x8E4209, 0xFFB531, 2f * gold - 1f);
                int blue = mix(0x304963, 0x94B5D0, 0.18f + v * 1.12f + a * 0.22f);
                int rgb = mix(leaf, blue, sky);
                float shade = smooth(0.72f, 1f, v + detail * 0.14f + (a - 0.5f) * 0.10f);
                rgb = mix(rgb, mix(0x080A0D, 0x354555, b * a), shade);
                pixels[y * width + x] = mix(0, rgb, exposure);
            }
        }
        return pixels;
    }

    private static int mix(int x, int y, float amount) {
        return GlassTone.mix(x | 0xFF000000, y | 0xFF000000, Math.max(0f, Math.min(1f, amount)));
    }

    private static float smooth(float low, float high, float value) {
        float t = Math.max(0f, Math.min(1f, (value - low) / (high - low)));
        return t * t * (3f - 2f * t);
    }

    private static float noise(float x, float y) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        float tx = smooth(0f, 1f, x - i), ty = smooth(0f, 1f, y - j);
        float top = sample(i, j) * (1f - tx) + sample(i + 1, j) * tx;
        float bottom = sample(i, j + 1) * (1f - tx) + sample(i + 1, j + 1) * tx;
        return top + (bottom - top) * ty;
    }

    private static float sample(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h >>> 8) * (1f / 16777216f);
    }
}
