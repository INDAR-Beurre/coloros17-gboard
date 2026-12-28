package dev.coloros17.gboard.extension.geometry;

/**
 * Single source of truth for rounded panel and key geometry.
 *
 * <p>Android blur drawables, View outlines, Canvas paths, and the contour shader all consume the
 * same clamped radii. Keeping this calculation independent of Android also makes the edge cases
 * (small split-screen windows, large configured radii, and docked/floating transitions) testable.
 */
public final class RoundedCornerGeometry {
    /** Quadratic corner norm used by the contour shader. It is a standard circular round rect. */
    public static final float CONTOUR_CORNER_WEIGHT = 2.0f;

    private RoundedCornerGeometry() {
    }

    public static float clampRadius(int width, int height, float radius) {
        if (width <= 0 || height <= 0 || !Float.isFinite(radius) || radius <= 0f) return 0f;
        return Math.min(radius, Math.min(width, height) * 0.5f);
    }

    public static float[] radii(int width, int height, float topRadius, float bottomRadius) {
        float top = clampRadius(width, height, topRadius);
        float bottom = clampRadius(width, height, bottomRadius);
        return new float[]{
                top, top,
                top, top,
                bottom, bottom,
                bottom, bottom
        };
    }

    public static float bottomRadius(boolean docked, float topRadius) {
        return docked ? 0f : Math.max(0f, topRadius);
    }
}
