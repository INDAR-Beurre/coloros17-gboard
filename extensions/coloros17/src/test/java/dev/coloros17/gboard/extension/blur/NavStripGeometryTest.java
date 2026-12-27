package dev.coloros17.gboard.extension.blur;

import org.junit.Test;

import static org.junit.Assert.*;

public class NavStripGeometryTest {
    @Test
    public void navBarOnlyReturnsNoPaddingStrip() {
        assertNull(NavStripGeometry.computePaddingStrip(1700, 1700, 1700, true, 1700, true));
    }

    @Test
    public void paddingOnlyCoversFullPaddingInterval() {
        NavStripGeometry.Interval r = NavStripGeometry.computePaddingStrip(1700, 1700, 1800, false, 0, true);
        assertNotNull(r);
        assertEquals(1700, r.start);
        assertEquals(1800, r.end);
        assertEquals(100, r.height());
    }

    @Test
    public void partialOverlapWithDecorBarTrimsPaddingAboveBarTop() {
        NavStripGeometry.Interval r = NavStripGeometry.computePaddingStrip(1700, 1700, 1800, true, 1750, true);
        assertNotNull(r);
        assertEquals(1700, r.start);
        assertEquals(1750, r.end);
        assertEquals(50, r.height());
    }

    @Test
    public void fullOverlapWithDecorBarEliminatesDuplicatePaddingStrip() {
        assertNull(NavStripGeometry.computePaddingStrip(1700, 1700, 1800, true, 1700, true));
    }

    @Test
    public void rootExtendingIntoPaddingStartsStripAtRootBottom() {
        NavStripGeometry.Interval r = NavStripGeometry.computePaddingStrip(1750, 1700, 1800, false, 0, true);
        assertNotNull(r);
        assertEquals(1750, r.start);
        assertEquals(1800, r.end);
    }

    @Test
    public void rootCoveringAllPaddingReturnsNull() {
        assertNull(NavStripGeometry.computePaddingStrip(1800, 1700, 1800, false, 0, true));
    }

    @Test
    public void floatingKeyboardNeverJoinsNavigationStrip() {
        assertNull(NavStripGeometry.computePaddingStrip(1700, 1700, 1800, false, 0, false));
        assertEquals(0, NavStripGeometry.computeUnderExtension(1700, true, 1800, true, 1800, false));
    }
}
