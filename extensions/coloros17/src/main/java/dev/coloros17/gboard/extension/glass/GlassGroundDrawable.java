package dev.coloros17.gboard.extension.glass;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.ref.WeakReference;

/** The picture behind Liquid Glass keys, with AGSL top/bottom mist fading for toolbar, nav bar, and sub-pages. */
public final class GlassGroundDrawable extends Drawable {
    /** Everything on the page lies on the misted ground itself (emoji, clipboard, toolbox pages). */
    public static final float WHOLE = Float.MAX_VALUE;

    private final WeakReference<View> host;
    private final float density;
    private final RectF area = new RectF();
    private float calmTo;
    private float footFrom;
    private int fallback;
    private int version = -1;

    public GlassGroundDrawable(View host, float density) {
        this.host = new WeakReference<>(host);
        this.density = density;
    }

    public void update(float calmTo, float footFrom, int fallback, int version) {
        if (Math.abs(this.calmTo - calmTo) < 0.5f
                && Math.abs(this.footFrom - footFrom) < 0.5f
                && this.fallback == fallback
                && this.version == version) {
            return;
        }
        this.calmTo = calmTo;
        this.footFrom = footFrom;
        this.fallback = fallback;
        this.version = version;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        View view = host.get();
        if (view == null) return;
        area.set(getBounds());
        LiquidGlass.ground(canvas, view, area, calmTo, footFrom, density, fallback);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
