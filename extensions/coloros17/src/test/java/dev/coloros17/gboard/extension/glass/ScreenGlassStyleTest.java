package dev.coloros17.gboard.extension.glass;

import org.junit.Test;

import static org.junit.Assert.*;

public class ScreenGlassStyleTest {
    @Test
    public void defaultBlurIs32PhysicalPixels() {
        assertEquals(32, ScreenGlassStyle.DEFAULT_BLUR_PX);
        assertEquals(32, ScreenGlassStyle.Spec.defaults().blurPx);
    }

    @Test
    public void darkPanelHasTwentyPercentAndLightHasEighteenPercent() {
        int dark = ScreenGlassStyle.resolvePanelColor(true, ScreenGlassStyle.DEFAULT_PANEL_AUTO, 32, true, false);
        int light = ScreenGlassStyle.resolvePanelColor(false, ScreenGlassStyle.DEFAULT_PANEL_AUTO, 32, true, false);
        assertEquals(0x330E111A, dark);
        assertEquals(0x2EF4F7FC, light);
    }

    @Test
    public void defaultTransmissionIsHighForTrueScreenThroughLook() {
        float dark = ScreenGlassStyle.underlyingTransmission(
                ScreenGlassStyle.DEFAULT_PANEL_DARK_PCT, ScreenGlassStyle.DEFAULT_KEY_OPACITY_PCT);
        float light = ScreenGlassStyle.underlyingTransmission(
                ScreenGlassStyle.DEFAULT_PANEL_LIGHT_PCT, ScreenGlassStyle.DEFAULT_KEY_OPACITY_PCT);
        assertEquals(0.704f, dark, 0.0001f);
        assertEquals(0.7216f, light, 0.0001f);
    }

    @Test
    public void roleHierarchyMatchesOpticalSpec() {
        ScreenGlassStyle.RoleMaterial letter = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_LETTER, false, true, 12, 58, 0);
        ScreenGlassStyle.RoleMaterial space = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_SPACE, false, true, 12, 58, 0);
        ScreenGlassStyle.RoleMaterial modifier = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_MODIFIER, false, true, 12, 58, 0);
        ScreenGlassStyle.RoleMaterial action = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_ACTION, false, true, 12, 58, 0x3E8BFF);
        ScreenGlassStyle.RoleMaterial popup = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_POPUP, false, true, 12, 58, 0);

        assertEquals(0.12f, letter.faceOpacity, 0.001f);
        assertTrue("Spacebar should sit between letter and modifier",
                space.faceOpacity > letter.faceOpacity && space.faceOpacity < modifier.faceOpacity);
        assertEquals(0.20f, modifier.faceOpacity, 0.001f);
        assertEquals(0.58f, action.faceOpacity, 0.001f);
        assertEquals(0x3E8BFF, action.filmRgb);
        assertEquals(1.00f, popup.faceOpacity, 0.001f);
        assertEquals(0.00f, popup.shadowMultiplier, 0.001f);
    }

    @Test
    public void manualZeroBlurPreservesUserTintWhileUnavailableRequestedBlurUsesDenseFallback() {
        int manualZero = ScreenGlassStyle.resolvePanelColor(true, 20, 0, false, false);
        assertEquals(0x330E111A, manualZero);

        int unavailableDark = ScreenGlassStyle.resolvePanelColor(true, 20, 32, false, false);
        int unavailableLight = ScreenGlassStyle.resolvePanelColor(false, 18, 32, false, false);
        assertEquals(ScreenGlassStyle.FALLBACK_DARK, unavailableDark);
        assertEquals(ScreenGlassStyle.FALLBACK_LIGHT, unavailableLight);

        int solidDark = ScreenGlassStyle.resolvePanelColor(true, 20, 32, true, true);
        int solidLight = ScreenGlassStyle.resolvePanelColor(false, 18, 32, true, true);
        assertEquals(ScreenGlassStyle.SOLID_DARK, solidDark);
        assertEquals(ScreenGlassStyle.SOLID_LIGHT, solidLight);
    }

    @Test
    public void roleOpacityIsClampedAtSliderExtremes() {
        ScreenGlassStyle.RoleMaterial minMod = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_MODIFIER, false, false, -50, 10, 0);
        ScreenGlassStyle.RoleMaterial maxMod = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_MODIFIER, false, false, 999, 999, 0);
        ScreenGlassStyle.RoleMaterial maxAct = ScreenGlassStyle.resolveRoleMaterial(
                ScreenGlassStyle.ROLE_ACTION, false, false, 999, 999, 0x246BFD);
        assertEquals(0.08f, minMod.faceOpacity, 0.001f);
        assertEquals(0.53f, maxMod.faceOpacity, 0.001f);
        assertEquals(0.80f, maxAct.faceOpacity, 0.001f);
    }

    @Test
    public void enhancedReadabilityProtectionHitsWcagContrastAgainstExtremes() {
        float whiteProt = ScreenGlassStyle.computeReadabilityProtection(0xFFFFFFFF, true);
        assertTrue(whiteProt > 0.35f && whiteProt <= 1.0f);
        double whiteRatio = GlassTone.contrast(0xFFFFFFFF, GlassTone.mix(0xFFFFFFFF, 0xFF090B12, whiteProt));
        assertTrue("Expected >= 4.5 contrast, got " + whiteRatio, whiteRatio >= 4.5);

        float blackProt = ScreenGlassStyle.computeReadabilityProtection(0xFF10131A, false);
        assertTrue(blackProt > 0.35f && blackProt <= 1.0f);
        double blackRatio = GlassTone.contrast(0xFF10131A, GlassTone.mix(0xFF000000, 0xFFFFFFFF, blackProt));
        assertTrue("Expected >= 4.5 contrast, got " + blackRatio, blackRatio >= 4.5);
    }

    @Test
    public void headerAndDensePanelScrimsRespectRamblerAndDenseModes() {
        ScreenGlassStyle.Spec def = ScreenGlassStyle.Spec.defaults();
        assertEquals(0.18f, ScreenGlassStyle.resolveScrimOpacity(true, def, false, false), 0.001f);
        assertEquals(0.22f, ScreenGlassStyle.resolveScrimOpacity(false, def, false, false), 0.001f);
        assertEquals(0.24f, ScreenGlassStyle.resolveScrimOpacity(true, def, false, true), 0.001f);
        assertEquals(0.26f, ScreenGlassStyle.resolveScrimOpacity(false, def, false, true), 0.001f);
        assertEquals(0.44f, ScreenGlassStyle.resolveScrimOpacity(true, def, true, false), 0.001f);
    }

    @Test
    public void carouselPlacesScreenGlassFirstAndPreservesLiveSilkAndPresets() {
        assertEquals(GlassPictures.SCREEN, GlassPictures.PRESETS[0]);
        assertEquals("Screen Glass", GlassPictures.PRESET_NAMES[0]);
        assertEquals(GlassPictures.SKY, GlassPictures.PRESETS[1]);
        assertEquals("Amber Sky", GlassPictures.PRESET_NAMES[1]);
        assertEquals(GlassPictures.LIVE, GlassPictures.PRESETS[2]);
        assertEquals(GlassPictures.PRESETS.length, GlassPictures.PRESET_NAMES.length);
        assertFalse(GlassPictures.usesWindowBlur(GlassPictures.SKY));
        assertTrue(GlassPictures.isScreen(GlassPictures.SCREEN));
        assertFalse(GlassPictures.isLive(GlassPictures.SCREEN));
        assertTrue(GlassPictures.usesWindowBlur(GlassPictures.SCREEN));
        assertTrue(GlassPictures.usesWindowBlur(GlassPictures.LIVE));
        assertFalse(GlassPictures.usesWindowBlur(GlassPictures.OBSIDIAN));
    }

    @Test
    public void bendSliderCoversFlatThroughDoubleAndClampsStoredValues() {
        assertEquals(0f, ScreenGlassStyle.bend(-1), 0f);
        assertEquals(1f, ScreenGlassStyle.bend(ScreenGlassStyle.DEFAULT_BEND_PCT), 0f);
        assertEquals(1.25f, ScreenGlassStyle.bend(125), 0f);
        assertEquals(2f, ScreenGlassStyle.bend(300), 0f);
    }
}
