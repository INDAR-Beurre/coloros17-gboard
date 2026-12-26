package dev.coloros17.gboard.extension.glass;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

public class GlassToneTest {
    @Test
    public void wantsLightInkMatchesDarkAndBrightPictures() {
        int[] dark = new int[100];
        Arrays.fill(dark, 0xFF141828);
        assertTrue(GlassTone.wantsLightInk(dark));

        int[] bright = new int[100];
        Arrays.fill(bright, 0xFFF4F6FA);
        assertFalse(GlassTone.wantsLightInk(bright));
    }

    @Test
    public void accentFindsVividDominantHueAndFallsBackOnGray() {
        int[] gray = new int[64];
        Arrays.fill(gray, 0xFF808080);
        assertEquals(0xFF123456, GlassTone.accent(gray, 0xFF123456));

        int[] autumn = new int[64];
        Arrays.fill(autumn, 0xFFE67E22);
        int picked = GlassTone.accent(autumn, 0xFF0000FF);
        int r = (picked >> 16) & 255;
        int b = picked & 255;
        assertTrue("Expected warm orange accent with r > b, got " + Integer.toHexString(picked), r > b + 100);
    }

    @Test
    public void readableSurfaceMeetsWcagContrast() {
        int[] samples = {0xFFFFFFFF, 0xFF000000, 0xFF7F7F7F, 0xFFFFB03A, 0xFF2FE3C2, 0xFF8B6CFF};
        for (int sample : samples) {
            int darkSurface = GlassTone.readable(sample, true);
            assertTrue("Light ink contrast failed for " + Integer.toHexString(sample),
                    GlassTone.contrast(0xFFFFFFFF, darkSurface) >= GlassTone.READABLE);

            int lightSurface = GlassTone.readable(sample, false);
            assertTrue("Dark ink contrast failed for " + Integer.toHexString(sample),
                    GlassTone.contrast(0xFF14130F, lightSurface) >= GlassTone.READABLE);
        }
    }

    @Test
    public void blurSoftensImpulseAndPreservesConstantImage() {
        int[] flat = new int[16 * 16];
        Arrays.fill(flat, 0xFF336699);
        GlassTone.blur(flat, 16, 16, 2);
        assertEquals(0xFF336699, flat[8 * 16 + 8]);

        int[] impulse = new int[16 * 16];
        Arrays.fill(impulse, 0xFF000000);
        impulse[8 * 16 + 8] = 0xFFFFFFFF;
        GlassTone.blur(impulse, 16, 16, 2);
        int center = impulse[8 * 16 + 8] & 255;
        int neighbor = impulse[8 * 16 + 9] & 255;
        assertTrue(center < 255 && center > 0);
        assertTrue(neighbor > 0);
    }
}
