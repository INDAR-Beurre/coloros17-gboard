package dev.coloros17.gboard.extension.drawable;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Procedural ColorOS 17 outline vector icons for keyboard keys, toolbar controls, and settings.
 */
public final class CouiVectorIcons {
    public static final int ICON_MIC = 1;
    public static final int ICON_EMOJI = 2;
    public static final int ICON_SHIFT = 3;
    public static final int ICON_BACKSPACE = 4;
    public static final int ICON_BACK_ARROW = 5;
    public static final int ICON_SHIFT_ON = 6;
    public static final int ICON_SHIFT_LOCKED = 7;
    public static final int ICON_TOOLBOX = 8;
    public static final int ICON_SEARCH = 9;
    public static final int ICON_RETURN = 10;
    public static final int ICON_DONE = 11;
    public static final int ICON_NEXT = 12;
    public static final int ICON_WRITING_TOOLS = 13;
    public static final int ICON_CLOSE = 14;

    public static final int ICON_CLIPBOARD = 15;
    public static final int ICON_STICKER = 16;
    public static final int ICON_GIF = 17;

    private CouiVectorIcons() {
    }

    public static CouiIconDrawable create(int iconType, float density, int tintColor, float sizeDp) {
        return new CouiIconDrawable(iconType, density, tintColor, sizeDp);
    }

    public static final class CouiIconDrawable extends Drawable {
        private final int iconType;
        private final float density;
        private final int intrinsicPx;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rectF = new RectF();

        private int color;
        private boolean activated;
        private boolean selected;
        private float cachedCornerScale = -1f;
        private CornerPathEffect shiftCornerEffect;
        private CornerPathEffect backspaceCornerEffect;

        CouiIconDrawable(int iconType, float density, int tintColor, float sizeDp) {
            this.iconType = iconType;
            this.density = density;
            this.intrinsicPx = Math.max(16, Math.round(sizeDp * density));
            this.color = tintColor;

            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            strokePaint.setColor(tintColor);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(tintColor);
        }

        public int getIconType() {
            return iconType;
        }

        public void setIconColor(int tintColor) {
            if (this.color == tintColor) return;
            this.color = tintColor;
            strokePaint.setColor(tintColor);
            fillPaint.setColor(tintColor);
            invalidateSelf();
        }

        @Override
        public int getIntrinsicWidth() {
            return intrinsicPx;
        }

        @Override
        public int getIntrinsicHeight() {
            return intrinsicPx;
        }

        @Override
        public boolean isStateful() {
            return iconType == ICON_SHIFT;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            if (iconType != ICON_SHIFT) return false;
            boolean act = false;
            boolean sel = false;
            if (state != null) {
                for (int s : state) {
                    if (s == android.R.attr.state_activated) act = true;
                    else if (s == android.R.attr.state_selected) sel = true;
                }
            }
            if (act != activated || sel != selected) {
                activated = act;
                selected = sel;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int bw = b.width();
            int bh = b.height();
            if (bw <= 2 || bh <= 2) return;

            // Keep crisp uniform visual size centered inside whatever ImageView bounds Gboard provides
            float size = Math.min(Math.min(bw, bh), intrinsicPx * 1.25f);
            float scale = size / 24f;
            float ox = b.left + (bw - size) * 0.5f;
            float oy = b.top + (bh - size) * 0.5f;

            // Strokes overlap where they cross. Draw them opaque and fade the whole icon once, or a
            // translucent ink shows dark spots at every crossing.
            int alpha = strokePaint.getAlpha();
            int saved = alpha < 255
                    ? canvas.saveLayerAlpha(b.left, b.top, b.right, b.bottom, alpha) : canvas.save();
            strokePaint.setAlpha(255);
            fillPaint.setAlpha(255);
            canvas.translate(ox, oy);
            try {
                switch (iconType) {
                    case ICON_MIC:
                        drawMic(canvas, scale);
                        break;
                    case ICON_EMOJI:
                        drawEmoji(canvas, scale);
                        break;
                    case ICON_SHIFT:
                        drawShift(canvas, scale, 0);
                        break;
                    case ICON_SHIFT_ON:
                        drawShift(canvas, scale, 1);
                        break;
                    case ICON_SHIFT_LOCKED:
                        drawShift(canvas, scale, 2);
                        break;
                    case ICON_BACKSPACE:
                        drawBackspace(canvas, scale);
                        break;
                    case ICON_BACK_ARROW:
                        drawBackArrow(canvas, scale);
                        break;
                    case ICON_TOOLBOX:
                        drawToolbox(canvas, scale);
                        break;
                    case ICON_SEARCH:
                        drawSearch(canvas, scale);
                        break;
                    case ICON_RETURN:
                        drawReturn(canvas, scale);
                        break;
                    case ICON_DONE:
                        drawDone(canvas, scale);
                        break;
                    case ICON_NEXT:
                        drawNext(canvas, scale);
                        break;
                    case ICON_WRITING_TOOLS:
                        drawWritingTools(canvas, scale);
                        break;
                    case ICON_CLIPBOARD:
                    case ICON_STICKER:
                    case ICON_GIF:
                        drawTool(canvas, scale);
                        break;
                    case ICON_CLOSE:
                        drawClose(canvas, scale);
                        break;
                }
            } finally {
                canvas.restoreToCount(saved);
                strokePaint.setAlpha(alpha);
                fillPaint.setAlpha(alpha);
            }
        }

        private void drawMic(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            // Hollow rounded microphone capsule
            rectF.set(8.8f * s, 3.6f * s, 15.2f * s, 13.6f * s);
            canvas.drawRoundRect(rectF, 3.2f * s, 3.2f * s, strokePaint);
            // Open U-shaped acoustic cradle
            rectF.set(5.9f * s, 7.6f * s, 18.1f * s, 16.9f * s);
            canvas.drawArc(rectF, 12f, 156f, false, strokePaint);
            // Short vertical stem + subtle rounded base
            canvas.drawLine(12f * s, 16.9f * s, 12f * s, 20.1f * s, strokePaint);
            canvas.drawLine(9.7f * s, 20.2f * s, 14.3f * s, 20.2f * s, strokePaint);
        }

        private void drawEmoji(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            // Crisp thin hollow ring
            canvas.drawCircle(12f * s, 12f * s, 8.4f * s, strokePaint);
            // Two crisp circular eyes
            canvas.drawCircle(9.15f * s, 10.15f * s, 1.12f * s, fillPaint);
            canvas.drawCircle(14.85f * s, 10.15f * s, 1.12f * s, fillPaint);
            // Gentle curved ColorOS smile
            rectF.set(8.0f * s, 8.5f * s, 16.0f * s, 16.1f * s);
            canvas.drawArc(rectF, 26f, 128f, false, strokePaint);
        }

        /**
         * 3-state ColorOS 17 Shift / Caps Lock icon:
         * - mode 0 (off):    crisp hollow rounded up-arrow
         * - mode 1 (on):     solid filled crisp up-arrow
         * - mode 2 (locked): lifted solid filled up-arrow + bold rounded lock bar underneath
         */
        private void drawShift(Canvas canvas, float s, int mode) {
            boolean locked = (mode == 2) || (mode == 0 && selected);
            boolean filled = (mode == 1) || locked || (mode == 0 && activated);
            float liftY = locked ? -1.0f * s : 0.65f * s;

            strokePaint.setStrokeWidth(1.75f * s);
            if (shiftCornerEffect == null || Math.abs(cachedCornerScale - s) > 0.01f) {
                shiftCornerEffect = new CornerPathEffect(1.45f * s);
                backspaceCornerEffect = new CornerPathEffect(1.65f * s);
                cachedCornerScale = s;
            }
            strokePaint.setPathEffect(shiftCornerEffect);
            fillPaint.setPathEffect(shiftCornerEffect);

            path.reset();
            path.moveTo(12f * s, 4.3f * s + liftY);
            path.lineTo(19.4f * s, 12.1f * s + liftY);
            path.lineTo(15.2f * s, 12.1f * s + liftY);
            path.lineTo(15.2f * s, 18.4f * s + liftY);
            path.lineTo(8.8f * s, 18.4f * s + liftY);
            path.lineTo(8.8f * s, 12.1f * s + liftY);
            path.lineTo(4.6f * s, 12.1f * s + liftY);
            path.close();

            if (filled) {
                canvas.drawPath(path, fillPaint);
                // Same stroke as the outline, so the arrow keeps its size when it fills in
                canvas.drawPath(path, strokePaint);
                if (locked) {
                    // Bold rounded ColorOS Caps Lock bar beneath the arrow
                    fillPaint.setPathEffect(null);
                    float barH = 2.15f * s;
                    rectF.set(7.6f * s, 19.3f * s, 16.4f * s, 19.3f * s + barH);
                    canvas.drawRoundRect(rectF, barH * 0.5f, barH * 0.5f, fillPaint);
                }
            } else {
                canvas.drawPath(path, strokePaint);
            }
            strokePaint.setPathEffect(null);
            fillPaint.setPathEffect(null);
        }

        private void drawTool(Canvas canvas, float s) {
            canvas.scale(s, s);
            strokePaint.setStrokeWidth(1.75f);
            path.reset();
            if (iconType == ICON_CLIPBOARD) {
                canvas.drawRoundRect(9, 3, 15, 7, 1.7f, 1.7f, strokePaint);
                path.moveTo(9, 5);
                path.lineTo(8, 5);
                path.quadTo(5, 5, 5, 8);
                path.lineTo(5, 18);
                path.quadTo(5, 21, 8, 21);
                path.lineTo(16, 21);
                path.quadTo(19, 21, 19, 18);
                path.lineTo(19, 8);
                path.quadTo(19, 5, 16, 5);
                path.lineTo(15, 5);
                canvas.drawLine(9, 11, 15, 11, strokePaint);
                canvas.drawLine(9, 15, 14, 15, strokePaint);
            } else if (iconType == ICON_STICKER) {
                path.moveTo(8, 4);
                path.lineTo(16, 4);
                path.quadTo(20, 4, 20, 8);
                path.lineTo(20, 14);
                path.lineTo(14, 20);
                path.lineTo(8, 20);
                path.quadTo(4, 20, 4, 16);
                path.lineTo(4, 8);
                path.quadTo(4, 4, 8, 4);
                path.moveTo(14, 20);
                path.lineTo(14, 17);
                path.quadTo(14, 14, 17, 14);
                path.lineTo(20, 14);
                canvas.drawCircle(9, 9, 1, fillPaint);
                canvas.drawCircle(15, 9, 1, fillPaint);
                path.moveTo(8, 12);
                path.quadTo(10, 14, 12, 13);
            } else {
                // Balanced geometric GIF wordmark centered across x=2.8..21.2, y=8.2..15.8
                rectF.set(2.8f, 8.2f, 9.4f, 15.8f);
                path.addArc(rectF, 38f, 274f);
                path.moveTo(6.4f, 12.2f);
                path.lineTo(9.4f, 12.2f);
                path.lineTo(9.4f, 15.4f);
                path.moveTo(12.4f, 8.2f);
                path.lineTo(12.4f, 15.8f);
                path.moveTo(15.6f, 15.8f);
                path.lineTo(15.6f, 8.2f);
                path.lineTo(21.2f, 8.2f);
                path.moveTo(15.6f, 12.0f);
                path.lineTo(19.8f, 12.0f);
            }
            canvas.drawPath(path, strokePaint);
        }

        private void drawToolbox(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            for (int i = 0; i < 4; i++) {
                float x = (4.5f + 9.6f * (i % 2)) * s;
                float y = (4.5f + 9.6f * (i / 2)) * s;
                rectF.set(x, y, x + 5.4f * s, y + 5.4f * s);
                canvas.drawRoundRect(rectF, 1.5f * s, 1.5f * s, strokePaint);
            }
        }

        /**
         * Sleek ColorOS 17 Search magnifying glass icon.
         */
        private void drawSearch(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            canvas.drawCircle(10.6f * s, 10.6f * s, 6.2f * s, strokePaint);
            canvas.drawLine(15.1f * s, 15.1f * s, 19.7f * s, 19.7f * s, strokePaint);
        }

        /**
         * Sleek ColorOS 17 Return / Enter bent arrow icon.
         */
        private void drawReturn(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            // Smooth rounded 90-degree elbow shaft
            path.reset();
            path.moveTo(18.6f * s, 6.6f * s);
            path.lineTo(18.6f * s, 12.1f * s);
            path.quadTo(18.6f * s, 14.1f * s, 16.6f * s, 14.1f * s);
            path.lineTo(5.8f * s, 14.1f * s);
            canvas.drawPath(path, strokePaint);

            // Crisp 45-degree left chevron head
            path.reset();
            path.moveTo(9.8f * s, 10.1f * s);
            path.lineTo(5.6f * s, 14.1f * s);
            path.lineTo(9.8f * s, 18.1f * s);
            canvas.drawPath(path, strokePaint);
        }

        /**
         * Sleek ColorOS 17 Done checkmark icon.
         */
        private void drawDone(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(2.0f * s);
            path.reset();
            path.moveTo(4.9f * s, 12.2f * s);
            path.lineTo(9.6f * s, 16.9f * s);
            path.lineTo(19.0f * s, 7.5f * s);
            canvas.drawPath(path, strokePaint);
        }

        /**
         * Sleek ColorOS 17 Next / Go right arrow icon.
         */
        private void drawNext(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            canvas.drawLine(5.0f * s, 12.0f * s, 18.8f * s, 12.0f * s, strokePaint);
            path.reset();
            path.moveTo(13.2f * s, 6.4f * s);
            path.lineTo(19.0f * s, 12.0f * s);
            path.lineTo(13.2f * s, 17.6f * s);
            canvas.drawPath(path, strokePaint);
        }

        private void drawWritingTools(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);

            // Outlined diagonal pencil body pointing toward bottom-left (5.2, 18.8)
            path.reset();
            path.moveTo(5.6f * s, 18.4f * s);
            path.lineTo(6.9f * s, 13.7f * s);
            path.lineTo(14.6f * s, 6.0f * s);
            path.quadTo(15.9f * s, 4.7f * s, 17.2f * s, 6.0f * s);
            path.lineTo(18.0f * s, 6.8f * s);
            path.quadTo(19.3f * s, 8.1f * s, 18.0f * s, 9.4f * s);
            path.lineTo(10.3f * s, 17.1f * s);
            path.close();
            canvas.drawPath(path, strokePaint);

            // Eraser collar line near top-right of pencil
            canvas.drawLine(12.8f * s, 7.8f * s, 16.2f * s, 11.2f * s, strokePaint);
            fillPaint.setPathEffect(null);
            drawFourPointSparkle(canvas, 6.4f * s, 7.6f * s, 2.75f * s);
            drawFourPointSparkle(canvas, 17.6f * s, 16.9f * s, 2.75f * s);
        }

        private void drawFourPointSparkle(Canvas canvas, float cx, float cy, float r) {
            float inner = r * 0.30f;
            path.reset();
            path.moveTo(cx, cy - r);
            path.quadTo(cx + inner * 0.4f, cy - inner * 0.4f, cx + r, cy);
            path.quadTo(cx + inner * 0.4f, cy + inner * 0.4f, cx, cy + r);
            path.quadTo(cx - inner * 0.4f, cy + inner * 0.4f, cx - r, cy);
            path.quadTo(cx - inner * 0.4f, cy - inner * 0.4f, cx, cy - r);
            path.close();
            canvas.drawPath(path, fillPaint);
        }

        private void drawBackspace(Canvas canvas, float s) {
            strokePaint.setStrokeWidth(1.75f * s);
            if (backspaceCornerEffect == null || Math.abs(cachedCornerScale - s) > 0.01f) {
                shiftCornerEffect = new CornerPathEffect(1.45f * s);
                backspaceCornerEffect = new CornerPathEffect(1.65f * s);
                cachedCornerScale = s;
            }
            strokePaint.setPathEffect(backspaceCornerEffect);
            path.reset();
            path.moveTo(3.5f * s, 12.0f * s);
            path.lineTo(8.5f * s, 5.9f * s);
            path.lineTo(19.9f * s, 5.9f * s);
            path.lineTo(19.9f * s, 18.1f * s);
            path.lineTo(8.5f * s, 18.1f * s);
            path.close();
            canvas.drawPath(path, strokePaint);

            // Crisp centered X inside the backspace key
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            canvas.drawLine(11.3f * s, 9.6f * s, 16.1f * s, 14.4f * s, strokePaint);
            canvas.drawLine(16.1f * s, 9.6f * s, 11.3f * s, 14.4f * s, strokePaint);
        }

        private void drawClose(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            canvas.drawLine(6.5f * s, 6.5f * s, 17.5f * s, 17.5f * s, strokePaint);
            canvas.drawLine(17.5f * s, 6.5f * s, 6.5f * s, 17.5f * s, strokePaint);
        }

        private void drawBackArrow(Canvas canvas, float s) {
            strokePaint.setPathEffect(null);
            strokePaint.setStrokeWidth(1.75f * s);
            canvas.drawLine(19.6f * s, 12.0f * s, 4.8f * s, 12.0f * s, strokePaint);
            path.reset();
            path.moveTo(11.8f * s, 5.0f * s);
            path.lineTo(4.7f * s, 12.0f * s);
            path.lineTo(11.8f * s, 19.0f * s);
            canvas.drawPath(path, strokePaint);
        }

        @Override
        public void setAlpha(int alpha) {
            strokePaint.setAlpha(alpha);
            fillPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            strokePaint.setColorFilter(colorFilter);
            fillPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public void setTint(int tintColor) {
            setIconColor(tintColor);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
