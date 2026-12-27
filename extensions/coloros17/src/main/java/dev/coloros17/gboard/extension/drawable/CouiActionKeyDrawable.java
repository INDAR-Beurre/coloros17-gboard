package dev.coloros17.gboard.extension.drawable;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import dev.coloros17.gboard.extension.shader.GlowPaint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import dev.coloros17.gboard.extension.glass.LiquidGlass;
import dev.coloros17.gboard.extension.shader.CouiContourShaderEngine;
import dev.coloros17.gboard.extension.shader.CouiSpotlightShader;

/**
 * Dynamic accent Enter / Search / Action button drawable with a ColorOS 17 contour rim
 * and interactive press/neighbor-glow feedback.
 */
public final class CouiActionKeyDrawable extends Drawable {
    private final Drawable original;
    private final float density;
    private final Rect inset = new Rect();
    private final Rect padding = new Rect();
    private final boolean hasPadding;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint pressWashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GlowPaint neighborRim = new GlowPaint(0.55f);

    private int accentColor;
    private float cornerRadiusPx;
    private float lineAlpha;
    private boolean dark;
    private int configVersion;
    private boolean liquid;

    private boolean isPressed;
    private boolean spotlightDriven;
    private float spotlightProgress;
    private float spotlightRadiusPx;
    private float hotspotX = -1f;
    private float hotspotY = -1f;
    private float neighborGlowProgress;
    private float neighborLightX;
    private float neighborLightY;
    private float neighborRadiusPx;
    private Path clipPath;
    private int clipW = -1;
    private int clipH = -1;
    private float clipR = -1f;

    public CouiActionKeyDrawable(
            Drawable original,
            float density,
            Rect visualInset,
            Rect originalPadding,
            boolean hasOriginalPadding) {
        this.original = original;
        this.density = density;
        if (visualInset != null) this.inset.set(visualInset);
        if (originalPadding != null) this.padding.set(originalPadding);
        this.hasPadding = hasOriginalPadding;
    }

    public Drawable getOriginal() {
        return original;
    }

    public void updateStyle(
            int accentColor,
            float cornerRadiusPx,
            float lineAlpha,
            boolean dark,
            int configVersion) {
        if (this.accentColor == accentColor
                && Math.abs(this.cornerRadiusPx - cornerRadiusPx) < 0.25f
                && Math.abs(this.lineAlpha - lineAlpha) < 0.005f
                && this.dark == dark
                && this.configVersion == configVersion) {
            return;
        }
        this.accentColor = accentColor;
        this.cornerRadiusPx = cornerRadiusPx;
        this.lineAlpha = lineAlpha;
        this.dark = dark;
        this.configVersion = configVersion;
        clipW = -1;
        invalidateSelf();
    }

    /** Draws this surface as Liquid Glass instead of frosted ColorOS glass. */
    public void setLiquid(boolean liquid) {
        if (this.liquid == liquid) return;
        this.liquid = liquid;
        invalidateSelf();
    }

    public void setSpotlightState(float progress, float radiusPx) {
        if (Math.abs(this.spotlightProgress - progress) < 0.002f
                && Math.abs(this.spotlightRadiusPx - radiusPx) < 1f) {
            return;
        }
        this.spotlightProgress = progress;
        this.spotlightRadiusPx = radiusPx;
        invalidateSelf();
    }

    public void setNeighborGlowState(float progress, float localLightX, float localLightY, float radiusPx) {
        if (progress <= 0.002f && this.neighborGlowProgress <= 0.002f) return;
        if (Math.abs(this.neighborGlowProgress - progress) < 0.003f
                && Math.abs(this.neighborLightX - localLightX) < 1.5f
                && Math.abs(this.neighborLightY - localLightY) < 1.5f) {
            return;
        }
        this.neighborGlowProgress = Math.max(0f, Math.min(1f, progress));
        this.neighborLightX = localLightX;
        this.neighborLightY = localLightY;
        this.neighborRadiusPx = radiusPx;
        invalidateSelf();
    }

    public void setSpotlightDriven(boolean driven) {
        this.spotlightDriven = driven;
    }

    public void clearDynamicEffects() {
        boolean dirty = spotlightProgress > 0f || neighborGlowProgress > 0f || isPressed;
        spotlightProgress = 0f;
        neighborGlowProgress = 0f;
        isPressed = false;
        spotlightDriven = false;
        if (dirty) invalidateSelf();
    }

    public void setHotspotCoords(float x, float y) {
        boolean moved = Math.abs(this.hotspotX - x) > 1.5f || Math.abs(this.hotspotY - y) > 1.5f;
        this.hotspotX = x;
        this.hotspotY = y;
        if (moved && (spotlightProgress > 0.005f || isPressed)) {
            invalidateSelf();
        }
    }

    @Override
    public void setHotspot(float x, float y) {
        super.setHotspot(x, y);
        setHotspotCoords(x, y);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean pressed = false;
        if (state != null) {
            for (int s : state) {
                if (s == android.R.attr.state_pressed) {
                    pressed = true;
                    break;
                }
            }
        }
        if (pressed != this.isPressed) {
            this.isPressed = pressed;
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int left = b.left + inset.left;
        int top = b.top + inset.top;
        int right = b.right - inset.right;
        int bottom = b.bottom - inset.bottom;
        int w = right - left;
        int h = bottom - top;
        if (w <= 1 || h <= 1) return;
        float radius = Math.min(cornerRadiusPx, Math.min(w, h) * 0.5f);

        int saved = canvas.save();
        try {
            canvas.translate(left, top);
            if (liquid) {
                float lit = spotlightDriven ? spotlightProgress : Math.max(spotlightProgress, isPressed ? 0.75f : 0f);
                float tx = hotspotX >= 0f ? Math.max(0f, Math.min(w, hotspotX - left)) : w * 0.5f;
                float ty = hotspotY >= 0f ? Math.max(0f, Math.min(h, hotspotY - top)) : h * 0.5f;
                if (lit <= 0.005f && neighborGlowProgress > 0.004f) {
                    lit = neighborGlowProgress * 0.45f;
                    tx = neighborLightX - left;
                    ty = neighborLightY - top;
                }
                LiquidGlass.draw(canvas, this, left, top, w, h, radius, density,
                        (accentColor & 0x00FFFFFF) | 0xEB000000, CouiGlassKeyDrawable.ROLE_ACTION, false,
                        lit, tx, ty, bitmapPaint.getAlpha());
                return;
            }
            // STYLE_ACTION gives the Enter key its own sheen, as the original look had.
            CouiContourShaderEngine.drawHardwareOrCached(
                    canvas, bitmapPaint, w, h, radius, radius, density,
                    CouiContourShaderEngine.STYLE_ACTION, accentColor,
                    lineAlpha, lineAlpha * 0.30f, dark, 0);

            if (neighborGlowProgress > 0.004f && neighborRadiusPx > 1f) {
                ensureClipPath(w, h, radius);
                float lx = neighborLightX - left;
                float ly = neighborLightY - top;
                int rimAlpha = Math.round(neighborGlowProgress * (dark ? 71f : 46f));
                if (rimAlpha > 2) {
                    Paint neighborRimPaint = neighborRim.position(lx, ly, neighborRadiusPx * 0.92f, Color.WHITE, rimAlpha);
                    neighborRimPaint.setStyle(Paint.Style.STROKE);
                    neighborRimPaint.setStrokeWidth(Math.max(1.5f, 1.35f * density));
                    int clipSaved = canvas.save();
                    canvas.clipPath(clipPath);
                    canvas.drawPath(clipPath, neighborRimPaint);
                    canvas.restoreToCount(clipSaved);
                }
            }

            float pressIntensity = spotlightDriven
                    ? spotlightProgress
                    : Math.max(spotlightProgress, isPressed ? 0.55f : 0f);
            if (pressIntensity > 0.005f) {
                ensureClipPath(w, h, radius);
                int washAlpha = Math.round(pressIntensity * 48f);
                pressWashPaint.setColor(Color.argb(washAlpha, 255, 255, 255));
                canvas.drawPath(clipPath, pressWashPaint);

                if (spotlightProgress > 0.005f && spotlightRadiusPx > 1f) {
                    float hx = (hotspotX >= 0f) ? (hotspotX - left) : (w * 0.5f);
                    float hy = (hotspotY >= 0f) ? (hotspotY - top) : (h * 0.5f);
                    hx = Math.max(0f, Math.min(w, hx));
                    hy = Math.max(0f, Math.min(h, hy));
                    CouiSpotlightShader.drawSpotlight(
                            canvas, clipPath, w, h, hx, hy,
                            spotlightProgress, spotlightRadiusPx, true, Color.WHITE);
                }
            }
        } catch (Throwable ignored) {
            // Fail closed inside draw traversal
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    private void ensureClipPath(int w, int h, float r) {
        if (clipPath == null || clipW != w || clipH != h || Math.abs(clipR - r) > 0.25f) {
            clipPath = CouiContourShaderEngine.buildRoundedPath(w, h, r, r);
            clipW = w;
            clipH = h;
            clipR = r;
        }
    }

    @Override
    public boolean getPadding(Rect pad) {
        if (hasPadding) {
            pad.set(padding);
            return true;
        }
        return super.getPadding(pad);
    }

    @Override
    public void getOutline(Outline outline) {
        Rect b = getBounds();
        int left = b.left + inset.left;
        int top = b.top + inset.top;
        int right = b.right - inset.right;
        int bottom = b.bottom - inset.bottom;
        if (right > left && bottom > top) {
            float r = Math.min(cornerRadiusPx, Math.min(right - left, bottom - top) * 0.5f);
            outline.setRoundRect(left, top, right, bottom, r);
        } else {
            outline.setEmpty();
        }
    }

    @Override
    public void setAlpha(int alpha) {
        bitmapPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return bitmapPaint.getAlpha();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        bitmapPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
