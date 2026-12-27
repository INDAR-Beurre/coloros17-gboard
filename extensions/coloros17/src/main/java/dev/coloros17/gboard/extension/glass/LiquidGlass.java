package dev.coloros17.gboard.extension.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewParent;
import android.widget.ImageView;

import androidx.annotation.RequiresApi;

import java.lang.ref.WeakReference;

import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;

/**
 * Optical Liquid Glass renderer for every Gboard key, pill, chip, popup, and panel surface.
 *
 * <p>Supports two authentic Liquid Glass modes:
 * <ul>
 *   <li><b>Picture Refraction Mode</b> (Panta-Morphe / Glisse / bilalgursen optical lens):
 *       bends a sharp or subtly blurred high-resolution artwork or user photo along each key's
 *       curved bezel with RGB chromatic dispersion, per-key WCAG adaptive contrast milk, directional
 *       specular glass rims, touch glow, and smooth top/bottom AGSL mist gradients.</li>
 *   <li><b>Live Backdrop Mode (iOS 26 style)</b>: sits over Android's real live cross-window
 *       backdrop blur ({@code BackgroundBlurDrawable}) and renders floating crystal-clear specular
 *       glass keys with dual-sided Fresnel edge highlights, subtle dome sheen, touch bloom, and
 *       soft elevation shadows — letting the live blurred app behind the keyboard shine through.</li>
 * </ul>
 *
 * <p>Adapted from Panta-Morphe's Glass.java (GPL-3.0, github.com/nanbeimerco/Panta-Morphe),
 * building on glisse, bilalgursen/liquid-glass, unzoid/liquid-glass, and Glass-HQ/liquid-glass (MIT).
 * See NOTICE.
 */
public final class LiquidGlass {
    private static final String TAG = "ColorOs17Glass";
    /** Higher-res picture ceiling so refracted bevels stay razor-sharp. */
    private static final int MAX_WIDTH = 1080;
    /** Grid step (px) for per-key adaptive readability checks. */
    private static final int TINY = 16;
    /** Tile size (dp) for the ground mist readability veil. */
    private static final int TINT_GRID_DP = 14;

    /**
     * Exact Panta-Morphe / Glisse optical lens refraction shader (no destructive global brightness clamp!).
     * Uses per-key adaptive {@code milk.a} computed from the real picture behind each key, or the user's
     * manual glass tone, plus real chromatic dispersion, dome magnification, specular rim, and touch glow.
     */
    private static final String PICTURE_SHADER = ""
            + "uniform shader pic;\n"
            + "uniform float2 org;\n"
            + "uniform float4 box;\n"
            + "uniform float radius, px, bezel, bend, fringe, shine, glowBase, touchTint, vibrancy, magnify, room, alpha;\n"
            + "uniform float4 milk, touch;\n"
            + "half4 main(float2 p) {\n"
            + "  float2 h = (box.zw - box.xy) * .5, q = p - (box.xy + box.zw) * .5;\n"
            + "  float2 s = float2(q.x < 0. ? -1. : 1., q.y < 0. ? -1. : 1.);\n"
            + "  float2 w = abs(q) - h + radius;\n"
            + "  float d = min(max(w.x, w.y), 0.) + length(max(w, 0.)) - radius;\n"
            + "  if (d > room) return half4(0.);\n"
            // Smooth outward normal: flat along edges, turning continuously around corners
            + "  float2 v = max(abs(q) - h + min(max(radius, bezel), min(h.x, h.y)), 0.);\n"
            + "  float2 n = v * s / max(length(v), .001);\n"
            + "  float t = clamp(1. + d / bezel, 0., 1.);\n"
            + "  float2 at = p + org - q * magnify;\n"
            + "  float2 go = n * bend * (1. - sqrt(1. - t * t * .985));\n"
            + "  half3 c;\n"
            + "  SAMPLE\n"
            + "  half l = dot(c, half3(.299, .587, .114));\n"
            + "  c = clamp(mix(half3(l), c, vibrancy), 0., 1.);\n"
            + "  c = mix(c, milk.rgb, milk.a);\n"
            // Directional specular rim from upper-left + softer exit highlight on opposite rim
            + "  float lit = dot(n, float2(-.51, -.86));\n"
            + "  float line = smoothstep(-2.0 * px, -.45 * px, d);\n"
            + "  float rim = lit > 0. ? .20 + .64 * lit * lit : .11 + .36 * lit * lit;\n"
            + "  c += shine * line * rim + shine * .11 * t * t * t * lit;\n"
            // Interactive finger light bloom (brightens both interior and curved rim)
            + "  float2 f = p - touch.xy;\n"
            + "  float near = touch.z * exp(-dot(f, f) / (touch.w * touch.w));\n"
            + "  c += near * (glowBase + (.92 - glowBase) * t * t * t) * mix(half3(1.), c + .25, touchTint);\n"
            + "  float in_ = clamp(.5 - d, 0., 1.);\n"
            + "  float shade = .22 * exp(-max(d, 0.) / (2.3 * px)) * clamp(.55 - .45 * lit, 0., 1.);\n"
            + "  return half4(half3(clamp(c, 0., 1.)) * in_, in_ + (1. - in_) * shade * smoothstep(room, .52 * room, d)) * alpha;\n"
            + "}\n";

    private static final String SPLIT = "c.g = pic.eval(at - go).g;\n"
            + "  c.r = pic.eval(at - go * (1. + fringe)).r;\n"
            + "  c.b = pic.eval(at - go * (1. - fringe)).b;";
    private static final String PLAIN = "c = pic.eval(at - go * (1. + fringe * 0.)).rgb;";

    /**
     * iOS 26 Live Translucent Liquid Glass shader for keys floating over Android's real live
     * cross-window backdrop blur ({@code BackgroundBlurDrawable}).
     * Keeps the key interior airy and transparent so the live blurred app shines through, while
     * painting crisp Apple-style dual-edge Fresnel specular rims, a curved top caustic sheen,
     * interactive touch bloom, and a clean elevation shadow.
     */
    private static final String LIVE_SHADER = ""
            + "uniform float4 box;\n"
            + "uniform float radius, px, bezel, shine, darkMode, room, alpha;\n"
            + "uniform float4 fill, touch;\n"
            + "half4 main(float2 p) {\n"
            + "  float2 h = (box.zw - box.xy) * .5, q = p - (box.xy + box.zw) * .5;\n"
            + "  float2 s = float2(q.x < 0. ? -1. : 1., q.y < 0. ? -1. : 1.);\n"
            + "  float2 w = abs(q) - h + radius;\n"
            + "  float d = min(max(w.x, w.y), 0.) + length(max(w, 0.)) - radius;\n"
            + "  if (d > room) return half4(0.);\n"
            + "  float2 v = max(abs(q) - h + min(max(radius, bezel), min(h.x, h.y)), 0.);\n"
            + "  float2 n = v * s / max(length(v), .001);\n"
            + "  float t = clamp(1. + d / bezel, 0., 1.);\n"
            + "  float lit = dot(n, float2(-.48, -.88));\n"
            // Curved optical dome sheen: gentle overhead light falloff across the key face
            + "  float yNorm = clamp(0.5 - q.y / max(2. * h.y, 1.), 0., 1.);\n"
            + "  float caustic = pow(t, 2.6) * (0.14 * max(lit, 0.) + 0.05 * max(-lit, 0.)) * shine;\n"
            + "  float edgeLine = smoothstep(-2.1 * px, -.38 * px, d);\n"
            + "  float specTop = lit > 0. ? (.26 + .74 * lit * lit) : (.10 + .34 * lit * lit);\n"
            + "  float rimBoost = edgeLine * specTop * shine * (darkMode > .5 ? .58 : .95);\n"
            // Subtle bottom internal refraction line (iOS 26 liquid-glass thickness cue)
            + "  float innerRim = smoothstep(-3.4 * px, -1.6 * px, d) * smoothstep(-.2 * px, -1.4 * px, d) * (darkMode > .5 ? .10 : .16) * shine;\n"
            // Touch bloom
            + "  float2 f = p - touch.xy;\n"
            + "  float near = touch.z * exp(-dot(f, f) / (touch.w * touch.w));\n"
            + "  float bloom = near * (.28 + .42 * t * t * t);\n"
            // Premultiplied translucent glass output
            + "  float baseA = clamp(fill.a + (yNorm - 0.5) * (darkMode > .5 ? .05 : .08), 0.02, 0.96);\n"
            + "  half3 baseRgb = half3(fill.rgb) * baseA;\n"
            + "  half3 specRgb = half3(1.0, 1.0, 1.0) * (rimBoost + caustic + innerRim + bloom);\n"
            + "  float outA = clamp(baseA + rimBoost * .85 + caustic * .55 + innerRim * .5 + bloom * .45, 0., 1.);\n"
            + "  half3 outRgb = clamp(baseRgb + specRgb, 0., 1.);\n"
            + "  float in_ = clamp(.5 - d, 0., 1.);\n"
            + "  float shadeA = (darkMode > .5 ? .24 : .12) * exp(-max(d, 0.) / (2.4 * px)) * clamp(.55 - .45 * lit, 0., 1.) * smoothstep(room, .50 * room, d);\n"
            + "  return half4(outRgb * in_, in_ * outA + (1. - in_) * shadeA) * alpha;\n"
            + "}\n";

    /** Panta-Morphe's dual-end AGSL mist shader for the toolbar/suggestion strip and bottom nav bar. */
    private static final String MIST_SHADER = ""
            + "uniform shader calm, tint, low, lowTint;\n"
            + "uniform float2 org, line;\n"
            + "uniform float3 foot;\n"
            + "uniform float open;\n"
            + "half4 main(float2 p) {\n"
            + "  float2 q = p + org;\n"
            + "  half4 t = tint.eval(q);\n"
            + "  half3 c = t.rgb + calm.eval(q).rgb * (1. - t.a);\n"
            + "  float a = max(open, line.x > 0. ? (1. - smoothstep(line.x, line.x + line.y, q.y)) : 0.);\n"
            + "  float b = foot.z * smoothstep(foot.x - foot.y, foot.x, q.y) * (1. - a);\n"
            + "  if (b <= 0.) return half4(c * a, a);\n"
            + "  half4 u = lowTint.eval(q);\n"
            + "  half3 e = u.rgb + low.eval(q).rgb * (1. - u.a);\n"
            + "  return half4(c * a + e * b, a + b);\n"
            + "}\n";

    // Main-thread state
    private static Look look;
    private static Look paintedLook;
    private static Bitmap sharp, lens, popLens, calm, low, topTint, lowTint;
    private static BitmapShader sharpShader, lensShader, popLensShader, calmShader, lowShader, topTintShader, lowTintShader;
    private static int[] tiny, popTiny;
    private static int tinyW, tinyH;
    private static int width, height, below;
    private static int average = 0xFF1B1F2E;
    private static WeakReference<View> panel = new WeakReference<>(null);
    private static Object splitShader, plainShader, popSplitShader, popPlainShader, liveShader, mistShader;
    private static boolean shaderFailed;

    private static final Paint GLASS = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint FLAT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint RIM = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF BOX = new RectF();
    private static final Matrix MATRIX = new Matrix();
    private static final float[] ORIGIN = new float[2];
    private static final int[] HERE = new int[2], THERE = new int[2];

    private LiquidGlass() {
    }

    /** Complete immutable snapshot of all Liquid Glass optical and framing parameters. */
    public record Look(
            String picture,
            int photoStamp,
            boolean live,
            int kind,
            int inkMode,
            int letterColor,
            boolean lightInk,
            float glassTone,   // -1..+1 (custom glass tint when inkMode == INK_CUSTOM)
            float zoom,        // 1..3
            float panX,        // 0..1
            float panY,        // 0..1
            float dim,         // 0..0.8
            float bend,        // 0..2
            float rim,         // 0.3..2
            float blur,        // 0..1
            float fringe,      // 0..1
            float milk,        // 0..0.8
            float vibrancy,    // 0.5..1.8
            float magnify,     // 0..0.15
            float shine,       // 0..2
            float glow,        // 0..2
            float pull,        // 0..2
            int topMist,       // 0..28
            int topFade,       // 0..90 dp
            int lowMist,       // 0..28
            int lowFade,       // 0..90 dp
            int popMist,       // 0..28
            int popBlur,       // 0..28
            int liveBlurPx,    // 0..96 px (Live Glass mode)
            float liveTint,    // 0..0.8 (Live Glass panel tint)
            int tier) {

        boolean samePicture(Look o) {
            return o != null
                    && live == o.live
                    && picture.equals(o.picture)
                    && photoStamp == o.photoStamp
                    && letterColor == o.letterColor
                    && inkMode == o.inkMode
                    && Math.abs(glassTone - o.glassTone) < 0.005f
                    && Math.abs(zoom - o.zoom) < 0.005f
                    && Math.abs(panX - o.panX) < 0.005f
                    && Math.abs(panY - o.panY) < 0.005f
                    && Math.abs(dim - o.dim) < 0.005f
                    && Math.abs(blur - o.blur) < 0.005f
                    && topMist == o.topMist
                    && lowMist == o.lowMist
                    && popBlur == o.popBlur;
        }
    }

    // ---------------------------------------------------------------- picture preparation

    /** Prepares the refracting background buffers for the current keyboard dimensions. */
    public static void prepare(Context context, View root, int under, Look wanted, float density) {
        panel = new WeakReference<>(root);
        look = wanted;
        if (wanted == null) return;
        if (wanted.live) {
            releaseBitmapsOnly();
            average = wanted.lightInk ? 0xFF141821 : 0xFFF2F5FA;
            return;
        }
        int w = root.getWidth(), h = root.getHeight() + under;
        if (w <= 0 || h <= 0) return;
        boolean fits = sharp != null && w == width && h <= height && h > height * 0.6f;
        below = under;
        if (fits && wanted.samePicture(paintedLook)) return;
        width = w;
        if (!fits) height = Math.round(h * 1.08f);
        try {
            paint(context, wanted, density);
            paintedLook = wanted;
        } catch (RuntimeException | OutOfMemoryError failure) {
            Log.w(TAG, "picture", failure);
            release();
        }
    }

    private static void paint(Context context, Look l, float density) {
        long start = SystemClock.uptimeMillis();
        float s = Math.min(1f, MAX_WIDTH / (float) width);
        int w = Math.max(8, Math.round(width * s));
        int h = Math.max(8, Math.round(height * s));
        Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(full);
        canvas.drawColor(0xFF1D2230);
        Bitmap src = GlassPictures.load(context, l.picture, 2000);
        if (src != null) {
            float scale = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight()) * l.zoom;
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate((w - src.getWidth() * scale) * l.panX, (h - src.getHeight() * scale) * l.panY);
            canvas.drawBitmap(src, m, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        }
        if (l.dim > 0.001f) {
            canvas.drawColor(Math.round(l.dim * 255f) << 24);
        }

        // Exact Panta blur curve: Clear mode (blur=0.06) produces radius < 0.7px -> 100% SHARP crystal lens!
        float effDensity = density * s;
        Bitmap softBmp = blurred(full, l.blur * l.blur * 18f * effDensity);
        Bitmap popSoftBmp = blurred(full, l.popBlur * effDensity * 1.5f);
        Bitmap calmBmp = blurred(full, l.topMist * effDensity * 1.7f);
        Bitmap lowBmp = l.lowMist == l.topMist ? calmBmp : blurred(full, l.lowMist * effDensity * 1.7f);

        // Tiny readability grid for per-key adaptive contrast
        tinyW = Math.max(2, (w + TINY - 1) / TINY);
        tinyH = Math.max(2, (h + TINY - 1) / TINY);
        tiny = samplePixels(softBmp, tinyW, tinyH);
        popTiny = popSoftBmp == softBmp ? tiny : samplePixels(popSoftBmp, tinyW, tinyH);
        average = GlassTone.mean(tiny);

        // Per-tile readability tint maps for top & bottom ground mist
        Bitmap topTintBmp = buildTintBitmap(calmBmp, w, h, effDensity, l);
        Bitmap lowTintBmp = lowBmp == calmBmp ? topTintBmp : buildTintBitmap(lowBmp, w, h, effDensity, l);

        sharp = upload(full);
        lens = softBmp == full ? sharp : upload(softBmp);
        popLens = popSoftBmp == full ? sharp : (popSoftBmp == softBmp ? lens : upload(popSoftBmp));
        calm = calmBmp == full ? sharp : upload(calmBmp);
        low = lowBmp == calmBmp ? calm : (lowBmp == full ? sharp : upload(lowBmp));
        topTint = upload(topTintBmp);
        lowTint = lowTintBmp == topTintBmp ? topTint : upload(lowTintBmp);

        sharpShader = makeShader(sharp, Shader.TileMode.MIRROR);
        lensShader = lens == sharp ? sharpShader : makeShader(lens, Shader.TileMode.MIRROR);
        popLensShader = popLens == lens ? lensShader : makeShader(popLens, Shader.TileMode.MIRROR);
        calmShader = makeShader(calm, Shader.TileMode.CLAMP);
        lowShader = low == calm ? calmShader : makeShader(low, Shader.TileMode.CLAMP);
        topTintShader = makeShader(topTint, Shader.TileMode.CLAMP);
        lowTintShader = lowTint == topTint ? topTintShader : makeShader(lowTint, Shader.TileMode.CLAMP);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) bindShaders();
        Log.d(TAG, "picture " + l.picture + " " + w + "x" + h + " in " + (SystemClock.uptimeMillis() - start) + " ms");
    }

    /** Exact Panta downscaled Gaussian-like blur; returns {@code from} untouched when radius < 0.7px. */
    private static Bitmap blurred(Bitmap from, float radiusPx) {
        if (radiusPx < 0.7f) return from;
        int w = from.getWidth(), h = from.getHeight();
        int k = Math.max(1, Math.min(8, Math.round(radiusPx / 5f)));
        int bw = Math.max(4, (w + k - 1) / k);
        int bh = Math.max(4, (h + k - 1) / k);
        Bitmap small = Bitmap.createScaledBitmap(from, bw, bh, true);
        int[] px = new int[bw * bh];
        small.getPixels(px, 0, bw, 0, 0, bw, bh);
        GlassTone.blur(px, bw, bh, Math.max(1, Math.round(radiusPx / k / 1.7f)));
        return Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888);
    }

    private static int[] samplePixels(Bitmap bmp, int tw, int th) {
        Bitmap s = Bitmap.createScaledBitmap(bmp, tw, th, true);
        int[] px = new int[tw * th];
        s.getPixels(px, 0, tw, 0, 0, tw, th);
        return px;
    }

    private static Bitmap buildTintBitmap(Bitmap surface, int w, int h, float effDensity, Look l) {
        if (l.inkMode == ColorOs17Prefs.INK_CUSTOM) {
            int milk = GlassTone.milkColor(l.glassTone < 0f);
            int a = Math.round(Math.abs(l.glassTone) * 0.85f * 255f);
            int col = (milk & 0x00FFFFFF) | (a << 24);
            Bitmap b = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
            b.eraseColor(col);
            return b;
        }
        int step = Math.max(1, Math.round(TINT_GRID_DP * effDensity));
        int tw = Math.max(2, w / step);
        int th = Math.max(2, h / step);
        int[] px = samplePixels(surface, tw, th);
        int[] tinted = GlassTone.tintMap(px, tw, th, l.letterColor);
        return Bitmap.createBitmap(tinted, tw, th, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap upload(Bitmap bitmap) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return bitmap;
        try {
            Bitmap gpu = bitmap.copy(Bitmap.Config.HARDWARE, false);
            if (gpu != null) return gpu;
        } catch (RuntimeException ignored) {
        }
        return bitmap;
    }

    private static BitmapShader makeShader(Bitmap bitmap, Shader.TileMode tile) {
        BitmapShader shader = new BitmapShader(bitmap, tile, tile);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        }
        place(shader, bitmap, 0, 0);
        return shader;
    }

    private static void place(BitmapShader shader, Bitmap bitmap, float ox, float oy) {
        MATRIX.setScale(width / (float) bitmap.getWidth(), height / (float) bitmap.getHeight());
        MATRIX.postTranslate(-ox, -oy);
        shader.setLocalMatrix(MATRIX);
    }

    private static void releaseBitmapsOnly() {
        sharp = lens = popLens = calm = low = topTint = lowTint = null;
        sharpShader = lensShader = popLensShader = calmShader = lowShader = topTintShader = lowTintShader = null;
        tiny = popTiny = null;
        paintedLook = null;
    }

    /** Frees all cached GPU textures and shaders when switching away from Liquid Glass. */
    public static void release() {
        releaseBitmapsOnly();
        splitShader = plainShader = popSplitShader = popPlainShader = liveShader = mistShader = null;
    }

    public static int average() {
        return average;
    }

    public static Look currentLook() {
        return look;
    }

    // ---------------------------------------------------------------- coordinate mapping

    private static float[] origin(View host) {
        View root = panel.get();
        ORIGIN[0] = ORIGIN[1] = 0;
        if (root == null || host == null) return ORIGIN;
        float x = 0, y = 0;
        View at = host;
        while (at != root) {
            x += at.getLeft();
            y += at.getTop();
            ViewParent parent = at.getParent();
            if (!(parent instanceof View next)) {
                at = null;
                break;
            }
            x -= next.getScrollX();
            y -= next.getScrollY();
            at = next;
        }
        if (at == null) {
            host.getLocationOnScreen(HERE);
            root.getLocationOnScreen(THERE);
            x = HERE[0] - THERE[0];
            y = HERE[1] - THERE[1];
        }
        ORIGIN[0] = x;
        ORIGIN[1] = height - below - root.getHeight() + y;
        return ORIGIN;
    }

    // ---------------------------------------------------------------- key drawing

    /**
     * Draws one Liquid Glass key, pill, chip, popup, or action button.
     *
     * @param explicitTint non-zero ARGB to override adaptive milk (used for Enter/action key or activated keys)
     * @param isPopup      true for popup bubbles/menus (uses popup blur buffer)
     * @param isModifier   true for modifier/function keys (subtle extra depth)
     */
    public static void draw(
            Canvas canvas,
            Drawable owner,
            float dx,
            float dy,
            float w,
            float h,
            float radius,
            float density,
            int explicitTint,
            boolean isPopup,
            boolean isModifier,
            float press,
            float touchX,
            float touchY,
            int alpha) {
        Look l = look;
        float r = Math.min(radius, Math.min(w, h) * 0.5f);
        BOX.set(0, 0, w, h);
        if (l == null) {
            drawFallbackSolid(canvas, r, explicitTint != 0 ? explicitTint : 0xCC222630, alpha);
            return;
        }

        // Mode 1: iOS 26 Live Backdrop Liquid Glass (floating specular glass over live window blur)
        if (l.live) {
            int fillColor = resolveLiveFill(l, explicitTint, isPopup, isModifier);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && l.tier != ColorOs17Prefs.TIER_SOLID
                    && !shaderFailed
                    && canvas.isHardwareAccelerated()) {
                try {
                    drawLiveGlass(canvas, w, h, r, density, fillColor, press * l.glow, touchX, touchY, alpha, l);
                    return;
                } catch (RuntimeException failure) {
                    shaderFailed = true;
                    Log.w(TAG, "live shader", failure);
                }
            }
            drawLiveFallback(canvas, h, r, density, fillColor, press * l.glow, alpha, l);
            return;
        }

        // Mode 2: Picture Refraction Liquid Glass (Panta-Morphe / Glisse AGSL lens)
        View host = owner.getCallback() instanceof View v ? v : null;
        if (lens == null || host == null || !canvas.isHardwareAccelerated()) {
            int fallbackFill = explicitTint != 0 ? explicitTint
                    : GlassTone.mix(GlassTone.readable(average, l.lightInk), GlassTone.milkColor(l.lightInk), Math.max(0.24f, l.milk));
            drawFallbackSolid(canvas, r, fallbackFill, alpha);
            return;
        }

        float[] at = origin(host);
        float ox = at[0] + dx, oy = at[1] + dy;
        if (host instanceof ImageView image && image.getDrawable() == owner) {
            ox += image.getPaddingLeft();
            oy += image.getPaddingTop();
        }

        int milkRgb;
        float dense;
        if (explicitTint != 0) {
            milkRgb = explicitTint;
            dense = Color.alpha(explicitTint) / 255f;
        } else {
            milkRgb = resolvePlainMilkColor(l);
            dense = resolveAdaptiveDensity(l, ox, oy, w, h, isPopup, isModifier);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && l.tier != ColorOs17Prefs.TIER_SOLID
                && !shaderFailed) {
            try {
                drawPictureGlass(canvas, ox, oy, w, h, r, density, milkRgb, dense, isPopup,
                        press * l.glow, touchX, touchY, alpha, l);
                return;
            } catch (RuntimeException failure) {
                shaderFailed = true;
                Log.w(TAG, "picture shader", failure);
            }
        }
        drawPictureFallback(canvas, ox, oy, h, r, density, milkRgb, dense, press * l.glow, alpha, l);
    }

    private static int resolvePlainMilkColor(Look l) {
        if (l.inkMode == ColorOs17Prefs.INK_CUSTOM) {
            return GlassTone.milkColor(l.glassTone < 0f);
        }
        return GlassTone.milkColor(l.lightInk);
    }

    private static float resolveAdaptiveDensity(Look l, float ox, float oy, float w, float h,
            boolean isPopup, boolean isModifier) {
        if (l.inkMode == ColorOs17Prefs.INK_CUSTOM) {
            float base = Math.abs(l.glassTone) * 0.90f;
            return isPopup ? Math.max(0.45f, base) : Math.min(0.92f, base + (isModifier ? 0.05f : 0f));
        }
        float least = l.milk + (isModifier ? 0.05f : 0f);
        if (isPopup) least = Math.max(least, 0.32f);
        int[] grid = isPopup ? popTiny : tiny;
        if (grid == null || width <= 0 || height <= 0) return Math.max(least, 0.22f);
        float sx = tinyW / (float) width;
        float sy = tinyH / (float) height;
        float gl = ox * sx, gt = oy * sy, gr = (ox + w) * sx, gb = (oy + h) * sy;
        boolean wide = w > h * 2.2f;
        return wide
                ? GlassTone.milkForLong(grid, tinyW, tinyH, gl, gt, gr, gb, l.letterColor, least)
                : GlassTone.milkFor(grid, tinyW, tinyH, gl, gt, gr, gb, l.letterColor, least);
    }

    private static int resolveLiveFill(Look l, int explicitTint, boolean isPopup, boolean isModifier) {
        if (explicitTint != 0) return explicitTint;
        if (l.inkMode == ColorOs17Prefs.INK_CUSTOM) {
            int base = l.glassTone < 0f ? 0x10131A : 0xFFFFFF;
            float a = Math.max(0.08f, Math.min(0.88f, Math.abs(l.glassTone) * 0.80f + (isModifier ? 0.08f : 0f)));
            if (isPopup) a = Math.max(a, 0.82f);
            return base | (Math.round(a * 255f) << 24);
        }
        if (l.lightInk) {
            // Dark iOS 26 Liquid Glass: translucent luminous obsidian keys over blurred backdrop
            float a = isPopup ? 0.84f : (isModifier ? 0.22f : 0.14f) + l.milk * 0.55f;
            int rgb = isModifier ? 0x1C202B : 0x262B38;
            return rgb | (Math.min(242, Math.round(a * 255f)) << 24);
        } else {
            // Light iOS 26 Liquid Glass: airy crystal-white keys over bright frosted backdrop
            float a = isPopup ? 0.90f : (isModifier ? 0.42f : 0.62f) + l.milk * 0.35f;
            int rgb = isModifier ? 0xE6ECF5 : 0xFFFFFF;
            return rgb | (Math.min(246, Math.round(a * 255f)) << 24);
        }
    }

    @RequiresApi(33)
    private static void bindShaders() {
        if (splitShader instanceof RuntimeShader s) s.setInputShader("pic", lensShader);
        if (plainShader instanceof RuntimeShader s) s.setInputShader("pic", lensShader);
        if (popSplitShader instanceof RuntimeShader s) s.setInputShader("pic", popLensShader);
        if (popPlainShader instanceof RuntimeShader s) s.setInputShader("pic", popLensShader);
        if (mistShader instanceof RuntimeShader m) {
            m.setInputShader("calm", calmShader);
            m.setInputShader("tint", topTintShader);
            m.setInputShader("low", lowShader);
            m.setInputShader("lowTint", lowTintShader);
        }
    }

    @RequiresApi(33)
    private static RuntimeShader pictureShader(boolean fringes, boolean isPopup) {
        Object have = isPopup ? (fringes ? popSplitShader : popPlainShader) : (fringes ? splitShader : plainShader);
        if (have instanceof RuntimeShader s) return s;
        RuntimeShader s = new RuntimeShader(PICTURE_SHADER.replace("SAMPLE", fringes ? SPLIT : PLAIN));
        s.setInputShader("pic", isPopup ? popLensShader : lensShader);
        if (isPopup) {
            if (fringes) popSplitShader = s; else popPlainShader = s;
        } else {
            if (fringes) splitShader = s; else plainShader = s;
        }
        return s;
    }

    @RequiresApi(33)
    private static RuntimeShader liveGlassShader() {
        if (liveShader instanceof RuntimeShader s) return s;
        RuntimeShader s = new RuntimeShader(LIVE_SHADER);
        liveShader = s;
        return s;
    }

    @RequiresApi(33)
    private static RuntimeShader mistRuntimeShader() {
        if (mistShader instanceof RuntimeShader m) return m;
        RuntimeShader m = new RuntimeShader(MIST_SHADER);
        m.setInputShader("calm", calmShader);
        m.setInputShader("tint", topTintShader);
        m.setInputShader("low", lowShader);
        m.setInputShader("lowTint", lowTintShader);
        mistShader = m;
        return m;
    }

    @RequiresApi(33)
    private static void drawPictureGlass(
            Canvas canvas, float ox, float oy, float w, float h, float r, float density,
            int milkRgb, float dense, boolean isPopup, float press, float touchX, float touchY, int alpha, Look l) {
        boolean fringes = l.tier == ColorOs17Prefs.TIER_FULL && l.fringe > 0.005f;
        RuntimeShader s = pictureShader(fringes, isPopup);
        float half = Math.min(w, h) * 0.5f;
        float bezel = Math.max(1f, Math.min(half, 15f * density * l.rim));
        float room = 4.5f * density;
        s.setFloatUniform("org", ox, oy);
        s.setFloatUniform("box", 0f, 0f, w, h);
        s.setFloatUniform("radius", r);
        s.setFloatUniform("px", density);
        s.setFloatUniform("bezel", bezel);
        s.setFloatUniform("bend", bezel * 2.1f * l.bend);
        s.setFloatUniform("fringe", l.fringe * 0.45f);
        s.setFloatUniform("shine", l.shine * (l.lightInk ? 0.82f : 1.0f));
        s.setFloatUniform("glowBase", l.lightInk ? 0.42f : 0.46f);
        s.setFloatUniform("touchTint", l.lightInk ? 0.45f : 0f);
        s.setFloatUniform("vibrancy", l.vibrancy);
        s.setFloatUniform("magnify", l.magnify);
        s.setFloatUniform("room", room);
        s.setFloatUniform("alpha", alpha / 255f);
        s.setFloatUniform("milk", Color.red(milkRgb) / 255f, Color.green(milkRgb) / 255f, Color.blue(milkRgb) / 255f, dense);
        s.setFloatUniform("touch", touchX, touchY, press, Math.max(34f * density, h * 0.95f));
        GLASS.setShader(s);
        canvas.drawRect(-room, -room, w + room, h + room, GLASS);
    }

    @RequiresApi(33)
    private static void drawLiveGlass(
            Canvas canvas, float w, float h, float r, float density, int fillColor,
            float press, float touchX, float touchY, int alpha, Look l) {
        RuntimeShader s = liveGlassShader();
        float half = Math.min(w, h) * 0.5f;
        float bezel = Math.max(1f, Math.min(half, 15f * density * l.rim));
        float room = 4.5f * density;
        s.setFloatUniform("box", 0f, 0f, w, h);
        s.setFloatUniform("radius", r);
        s.setFloatUniform("px", density);
        s.setFloatUniform("bezel", bezel);
        s.setFloatUniform("shine", l.shine);
        s.setFloatUniform("darkMode", l.lightInk ? 1f : 0f);
        s.setFloatUniform("room", room);
        s.setFloatUniform("alpha", alpha / 255f);
        s.setFloatUniform("fill", Color.red(fillColor) / 255f, Color.green(fillColor) / 255f,
                Color.blue(fillColor) / 255f, Color.alpha(fillColor) / 255f);
        s.setFloatUniform("touch", touchX, touchY, press, Math.max(34f * density, h * 0.95f));
        GLASS.setShader(s);
        canvas.drawRect(-room, -room, w + room, h + room, GLASS);
    }

    private static void drawPictureFallback(
            Canvas canvas, float ox, float oy, float h, float r, float density,
            int milkRgb, float dense, float press, int alpha, Look l) {
        place(lensShader, lens, ox, oy);
        FLAT.setShader(lensShader);
        FLAT.setAlpha(alpha);
        canvas.drawRoundRect(BOX, r, r, FLAT);
        place(lensShader, lens, 0, 0);
        FLAT.setShader(null);
        FLAT.setColor((milkRgb & 0x00FFFFFF) | (Math.min(255, Math.round(dense * 255f)) << 24));
        canvas.drawRoundRect(BOX, r, r, FLAT);
        if (press > 0.005f) {
            FLAT.setColor(Color.argb(Math.min(255, Math.round(press * 90f)), 255, 255, 255));
            canvas.drawRoundRect(BOX, r, r, FLAT);
        }
        drawSpecularStroke(canvas, h, r, density, l.shine);
    }

    private static void drawLiveFallback(
            Canvas canvas, float h, float r, float density, int fillColor, float press, int alpha, Look l) {
        FLAT.setShader(null);
        FLAT.setColor(fillColor);
        FLAT.setAlpha(Math.round(Color.alpha(fillColor) * (alpha / 255f)));
        canvas.drawRoundRect(BOX, r, r, FLAT);
        if (press > 0.005f) {
            FLAT.setColor(Color.argb(Math.min(255, Math.round(press * 80f)), 255, 255, 255));
            canvas.drawRoundRect(BOX, r, r, FLAT);
        }
        drawSpecularStroke(canvas, h, r, density, l.shine);
    }

    private static void drawSpecularStroke(Canvas canvas, float h, float r, float density, float shine) {
        float line = Math.max(1f, density * 0.95f);
        int bright = Math.min(255, Math.round(shine * 185f));
        int dim = Math.min(255, Math.round(shine * 68f));
        RIM.setStyle(Paint.Style.STROKE);
        RIM.setStrokeWidth(line);
        RIM.setShader(new LinearGradient(0f, 0f, 0f, h,
                new int[]{Color.argb(bright, 255, 255, 255), Color.argb(dim / 2, 255, 255, 255), Color.argb(dim, 255, 255, 255)},
                null, Shader.TileMode.CLAMP));
        BOX.inset(line * 0.5f, line * 0.5f);
        canvas.drawRoundRect(BOX, r, r, RIM);
        BOX.inset(-line * 0.5f, -line * 0.5f);
    }

    private static void drawFallbackSolid(Canvas canvas, float r, int color, int alpha) {
        FLAT.setShader(null);
        FLAT.setColor(color);
        FLAT.setAlpha(Math.round(Color.alpha(color) * (alpha / 255f)));
        canvas.drawRoundRect(BOX, r, r, FLAT);
    }

    // ---------------------------------------------------------------- ground & mist

    /**
     * Draws the refracting picture behind the keyboard, with smooth AGSL top mist (toolbar/suggestions)
     * and bottom mist (navigation bar strip) fading seamlessly into the sharp key area.
     */
    static void ground(Canvas canvas, View host, RectF area, float calmTo, float footFrom, float density, int fallback) {
        Look l = look;
        if (sharp == null || l == null || !canvas.isHardwareAccelerated()) {
            FLAT.setShader(null);
            FLAT.setColor(fallback);
            canvas.drawRect(area, FLAT);
            return;
        }
        float[] at = origin(host);
        float ox = at[0], oy = at[1];
        FLAT.setAlpha(255);
        place(sharpShader, sharp, ox, oy);
        FLAT.setShader(sharpShader);
        canvas.drawRect(area, FLAT);

        boolean fullMist = calmTo >= GlassGroundDrawable.WHOLE * 0.5f;
        float topLine = fullMist ? 0f : (calmTo > 0f ? oy + calmTo : 0f);
        float footLine = footFrom > 0f ? oy + footFrom : 0f;
        boolean wantTop = fullMist || (topLine > 0f && l.topMist > 0);
        boolean wantLow = !fullMist && footLine > 0f && l.lowMist > 0;

        if ((wantTop || wantLow) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && calm != null && topTint != null) {
            try {
                RuntimeShader m = mistRuntimeShader();
                m.setFloatUniform("org", ox, oy);
                m.setFloatUniform("line", topLine, Math.max(1f, l.topFade * density));
                m.setFloatUniform("foot", footLine, Math.max(1f, l.lowFade * density), wantLow ? 1f : 0f);
                m.setFloatUniform("open", fullMist ? 1f : 0f);
                FLAT.setShader(m);
                canvas.drawRect(area, FLAT);
                FLAT.setShader(null);
                return;
            } catch (RuntimeException failure) {
                Log.w(TAG, "mist shader", failure);
            }
        }

        // Pre-Android 13 fallback mist
        if (wantTop && calm != null) {
            place(calmShader, calm, ox, oy);
            FLAT.setShader(calmShader);
            if (fullMist) {
                canvas.drawRect(area, FLAT);
                FLAT.setShader(null);
                int veil = l.lightInk ? 0x50000000 : 0x78FFFFFF;
                FLAT.setColor(veil);
                canvas.drawRect(area, FLAT);
            } else if (calmTo > area.top) {
                canvas.drawRect(area.left, area.top, area.right, Math.min(area.bottom, calmTo), FLAT);
            }
        }
        FLAT.setShader(null);
    }
}
