package dev.coloros17.gboard.extension.theme;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ColorOs17UiStyleTest {
    @Test
    public void migratesLegacyEnabledFlagWhenStyleUnset() {
        assertEquals(ColorOs17Prefs.UI_COLOROS, ColorOs17Prefs.resolveUiStyle(-1, true));
        assertEquals(ColorOs17Prefs.UI_GBOARD, ColorOs17Prefs.resolveUiStyle(-1, false));
    }

    @Test
    public void respectsAllThreeExplicitUiStyles() {
        assertEquals(ColorOs17Prefs.UI_GBOARD, ColorOs17Prefs.resolveUiStyle(ColorOs17Prefs.UI_GBOARD, true));
        assertEquals(ColorOs17Prefs.UI_COLOROS, ColorOs17Prefs.resolveUiStyle(ColorOs17Prefs.UI_COLOROS, false));
        assertEquals(ColorOs17Prefs.UI_GLASS, ColorOs17Prefs.resolveUiStyle(ColorOs17Prefs.UI_GLASS, false));
    }
}
