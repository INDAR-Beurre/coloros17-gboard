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
 * Frosted glass keycap and pill drawable with AGSL contour bevels, active press spotlight,
 * and directional neighbor proximity glow.
 */
public final class CouiGlassKeyDrawable extends Drawable {
    public static final int ROLE_LETTER = 0;
    public static final int ROLE_MODIFIER = 1;
    public static final int ROLE_SPACE = 2;
    public static final int ROLE_CIRCLE_PILL = 3;
    public static final int ROLE_CHIP = 4;
    public static final int ROLE_POPUP = 5;


    private final Drawable original;
    private final int role;
    private final float density;
    private final Rect inset = new Rect();
    private final Rect padding = new Rect();
    private final boolean hasPadding;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint pressWashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GlowPaint neighborRim = new GlowPaint(0.55f);

    private int fillArgb;
    private int activatedFillArgb;
    private float cornerRadiusPx;
    private float lineAlpha;
    private float innerGlowAlpha;
    private boolean dark;
    private int shadowColor;
    private int configVersion;
    private boolean liquid;

    private boolean isActivated;
    private boolean isPressed;
    private boolean spotlightDriven;
    private float spotlightProgress;
    private float spotlightRadiusPx;
    private float hotspotX = -1f;
    private float hotspotY = -1f;

    // Neighbor proximity illumination state (light cast from an adjacent pressed key)
    private float neighborGlowProgress;
    private float neighborLightX;
    private float neighborLightY;
    private float neighborRadiusPx;

    private Path clipPath;
    private int clipW = -1;
    private int clipH = -1;
    private float clipR = -1f;

    public CouiGlassKeyDrawable(
            Drawable original,
            int role,
            float density,
            Rect visualInset,
            Rect originalPadding,
            boolean hasOriginalPadding) {
        this.original = original;
        this.role = role;
        this.density = density;
        if (visualInset != null) {
            this.inset.set(visualInset);
        }
        if (originalPadding != null) {
            this.padding.set(originalPadding);
        }
        this.hasPadding = hasOriginalPadding;
    }

    public Drawable getOriginal() {
        return original;
    }

    /** How far the visible face sits right of the view's center. */
    public int getFaceOffsetX() {
        return (inset.left - inset.right) / 2;
    }

    public int getRole() {
        return role;
    }

    public void updateStyle(
            int fillArgb,
            int activatedFillArgb,
            float cornerRadiusPx,
            float lineAlpha,
            float innerGlowAlpha,
            boolean dark,
            int shadowColor,
            int configVersion) {
        if (this.fillArgb == fillArgb
                && this.activatedFillArgb == activatedFillArgb
                && Math.abs(this.cornerRadiusPx - cornerRadiusPx) < 0.25f
                && Math.abs(this.lineAlpha - lineAlpha) < 0.005f
                && Math.abs(this.innerGlowAlpha - innerGlowAlpha) < 0.005f
                && this.dark == dark
                && this.shadowColor == shadowColor
                && this.configVersion == configVersion) {
            return;
        }
        this.fillArgb = fillArgb;
        this.activatedFillArgb = activatedFillArgb;
        this.cornerRadiusPx = cornerRadiusPx;
        this.lineAlpha = lineAlpha;
        this.innerGlowAlpha = innerGlowAlpha;
        this.dark = dark;
        this.shadowColor = shadowColor;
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
        if (progress <= 0.002f && this.neighborGlowProgress <= 0.002f) {
            return;
        }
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
        if (dirty) {
            invalidateSelf();
        }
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

    public void setForceActivated(boolean forceActivated) {
        if (this.isActivated != forceActivated) {
            this.isActivated = forceActivated;
            invalidateSelf();
        }
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean pressed = false;
        boolean activated = false;
        if (state != null) {
            for (int s : state) {
                if (s == android.R.attr.state_pressed) pressed = true;
                else if (s == android.R.attr.state_activated
                        || s == android.R.attr.state_selected
                        || s == android.R.attr.state_checked) {
                    activated = true;
                }
            }
        }
        boolean changed = (pressed != this.isPressed) || (activated != this.isActivated);
        this.isPressed = pressed;
        this.isActivated = activated;
        if (changed) {
            invalidateSelf();
        }
        return changed;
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

        // Cap toolbar/side-bar circular pills to 40dp while keeping wide capsules full-width.
        // Never cap height on ROLE_CHIP so clipboard cards and multi-line chips keep full height.
        boolean isCirclePill = role == ROLE_CIRCLE_PILL && w <= Math.round(h * 2.25f);
        if (isCirclePill) {
            int size = Math.min(Math.min(w, h), Math.round(40f * density));
            if (size > 0) {
                left += (w - size) / 2;
                top += (h - size) / 2;
                w = size;
                h = size;
            }
        } else if (role == ROLE_CIRCLE_PILL) {
            int maxH = Math.round(40f * density);
            if (h > maxH) {
                top += (h - maxH) / 2;
                h = maxH;
            }
        }

        int style = isCirclePill
                ? CouiContourShaderEngine.STYLE_CIRCLE
                : (role == ROLE_POPUP ? CouiContourShaderEngine.STYLE_POPUP : CouiContourShaderEngine.STYLE_KEY);
        float effRadius = (isCirclePill || role == ROLE_CIRCLE_PILL)
                ? Math.min(w, h) * 0.5f
                : cornerRadiusPx;
        int baseFill = (isActivated && activatedFillArgb != 0) ? activatedFillArgb : fillArgb;
        if (baseFill == Color.TRANSPARENT && !isPressed && spotlightProgress <= 0.005f) {
            return;
        }
        float drawLineAlpha = (isActivated && activatedFillArgb != 0)
                ? Math.min(1f, lineAlpha * 1.25f)
                : lineAlpha;
        float drawGlowAlpha = (isActivated && activatedFillArgb != 0)
                ? Math.min(1f, innerGlowAlpha * 1.20f)
                : innerGlowAlpha;

        int saved = canvas.save();
        canvas.translate(left, top);
        try {
            if (liquid) {
                float lit = spotlightDriven ? spotlightProgress : Math.max(spotlightProgress, isPressed ? 0.75f : 0f);
                float tx = hotspotX >= 0f ? Math.max(0f, Math.min(w, hotspotX - left)) : w * 0.5f;
                float ty = hotspotY >= 0f ? Math.max(0f, Math.min(h, hotspotY - top)) : h * 0.5f;
                // Light from a key pressed next to this one.
                if (lit <= 0.005f && neighborGlowProgress > 0.004f) {
                    lit = neighborGlowProgress * 0.45f;
                    tx = neighborLightX - left;
                    ty = neighborLightY - top;
                }
                // Pass explicitTint only when activated (e.g. Shift Lock / selected tab); normal keys use
                // per-key adaptive contrast so glass stays crystal-clear over clean regions.
                int explicitTint = (isActivated && activatedFillArgb != 0) ? activatedFillArgb : 0;
                boolean isPopup = role == ROLE_POPUP;
                boolean isModifier = role == ROLE_MODIFIER || role == ROLE_CIRCLE_PILL || role == ROLE_CHIP;
                LiquidGlass.draw(canvas, this, left, top, w, h, effRadius, density,
                        explicitTint, isPopup, isModifier, lit, tx, ty, bitmapPaint.getAlpha());
                return;
            }
            CouiContourShaderEngine.drawHardwareOrCached(
                    canvas, bitmapPaint, w, h, effRadius, effRadius, density, style, baseFill,
                    drawLineAlpha, drawGlowAlpha, dark, shadowColor);

            // Neighbor proximity glow illuminating the edge facing the pressed key.
            if (neighborGlowProgress > 0.004f && neighborRadiusPx > 1f) {
                ensureClipPath(w, h, effRadius);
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

            // Active press wash + AGSL fingertip radial spotlight bloom
            float pressIntensity = spotlightDriven
                    ? spotlightProgress
                    : Math.max(spotlightProgress, isPressed ? 0.48f : 0f);
            if (pressIntensity > 0.005f) {
                ensureClipPath(w, h, effRadius);
                int washAlpha = Math.round(pressIntensity * (dark ? 26f : 20f));
                pressWashPaint.setColor(dark
                        ? Color.argb(washAlpha, 255, 255, 255)
                        : Color.argb(washAlpha, 0, 0, 0));
                canvas.drawPath(clipPath, pressWashPaint);

                if (spotlightProgress > 0.005f && spotlightRadiusPx > 1f) {
                    float hx = (hotspotX >= 0f) ? (hotspotX - left) : (w * 0.5f);
                    float hy = (hotspotY >= 0f) ? (hotspotY - top) : (h * 0.5f);
                    hx = Math.max(0f, Math.min(w, hx));
                    hy = Math.max(0f, Math.min(h, hy));
                    CouiSpotlightShader.drawSpotlight(
                            canvas, clipPath, w, h, hx, hy,
                            spotlightProgress, spotlightRadiusPx,
                            dark, dark ? Color.WHITE : 0xFFE6EEFF);
                }
            }

        } catch (Throwable ignored) {
            // Never escape View draw traversal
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
            int ow = right - left;
            int oh = bottom - top;
            if (role == ROLE_CIRCLE_PILL && ow <= Math.round(oh * 2.25f)) {
                int size = Math.min(Math.min(ow, oh), Math.round(40f * density));
                int cl = left + (ow - size) / 2;
                int ct = top + (oh - size) / 2;
                outline.setRoundRect(cl, ct, cl + size, ct + size, size * 0.5f);
            } else {
                float r = (role == ROLE_CIRCLE_PILL)
                        ? Math.min(ow, oh) * 0.5f
                        : Math.min(cornerRadiusPx, Math.min(ow, oh) * 0.5f);
                outline.setRoundRect(left, top, right, bottom, r);
            }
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
