package dev.coloros17.gboard.extension.glass;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.ref.WeakReference;

/** The picture behind the glass keys, or the strip of it behind the system's buttons. */
public final class GlassGroundDrawable extends Drawable {
    /** Everything on the page lies on the ground itself, as emoji and clipboard pages do. */
    public static final float WHOLE = Float.MAX_VALUE;

    private final WeakReference<View> host;
    private final float density;
    private final RectF area = new RectF();
    private float calmTo;
    private int fallback;
    private int version = -1;

    public GlassGroundDrawable(View host, float density) {
        this.host = new WeakReference<>(host);
        this.density = density;
    }

    public void update(float calmTo, int fallback, int version) {
        if (Math.abs(this.calmTo - calmTo) < .5f && this.fallback == fallback && this.version == version) return;
        this.calmTo = calmTo;
        this.fallback = fallback;
        this.version = version;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        View view = host.get();
        if (view == null) return;
        area.set(getBounds());
        LiquidGlass.ground(canvas, view, area, calmTo, density, fallback);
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
