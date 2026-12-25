package dev.coloros17.gboard.extension.drawable;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;



/**
 * ViewOverlay drawable that renders the top rounded contour rim and subtle inward glow
 * along the upper edge of the keyboard panel.
 */
public final class CouiPanelContourDrawable extends Drawable {
    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private float topRadiusPx;
    private float lineAlpha;
    private float innerGlowAlpha;
    private boolean dark;
    private boolean enabled;
    private float lastFadeEnd;

    public CouiPanelContourDrawable(float density) {
        this.density = density;
    }

    public void updateStyle(
            float topRadiusPx,
            float lineAlpha,
            float innerGlowAlpha,
            boolean dark,
            boolean enabled) {
        if (Math.abs(this.topRadiusPx - topRadiusPx) < 0.25f
                && Math.abs(this.lineAlpha - lineAlpha) < 0.005f
                && Math.abs(this.innerGlowAlpha - innerGlowAlpha) < 0.005f
                && this.dark == dark
                && this.enabled == enabled) {
            return;
        }
        this.topRadiusPx = topRadiusPx;
        this.lineAlpha = lineAlpha;
        this.innerGlowAlpha = innerGlowAlpha;
        this.dark = dark;
        this.enabled = enabled;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        if (!enabled || (lineAlpha <= 0.005f && innerGlowAlpha <= 0.005f)) {
            return;
        }
        Rect b = getBounds();
        int w = b.width();
        int totalH = b.height();
        if (w <= 4 || totalH <= 4) return;

        float stroke = Math.max(1f, density);
        float r = Math.max(0, topRadiusPx - stroke * 0.5f);
        int saved = canvas.save();
        float fadeEnd = b.top + topRadiusPx + stroke;
        if (fadeEnd != lastFadeEnd) {
            paint.setShader(new LinearGradient(0, b.top, 0, fadeEnd, Color.WHITE,
                    0x00ffffff, Shader.TileMode.CLAMP));
            lastFadeEnd = fadeEnd;
        }
        canvas.clipRect(b.left, b.top, b.right, fadeEnd);
        if (dark && topRadiusPx >= 2f * density) {
            // Soft feathered inward mist along rounded dark panel top edge
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(3f, 3.2f * density));
            paint.setColor(Color.WHITE);
            paint.setAlpha(Math.min(255, Math.round(92f * lineAlpha)));
            canvas.drawRoundRect(b.left + stroke, b.top + stroke, b.right - stroke,
                    b.bottom, r, r, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(Color.WHITE);
        paint.setAlpha(Math.min(255, Math.round(255 * lineAlpha)));
        canvas.drawRoundRect(b.left + stroke / 2, b.top + stroke / 2, b.right - stroke / 2,
                b.bottom, r, r, paint);
        canvas.restoreToCount(saved);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
