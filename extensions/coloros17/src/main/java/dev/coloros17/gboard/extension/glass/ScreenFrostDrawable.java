package dev.coloros17.gboard.extension.glass;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import dev.coloros17.gboard.extension.geometry.RoundedCornerGeometry;

/**
 * Uniform translucent panel frost + optional localized fading header scrim / dense panel frost
 * for Screen Glass mode. Zero wallpaper bitmaps, zero per-frame allocations.
 */
public final class ScreenFrostDrawable extends Drawable {
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF area = new RectF();
    private final Path clipPath = new Path();

    private int baseColor;
    private int scrimRgb;
    private float scrimAlpha;   // 0..1 additional composited opacity
    private float calmTo;       // <= 0 none, >= WHOLE*0.5 dense full page, else header bottom px
    private float fadePx;       // vertical fade distance below calmTo
    private float topRadius;
    private float bottomRadius;

    private LinearGradient cachedHeaderGrad;
    private float gradCalmTo = -1f;
    private float gradFadePx = -1f;
    private int gradColor = 0;

    public ScreenFrostDrawable(int initialBaseColor) {
        this.baseColor = initialBaseColor;
        basePaint.setColor(initialBaseColor);
    }

    public int getBaseColor() {
        return baseColor;
    }

    public void setBaseColor(int argb) {
        if (this.baseColor == argb) return;
        this.baseColor = argb;
        basePaint.setColor(argb);
        invalidateSelf();
    }

    public void setCornerRadii(float topR, float bottomR) {
        if (Math.abs(topRadius - topR) < 0.25f && Math.abs(bottomRadius - bottomR) < 0.25f) return;
        topRadius = topR;
        bottomRadius = bottomR;
        rebuildClip();
        invalidateSelf();
    }

    public void updateScrim(float calmTo, int scrimRgb, float scrimAlpha, float fadePx) {
        int rgb = scrimRgb & 0x00FFFFFF;
        float a = Math.max(0f, Math.min(0.85f, scrimAlpha));
        float f = Math.max(1f, fadePx);
        if (Math.abs(this.calmTo - calmTo) < 0.5f
                && this.scrimRgb == rgb
                && Math.abs(this.scrimAlpha - a) < 0.004f
                && Math.abs(this.fadePx - f) < 0.5f) {
            return;
        }
        this.calmTo = calmTo;
        this.scrimRgb = rgb;
        this.scrimAlpha = a;
        this.fadePx = f;
        cachedHeaderGrad = null;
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
            // 1. Uniform translucent glass tint across the entire panel
            if ((baseColor >>> 24) > 0) {
                canvas.drawRect(area, basePaint);
            }

            // 2. Optional localized header scrim or dense sub-panel scrim
            if (scrimAlpha > 0.004f) {
                int sa = Math.max(0, Math.min(255, Math.round(scrimAlpha * 255f)));
                int col = (sa << 24) | scrimRgb;
                if (calmTo >= GlassGroundDrawable.WHOLE * 0.5f) {
                    scrimPaint.setShader(null);
                    scrimPaint.setColor(col);
                    canvas.drawRect(area, scrimPaint);
                } else if (calmTo > area.top + 1f) {
                    float endY = Math.min(area.bottom, area.top + calmTo + fadePx);
                    float solidEnd = Math.min(area.bottom, area.top + calmTo);
                    if (cachedHeaderGrad == null
                            || Math.abs(gradCalmTo - solidEnd) >= 0.5f
                            || Math.abs(gradFadePx - endY) >= 0.5f
                            || gradColor != col) {
                        float stop = endY > area.top + 0.5f
                                ? Math.max(0f, Math.min(1f, (solidEnd - area.top) / (endY - area.top)))
                                : 1f;
                        cachedHeaderGrad = new LinearGradient(
                                0f, area.top, 0f, Math.max(area.top + 1f, endY),
                                new int[]{col, col, scrimRgb},
                                new float[]{0f, stop, 1f},
                                Shader.TileMode.CLAMP);
                        gradCalmTo = solidEnd;
                        gradFadePx = endY;
                        gradColor = col;
                    }
                    scrimPaint.setShader(cachedHeaderGrad);
                    canvas.drawRect(area.left, area.top, area.right, endY, scrimPaint);
                    scrimPaint.setShader(null);
                }
            }
        } finally {
            if (clip) canvas.restoreToCount(saved);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        basePaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        basePaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
