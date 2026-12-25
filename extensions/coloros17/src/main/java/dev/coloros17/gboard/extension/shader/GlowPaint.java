package dev.coloros17.gboard.extension.shader;

import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

public final class GlowPaint {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix transform = new Matrix();
    private final float midpoint;
    private int color;
    private float lastX, lastY, lastRadius;

    public GlowPaint(float midpoint) {
        this.midpoint = midpoint;
    }

    public Paint position(float x, float y, float radius, int rgb, int alpha) {
        int opaque = rgb | 0xff000000;
        if (color != opaque) {
            color = opaque;
            int clear = color & 0x00ffffff;
            paint.setShader(midpoint == 0f
                    ? new RadialGradient(0f, 0f, 1f, color, clear, Shader.TileMode.CLAMP)
                    : new RadialGradient(0f, 0f, 1f, new int[]{color, clear | 0x55000000, clear},
                            new float[]{0f, midpoint, 1f}, Shader.TileMode.CLAMP));
            lastRadius = -1f;
        }
        if (lastX != x || lastY != y || lastRadius != radius) {
            transform.setScale(radius, radius);
            transform.postTranslate(x, y);
            paint.getShader().setLocalMatrix(transform);
            lastX = x;
            lastY = y;
            lastRadius = radius;
        }
        paint.setAlpha(alpha);
        return paint;
    }
}
