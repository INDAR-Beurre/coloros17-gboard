package dev.coloros17.gboard.extension.drawable;

import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;

import java.util.function.Consumer;

import dev.coloros17.gboard.extension.geometry.RoundedCornerGeometry;

/**
 * Software-canvas-safe composite LayerDrawable wrapping Android's hidden BackgroundBlurDrawable.
 *
 * BackgroundBlurDrawable internally calls Canvas.drawRenderNode(...), which throws on non-recording
 * software canvases such as Gboard's CopyImageView snapshot canvas. Guarding drawBlurLayer with
 * canvas.isHardwareAccelerated() and try/catch guarantees zero IME crashes.
 */
public final class SafeBlurLayerDrawable extends LayerDrawable {
    private final Drawable blurLayer;
    private final Drawable tintLayer;
    private Consumer<Throwable> blurFailureListener;
    private boolean blurFailed;
    private float topLeftR;
    private float topRightR;
    private float bottomLeftR;
    private float bottomRightR;
    private Path cachedOutlinePath;
    private int outlineLeft = Integer.MIN_VALUE;
    private int outlineTop = Integer.MIN_VALUE;
    private int outlineRight = Integer.MIN_VALUE;
    private int outlineBottom = Integer.MIN_VALUE;
    private int outlineW = -1;
    private int outlineH = -1;

    public SafeBlurLayerDrawable(Drawable blurLayer, Drawable tintLayer) {
        super(tintLayer != null ? new Drawable[]{blurLayer, tintLayer} : new Drawable[]{blurLayer});
        this.blurLayer = blurLayer;
        this.tintLayer = tintLayer;
    }

    public Drawable getTintLayer() {
        return tintLayer;
    }

    public Drawable getBlurLayer() {
        return blurLayer;
    }

    public void setBlurFailureListener(Consumer<Throwable> listener) {
        this.blurFailureListener = listener;
    }

    public void setCornerRadii(float tl, float tr, float bl, float br) {
        if (Math.abs(topLeftR - tl) < 0.25f
                && Math.abs(topRightR - tr) < 0.25f
                && Math.abs(bottomLeftR - bl) < 0.25f
                && Math.abs(bottomRightR - br) < 0.25f) {
            return;
        }
        topLeftR = tl;
        topRightR = tr;
        bottomLeftR = bl;
        bottomRightR = br;
        cachedOutlinePath = null;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        boolean canDrawBlur = !blurFailed && blurLayer != null && canvas.isHardwareAccelerated();
        for (int i = 0, count = getNumberOfLayers(); i < count; i++) {
            Drawable layer = getDrawable(i);
            if (layer == null) continue;
            if (layer == blurLayer) {
                if (canDrawBlur) {
                    drawBlurSafely(canvas);
                }
            } else {
                layer.draw(canvas);
            }
        }
    }

    private void drawBlurSafely(Canvas canvas) {
        int saved = canvas.save();
        try {
            blurLayer.draw(canvas);
        } catch (Throwable failure) {
            blurFailed = true;
            Consumer<Throwable> listener = blurFailureListener;
            blurFailureListener = null;
            if (listener != null) {
                try {
                    listener.accept(failure);
                } catch (Throwable ignored) {
                    // Fail closed
                }
            }
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    @Override
    public void getOutline(Outline outline) {
        try {
            android.graphics.Rect bounds = getBounds();
            int w = bounds.width();
            int h = bounds.height();
            if (w <= 0 || h <= 0) {
                outline.setEmpty();
                return;
            }
            float tl = RoundedCornerGeometry.clampRadius(w, h, topLeftR);
            float tr = RoundedCornerGeometry.clampRadius(w, h, topRightR);
            float bl = RoundedCornerGeometry.clampRadius(w, h, bottomLeftR);
            float br = RoundedCornerGeometry.clampRadius(w, h, bottomRightR);
            if (tl == tr && tl == bl && tl == br) {
                outline.setRoundRect(bounds, tl);
                return;
            }
            if (cachedOutlinePath == null || outlineW != w || outlineH != h
                    || outlineLeft != bounds.left || outlineTop != bounds.top
                    || outlineRight != bounds.right || outlineBottom != bounds.bottom) {
                Path p = new Path();
                float[] radii = new float[]{
                        tl, tl,
                        tr, tr,
                        br, br,
                        bl, bl
                };
                p.addRoundRect(new RectF(bounds), radii, Path.Direction.CW);
                cachedOutlinePath = p;
                outlineLeft = bounds.left;
                outlineTop = bounds.top;
                outlineRight = bounds.right;
                outlineBottom = bounds.bottom;
                outlineW = w;
                outlineH = h;
            }
            if (android.os.Build.VERSION.SDK_INT >= 30) outline.setPath(cachedOutlinePath);
            else outline.setConvexPath(cachedOutlinePath);
        } catch (Throwable ignored) {
            outline.setEmpty();
        }
    }
}
