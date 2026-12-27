package dev.coloros17.gboard.extension.glass;

import org.junit.Test;

import static org.junit.Assert.*;

public class GlassFieldPresetsTest {
    @Test
    public void recognizesAllOpticalFields() {
        String[] fields = {
                GlassFieldPresets.LIVE,
                GlassFieldPresets.OBSIDIAN,
                GlassFieldPresets.SILVER,
                GlassFieldPresets.MONET,
                GlassFieldPresets.SKY,
                GlassFieldPresets.AMBER,
                GlassFieldPresets.AURORA,
                GlassFieldPresets.CHAMPAGNE
        };
        for (String id : fields) {
            assertTrue("Expected field preset: " + id, GlassFieldPresets.isField(id));
        }
        assertFalse(GlassFieldPresets.isField("citrus"));
        assertFalse(GlassFieldPresets.isField("own_abc"));
        assertFalse(GlassFieldPresets.isField("screen"));
        assertTrue(GlassFieldPresets.isThemeAware(GlassFieldPresets.LIVE));
        assertTrue(GlassFieldPresets.isThemeAware(GlassFieldPresets.MONET));
        assertFalse(GlassFieldPresets.isThemeAware(GlassFieldPresets.OBSIDIAN));
    }

    @Test
    public void obsidianAndSilverProduceSpatialLuminanceVariationForRefraction() {
        for (String id : new String[]{GlassFieldPresets.OBSIDIAN, GlassFieldPresets.SILVER,
                GlassFieldPresets.AURORA, GlassFieldPresets.CHAMPAGNE}) {
            GlassFieldPresets.Spec spec = GlassFieldPresets.resolve(id, true, 0xFF3366FF, 0xFF9944EE);
            int[] px = GlassFieldPresets.renderPixels(160, 100, 16f, spec, 1f, 0.5f, 0.5f, 0f);
            assertEquals(160 * 100, px.length);
            double minL = 1.0, maxL = 0.0;
            for (int c : px) {
                assertEquals(0xFF000000, c & 0xFF000000);
                double l = GlassTone.luminance(c);
                minL = Math.min(minL, l);
                maxL = Math.max(maxL, l);
            }
            assertTrue("Preset " + id + " needs luminance spread for visible refraction, got "
                    + (maxL - minL), (maxL - minL) > 0.12);
        }
    }

    @Test
    public void amberLightMatchesReferenceMoodWithCoolWindowWarmGlowAndOrangeAccent() {
        GlassFieldPresets.Spec spec = GlassFieldPresets.resolve(GlassFieldPresets.AMBER, true, 0, 0);
        assertTrue(spec.amber);
        assertTrue(spec.lightInk);
        int enter = spec.accents[0];
        int r = (enter >> 16) & 255;
        int b = enter & 255;
        assertTrue("Amber Light accent should be warm burnt orange, got " + Integer.toHexString(enter), r > b + 120);

        int[] px = GlassFieldPresets.renderPixels(200, 120, 20f, spec, 1f, 0.5f, 0.5f, 0f);
        // Upper-middle twilight window (~39%, 22%) should be noticeably cooler (higher blue share) than lower-right amber
        int winPx = px[Math.round(0.22f * 120) * 200 + Math.round(0.39f * 200)];
        int warmPx = px[Math.round(0.75f * 120) * 200 + Math.round(0.85f * 200)];
        int winBlueDelta = (winPx & 255) - ((winPx >> 16) & 255);
        int warmBlueDelta = (warmPx & 255) - ((warmPx >> 16) & 255);
        assertTrue("Expected cool upper twilight window vs warm lower amber", winBlueDelta > warmBlueDelta + 20);
    }

    @Test
    public void monetSilkAdaptsToSystemAccentsAndThemeMode() {
        GlassFieldPresets.Spec darkBlue = GlassFieldPresets.resolve(GlassFieldPresets.MONET, true, 0xFF0066FF, 0xFF00CCAA);
        GlassFieldPresets.Spec darkPink = GlassFieldPresets.resolve(GlassFieldPresets.MONET, true, 0xFFFF2288, 0xFFFF8800);
        GlassFieldPresets.Spec lightBlue = GlassFieldPresets.resolve(GlassFieldPresets.MONET, false, 0xFF0066FF, 0xFF00CCAA);

        assertTrue(darkBlue.lightInk);
        assertFalse(lightBlue.lightInk);
        assertNotEquals(darkBlue.mid, darkPink.mid);
        assertTrue(GlassTone.luminance(lightBlue.mid) > GlassTone.luminance(darkBlue.mid) + 0.35);
    }

    @Test
    public void amberSkyKeepsCoolOpeningWarmCanopyAndRepeatableFraming() {
        GlassFieldPresets.Spec spec = GlassFieldPresets.resolve(GlassFieldPresets.SKY, true, 0, 0);
        int[] scene = GlassFieldPresets.renderPixels(200, 140, 20f, spec, 1f, 0f, 0f, 0f);
        assertArrayEquals(scene, AmberSky.render(200, 140, 1f, 1f, 1f, 0f));
        int sky = scene[28 * 200 + 75];
        assertTrue((sky & 255) > ((sky >> 16) & 255) + 30);
        int warm = 0;
        for (int y = 65; y < 105; y++) {
            for (int x = 0; x < 200; x++) {
                int c = scene[y * 200 + x];
                if (((c >> 16) & 255) > (c & 255) + 45) warm++;
                assertEquals(255, c >>> 24);
            }
        }
        assertTrue(warm > 5400);
        int[] zoom = AmberSky.render(200, 140, 2f, 0.5f, 0.5f, 0f);
        assertEquals(scene[35 * 200 + 50], zoom[0]);
        assertTrue(GlassTone.luminance(AmberSky.render(200, 140, 1f, 0f, 0f, 0.5f)[28 * 200 + 75])
                < GlassTone.luminance(sky));
    }
}
