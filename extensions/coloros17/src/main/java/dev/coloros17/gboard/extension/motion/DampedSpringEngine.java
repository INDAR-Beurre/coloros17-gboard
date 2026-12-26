package dev.coloros17.gboard.extension.motion;

import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import dev.coloros17.gboard.extension.drawable.CouiActionKeyDrawable;
import dev.coloros17.gboard.extension.drawable.CouiGlassKeyDrawable;
import dev.coloros17.gboard.extension.runtime.ColorOs17KeyboardRuntime;
import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;

/**
 * Single-Choreographer damped harmonic spring, fingertip spotlight, and neighbor proximity glow engine.
 *
 * <p>Checks {@link View#isPressed()} each frame and force-releases active keys on {@code ACTION_UP} /
 * {@code ACTION_CANCEL} so keys never remain visually stuck during fast typing or panel switches.
 */
public final class DampedSpringEngine implements Choreographer.FrameCallback {
    private static final DampedSpringEngine INSTANCE = new DampedSpringEngine();

    private final WeakHashMap<View, KeyAnimState> activeKeys = new WeakHashMap<>();
    private final List<View> neighborScratch = new ArrayList<>(16);
    private final int[] locScratch = new int[2];
    private final int[] keyLocScratch = new int[2];

    private static final float PRESS = 0.098f;
    private static final float RELEASE = 0.215f;
    private static final float ELASTIC_RELEASE = 0.240f;
    private static final float FADE = 0.120f;
    private final List<View> lightSources = new ArrayList<>(4);
    private float durationScale = 1f;
    private boolean frameScheduled;
    private long lastFrameNanos;
    private int lastSpringStrength = ColorOs17Prefs.SPRING_NORMAL;

    // Last known live pointer coordinates in screen space (updated by InputView.dispatchTouchEvent)
    private float lastTouchScreenX = Float.NaN;
    private float lastTouchScreenY = Float.NaN;
    private long lastTouchUpdateMs;

    private DampedSpringEngine() {
    }

    public static DampedSpringEngine get() {
        return INSTANCE;
    }

    public void updateLiveTouchScreenPos(float rawX, float rawY) {
        this.lastTouchScreenX = rawX;
        this.lastTouchScreenY = rawY;
        this.lastTouchUpdateMs = SystemClock.uptimeMillis();
    }

    /**
     * Releases any key still visually pressed down (called on InputView ACTION_UP / ACTION_CANCEL).
     * Guarantees zero stuck keys even when Gboard cancels touch internally during fast typing or glide.
     */
    public void releaseAllPressed() {
        if (activeKeys.isEmpty()) return;
        boolean anyChanged = false;
        for (Map.Entry<View, KeyAnimState> entry : activeKeys.entrySet()) {
            KeyAnimState st = entry.getValue();
            if (st.pressed || st.scaleTarget < 0.999f || st.spotTarget > 0.001f || st.neighborTarget > 0.001f) {
                beginRelease(st, lastSpringStrength);
                anyChanged = true;
            }
        }
        if (anyChanged) {
            scheduleFrameIfNeeded();
        }
    }

    /**
     * Immediately resets all keys to 1.0x scale and zero glow (called on keyboard hide / detach).
     */
    public void resetAll() {
        if (activeKeys.isEmpty()) return;
        for (Map.Entry<View, KeyAnimState> entry : activeKeys.entrySet()) {
            View v = entry.getKey();
            if (v != null) {
                v.setScaleX(1.0f);
                v.setScaleY(1.0f);
                clearDrawables(v);
            }
        }
        activeKeys.clear();
        if (frameScheduled) {
            Choreographer.getInstance().removeFrameCallback(this);
            frameScheduled = false;
        }
        lastFrameNanos = 0L;
    }

    public void onKeyPress(
            View keyView,
            boolean pressed,
            boolean enableSpring,
            boolean enableSpotlight,
            boolean enableNeighborGlow,
            int springStrength) {
        if (keyView == null) return;
        durationScale = ColorOs17Prefs.animatorScale(keyView.getContext());
        if (durationScale <= 0f) {
            resetAll();
            return;
        }
        this.lastSpringStrength = springStrength;

        // Release any stale other keys that are no longer actually pressed (multi-tap / swipe safety)
        if (pressed && !activeKeys.isEmpty()) {
            for (Map.Entry<View, KeyAnimState> entry : activeKeys.entrySet()) {
                View other = entry.getKey();
                KeyAnimState ost = entry.getValue();
                if (other != null && other != keyView && ost.pressed && !other.isPressed()) {
                    beginRelease(ost, springStrength);
                }
            }
        }

        KeyAnimState state = activeKeys.get(keyView);
        if (state == null) {
            if (!pressed) {
                // Ensure view isn't left slightly scaled even if somehow untracked
                if (keyView.getScaleX() != 1f || keyView.getScaleY() != 1f) {
                    keyView.setScaleX(1f);
                    keyView.setScaleY(1f);
                }
                clearDrawables(keyView);
                return;
            }
            state = new KeyAnimState(keyView);
            activeKeys.put(keyView, state);
        }

        int w = keyView.getWidth();
        int h = keyView.getHeight();
        float density = keyView.getResources().getDisplayMetrics().density;

        state.pressed = pressed;
        state.castsLight = pressed && enableNeighborGlow;
        if (pressed) {
            state.pressStartMs = SystemClock.uptimeMillis();
        }

        if (enableSpring && w > 0 && h > 0) {
            keyView.setPivotX(w * 0.5f);
            keyView.setPivotY(h * 0.5f);
            if (pressed) {
                state.scaleTarget = computeCouiPressTargetScale(w, h, density, springStrength);
                state.scaleResponse = PRESS;
                state.scaleBounce = 0.0f;
                state.springActive = true;
            } else {
                state.scaleTarget = 1.0f;
                state.scaleResponse = springStrength == ColorOs17Prefs.SPRING_BOUNCY ? ELASTIC_RELEASE
                : springStrength == ColorOs17Prefs.SPRING_SUBTLE ? 0.19f : RELEASE;
                state.scaleBounce = springStrength == ColorOs17Prefs.SPRING_SUBTLE ? 0.10f
                        : (springStrength == ColorOs17Prefs.SPRING_BOUNCY ? 0.32f : 0.20f);
                state.springActive = true;
            }
        } else {
            state.scaleValue = 1.0f;
            state.scaleTarget = 1.0f;
            state.scaleVelocity = 0.0f;
            state.springActive = false;
            keyView.setScaleX(1.0f);
            keyView.setScaleY(1.0f);
        }

        if (enableSpotlight && w > 0 && h > 0) {
            state.maxDim = Math.max(w, h);
            state.setSpotlightDriven(true);
            if (pressed) {
                state.spotTarget = 1.0f;
                state.spotResponse = PRESS;
                // The key has to answer in the same frame as its popup, so don't fade in from nothing.
                state.spotValue = Math.max(state.spotValue, 0.7f);
                state.spotlight(state.spotValue, state.maxDim * 0.9f);
                state.spotExtinguishing = false;
                state.spotActive = true;
            } else {
                state.spotTarget = 0.0f;
                state.spotResponse = FADE;
                state.spotExtinguishing = true;
                state.spotActive = true;
            }
        } else {
            state.setSpotlightDriven(false);
            if (!pressed && state.spotValue > 0f) {
                state.spotValue = 0f;
                state.spotTarget = 0f;
                state.spotActive = false;
                state.spotlight(0f, 0f);
            }
        }

        if (enableNeighborGlow) refreshNeighbors();
        scheduleFrameIfNeeded();
    }

    private void refreshNeighbors() {
        for (Map.Entry<View, KeyAnimState> entry : activeKeys.entrySet()) {
            KeyAnimState st = entry.getValue();
            st.neighborLit = false;
            st.neighborNextTarget = 0f;
            if (st.castsLight) lightSources.add(entry.getKey());
        }
        for (int i = 0; i < lightSources.size(); i++) {
            View key = lightSources.get(i);
            if (key != null && key.getWidth() > 0 && key.getHeight() > 0) {
                triggerNeighborGlow(key, key.getWidth(), key.getHeight(), key.getResources().getDisplayMetrics().density);
            }
        }
        lightSources.clear();
        for (Map.Entry<View, KeyAnimState> entry : activeKeys.entrySet()) {
            KeyAnimState st = entry.getValue();
            if (st.neighborLit) {
                st.neighborTarget = st.neighborNextTarget;
                st.neighborResponse = PRESS;
                st.neighborActive = true;
            } else if (st.neighborTarget > 0f || st.neighborValue > 0.002f) {
                st.neighborTarget = 0f;
                st.neighborResponse = FADE;
                st.neighborActive = true;
            }
        }
    }

    private void triggerNeighborGlow(View pressedKey, int w, int h, float density) {
        pressedKey.getLocationOnScreen(keyLocScratch);
        float centerX = keyLocScratch[0] + w * 0.5f;
        float centerY = keyLocScratch[1] + h * 0.5f;

        // Use exact live finger touch point if recent and within this key; otherwise key center
        float lightScreenX = centerX;
        float lightScreenY = centerY;
        if (!Float.isNaN(lastTouchScreenX)
                && SystemClock.uptimeMillis() - lastTouchUpdateMs < 250L
                && Math.abs(lastTouchScreenX - centerX) <= w * 0.85f
                && Math.abs(lastTouchScreenY - centerY) <= h * 0.85f) {
            lightScreenX = lastTouchScreenX;
            lightScreenY = lastTouchScreenY;
        }

        // Tight neighborhood (~1-2 immediately adjacent keys) instead of sprawling across the board
        float radiusPx = 64f * density;
        neighborScratch.clear();
        ColorOs17KeyboardRuntime.collectNeighborKeyViews(
                pressedKey, lightScreenX, lightScreenY, radiusPx, neighborScratch);

        for (int i = 0, n = neighborScratch.size(); i < n; i++) {
            View neighbor = neighborScratch.get(i);
            if (neighbor == null || neighbor == pressedKey || !neighbor.isAttachedToWindow()) continue;
            neighbor.getLocationOnScreen(locScratch);
            int nw = neighbor.getWidth();
            int nh = neighbor.getHeight();
            if (nw <= 0 || nh <= 0) continue;

            // Measure from light source to the closest point on the neighbor key's bounds so
            // immediately adjacent keys (including wide spacebar/modifiers) glow brightly while
            // keys 2+ columns away stay crisp and dark!
            float closestX = Math.max(locScratch[0], Math.min(lightScreenX, locScratch[0] + nw));
            float closestY = Math.max(locScratch[1], Math.min(lightScreenY, locScratch[1] + nh));
            float dx = closestX - lightScreenX;
            float dy = closestY - lightScreenY;
            float dist = (float) Math.hypot(dx, dy);
            if (dist >= radiusPx) continue;

            float proximity = clamp01(1f - dist / radiusPx);
            float target = (float) Math.pow(proximity, 1.75) * 0.90f;
            if (target < 0.08f) continue;

            KeyAnimState nst = activeKeys.get(neighbor);
            if (nst == null) {
                nst = new KeyAnimState(neighbor);
                activeKeys.put(neighbor, nst);
            }
            if (nst.pressed || nst.neighborNextTarget >= target) continue;
            float lx = lightScreenX - locScratch[0];
            float ly = lightScreenY - locScratch[1];
            if (nst.neighborValue > 0.05f && nst.neighborRadiusPx > 1f) {
                nst.neighborLightX += (lx - nst.neighborLightX) * 0.45f;
                nst.neighborLightY += (ly - nst.neighborLightY) * 0.45f;
            } else {
                nst.neighborLightX = lx;
                nst.neighborLightY = ly;
            }
            nst.neighborRadiusPx = radiusPx * 1.15f;
            nst.neighborNextTarget = target;
            nst.neighborLit = true;
        }
        neighborScratch.clear();
    }

    private static void beginRelease(KeyAnimState st, int springStrength) {
        st.pressed = false;
        st.castsLight = false;
        st.scaleTarget = 1.0f;
        st.scaleResponse = springStrength == ColorOs17Prefs.SPRING_BOUNCY ? ELASTIC_RELEASE
                : springStrength == ColorOs17Prefs.SPRING_SUBTLE ? 0.19f : RELEASE;
        st.scaleBounce = springStrength == ColorOs17Prefs.SPRING_SUBTLE ? 0.10f
                : (springStrength == ColorOs17Prefs.SPRING_BOUNCY ? 0.32f : 0.20f);
        st.springActive = true;

        st.spotTarget = 0.0f;
        st.spotResponse = FADE;
        st.spotExtinguishing = true;
        st.spotActive = true;

        if (st.neighborTarget > 0f || st.neighborValue > 0.002f) {
            st.neighborTarget = 0.0f;
            st.neighborResponse = FADE;
            st.neighborActive = true;
        }
    }

    public void updateHotspot(View keyView, float x, float y) {
        if (keyView == null) return;
        propagateHotspot(keyView, x, y);
    }

    private static float computeCouiPressTargetScale(int width, int height, float density, int strength) {
        float target = width >= 64 * density || width > 1.4f * height ? 0.96f : 0.94f;
        float delta = 1f - target;
        if (strength == ColorOs17Prefs.SPRING_SUBTLE) {
            delta *= 0.62f;
        } else if (strength == ColorOs17Prefs.SPRING_BOUNCY) {
            delta *= 1.30f;
        }
        return Math.max(0.85f, Math.min(0.985f, 1f - delta));
    }

    private void scheduleFrameIfNeeded() {
        if (!frameScheduled && !activeKeys.isEmpty()) {
            frameScheduled = true;
            lastFrameNanos = System.nanoTime();
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        frameScheduled = false;
        float dt = lastFrameNanos == 0L
                ? (1f / 90f)
                : Math.min(0.35f, Math.max(0.004f, (frameTimeNanos - lastFrameNanos) / 1_000_000_000f));
        dt = Math.min(0.25f, dt / durationScale);
        lastFrameNanos = frameTimeNanos;
        boolean moving = false;
        boolean lightsChanged = false;
        long nowMs = SystemClock.uptimeMillis();

        Iterator<Map.Entry<View, KeyAnimState>> it = activeKeys.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, KeyAnimState> entry = it.next();
            View view = entry.getKey();
            KeyAnimState st = entry.getValue();
            if (view == null || !view.isAttachedToWindow() || view.getVisibility() != View.VISIBLE) {
                if (view != null) {
                    view.setScaleX(1f);
                    view.setScaleY(1f);
                    clearDrawables(view);
                }
                lightsChanged |= st.castsLight;
                it.remove();
                continue;
            }

            // Watchdog: if Gboard cleared pressed state internally without calling setPressed(false),
            // detect it immediately on the very next frame and spring smoothly back to 1.0x!
            if (st.pressed && !view.isPressed() && (nowMs - st.pressStartMs) > 24L) {
                lightsChanged |= st.castsLight;
                beginRelease(st, lastSpringStrength);
            }

            if (st.springActive) {
                stepSpring(st, dt);
                view.setScaleX(st.scaleValue);
                view.setScaleY(st.scaleValue);
            }

            if (st.spotActive) {
                stepSpotlight(st, dt);
                float baseR = st.maxDim * 0.36f;
                float endR = st.maxDim * 1.15f;
                float radius = baseR + (endR - baseR) * st.spotValue
                        + (st.spotExtinguishing && st.spotValue > 0f ? endR * 0.55f * (1f - st.spotValue) : 0f);
                st.spotlight(st.spotValue, radius);
            }

            if (st.neighborActive) {
                stepNeighborGlow(st, dt);
                st.neighbor(st.neighborValue, st.neighborLightX, st.neighborLightY, st.neighborRadiusPx);
            }

            moving |= st.springActive || st.spotActive || st.neighborActive;
            boolean atRest = !st.pressed
                    && !st.springActive
                    && !st.spotActive
                    && !st.neighborActive
                    && Math.abs(st.scaleValue - 1f) < 0.003f
                    && st.spotValue < 0.004f
                    && st.neighborValue < 0.004f;
            if (atRest) {
                view.setScaleX(1f);
                view.setScaleY(1f);
                st.spotlight(0f, 0f);
                st.neighbor(0f, 0f, 0f, 0f);
                it.remove();
            }
        }

        if (lightsChanged) refreshNeighbors();
        if (moving || lightsChanged) {
            frameScheduled = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private static void stepSpring(KeyAnimState st, float dt) {
        int steps = Math.max(1, (int) Math.ceil(dt * 240f));
        float subDt = dt / steps;
        float omega = (float) (2.0 * Math.PI / Math.max(0.05f, st.scaleResponse));
        float stiffness = omega * omega;
        float damping = 2f * (1f - st.scaleBounce) * omega;

        for (int i = 0; i < steps; i++) {
            float disp = st.scaleValue - st.scaleTarget;
            float accel = -stiffness * disp - damping * st.scaleVelocity;
            st.scaleVelocity += accel * subDt;
            st.scaleValue += st.scaleVelocity * subDt;
        }

        if (Math.abs(st.scaleValue - st.scaleTarget) < 0.0008f
                && Math.abs(st.scaleVelocity) < 0.008f) {
            st.scaleValue = st.scaleTarget;
            st.scaleVelocity = 0f;
            st.springActive = false;
        }
    }

    private static void stepSpotlight(KeyAnimState st, float dt) {
        int steps = Math.max(1, (int) Math.ceil(dt * 240f));
        float subDt = dt / steps;
        float omega = (float) (2.0 * Math.PI / Math.max(0.05f, st.spotResponse));
        float stiffness = omega * omega;
        float damping = 2f * omega;

        for (int i = 0; i < steps; i++) {
            float disp = st.spotValue - st.spotTarget;
            float accel = -stiffness * disp - damping * st.spotVelocity;
            st.spotVelocity += accel * subDt;
            st.spotValue = clamp01(st.spotValue + st.spotVelocity * subDt);
        }

        if (Math.abs(st.spotValue - st.spotTarget) < 0.004f
                && Math.abs(st.spotVelocity) < 0.02f) {
            st.spotValue = st.spotTarget;
            st.spotVelocity = 0f;
            st.spotActive = false;
        }
    }

    private static void stepNeighborGlow(KeyAnimState st, float dt) {
        int steps = Math.max(1, (int) Math.ceil(dt * 240f));
        float subDt = dt / steps;
        float omega = (float) (2.0 * Math.PI / Math.max(0.05f, st.neighborResponse));
        float stiffness = omega * omega;
        float damping = 2f * omega;

        for (int i = 0; i < steps; i++) {
            float disp = st.neighborValue - st.neighborTarget;
            float accel = -stiffness * disp - damping * st.neighborVelocity;
            st.neighborVelocity += accel * subDt;
            st.neighborValue = clamp01(st.neighborValue + st.neighborVelocity * subDt);
        }

        if (Math.abs(st.neighborValue - st.neighborTarget) < 0.004f
                && Math.abs(st.neighborVelocity) < 0.02f) {
            st.neighborValue = st.neighborTarget;
            st.neighborVelocity = 0f;
            st.neighborActive = false;
        }
    }

    private static void clearDrawables(View root) {
        clearDrawable(root.getBackground());
        if (root instanceof ImageView img) clearDrawable(img.getDrawable());
        if (root instanceof ViewGroup group) {
            for (int i = 0, c = group.getChildCount(); i < c; i++) {
                View child = group.getChildAt(i);
                clearDrawable(child.getBackground());
                if (child instanceof ImageView img) clearDrawable(img.getDrawable());
            }
        }
    }

    private static void clearDrawable(Drawable d) {
        if (d instanceof CouiGlassKeyDrawable glass) {
            glass.clearDynamicEffects();
        } else if (d instanceof CouiActionKeyDrawable action) {
            action.clearDynamicEffects();
        }
    }

    private static void updateDrawableSpotlight(Drawable d, float progress, float radiusPx) {
        if (d instanceof CouiGlassKeyDrawable glass) {
            glass.setSpotlightState(progress, radiusPx);
        } else if (d instanceof CouiActionKeyDrawable action) {
            action.setSpotlightState(progress, radiusPx);
        }
    }

    private static void updateDrawableNeighbor(
            Drawable d,
            float progress,
            float lx,
            float ly,
            float radiusPx) {
        if (d instanceof CouiGlassKeyDrawable glass) {
            glass.setNeighborGlowState(progress, lx, ly, radiusPx);
        } else if (d instanceof CouiActionKeyDrawable action) {
            action.setNeighborGlowState(progress, lx, ly, radiusPx);
        }
    }

    private static void propagateHotspot(View root, float x, float y) {
        setDrawableHotspot(root.getBackground(), x, y);
        if (root instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                View child = group.getChildAt(i);
                float cx = x - child.getLeft();
                float cy = y - child.getTop();
                setDrawableHotspot(child.getBackground(), cx, cy);
                if (child instanceof ImageView img) {
                    setDrawableHotspot(img.getDrawable(), cx, cy);
                }
                if (child instanceof ViewGroup subGroup) {
                    for (int j = 0, sc = subGroup.getChildCount(); j < sc; j++) {
                        View grand = subGroup.getChildAt(j);
                        float gx = cx - grand.getLeft();
                        float gy = cy - grand.getTop();
                        setDrawableHotspot(grand.getBackground(), gx, gy);
                        if (grand instanceof ImageView img2) {
                            setDrawableHotspot(img2.getDrawable(), gx, gy);
                        }
                    }
                }
            }
        }
    }

    private static void setDrawableHotspot(Drawable d, float x, float y) {
        if (d instanceof CouiGlassKeyDrawable glass) {
            glass.setHotspotCoords(x, y);
        } else if (d instanceof CouiActionKeyDrawable action) {
            action.setHotspotCoords(x, y);
        }
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static final class KeyAnimState {
        private final List<Layer> layers = new ArrayList<>(2);
        boolean castsLight;

        KeyAnimState(View root) {
            collect(root, 0, 0, 0);
        }

        private void collect(View view, int x, int y, int depth) {
            add(view.getBackground(), x, y);
            if (view instanceof ImageView image) add(image.getDrawable(), x, y);
            if (depth < 2 && view instanceof ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    collect(child, x + child.getLeft(), y + child.getTop(), depth + 1);
                }
            }
        }

        private void add(Drawable d, int x, int y) {
            if (d instanceof CouiGlassKeyDrawable || d instanceof CouiActionKeyDrawable) {
                layers.add(new Layer(d, x, y));
            }
        }

        void spotlight(float value, float radius) {
            for (int i = 0; i < layers.size(); i++) {
                updateDrawableSpotlight(layers.get(i).drawable, value, radius);
            }
        }

        void setSpotlightDriven(boolean driven) {
            for (int i = 0; i < layers.size(); i++) {
                Drawable d = layers.get(i).drawable;
                if (d instanceof CouiGlassKeyDrawable glass) {
                    glass.setSpotlightDriven(driven);
                } else if (d instanceof CouiActionKeyDrawable action) {
                    action.setSpotlightDriven(driven);
                }
            }
        }

        void neighbor(float value, float x, float y, float radius) {
            for (int i = 0; i < layers.size(); i++) {
                Layer layer = layers.get(i);
                updateDrawableNeighbor(layer.drawable, value, x - layer.x, y - layer.y, radius);
            }
        }

        private static final class Layer {
            final Drawable drawable;
            final int x, y;

            Layer(Drawable drawable, int x, int y) {
                this.drawable = drawable;
                this.x = x;
                this.y = y;
            }
        }

        boolean pressed;
        long pressStartMs;

        float scaleValue = 1.0f;
        float scaleVelocity = 0.0f;
        float scaleTarget = 1.0f;
        float scaleResponse = PRESS;
        float scaleBounce = 0.0f;
        boolean springActive;

        float spotValue = 0.0f;
        float spotVelocity = 0.0f;
        float spotTarget = 0.0f;
        float spotResponse = PRESS;
        boolean spotExtinguishing;
        boolean spotActive;
        float maxDim = 96f;

        float neighborValue = 0.0f;
        float neighborVelocity = 0.0f;
        float neighborTarget = 0.0f;
        float neighborNextTarget = 0.0f;
        boolean neighborLit;
        float neighborResponse = PRESS;
        float neighborLightX;
        float neighborLightY;
        float neighborRadiusPx;
        boolean neighborActive;
    }
}
