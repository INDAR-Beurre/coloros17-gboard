package dev.coloros17.gboard.extension.glass;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

import dev.coloros17.gboard.extension.geometry.RoundedCornerGeometry;

import java.lang.ref.WeakReference;

/**
 * Draws the shared Liquid Glass backdrop behind the keyboard root and joined bottom navigation strip:
 * <ul>
 *   <li>Opaque Picture / Optical Silk mode: refracting picture + dual-end AGSL top/bottom mist</li>
 *   <li>Live Silk mode ({@code liveSheet = true}): translucent Optical Silk sheet layered directly over
 *       Android's {@code BackgroundBlurDrawable} with shared screen-aligned coordinates</li>
 * </ul>
 */
public final class GlassGroundDrawable extends Drawable {
    /** Everything on the page lies on the misted ground itself (emoji, clipboard, toolbox pages). */
    public static final float WHOLE = Float.MAX_VALUE;

    private final WeakReference<View> host;
    private final float density;
    private final boolean liveSheet;
    private final RectF area = new RectF();
    private final Path clipPath = new Path();
    private float topRadius;
    private float bottomRadius;
    private float calmTo;
    private int fallback;
    private int version = -1;

    public GlassGroundDrawable(View host, float density) {
        this(host, density, false);
    }

    public GlassGroundDrawable(View host, float density, boolean liveSheet) {
        this.host = new WeakReference<>(host);
        this.density = density;
        this.liveSheet = liveSheet;
    }

    public void setCornerRadii(float topR, float bottomR) {
        if (Math.abs(topRadius - topR) < 0.25f && Math.abs(bottomRadius - bottomR) < 0.25f) return;
        topRadius = topR;
        bottomRadius = bottomR;
        rebuildClip();
        invalidateSelf();
    }

    public void update(float calmTo, int fallback, int version) {
        if (Math.abs(this.calmTo - calmTo) < 0.5f
                && this.fallback == fallback
                && this.version == version) {
            return;
        }
        this.calmTo = calmTo;
        this.fallback = fallback;
        this.version = version;
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        area.set(bounds);
        rebuildClip();
    }

    private void rebuildClip() {
        clipPath.reset();
        if (!area.isEmpty() && (topRadius > 0.5f || bottomRadius > 0.5f)) {
            clipPath.addRoundRect(
                    area,
                    RoundedCornerGeometry.radii(
                            Math.round(area.width()), Math.round(area.height()),
                            topRadius, bottomRadius),
                    Path.Direction.CW);
        }
    }

    @Override
    public void draw(Canvas canvas) {
        View view = host.get();
        if (view == null) return;
        area.set(getBounds());
        if (area.isEmpty()) return;
        boolean clip = topRadius > 0.5f || bottomRadius > 0.5f;
        int saved = 0;
        if (clip) {
            if (clipPath.isEmpty()) rebuildClip();
            saved = canvas.save();
            canvas.clipPath(clipPath);
        }
        try {
            if (liveSheet) {
                LiquidGlass.drawLiveSheet(canvas, view, area, fallback);
            } else {
                LiquidGlass.ground(canvas, view, area, calmTo, density, fallback);
            }
        } finally {
            if (clip) canvas.restoreToCount(saved);
        }
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return liveSheet ? PixelFormat.TRANSLUCENT : PixelFormat.OPAQUE;
    }
}
