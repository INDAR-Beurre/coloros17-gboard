package dev.coloros17.gboard.extension.runtime;

import org.junit.Test;
import static org.junit.Assert.*;

public class HeaderSpacingTest {
    @Test public void dictationCentersControlsWithoutChangingPanelHeight() {
        for (float density : new float[]{1, 1.5f, 2, 2.625f, 3, 3.5f, 4}) {
            HeaderSpacing normal = new HeaderSpacing(density, 0, 0, 0, false);
            HeaderSpacing voice = new HeaderSpacing(density, 0, 0, 0, true);
            assertEquals(HeaderSpacing.root(0, density) + normal.top + normal.bottom, voice.top + voice.bottom);
            assertTrue(Math.abs(voice.top - voice.bottom) <= 1);
            assertTrue(voice.top >= Math.round(7 * density));
        }
    }

    @Test public void nativePaddingIsPreserved() {
        for (int root : new int[]{0, 5, 24}) {
            for (int top : new int[]{0, 12, 30}) {
                for (int bottom : new int[]{0, 20, 36}) {
                    HeaderSpacing normal = new HeaderSpacing(2, root, top, bottom, false);
                    HeaderSpacing voice = new HeaderSpacing(2, root, top, bottom, true);
                    assertTrue(voice.top >= top && voice.bottom >= bottom);
                    assertEquals(HeaderSpacing.root(root, 2) + normal.top + normal.bottom,
                            root + voice.top + voice.bottom);
                }
            }
        }
    }
}
