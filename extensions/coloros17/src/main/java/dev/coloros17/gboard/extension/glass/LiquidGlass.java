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
 * Draws glass that bends the picture behind the keyboard at its rim.
 *
 * <p>The look and the lens formula follow Panta-Morphe's Glass.java (GPL-3.0,
 * github.com/nanbeimerco/Panta-Morphe), which builds on glisse and liquid-glass (MIT). See NOTICE.
 *
 * <p>It works on any key, chip or button of any layout, because it only needs a rectangle. Cost is
 * kept low: the picture is painted once per keyboard size, there is no live blur, and a key is drawn
 * again only when it changes.
 */
public final class LiquidGlass {
    private static final String TAG = "ColorOs17Glass";
    /** Wider than this the picture gains nothing behind the keys. */
    private static final int MAX_WIDTH = 840;

    private static final String SHADER = ""
            + "uniform shader pic;\n"
            + "uniform float2 org;\n"      // from the canvas to the picture
            + "uniform float4 box;\n"
            + "uniform float radius, px, bezel, bend, fringe, shine, room, tone, alpha;\n"
            + "uniform float4 milk, touch;\n"
            + "half4 main(float2 p) {\n"
            + "  float2 h = (box.zw - box.xy) * .5, q = p - (box.xy + box.zw) * .5;\n"
            + "  float2 s = float2(q.x < 0. ? -1. : 1., q.y < 0. ? -1. : 1.), w = abs(q) - h + radius;\n"
            + "  float d = min(max(w.x, w.y), 0.) + length(max(w, 0.)) - radius;\n"
            + "  if (d > room) return half4(0.);\n"
            // The way out: straight at the sides, turning over the corner without a step.
            + "  float2 v = max(abs(q) - h + min(max(radius, bezel), min(h.x, h.y)), 0.);\n"
            + "  float2 n = v * s / max(length(v), .001);\n"
            + "  float t = clamp(1. + d / bezel, 0., 1.);\n"
            + "  float2 at = p + org - q * .05;\n"
            + "  float2 go = n * bend * (1. - sqrt(1. - t * t * .985));\n"
            + "  half3 c;\n"
            + "  SAMPLE\n"
            + "  half y = dot(c, half3(.299, .587, .114));\n"
            + "  c = clamp(mix(half3(y), c, 1.14), 0., 1.);\n"
            // Keeps letters readable on any picture: bright spots are held back under white letters,
            // dark ones lifted under black letters. The rim, where no letter is, stays free.
            + "  half free = t * t * .55;\n"
            + "  if (tone > 0.) c *= mix(min(1., tone / max(y, .001)), 1., free);\n"
            + "  else c = mix(c, half3(1.), clamp((-tone - y) / (1. - y + .001), 0., 1.) * (1. - free));\n"
            + "  c = mix(c, milk.rgb, milk.a);\n"
            // Light from the upper left: a thin line there and a weaker one where it leaves the glass.
            + "  float lit = dot(n, float2(-.51, -.86));\n"
            + "  float line = smoothstep(-2. * px, -.5 * px, d);\n"
            + "  float rim = lit > 0. ? .18 + .62 * lit * lit : .10 + .34 * lit * lit;\n"
            + "  c += shine * line * rim + shine * .10 * t * t * t * lit;\n"
            + "  float2 f = p - touch.xy;\n"
            + "  c += touch.z * exp(-dot(f, f) / (touch.w * touch.w)) * (.40 + .50 * t * t * t);\n"
            + "  float in_ = clamp(.5 - d, 0., 1.);\n"
            + "  float shade = .20 * exp(-max(d, 0.) / (2.2 * px)) * clamp(.55 - .45 * lit, 0., 1.)\n"
            + "    * smoothstep(room, .5 * room, d);\n"
            + "  return half4(half3(clamp(c, 0., 1.)) * in_, in_ + (1. - in_) * shade) * alpha;\n"
            + "}\n";
    private static final String SPLIT = "c.g = pic.eval(at - go).g;\n"
            + "  c.r = pic.eval(at - go * (1. + fringe)).r;\n"
            + "  c.b = pic.eval(at - go * (1. - fringe)).b;";
    private static final String PLAIN = "c = pic.eval(at - go * (1. + fringe * 0.)).rgb;";

    // Everything below is touched by the main thread only.
    private static Look look;
    private static Bitmap sharp, lens, calm;
    private static BitmapShader sharpShader, lensShader, calmShader;
    private static Look paintedLook;
    private static int width, height, below;
    private static int average = 0xFF1B1B2E;
    private static WeakReference<View> panel = new WeakReference<>(null);
    private static Object split, plain;    // RuntimeShader, Android 13+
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

    /** What the settings ask for. */
    public record Look(int picture, int photoStamp, boolean lightInk, float bend, float frost, float shine, int tier) {
        boolean samePicture(Look o) {
            return o != null && picture == o.picture && photoStamp == o.photoStamp && lightInk == o.lightInk
                    && frost == o.frost;
        }
    }

    // ---------------------------------------------------------------- the picture

    /** Makes the picture fit the keyboard. {@code under} is the strip below it, behind the system's buttons. */
    public static void prepare(Context context, View root, int under, Look wanted) {
        panel = new WeakReference<>(root);
        look = wanted;
        int w = root.getWidth(), h = root.getHeight() + under;
        if (w <= 0 || h <= 0) return;
        // Taller pages are common (dictation, search); only grow, and keep some headroom for them.
        boolean fits = sharp != null && w == width && h <= height && h > height * .6f;
        below = under;
        if (fits && wanted.samePicture(paintedLook)) return;
        width = w;
        if (!fits) height = Math.round(h * 1.08f);
        try {
            paint(context, wanted);
            paintedLook = wanted;
        } catch (RuntimeException | OutOfMemoryError failure) {
            Log.w(TAG, "picture", failure);
            release();
        }
    }

    private static void paint(Context context, Look l) {
        long start = SystemClock.uptimeMillis();
        float s = Math.min(1f, MAX_WIDTH / (float) width);
        int w = Math.max(8, Math.round(width * s)), h = Math.max(8, Math.round(height * s));
        Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        GlassPictures.paint(context, l.picture, full);
        // The farther the blur reaches, the coarser its grid may be.
        int step = 2 + Math.round(l.frost * 6);
        Bitmap soft = blurred(full, Math.max(8, w / step), Math.max(8, h / step), 1 + Math.round(l.frost * 3));
        Bitmap mist = blurred(full, Math.max(8, w / 14), Math.max(8, h / 14), 2);
        int[] px = new int[mist.getWidth() * mist.getHeight()];
        mist.getPixels(px, 0, mist.getWidth(), 0, 0, mist.getWidth(), mist.getHeight());
        average = GlassTone.mean(px);
        sharp = upload(full);
        lens = upload(soft);
        calm = upload(mist);
        sharpShader = shader(sharp);
        lensShader = shader(lens);
        calmShader = shader(calm);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) bindPicture();
        Log.d(TAG, "picture " + w + "x" + h + " in " + (SystemClock.uptimeMillis() - start) + " ms");
    }

    private static Bitmap blurred(Bitmap from, int w, int h, int radius) {
        Bitmap small = Bitmap.createScaledBitmap(from, w, h, true);
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        GlassTone.blur(px, w, h, radius);
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Moves the pixels into graphics memory, so they are not kept twice. */
    private static Bitmap upload(Bitmap bitmap) {
        Bitmap gpu = null;
        try {
            gpu = bitmap.copy(Bitmap.Config.HARDWARE, false);
        } catch (RuntimeException ignored) {
        }
        return gpu != null ? gpu : bitmap;
    }

    private static BitmapShader shader(Bitmap bitmap) {
        BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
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

    /** Frees the picture once another look is chosen. */
    public static void release() {
        sharp = lens = calm = null;
        sharpShader = lensShader = calmShader = null;
        paintedLook = null;
        split = plain = null;
    }

    public static int average() {
        return average;
    }

    // ---------------------------------------------------------------- where things lie

    /**
     * Where the host's top left corner lies on the picture. Counted from the keyboard's lower edge,
     * which stays put on the screen when the keyboard grows or shrinks.
     */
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
        if (at == null) { // a popup in a window of its own, or a panel laid over the keyboard
            host.getLocationOnScreen(HERE);
            root.getLocationOnScreen(THERE);
            x = HERE[0] - THERE[0];
            y = HERE[1] - THERE[1];
        }
        ORIGIN[0] = x;
        ORIGIN[1] = height - below - root.getHeight() + y;
        return ORIGIN;
    }

    // ---------------------------------------------------------------- drawing

    /**
     * One piece of glass.
     *
     * @param owner the drawable being drawn, to find the view it belongs to
     * @param dx    how far the canvas was moved inside the drawable
     * @param milk  color mixed into the glass; its alpha says how much
     * @param press 0 to 1, how brightly the glass is lit around (touchX, touchY)
     */
    public static void draw(Canvas canvas, Drawable owner, float dx, float dy, float w, float h, float radius,
            float density, int milk, float press, float touchX, float touchY, int alpha) {
        Look l = look;
        float r = Math.min(radius, Math.min(w, h) / 2);
        BOX.set(0, 0, w, h);
        View host = owner.getCallback() instanceof View v ? v : null;
        if (lens == null || l == null || host == null || !canvas.isHardwareAccelerated()) {
            FLAT.setShader(null);
            FLAT.setColor(GlassTone.mix(GlassTone.readable(average, l == null || l.lightInk), milk | 0xFF000000,
                    Color.alpha(milk) / 255f));
            FLAT.setAlpha(alpha);
            canvas.drawRoundRect(BOX, r, r, FLAT);
            return;
        }
        float[] at = origin(host);
        float ox = at[0] + dx, oy = at[1] + dy;
        if (host instanceof ImageView image && image.getDrawable() == owner) {
            ox += image.getPaddingLeft();
            oy += image.getPaddingTop();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && l.tier != ColorOs17Prefs.TIER_SOLID && !shaderFailed) {
            try {
                bend(canvas, ox, oy, w, h, r, density, milk, press, touchX, touchY, alpha, l);
                return;
            } catch (RuntimeException failure) { // a driver that rejects the shader
                shaderFailed = true;
                Log.w(TAG, "shader", failure);
            }
        }
        flat(canvas, ox, oy, h, r, density, milk, press, alpha, l);
    }

    @RequiresApi(33)
    private static void bindPicture() {
        if (split instanceof RuntimeShader s) s.setInputShader("pic", lensShader);
        if (plain instanceof RuntimeShader s) s.setInputShader("pic", lensShader);
    }

    @RequiresApi(33)
    private static RuntimeShader glass(boolean fringes) {
        Object have = fringes ? split : plain;
        if (have instanceof RuntimeShader shader) return shader;
        RuntimeShader shader = new RuntimeShader(SHADER.replace("SAMPLE", fringes ? SPLIT : PLAIN));
        shader.setInputShader("pic", lensShader);
        if (fringes) split = shader;
        else plain = shader;
        return shader;
    }

    @RequiresApi(33)
    private static void bend(Canvas canvas, float ox, float oy, float w, float h, float r, float density,
            int milk, float press, float touchX, float touchY, int alpha, Look l) {
        RuntimeShader s = glass(l.tier == ColorOs17Prefs.TIER_FULL);
        float half = Math.min(w, h) / 2;
        float bezel = Math.max(1, Math.min(half, 15 * density));
        float room = 2.4f * density;
        s.setFloatUniform("org", ox, oy);
        s.setFloatUniform("box", 0, 0, w, h);
        s.setFloatUniform("radius", r);
        s.setFloatUniform("px", density);
        s.setFloatUniform("bezel", bezel);
        s.setFloatUniform("bend", bezel * 2.1f * l.bend);
        s.setFloatUniform("fringe", .11f);
        s.setFloatUniform("shine", l.shine * (l.lightInk ? .85f : 1f));
        s.setFloatUniform("room", room);
        s.setFloatUniform("tone", l.lightInk ? .47f : -.62f);
        s.setFloatUniform("alpha", alpha / 255f);
        s.setFloatUniform("milk", Color.red(milk) / 255f, Color.green(milk) / 255f, Color.blue(milk) / 255f,
                Color.alpha(milk) / 255f);
        s.setFloatUniform("touch", touchX, touchY, press, Math.max(34 * density, h * .95f));
        GLASS.setShader(s);
        canvas.drawRect(-room, -room, w + room, h + room, GLASS);
    }

    /** Before Android 13, and while saving power: clear glass with a lit rim, without the bend. */
    private static void flat(Canvas canvas, float ox, float oy, float h, float r, float density,
            int milk, float press, int alpha, Look l) {
        place(lensShader, lens, ox, oy);
        FLAT.setShader(lensShader);
        FLAT.setAlpha(alpha);
        canvas.drawRoundRect(BOX, r, r, FLAT);
        place(lensShader, lens, 0, 0);
        FLAT.setShader(null);
        FLAT.setColor(l.lightInk ? 0x52000000 : 0x7AFFFFFF);
        canvas.drawRoundRect(BOX, r, r, FLAT);
        FLAT.setColor(milk);
        canvas.drawRoundRect(BOX, r, r, FLAT);
        if (press > .005f) {
            FLAT.setColor(Color.argb(Math.min(255, Math.round(press * 90)), 255, 255, 255));
            canvas.drawRoundRect(BOX, r, r, FLAT);
        }
        float line = Math.max(1, density * .9f);
        int bright = Math.min(255, Math.round(l.shine * 170)), dim = Math.min(255, Math.round(l.shine * 60));
        RIM.setStyle(Paint.Style.STROKE);
        RIM.setStrokeWidth(line);
        RIM.setShader(new LinearGradient(0, 0, 0, h, new int[]{Color.argb(bright, 255, 255, 255),
                Color.argb(dim / 2, 255, 255, 255), Color.argb(dim, 255, 255, 255)}, null, Shader.TileMode.CLAMP));
        BOX.inset(line / 2, line / 2);
        canvas.drawRoundRect(BOX, r, r, RIM);
        BOX.inset(-line / 2, -line / 2);
    }

    /**
     * The keyboard's ground: the picture, calmed down to {@code calmTo} (from the top) where icons
     * and suggestions lie directly on it.
     */
    static void ground(Canvas canvas, View host, RectF area, float calmTo, float density, int fallback) {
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
        if (calmTo > area.top) {
            float fade = Math.min(22 * density, calmTo - area.top);
            boolean all = calmTo >= area.bottom;
            place(calmShader, calm, ox, oy);
            int veil = l.lightInk ? 0x000000 : 0xFFFFFF;
            if (all) {
                FLAT.setShader(calmShader);
                canvas.drawRect(area, FLAT);
                FLAT.setShader(null);
                FLAT.setColor(veil | (l.lightInk ? 0x50000000 : 0x78000000));
                canvas.drawRect(area, FLAT);
            } else {
                Shader mask = new LinearGradient(0, calmTo - fade, 0, calmTo, 0xFF000000, 0, Shader.TileMode.CLAMP);
                FLAT.setShader(new android.graphics.ComposeShader(calmShader, mask, android.graphics.PorterDuff.Mode.DST_IN));
                canvas.drawRect(area.left, area.top, area.right, calmTo, FLAT);
                FLAT.setShader(new LinearGradient(0, calmTo - fade, 0, calmTo,
                        veil | (l.lightInk ? 0x50000000 : 0x78000000), veil, Shader.TileMode.CLAMP));
                canvas.drawRect(area.left, area.top, area.right, calmTo, FLAT);
            }
        }
        FLAT.setShader(null);
    }
}
