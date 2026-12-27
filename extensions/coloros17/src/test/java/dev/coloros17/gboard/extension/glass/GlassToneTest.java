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

    @Test
    public void milkForStaysMinimalOverCleanBackgroundAndRaisesOverLowContrast() {
        int[] dark = new int[48 * 40];
        Arrays.fill(dark, 0xFF10121A);
        // White ink on dark background already passes WCAG: milk stays at least (0.06f)
        assertEquals(0.06f, GlassTone.milkFor(dark, 48, 40, 4, 4, 20, 20, 0xFFFFFFFF, 0.06f), 0.001f);

        int[] bright = new int[48 * 40];
        Arrays.fill(bright, 0xFFFFFFFF);
        // White ink on white background must raise milk significantly so contrast >= READABLE
        float needed = GlassTone.milkFor(bright, 48, 40, 4, 4, 20, 20, 0xFFFFFFFF, 0.06f);
        assertTrue("Expected high milk over bright backdrop, got " + needed, needed >= 0.5f);
        assertTrue(GlassTone.contrast(0xFFFFFFFF, GlassTone.mix(0xFFFFFFFF, GlassTone.milkColor(true), needed))
                >= GlassTone.READABLE);
    }

    @Test
    public void milkForLongChecksWorstSegmentAcrossWideKeys() {
        int[] split = new int[60 * 20];
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 60; x++) {
                split[y * 60 + x] = x < 40 ? 0xFF10121A : 0xFFFFFFFF;
            }
        }
        float wideMilk = GlassTone.milkForLong(split, 60, 20, 0, 0, 60, 20, 0xFFFFFFFF, 0.06f);
        assertTrue("Spacebar milk must protect the bright segment, got " + wideMilk, wideMilk >= 0.5f);
    }

    @Test
    public void wantsLightInkForGlassChoosesClearerInk() {
        int[] dark = new int[48 * 40];
        Arrays.fill(dark, 0xFF121824);
        assertTrue(GlassTone.wantsLightInkForGlass(dark, 48, 40));

        int[] light = new int[48 * 40];
        Arrays.fill(light, 0xFFF2F5FA);
        assertFalse(GlassTone.wantsLightInkForGlass(light, 48, 40));
    }

    @Test
    public void proposeAccentsProducesThreeDistinctVividColors() {
        int[] multi = new int[60];
        for (int i = 0; i < 20; i++) multi[i] = 0xFFFF6A00; // orange
        for (int i = 20; i < 40; i++) multi[i] = 0xFF0099FF; // blue
        for (int i = 40; i < 60; i++) multi[i] = 0xFF22CC55; // green
        int[] picks = GlassTone.proposeAccents(multi);
        assertEquals(3, picks.length);
        assertNotEquals(picks[0], picks[1]);
        assertNotEquals(picks[1], picks[2]);
        assertNotEquals(picks[0], picks[2]);
    }

    @Test
    public void mirrorReflectsOutOfBoundsCoordinates() {
        assertEquals(0, GlassTone.mirror(0, 10));
        assertEquals(9, GlassTone.mirror(9, 10));
        assertEquals(0, GlassTone.mirror(-1, 10));
        assertEquals(1, GlassTone.mirror(-2, 10));
        assertEquals(9, GlassTone.mirror(10, 10));
        assertEquals(8, GlassTone.mirror(11, 10));
    }

    @Test
    public void tintMapProducesPerTileReadableVeil() {
        int[] white = new int[32 * 32];
        Arrays.fill(white, 0xFFFFFFFF);
        int[] veil = GlassTone.tintMap(white, 32, 32, 0xFFFFFFFF);
        assertEquals(32 * 32, veil.length);
        int alpha = (veil[16 * 32 + 16] >>> 24) & 255;
        assertTrue("White ink over white ground needs protective mist veil, got alpha=" + alpha, alpha >= 120);
    }
}
