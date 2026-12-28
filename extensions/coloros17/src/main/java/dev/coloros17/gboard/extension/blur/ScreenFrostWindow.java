package dev.coloros17.gboard.extension.blur;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;

import dev.coloros17.gboard.extension.geometry.RoundedCornerGeometry;

/**
 * Secondary OEM fallback for live cross-window blur when hidden
 * {@code ViewRootImpl.createBackgroundBlurDrawable()} is unavailable or rejected.
 *
 * <p>Opens one non-focusable, non-touchable {@link WindowManager.LayoutParams#TYPE_APPLICATION_MEDIA}
 * sub-window attached directly to the IME's own window token, positioned strictly behind the visible
 * keyboard slab + joined navigation strip, and uses Android 12+'s public
 * {@link Window#setBackgroundBlurRadius(int)} API.
 *
 * <p>Adapted from SenthilOMG1/LiquidGboard {@code FrostWindow} (GPL-3.0).
 */
final class ScreenFrostWindow {
    private static final String TAG = "ColorOs17Blur";

    private final View host;
    private final Runnable onStateChanged;

    private Dialog dialog;
    private View pane;
    private IBinder boundToken;
    private final Rect bounds = new Rect();
    private int appliedRadius = -1;
    private float appliedCorner = -1f;
    private boolean appliedDocked = true;
    private boolean failedForToken;
    private boolean active;

    ScreenFrostWindow(View host, Runnable onStateChanged) {
        this.host = host;
        this.onStateChanged = onStateChanged;
    }

    boolean isWorking() {
        return active && dialog != null && dialog.isShowing() && !failedForToken;
    }

    boolean hasFailedForCurrentToken() {
        IBinder token = host != null ? host.getWindowToken() : null;
        return failedForToken && token == boundToken;
    }

    /**
     * Shows or updates the bounded blur window behind {@code slabInWindow} (window coordinates).
     * Returns {@code true} if the fallback blur window is actively displaying blur.
     */
    boolean request(Rect slabInWindow, int radiusPx, float cornerPx, boolean docked) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || host == null || radiusPx <= 0
                || slabInWindow == null || slabInWindow.isEmpty()) {
            close();
            return false;
        }
        if (!host.isAttachedToWindow() || host.getWindowVisibility() != View.VISIBLE) {
            close();
            return false;
        }
        IBinder token = host.getWindowToken();
        if (token == null) {
            return false;
        }
        if (token != boundToken) {
            close();
            boundToken = token;
            failedForToken = false;
        }
        if (failedForToken) {
            return false;
        }

        if (dialog != null && dialog.isShowing()
                && bounds.equals(slabInWindow)
                && appliedRadius == radiusPx
                && Math.abs(appliedCorner - cornerPx) < 0.5f
                && appliedDocked == docked) {
            return true;
        }

        try {
            if (dialog == null) {
                Context ctx = host.getContext();
                Dialog d = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar);
                Window w = d.getWindow();
                if (w == null) {
                    failedForToken = true;
                    return false;
                }
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
                w.setWindowAnimations(0);

                View content = new View(ctx);
                content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                content.setBackgroundColor(Color.TRANSPARENT);
                d.setContentView(content);
                d.setCancelable(false);
                d.setCanceledOnTouchOutside(false);

                dialog = d;
                pane = content;
            }

            Window w = dialog.getWindow();
            if (w == null) {
                close();
                failedForToken = true;
                return false;
            }

            WindowManager.LayoutParams lp = w.getAttributes();
            lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_MEDIA;
            lp.token = token;
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = slabInWindow.left;
            lp.y = slabInWindow.top;
            lp.width = slabInWindow.width();
            lp.height = slabInWindow.height();
            lp.dimAmount = 0f;
            lp.windowAnimations = 0;
            w.setAttributes(lp);
            w.setBackgroundBlurRadius(radiusPx);

            if (pane != null) {
                final float r = Math.max(0f, cornerPx);
                final boolean dck = docked;
                pane.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        int vw = view.getWidth();
                        int vh = view.getHeight();
                        if (vw <= 0 || vh <= 0) {
                            outline.setEmpty();
                            return;
                        }
                        float top = RoundedCornerGeometry.clampRadius(vw, vh, r);
                        float bottom = RoundedCornerGeometry.bottomRadius(dck, top);
                        if (top <= 0.5f && bottom <= 0.5f) {
                            outline.setRect(0, 0, vw, vh);
                        } else if (Build.VERSION.SDK_INT < 33) {
                            int extra = dck ? (int) Math.ceil(top) : 0;
                            outline.setRoundRect(0, 0, vw, vh + extra, top);
                        } else {
                            Path path = new Path();
                            path.addRoundRect(
                                    new RectF(0f, 0f, vw, vh),
                                    RoundedCornerGeometry.radii(vw, vh, top, bottom),
                                    Path.Direction.CW);
                            outline.setPath(path);
                        }
                    }
                });
                pane.setClipToOutline(r > 0.5f);
                pane.invalidateOutline();
            }

            if (!dialog.isShowing()) {
                dialog.show();
            }
            bounds.set(slabInWindow);
            appliedRadius = radiusPx;
            appliedCorner = cornerPx;
            appliedDocked = docked;
            boolean wasActive = active;
            active = true;
            if (!wasActive && onStateChanged != null) {
                onStateChanged.run();
            }
            return true;
        } catch (Throwable err) {
            Log.w(TAG, "ScreenFrostWindow fallback unavailable: " + err.getClass().getSimpleName());
            failedForToken = true;
            close();
            return false;
        }
    }

    /** Immediately dismisses the fallback window without permanently marking this token failed. */
    void close() {
        boolean wasActive = active;
        active = false;
        appliedRadius = -1;
        appliedCorner = -1f;
        bounds.setEmpty();
        Dialog d = dialog;
        dialog = null;
        pane = null;
        if (d != null) {
            try {
                if (d.isShowing()) d.dismiss();
            } catch (Throwable ignored) {
            }
        }
        if (wasActive && onStateChanged != null) {
            onStateChanged.run();
        }
    }
}
