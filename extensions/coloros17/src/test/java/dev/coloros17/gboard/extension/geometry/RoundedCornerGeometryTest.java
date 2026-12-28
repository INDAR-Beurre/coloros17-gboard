package dev.coloros17.gboard.extension.geometry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RoundedCornerGeometryTest {
    @Test
    public void windowAndRadiusCombinationsStayInsideBounds() {
        int[] widths = {240, 360, 480, 720, 900, 1440};
        int[] heights = {120, 180, 320, 560, 900, 1520};
        float[] topRadii = {0f, 14f, 28f, 56f, 126f};
        int cases = 0;
        for (int w : widths) {
            for (int h : heights) {
                for (int i = 0; i < 5; i++) {
                    float top = topRadii[i];
                    float bottom = (cases & 1) == 0 ? top : 0f;
                    float[] radii = RoundedCornerGeometry.radii(w, h, top, bottom);
                    float limit = Math.min(w, h) * 0.5f;
                    float expectedTop = Math.min(top, limit);
                    float expectedBottom = Math.min(bottom, limit);

                    assertEquals(8, radii.length);
                    assertEquals(expectedTop, radii[0], 0f);
                    assertEquals(expectedTop, radii[1], 0f);
                    assertEquals(expectedTop, radii[2], 0f);
                    assertEquals(expectedTop, radii[3], 0f);
                    assertEquals(expectedBottom, radii[4], 0f);
                    assertEquals(expectedBottom, radii[5], 0f);
                    assertEquals(expectedBottom, radii[6], 0f);
                    assertEquals(expectedBottom, radii[7], 0f);
                    for (float radius : radii) {
                        assertTrue(radius >= 0f && radius <= limit);
                    }
                    cases++;
                }
            }
        }
        assertEquals(180, cases);
    }

    @Test
    public void invalidOrOversizedRadiiCannotReachAndroidOutlines() {
        assertEquals(0f, RoundedCornerGeometry.clampRadius(0, 500, 40f), 0f);
        assertEquals(0f, RoundedCornerGeometry.clampRadius(500, 0, 40f), 0f);
        assertEquals(0f, RoundedCornerGeometry.clampRadius(500, 500, -20f), 0f);
        assertEquals(0f, RoundedCornerGeometry.clampRadius(500, 500, Float.NaN), 0f);
        assertEquals(0f, RoundedCornerGeometry.clampRadius(500, 500, Float.POSITIVE_INFINITY), 0f);
        assertEquals(40f, RoundedCornerGeometry.clampRadius(100, 200, 40f), 0f);
        assertEquals(50f, RoundedCornerGeometry.clampRadius(100, 200, 400f), 0f);
    }

    @Test
    public void dockedPanelsNeverRoundTheirBottomCorners() {
        assertEquals(0f, RoundedCornerGeometry.bottomRadius(true, 96f), 0f);
        assertEquals(96f, RoundedCornerGeometry.bottomRadius(false, 96f), 0f);
    }

    @Test
    public void contourAndCanvasUseCircularRoundedRectangle() {
        assertEquals(2f, RoundedCornerGeometry.CONTOUR_CORNER_WEIGHT, 0f);
    }
}
