package dev.coloros17.gboard.extension.glass;

import org.junit.Test;
import static org.junit.Assert.*;

public class GlassVoicePaletteTest {
    @Test public void cropsDoNotBorrowEnterBlueOrInheritPreviousColors() {
        int[] amber = {0xFFB26713, 0xFFA85112, 0xFF994A0E, 0xFF4666A0};
        GlassVoicePalette warm = GlassVoicePalette.sample(amber, true);
        assertTrue((warm.body() >> 16 & 255) > (warm.body() & 255) + 100);
        GlassVoicePalette cool = GlassVoicePalette.sample(new int[]{0xFF1122CC}, true);
        assertTrue((cool.body() & 255) > (cool.body() >> 16 & 255) + 100);
        assertEquals(warm, GlassVoicePalette.sample(amber, true));
    }

    @Test public void redsAcrossTheHueBoundaryStayTogether() {
        GlassVoicePalette v = GlassVoicePalette.sample(new int[]{
                0xFFFF3000, 0xFFFF0030, 0xFF0088FF, 0xFF0088FF, 0xFFFF0000}, true);
        assertTrue((v.body() >> 16 & 255) > (v.body() & 255) + 100);
        assertTrue(Math.abs((v.body() >> 8 & 255) - (v.body() & 255)) <= 1);
    }

    @Test public void neutralPicturesRemainNeutralAndDarkImagesStayVisible() {
        for (int c : new int[]{0xFF000000, 0xFF878787, 0xFFFFFFFF}) {
            GlassVoicePalette v = GlassVoicePalette.sample(new int[]{c}, false);
            assertEquals(v.body() & 255, v.body() >> 16 & 255);
            assertTrue(GlassTone.luminance(v.glow()) > GlassTone.luminance(v.body()));
            assertTrue(GlassTone.contrast(v.confirm(), 0xFFFFFFFF) >= 4.5);
        }
    }

    @Test public void everyFieldAndBothLiveAppearancesHaveAReadableVoiceControl() {
        int count = 0;
        for (String id : GlassPictures.PRESETS) {
            if (!GlassPictures.isField(id)) continue;
            ++count;
            for (boolean night : new boolean[]{true, false}) {
                GlassFieldPresets.Spec spec = GlassFieldPresets.resolve(id, night, 0xFFCC7733, 0xFF169177);
                int[] pixels = GlassFieldPresets.renderPixels(128, 88, 12.8f, spec, 1f, 0.5f, 0.5f, 0f);
                GlassVoicePalette v = GlassVoicePalette.sample(pixels, spec.lightInk);
                assertTrue(id, GlassTone.contrast(v.confirm(), 0xFFFFFFFF) >= 4.5);
                assertTrue(id, GlassTone.luminance(v.glow()) > GlassTone.luminance(v.body()));
                if (id.equals(GlassPictures.SKY) || id.equals(GlassPictures.AMBER)) {
                    assertTrue(id, (v.body() >> 16 & 255) > (v.body() & 255) + 80);
                }
            }
        }
        assertEquals(8, count);
    }

    @Test public void liveScreenUsesTranslucentStopsWithoutSamplingTheApp() {
        for (boolean dark : new boolean[]{true, false}) {
            GlassVoicePalette v = GlassVoicePalette.screen(dark);
            assertEquals(v, GlassVoicePalette.sample(null, dark));
            assertTrue((v.glow() >>> 24) < 255);
            assertTrue((v.body() >>> 24) < 255);
            assertTrue((v.body() >>> 24) > 0);
        }
    }
}
