package dev.coloros17.gboard.extension.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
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
import java.util.HashMap;
import java.util.Map;

import dev.coloros17.gboard.extension.theme.ColorOs17Prefs;

/**
 * Unified physical-optics Liquid Glass renderer for every Gboard key, pill, chip, popup, and panel surface.
 *
 * <p>Uses one common Android 13+ AGSL {@link RuntimeShader} for both Live Silk and Picture/Silk backdrops:
 * <ul>
 *   <li><b>Cubic superellipse cross-section</b> {@code z = (1 - t³)^(1/3)} with exact <b>Snell's-law
 *       refraction</b> ({@code n = 1.5}) so curved bezels dramatically fold background light while the
 *       central label area stays sharp and legible</li>
 *   <li><b>Localized adaptive contrast</b>: keeps the curved glass rim crystal clear ({@code veil}) while
 *       protecting letter readability directly under the glyph ({@code guard})</li>
 *   <li><b>Razor-sharp directional Fresnel hairline</b>: peaks sharply on the upper-left lit edge and
 *       opposite exit corner, vanishing along neutral sides — eliminating thick uniform white borders</li>
 *   <li><b>Exit caustic gathering &amp; inner optical shoulder</b> plus subtle offset elevation/contact shadow</li>
 *   <li><b>Live Silk premultiplied-alpha correction</b>: draws over Android's real {@code BackgroundBlurDrawable}
 *       + continuous translucent Optical Silk sheet without ghosting or alpha-clipping</li>
 * </ul>
 *
 * <p>Adapted from Panta-Morphe (GPL-3.0), LiquidGboard (GPL-3.0), Kyant0/AndroidLiquidGlass (Apache-2.0),
 * glisse, bilalgursen/liquid-glass, unzoid/liquid-glass, and Glass-HQ/liquid-glass (MIT). See NOTICE.
 */
public final class LiquidGlass {
    private static final String TAG = "ColorOs17Glass";
    /** High-res texture ceiling for sharp photos and artworks. */
    private static final int MAX_PHOTO_WIDTH = 1080;
    /** Optimal cached resolution for smooth procedural Silk fields (zero per-frame trig cost). */
    private static final int MAX_FIELD_WIDTH = 640;
    /** Fine 8 px readability sampling grid (matching Panta-Morphe) for 59x78 px Latin keys. */
    private static final int TINY = 8;
    /** Tile size (dp) for the ground mist readability veil. */
    private static final int TINT_GRID_DP = 14;

    /**
     * Unified cubic-superellipse Snell's-law optical key shader (Skia-verified AGSL).
     * Works identically for Picture/Silk backdrops ({@code live = 0}) and Live Silk over
     * {@code BackgroundBlurDrawable} ({@code live = 1}).
     */
    private static final String OPTICAL_SHADER = ""
            + "uniform shader pic;\n"
            + "uniform float2 org, size;\n"
            + "uniform float radius, px, bezel, bend, fringe, shine, pull;\n"
            + "uniform float vibrancy, magnify, room, alpha, live, dark;\n"
            + "uniform float4 touch;\n"
            + "layout(color) uniform half4 film;\n"
            + "uniform float veil, guard, sheet, autoInk;\n"
            + "float sq(float x) { return x * x; }\n"
            + "float peak(float3 c) { return max(c.r, max(c.g, c.b)); }\n"
            + "float sd(float2 q, float2 h, float r) {\n"
            + "  float2 w = abs(q) - h + r;\n"
            + "  return length(max(w, 0.0)) + min(max(w.x, w.y), 0.0) - r;\n"
            + "}\n"
            + "half4 main(float2 p) {\n"
            + "  float2 h = size * 0.5, q = p - h;\n"
            + "  float m = min(h.x, h.y), r = min(radius, m);\n"
            + "  float d = sd(q, h, r);\n"
            + "  if (d >= room) return half4(0.0);\n"
            + "  float aa = clamp(0.5 - d, 0.0, 1.0);\n"
            // Offset elevation and crisp contact shadow
            + "  float ds = sd(q - float2(0.22, 0.82) * px, h, r);\n"
            + "  float sh = (0.10 + 0.07 * dark) * exp(-max(ds, 0.0) / (1.08 * px))\n"
            + "           + 0.058 * exp(-max(d, 0.0) / (0.45 * px));\n"
            + "  sh *= 1.0 - smoothstep(0.58 * room, room, d);\n"
            + "  if (aa <= 0.0) return half4(0.0, 0.0, 0.0, half(sh * alpha));\n"
            // Continuous outward normal through the rounded corners
            + "  float b = max(1.0, bezel);\n"
            + "  float2 v = max(abs(q) - h + min(m, max(b, 1.23 * r)), 0.0);\n"
            + "  float2 nb = sign(q) * v / max(length(v), 0.0001);\n"
            // A rounded dome normal curves the whole face. The boundary normal takes over near
            // the silhouette, keeping the corners continuous without producing flat prism facets.
            + "  float2 nd = sign(q) * pow(abs(q) / max(h - 0.12 * px, float2(1.0)), float2(1.65));\n"
            + "  nd /= max(length(nd), 0.0001);\n"
            + "  float edgeMix = 1.0 - smoothstep(0.0, max(b * 0.82, 1.0), -d);\n"
            + "  float2 n = mix(nd, nb, edgeMix * 0.46);\n"
            + "  n /= max(length(n), 0.0001);\n"
            // Cubic superellipse z = (1 - t^3)^(1/3) and Snell's law, n = 1.5
            + "  float t = clamp(1.0 + d / b, 0.0, 0.995);\n"
            + "  float t3 = t * t * t;\n"
            + "  float z = pow(1.0 - t3, 0.33333333);\n"
            + "  float z2 = z * z;\n"
            + "  float inv = inversesqrt(t * t * t * t + z2 * z2);\n"
            + "  float si = t * t * inv, ci = z2 * inv;\n"
            + "  float st = si / 1.5, ct = sqrt(1.0 - st * st);\n"
            + "  float slope = (si * ct - ci * st) / max(ci * ct + si * st, 0.001);\n"
            + "  float shift = min(1.42 * m, slope * (1.80 + 0.42 * z) * b * bend);\n"
            + "  float2 delta = (p - touch.xy) / max(touch.w, 1.0);\n"
            + "  float falloff = exp(-dot(delta, delta));\n"
            + "  float2 drag = clamp(touch.xy - p, -m, m) * (0.18 * pull * falloff);\n"
            + "  float2 uv = org + p - q * magnify * min(1.0, 2.0 * m / max(h.x, h.y)) - n * shift + drag;\n"
            // Confined spectral dispersion along the curved glass bezel
            + "  float3 c = float3(pic.eval(uv).rgb);\n"
            + "  if (fringe > 0.0 && shift > 0.25) {\n"
            + "    float2 e = n * min(0.75 * px, 0.095 * shift * fringe);\n"
            + "    c.r = pic.eval(uv + e).r;\n"
            + "    c.b = pic.eval(uv - e).b;\n"
            + "  }\n"
            + "  float grey = dot(c, float3(0.2126, 0.7152, 0.0722));\n"
            + "  c = clamp(mix(float3(grey), c, vibrancy), 0.0, 1.0);\n"
            // Localized adaptive contrast under the label; bezel stays crystal clear
            + "  float2 a = abs(q) / max(h, float2(1.0));\n"
            + "  float readability = 1.0 - smoothstep(0.58, 0.94, max(a.x, a.y));\n"
            + "  c = mix(c, float3(film.rgb), mix(veil, guard, readability));\n"
            // Razor-thin directional Fresnel hairline (vanishes on neutral sides)
            + "  float l = dot(n, float2(-0.56, -0.82849));\n"
            + "  float lobes = sq(sq(abs(l))) * (l > 0.0 ? 1.0 : 0.68);\n"
            + "  float f = 1.0 - ci;\n"
            + "  float fres = 0.04 + 0.96 * f * sq(sq(f));\n"
            + "  float hair = 1.0 - smoothstep(0.0, max(1.3, 0.78 * px), -d);\n"
            + "  float glint = hair * (0.62 + 0.36 * fres) * lobes;\n"
            // Caustic light gathering on exit side + darker inner optical shoulder
            + "  float gathering = exp(-sq((t - 0.74) / 0.123)) * sq(max(-l, 0.0));\n"
            + "  float shoulder = exp(-sq((t - 0.91) / 0.068));\n"
            + "  c *= 1.0 - shoulder * (0.093 + 0.072 * max(l, 0.0));\n"
            // Interactive finger light bloom
            + "  float glow = touch.z * falloff * (0.065 + 0.28 * t3);\n"
            // Reflected skylight sweeps across the crown, with a second, narrow line on the exit edge.
            + "  float2 dome = q / max(h, float2(1.0));\n"
            + "  float arc = dome.y + 0.74 - 0.19 * dome.x * dome.x + 0.09 * dome.x;\n"
            + "  float sky = exp(-sq(arc / 0.15)) * (1.0 - t3) * (1.0 - 0.58 * abs(dome.x));\n"
            + "  float focus = exp(-sq((t - 0.79) / 0.060)) * max(-l, 0.0);\n"
            + "  float k = clamp(shine * (glint + 0.16 * gathering + 0.19 * focus + 0.095 * sky) + glow, 0.0, 0.94);\n"
            + "  c = mix(c, float3(1.0), k);\n"
            // A refracted stripe may cross a label even if the original sample grid was safe.
            // Guard only the ink area after refraction, leaving the curved rim clear.
            + "  if (autoInk > 0.5 && live < 0.5) {\n"
            + "    float y = dot(c, float3(0.2126, 0.7152, 0.0722));\n"
            + "    float distanceToInk = dark > 0.5 ? 1.0 - y : y;\n"
            + "    float floorY = dark > 0.5 ? 0.59 : 0.57;\n"
            + "    float lift = max(0.0, floorY - distanceToInk) / max(0.001, 1.0 - distanceToInk);\n"
            + "    c = mix(c, float3(1.0 - dark), lift * readability);\n"
            + "  }\n"
            + "  float cover = 1.0;\n"
            + "  float3 rgb = c;\n"
            // Live Silk premultiplied-alpha correction over the translucent sheet
            + "  if (live > 0.5) {\n"
            + "    float3 base = float3(pic.eval(org + p).rgb);\n"
            + "    cover = 0.11 + 0.50 * t3 + 0.39 * veil;\n"
            + "    if (autoInk > 0.5) {\n"
            + "      float3 x = dark > 0.5 ? c : 1.0 - c;\n"
            + "      float3 bg = dark > 0.5 ? base : 1.0 - base;\n"
            + "      float lim = dark > 0.5 ? 0.435 : 0.465;\n"
            + "      float sc = min(1.0, lim / max(peak(x), 0.001));\n"
            + "      x *= mix(1.0, sc, readability);\n"
            + "      c = dark > 0.5 ? x : 1.0 - x;\n"
            + "      float leak = (1.0 - sheet) * peak(1.0 - bg);\n"
            + "      float req = 1.0 - clamp((lim - peak(x)) / max(leak, 0.001), 0.0, 1.0);\n"
            + "      cover = max(cover, req * readability);\n"
            + "    }\n"
            + "    float3 need = max((base - c) / max(base, float3(0.001)),\n"
            + "                      (c - base) / max(1.0 - base, float3(0.001)));\n"
            + "    cover = clamp(max(peak(need), cover), 0.0, 1.0);\n"
            + "    rgb = clamp(c - (1.0 - cover) * base, 0.0, cover);\n"
            + "  }\n"
            + "  return half4(half3(rgb * aa), half(aa * cover + (1.0 - aa) * sh)) * half(alpha);\n"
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

    /**
     * Android composites the app behind the IME after this pass. Refract a keyboard-space light
     * field around the transparent face without capturing or sampling the app's pixels.
     */
    private static final String SCREEN_GLASS_SHADER = """
            uniform float2 size, face;
            uniform float4 geom, optics, touch;
            uniform float4 scene;
            layout(color) uniform half4 film;
            float sq(float x) { return x*x; }
            float sd(float2 q, float2 h, float r) {
              float2 v = abs(q) - h + r;
              return length(max(v, 0.0)) + min(max(v.x, v.y), 0.0) - r;
            }
            float4 coat(float4 under, float3 color, float a) {
              float k = clamp(a, 0.0, 1.0);
              return under * (1.0 - k) + float4(color * k, k);
            }
            half4 main(float2 p) {
              float2 h = size * 0.5, q = p - h;
              float m = min(h.x,h.y), r = clamp(geom.x, 0.0, m);
              float px = max(geom.y, 0.5), b = max(geom.z, 1.0);
              float room = max(geom.w, 1.0), d = sd(q, h, r);
              if (d >= room) return half4(0.0);
              float aa = clamp(0.5 - d, 0.0, 1.0);
              float ds = sd(q - float2(0.24, 1.00) * px, h, r);
              float sh = 0.15 * exp(-max(ds, 0.0) / (1.12 * px))
                       + 0.09 * exp(-max(d, 0.0) / (0.42 * px));
              sh *= optics.z * (1.0 - smoothstep(0.55 * room, room, d)) * (1.0 - 0.55 * face.y);
              float4 shade = float4(0.0, 0.0, 0.0, min(sh,1.0));
              if (aa <= 0.0) return half4(shade * optics.w);
              float2 v = max(abs(q) - h + min(m, max(b, 1.18 * r)), 0.0);
              float2 nb = sign(q) * v / max(length(v), 0.0001);
              float2 nd = sign(q) * pow(abs(q) / max(h - 0.12 * px, float2(1.0)), float2(1.65));
              nd /= max(length(nd), 0.0001);
              float edgeMix = 1.0 - smoothstep(0.0, max(b * 0.82, 1.0), -d);
              float2 n = mix(nd, nb, edgeMix * 0.46);
              n /= max(length(n), 0.0001);
              float t = clamp(1.0 + d / b, 0.0, 0.998);
              float z = pow(1.0 - t*t*t, 0.33333333);
              float inv = inversesqrt(sq(t*t) + sq(z*z));
              float si = t*t*inv, ci = z*z*inv;
              float st = si / 1.5, ct = sqrt(1.0 - st*st);
              float slope = (si*ct - ci*st) / max(ci*ct + si*st, 0.001);
              float2 delta = (p - touch.xy) / max(touch.w, 1.0);
              float falloff = exp(-dot(delta,delta));
              float pulse = touch.z * falloff;
              float pull = scene.w * falloff;
              float shift = min(1.72*m, slope * b * (2.05 + 0.55*pull) * scene.z);
              float2 drag = clamp(touch.xy - p, -m, m) * (0.22 * pull);
              float2 uv = (scene.xy + p - n * shift + drag) / px;
              // Broad reflected window crossed by narrower strips of light.
              float phase = dot(uv,float2(0.062,0.045)) + 1.05*sin(0.047*uv.y - 0.024*uv.x);
              float windowLight = cos(phase) + 0.26*cos(1.73*phase + 0.072*uv.y);
              float ribbon = smoothstep(0.36,1.28,windowLight);
              float trough = 1.0 - smoothstep(-1.15,-0.18,windowLight);
              float l = clamp(dot(n,float2(-0.56,-0.82849)),-1.0,1.0);
              float forward = max(l,0.0), back = max(-l,0.0);
              float shoulder = exp(-sq((t - 0.85) / 0.115));
              float arc = exp(-sq((t - 0.63) / 0.18));
              float hair = 1.0 - smoothstep(0.0,max(1.35,0.88*px),-d);
              float edge = smoothstep(0.15,0.76,t);
              float4 c = coat(float4(0.0),float3(film.rgb),face.x * (1.0 - 0.32*edge));
              float3 deep = float3(0.018,0.031,0.055);
              c = coat(c,deep, optics.z * (shoulder*(0.14 + 0.18*forward + 0.16*trough)
                         + arc*(0.06 + 0.24*trough) + 0.055*edge));
              float3 spectral = mix(float3(0.34,0.79,1.0),float3(1.0,0.71,0.36),smoothstep(0.68,0.92,t));
              c = coat(c,spectral,optics.y*(0.20*arc + 0.17*shoulder)*(0.28 + ribbon));
              float focus = exp(-sq((t - 0.77) / 0.065));
              float caustic = arc*(0.045 + 0.14*back*back + 0.15*ribbon) + focus*0.29*back;
              float fresnel = 0.04 + 0.96*sq(sq(1.0 - ci))*(1.0 - ci);
              float glint = hair*(0.035 + (0.66 + 0.32*fresnel)*sq(sq(l)) + 0.14*ribbon);
              float2 dome = (q + drag) / max(h, float2(1.0));
              float crown = dome.y + 0.73 - 0.17*dome.x*dome.x + 0.08*dome.x;
              float sky = exp(-sq(crown / 0.16)) * (1.0 - t*t*t) * (1.0 - 0.56*abs(dome.x));
              c = coat(c,float3(1.0),optics.x*(caustic + glint + sky*0.14
                         + 0.23*ribbon*edge*(1.0 - ci)) + pulse*(0.07 + 0.28*edge));
              return half4(mix(shade,c,aa) * optics.w);
            }
            """;

    // Main-thread state
    private static Look look;
    private static Look paintedLook;
    private static Bitmap sharp, lens, popLens, calm, low, topTint, lowTint;
    private static BitmapShader sharpShader, lensShader, popLensShader, calmShader, lowShader, topTintShader, lowTintShader;
    private static int[] tiny, popTiny;
    private static int tinyW, tinyH;
    private static int width, height, below;
    private static float footSceneY = -1f;
    private static float sheetAlpha = 0.62f;
    private static GlassVoicePalette voicePalette;
    private static int average = 0xFF192333;
    private static WeakReference<View> panel = new WeakReference<>(null);
    private static Object keyShader, popKeyShader, mistShader, screenShader;
    private static boolean opticalShaderFailed, mistShaderFailed, screenShaderFailed;
    private static final Map<Long, Float> MILK_CACHE = new HashMap<>(64);
    private static final Map<Long, LinearGradient> SCREEN_RIM_CACHE = new HashMap<>(24);
    private static final Map<Long, LinearGradient> SCREEN_DOME_CACHE = new HashMap<>(24);
    private static final Paint GUARD_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF GUARD_BOX = new RectF();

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
            boolean appearanceDark,
            int themeSeed,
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
            int liveBlurPx,    // 0..96 px (Live Silk mode)
            float liveTint,    // 0..0.8 (Live Silk sheet intensity)
            ScreenGlassStyle.Spec screenSpec,
            int tier) {

        public boolean screen() {
            return GlassPictures.isScreen(picture);
        }

        boolean samePicture(Look o) {
            return o != null
                    && live == o.live
                    && tier == o.tier
                    && appearanceDark == o.appearanceDark
                    && themeSeed == o.themeSeed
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

    // ---------------------------------------------------------------- picture & silk field preparation

    /**
     * Prepares zero-bitmap Screen Glass state. Frees any wallpaper/silk bitmaps left over from
     * Picture or Live Silk modes immediately.
     */
    public static void prepareScreen(View root, Look wanted) {
        if (look == null || !look.screen()) {
            releaseBitmapsOnly();
            keyShader = popKeyShader = mistShader = null;
        }
        panel = new WeakReference<>(root);
        look = wanted;
        sheetAlpha = 0f;
        footSceneY = -1f;
        average = (wanted != null && wanted.appearanceDark)
                ? ScreenGlassStyle.SOLID_DARK
                : ScreenGlassStyle.SOLID_LIGHT;
    }

    /**
     * Prepares the refracting background buffers (Picture, Optical Silk, or Live Silk) for the current
     * keyboard dimensions and shared navigation extension.
     *
     * @param under       pixels below {@code root} covered by the joined navigation bar (Android 14 or 15)
     * @param footYInRoot top edge of the bottom navigation strip relative to {@code root.top}, or {@code < 0} if none
     * @param blurWorking whether cross-window {@code BackgroundBlurDrawable} is active behind the panel
     */
    public static void prepare(
            Context context,
            View root,
            int under,
            float footYInRoot,
            Look wanted,
            float density,
            boolean blurWorking) {
        panel = new WeakReference<>(root);
        look = wanted;
        if (wanted == null || root == null) return;
        int w = root.getWidth(), h = root.getHeight() + Math.max(0, under);
        if (w <= 0 || h <= 0) return;

        sheetAlpha = wanted.live
                ? (blurWorking ? Math.min(0.88f, 0.46f + 0.72f * wanted.liveTint) : 1f)
                : 1f;

        boolean fits = sharp != null && w == width && h <= height && h > height * 0.6f;
        below = Math.max(0, under);
        if (!fits) {
            width = w;
            height = wanted.live ? h : Math.round(h * 1.08f);
        }
        footSceneY = footYInRoot >= 0f ? (height - below - root.getHeight() + footYInRoot) : -1f;

        if (fits && wanted.samePicture(paintedLook)) return;
        try {
            paint(context, wanted, density);
            paintedLook = wanted;
        } catch (RuntimeException | OutOfMemoryError failure) {
            Log.w(TAG, "prepare", failure);
            release();
        }
    }

    /** Updates the centralized bottom mist line without repainting bitmaps. */
    public static void setFootY(View root, float footYInRoot) {
        if (root == null) return;
        footSceneY = footYInRoot >= 0f ? (height - below - root.getHeight() + footYInRoot) : -1f;
    }

    private static void paint(Context context, Look l, float density) {
        long start = SystemClock.uptimeMillis();
        MILK_CACHE.clear();
        boolean isField = GlassPictures.isField(l.picture);
        int maxW = isField ? MAX_FIELD_WIDTH : MAX_PHOTO_WIDTH;
        float s = Math.min(1f, maxW / (float) width);
        int w = Math.max(8, Math.round(width * s));
        int h = Math.max(8, Math.round(height * s));

        Bitmap full;
        if (isField) {
            float pitchFull = Math.max(30f * density, Math.min(48f * density, width / 10f));
            float pitchScaled = Math.max(6f, pitchFull * s);
            float z = l.live ? 1f : l.zoom;
            float px = l.live ? 0.5f : l.panX;
            float py = l.live ? 0.5f : l.panY;
            float dm = l.live ? 0f : l.dim;
            full = GlassPictures.renderFieldBitmap(context, l.picture, l.appearanceDark, w, h, pitchScaled, z, px, py, dm);
        } else {
            full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(full);
            canvas.drawColor(0xFF19202D);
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
        }

        // Quadratic blur curve: Clear mode (blur=0.06) produces radius < 0.7px -> 100% sharp crystal lens!
        float effDensity = density * s;
        Bitmap softBmp = blurred(full, l.blur * l.blur * 18f * effDensity);
        Bitmap popSoftBmp = l.live ? softBmp : blurred(full, l.popBlur * effDensity * 1.5f);
        Bitmap calmBmp = l.live ? full : blurred(full, l.topMist * effDensity * 1.7f);
        Bitmap lowBmp = l.live ? full : (l.lowMist == l.topMist ? calmBmp : blurred(full, l.lowMist * effDensity * 1.7f));

        // Fine 8px readability grid for per-key localized contrast
        tinyW = Math.max(2, (w + TINY - 1) / TINY);
        tinyH = Math.max(2, (h + TINY - 1) / TINY);
        tiny = samplePixels(softBmp, tinyW, tinyH);
        popTiny = popSoftBmp == softBmp ? tiny : samplePixels(popSoftBmp, tinyW, tinyH);
        average = GlassTone.mean(tiny);
        voicePalette = GlassVoicePalette.sample(tiny, l.lightInk);

        // Per-tile readability tint maps for top & bottom ground mist (opaque picture/silk modes)
        Bitmap topTintBmp = l.live ? null : buildTintBitmap(calmBmp, w, h, effDensity, l);
        Bitmap lowTintBmp = l.live ? null : (lowBmp == calmBmp ? topTintBmp : buildTintBitmap(lowBmp, w, h, effDensity, l));

        // Preserve the full-resolution image inside each lens and defocus only the gaps.
        float gapBlur = GlassPictures.SKY.equals(l.picture) ? 3.5f : isField ? 1.6f : 2.8f;
        Bitmap ground = l.live || l.tier == ColorOs17Prefs.TIER_SOLID
                ? full : blurred(full, gapBlur * effDensity);
        sharp = upload(ground);
        lens = softBmp == ground ? sharp : upload(softBmp);
        popLens = popSoftBmp == softBmp ? lens : (popSoftBmp == ground ? sharp : upload(popSoftBmp));
        calm = calmBmp == full ? sharp : upload(calmBmp);
        low = lowBmp == calmBmp ? calm : (lowBmp == full ? sharp : upload(lowBmp));
        topTint = topTintBmp == null ? null : upload(topTintBmp);
        lowTint = lowTintBmp == topTintBmp ? topTint : (lowTintBmp == null ? null : upload(lowTintBmp));

        sharpShader = makeShader(sharp, Shader.TileMode.MIRROR);
        lensShader = lens == sharp ? sharpShader : makeShader(lens, Shader.TileMode.MIRROR);
        popLensShader = popLens == lens ? lensShader : makeShader(popLens, Shader.TileMode.MIRROR);
        calmShader = makeShader(calm, Shader.TileMode.CLAMP);
        lowShader = low == calm ? calmShader : makeShader(low, Shader.TileMode.CLAMP);
        topTintShader = topTint == null ? null : makeShader(topTint, Shader.TileMode.CLAMP);
        lowTintShader = lowTint == topTint ? topTintShader : (lowTint == null ? null : makeShader(lowTint, Shader.TileMode.CLAMP));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) bindShaders();
        Log.d(TAG, "prepared " + l.picture + " " + w + "x" + h + (l.live ? " (live)" : "")
                + " in " + (SystemClock.uptimeMillis() - start) + " ms");
    }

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
        voicePalette = null;
        MILK_CACHE.clear();
    }

    /** Frees all cached GPU textures and shaders when switching away from Liquid Glass. */
    public static void release() {
        releaseBitmapsOnly();
        keyShader = popKeyShader = mistShader = screenShader = null;
        SCREEN_RIM_CACHE.clear();
        SCREEN_DOME_CACHE.clear();
        look = null;
        panel = new WeakReference<>(null);
        footSceneY = -1f;
    }

    public static GlassVoicePalette voicePalette(Look wanted) {
        if (wanted.screen()) return GlassVoicePalette.screen(wanted.appearanceDark);
        if (voicePalette != null && wanted.samePicture(paintedLook)) return voicePalette;
        // A newly attached IME may request a native light bar before the first layout pass.
        return GlassVoicePalette.screen(wanted.lightInk);
    }

    public static int average() {
        return average;
    }

    public static float currentSheetAlpha() {
        return sheetAlpha;
    }

    public static Look currentLook() {
        return look;
    }

    // ---------------------------------------------------------------- shared coordinate mapping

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
            host.getLocationInWindow(HERE);
            root.getLocationInWindow(THERE);
            x = HERE[0] - THERE[0];
            y = HERE[1] - THERE[1];
        }
        ORIGIN[0] = x;
        ORIGIN[1] = look != null && look.screen() ? y : height - below - root.getHeight() + y;
        return ORIGIN;
    }

    // ---------------------------------------------------------------- unified optical key drawing

    /**
     * Draws one Liquid Glass key, pill, chip, popup, or action button using either Screen Glass
     * (zero-bitmap transparent optical shell) or the Picture/Live Silk cubic-superellipse shader.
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
        int role = isPopup ? ScreenGlassStyle.ROLE_POPUP
                : (isModifier ? ScreenGlassStyle.ROLE_MODIFIER : ScreenGlassStyle.ROLE_LETTER);
        draw(canvas, owner, dx, dy, w, h, radius, density, explicitTint, role, false, press, touchX, touchY, alpha);
    }

    /**
     * Role-aware entry point distinguishing letter, modifier, spacebar, circle pill, chip, popup,
     * activated toggle, and action/Enter jewel surfaces.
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
            int role,
            boolean isActivated,
            float press,
            float touchX,
            float touchY,
            int alpha) {
        Look l = look;
        float m = Math.min(w, h) * 0.5f;
        float r = Math.min(radius, m);
        BOX.set(0, 0, w, h);
        if (l == null) {
            drawFallbackSolid(canvas, r, explicitTint != 0 ? explicitTint : 0xCC1C2230, alpha);
            return;
        }
        if (l.screen()) {
            View host = owner.getCallback() instanceof View view ? view : null;
            float[] at = origin(host);
            drawScreenGlass(canvas, at[0] + dx, at[1] + dy, w, h, r, density, explicitTint, role,
                    isActivated, press, touchX, touchY, alpha, l);
            return;
        }

        boolean isPopup = role == ScreenGlassStyle.ROLE_POPUP;
        boolean isModifier = role == ScreenGlassStyle.ROLE_MODIFIER
                || role == ScreenGlassStyle.ROLE_CIRCLE_PILL
                || role == ScreenGlassStyle.ROLE_CHIP;

        View host = owner.getCallback() instanceof View v ? v : null;
        if (lens == null || host == null || !canvas.isHardwareAccelerated()) {
            int fallbackFill = explicitTint != 0 ? explicitTint
                    : GlassTone.mix(GlassTone.readable(average, l.lightInk), GlassTone.milkColor(l.lightInk),
                    Math.max(0.24f, l.milk));
            drawFallbackSolid(canvas, r, fallbackFill, alpha);
            return;
        }

        float[] at = origin(host);
        float ox = at[0] + dx, oy = at[1] + dy;
        if (host instanceof ImageView image && image.getDrawable() == owner) {
            ox += image.getPaddingLeft();
            oy += image.getPaddingTop();
        }

        float veil = Math.min(0.80f, l.milk + (isModifier ? 0.025f : 0f));
        float guard = l.live ? veil : Math.max(veil, resolveAdaptiveDensityCached(l, ox, oy, w, h, isPopup, isModifier));
        int filmColor = resolvePlainMilkColor(l);

        if (explicitTint != 0) {
            filmColor = explicitTint;
            guard = Color.alpha(explicitTint) / 255f;
            // Keep the accent behind the glyph and reveal the refracted picture around its rim.
            veil = role == ScreenGlassStyle.ROLE_ACTION ? guard * 0.62f : guard;
        } else if (l.inkMode == ColorOs17Prefs.INK_CUSTOM) {
            veil = guard = Math.abs(l.glassTone) * 0.90f;
        }

        if (isPopup) {
            veil = Math.max(veil, l.live ? 0.72f : 0.25f);
            guard = Math.max(guard, veil);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && l.tier != ColorOs17Prefs.TIER_SOLID
                && !opticalShaderFailed) {
            try {
                drawOpticalGlass(canvas, ox, oy, w, h, r, m, density, filmColor, veil, guard,
                        explicitTint == 0, isPopup, press, touchX, touchY, alpha, l);
                return;
            } catch (RuntimeException failure) {
                opticalShaderFailed = true;
                Log.w(TAG, "optical shader", failure);
            }
        }
        drawFallbackGlass(canvas, ox, oy, h, r, density, filmColor, guard, press * l.glow, alpha, l);
    }

    private static int resolvePlainMilkColor(Look l) {
        if (l.inkMode == ColorOs17Prefs.INK_CUSTOM) {
            return GlassTone.milkColor(l.glassTone < 0f);
        }
        return GlassTone.milkColor(l.lightInk);
    }

    private static float resolveAdaptiveDensityCached(Look l, float ox, float oy, float w, float h,
                                                      boolean isPopup, boolean isModifier) {
        if (l.inkMode == ColorOs17Prefs.INK_CUSTOM) {
            float base = Math.abs(l.glassTone) * 0.90f;
            return isPopup ? Math.max(0.45f, base) : Math.min(0.92f, base + (isModifier ? 0.05f : 0f));
        }
        long key = ((long) (Math.round(ox) & 0xFFFF) << 48)
                | ((long) (Math.round(oy) & 0xFFFF) << 32)
                | ((long) (Math.round(w) & 0x7FFF) << 17)
                | ((long) (Math.round(h) & 0x7FFF) << 2)
                | (isPopup ? 2L : 0L)
                | (isModifier ? 1L : 0L);
        Float cached = MILK_CACHE.get(key);
        if (cached != null) return cached;

        float least = l.milk + (isModifier ? 0.025f : 0f);
        if (isPopup) least = Math.max(least, 0.25f);
        int[] grid = isPopup ? popTiny : tiny;
        float computed;
        if (grid == null || width <= 0 || height <= 0) {
            computed = Math.max(least, 0.22f);
        } else {
            float sx = tinyW / (float) width;
            float sy = tinyH / (float) height;
            float gl = ox * sx, gt = oy * sy, gr = (ox + w) * sx, gb = (oy + h) * sy;
            boolean wide = w > h * 2.2f;
            computed = wide
                    ? GlassTone.milkForLong(grid, tinyW, tinyH, gl, gt, gr, gb, l.letterColor, least)
                    : GlassTone.milkFor(grid, tinyW, tinyH, gl, gt, gr, gb, l.letterColor, least);
        }
        if (MILK_CACHE.size() > 160) MILK_CACHE.clear();
        MILK_CACHE.put(key, computed);
        return computed;
    }

    @RequiresApi(33)
    private static void bindShaders() {
        if (keyShader instanceof RuntimeShader s && lensShader != null) s.setInputShader("pic", lensShader);
        if (popKeyShader instanceof RuntimeShader s && popLensShader != null) s.setInputShader("pic", popLensShader);
        if (mistShader instanceof RuntimeShader m && calmShader != null && topTintShader != null
                && lowShader != null && lowTintShader != null) {
            m.setInputShader("calm", calmShader);
            m.setInputShader("tint", topTintShader);
            m.setInputShader("low", lowShader);
            m.setInputShader("lowTint", lowTintShader);
        }
    }

    @RequiresApi(33)
    private static RuntimeShader opticalShader(boolean isPopup) {
        Object have = isPopup ? popKeyShader : keyShader;
        if (have instanceof RuntimeShader s) return s;
        RuntimeShader s = new RuntimeShader(OPTICAL_SHADER);
        s.setInputShader("pic", isPopup ? popLensShader : lensShader);
        if (isPopup) popKeyShader = s;
        else keyShader = s;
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
    private static void drawOpticalGlass(
            Canvas canvas, float ox, float oy, float w, float h, float r, float m, float density,
            int filmColor, float veil, float guard, boolean plainKey, boolean isPopup,
            float press, float touchX, float touchY, int alpha, Look l) {
        RuntimeShader s = opticalShader(isPopup);
        float bezel = Math.max(1f, Math.min(m * 0.94f, Math.min(m * 0.80f, 16.5f * density) * l.rim));
        float room = 4f * density;
        s.setFloatUniform("org", ox, oy);
        s.setFloatUniform("size", w, h);
        s.setFloatUniform("radius", r);
        s.setFloatUniform("px", density);
        s.setFloatUniform("bezel", bezel);
        s.setFloatUniform("bend", l.bend);
        s.setFloatUniform("pull", press * l.pull);
        s.setFloatUniform("fringe", l.tier == ColorOs17Prefs.TIER_FULL ? l.fringe : 0f);
        s.setFloatUniform("shine", Math.min(1.35f, l.shine * 1.12f));
        s.setFloatUniform("vibrancy", l.vibrancy);
        s.setFloatUniform("magnify", Math.min(0.20f, l.magnify + 0.035f * press * l.pull));
        s.setFloatUniform("room", room);
        s.setFloatUniform("alpha", alpha / 255f);
        s.setFloatUniform("live", l.live ? 1f : 0f);
        s.setFloatUniform("dark", l.lightInk ? 1f : 0f);
        s.setFloatUniform("touch", touchX, touchY, press * l.glow, Math.max(h * 0.90f, 28f * density));
        s.setColorUniform("film", filmColor | 0xFF000000);
        s.setFloatUniform("veil", veil);
        s.setFloatUniform("guard", guard);
        s.setFloatUniform("sheet", sheetAlpha);
        s.setFloatUniform("autoInk", l.inkMode == ColorOs17Prefs.INK_AUTO && plainKey ? 1f : 0f);
        GLASS.setAlpha(255);
        GLASS.setShader(s);
        try {
            canvas.drawRect(-room, -room, w + room, h + room, GLASS);
        } finally {
            GLASS.setShader(null);
        }
    }

    private static void drawFallbackGlass(
            Canvas canvas, float ox, float oy, float h, float r, float density,
            int milkRgb, float dense, float press, int alpha, Look l) {
        if (l.live) {
            FLAT.setShader(null);
            int a = Math.min(242, Math.round((0.18f + dense * 0.72f) * alpha));
            FLAT.setColor((milkRgb & 0x00FFFFFF) | (a << 24));
            canvas.drawRoundRect(BOX, r, r, FLAT);
        } else {
            place(lensShader, lens, ox, oy);
            FLAT.setShader(lensShader);
            FLAT.setAlpha(alpha);
            canvas.drawRoundRect(BOX, r, r, FLAT);
            place(lensShader, lens, 0, 0);
            FLAT.setShader(null);
            FLAT.setColor((milkRgb & 0x00FFFFFF) | (Math.min(255, Math.round(dense * 255f)) << 24));
            canvas.drawRoundRect(BOX, r, r, FLAT);
        }
        if (press > 0.005f) {
            FLAT.setColor(Color.argb(Math.min(255, Math.round(press * 70f)), 255, 255, 255));
            canvas.drawRoundRect(BOX, r, r, FLAT);
        }
        float line = Math.max(1f, density * 0.85f);
        int bright = Math.min(255, Math.round(l.shine * 155f));
        int dim = Math.min(255, Math.round(l.shine * 52f));
        RIM.setStyle(Paint.Style.STROKE);
        RIM.setStrokeWidth(line);
        RIM.setShader(new LinearGradient(0f, 0f, 0f, h,
                new int[]{Color.argb(bright, 255, 255, 255), Color.TRANSPARENT, Color.argb(dim, 255, 255, 255)},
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

    // ---------------------------------------------------------------- Screen Glass (zero-bitmap)

    private static void drawScreenGlass(
            Canvas canvas, float ox, float oy,
            float w,
            float h,
            float r,
            float density,
            int explicitTint,
            int role,
            boolean isActivated,
            float press,
            float touchX,
            float touchY,
            int alpha,
            Look l) {
        ScreenGlassStyle.Spec spec = l.screenSpec != null ? l.screenSpec : ScreenGlassStyle.Spec.defaults();
        int accentRgb = explicitTint != 0 ? (explicitTint & 0x00FFFFFF) : 0;
        ScreenGlassStyle.RoleMaterial mat = ScreenGlassStyle.resolveRoleMaterial(
                role, isActivated, l.appearanceDark, spec.keyOpacityPct, spec.actionPct, accentRgb);
        float effShine = spec.shine * mat.shineMultiplier;
        float effPrism = l.tier == ColorOs17Prefs.TIER_FULL ? spec.prism : 0f;
        float effShadow = spec.shadow * mat.shadowMultiplier;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && l.tier != ColorOs17Prefs.TIER_SOLID
                && canvas.isHardwareAccelerated()
                && !screenShaderFailed) {
            try {
                drawScreenHardware(canvas, ox, oy, l.bend, l.pull, w, h, r, density, mat.filmRgb, mat.faceOpacity,
                        spec.bevelScale, effShine, effPrism, effShadow, press, spec.pressGlow,
                        touchX, touchY, alpha);
            } catch (RuntimeException failure) {
                screenShaderFailed = true;
                Log.w(TAG, "screen glass shader", failure);
                drawScreenFallback(canvas, w, h, r, density, mat.filmRgb, mat.faceOpacity,
                        effShine, effShadow, press * spec.pressGlow, touchX, touchY, alpha);
            }
        } else {
            drawScreenFallback(canvas, w, h, r, density, mat.filmRgb, mat.faceOpacity,
                    effShine, effShadow, press * spec.pressGlow, touchX, touchY, alpha);
        }

        // Optional Enhanced Readability: compact opposite-luminance feather strictly behind the glyph
        // (keeps outer glass bevel & wide spacebar edges completely see-through).
        if (spec.enhancedReadability
                && role != ScreenGlassStyle.ROLE_POPUP
                && role != ScreenGlassStyle.ROLE_ACTION
                && !isActivated) {
            drawEnhancedGlyphBacking(canvas, w, h, density, l.letterColor, l.lightInk, alpha);
        }
    }

    @RequiresApi(33)
    private static void drawScreenHardware(
            Canvas canvas, float ox, float oy, float bend, float pull,
            float w, float h,
            float radius, float density,
            int filmRgb, float faceOpacity,
            float bevelScale,
            float shine, float prism, float shadow,
            float press, float glowStrength,
            float touchX, float touchY,
            int alpha) {
        RuntimeShader s;
        if (screenShader instanceof RuntimeShader cached) {
            s = cached;
        } else {
            s = new RuntimeShader(SCREEN_GLASS_SHADER);
            screenShader = s;
        }
        float m = Math.min(w, h) * 0.5f;
        float bevel = Math.max(1f, Math.min(
                m * 0.88f,
                Math.min(m * 0.82f, 15.5f * density) * bevelScale));
        float room = 3.5f * density;
        float pressed = Math.max(0f, Math.min(1f, press));

        s.setFloatUniform("size", w, h);
        s.setFloatUniform("scene", ox, oy, bend, pressed * pull);
        s.setFloatUniform("geom", Math.min(radius, m), density, bevel, room);
        s.setFloatUniform("optics", shine, prism, shadow, Math.max(0, Math.min(255, alpha)) / 255f);
        s.setFloatUniform("face", faceOpacity, pressed);
        s.setFloatUniform("touch", touchX, touchY, pressed * glowStrength, Math.max(28f * density, h * 0.76f));
        s.setColorUniform("film", filmRgb | 0xFF000000);

        GLASS.setAlpha(255);
        GLASS.setShader(s);
        try {
            canvas.drawRect(-room, -room, w + room, h + room, GLASS);
        } finally {
            GLASS.setShader(null);
        }
    }

    /** Zero-bitmap Canvas fallback for Android 12, software canvases, Solid tier, or shader failure. */
    private static void drawScreenFallback(
            Canvas canvas,
            float w, float h, float r, float density,
            int filmRgb, float faceOpacity,
            float shine, float shadow,
            float pressGlow, float touchX, float touchY, int alpha) {
        float af = Math.max(0, Math.min(255, alpha)) / 255f;
        if (af <= 0.002f) return;

        // 1. Two soft offset shadow passes
        if (shadow > 0.01f) {
            FLAT.setShader(null);
            FLAT.setStyle(Paint.Style.FILL);
            int s1 = Math.min(255, Math.round(0.08f * shadow * af * 255f));
            int s2 = Math.min(255, Math.round(0.04f * shadow * af * 255f));
            if (s1 > 0) {
                GUARD_BOX.set(0.2f * density, 0.72f * density, w + 0.2f * density, h + 0.72f * density);
                FLAT.setColor(s1 << 24);
                canvas.drawRoundRect(GUARD_BOX, r, r, FLAT);
            }
            if (s2 > 0) {
                GUARD_BOX.set(0f, 1.35f * density, w, h + 1.35f * density);
                FLAT.setColor(s2 << 24);
                canvas.drawRoundRect(GUARD_BOX, r, r, FLAT);
            }
        }

        // 2. Transparent role-specific body
        FLAT.setShader(null);
        FLAT.setStyle(Paint.Style.FILL);
        int bodyA = Math.min(255, Math.round(faceOpacity * af * 255f));
        if (bodyA > 0) {
            FLAT.setColor((filmRgb & 0x00FFFFFF) | (bodyA << 24));
            canvas.drawRoundRect(BOX, r, r, FLAT);
        }

        // 3. Subtle overhead dome sheen (cached per geometry)
        if (shine > 0.01f) {
            int domeA = Math.min(255, Math.round(0.065f * shine * af * 255f));
            if (domeA > 0) {
                long domeKey = (((long) Math.round(h)) << 16) | (domeA & 0xFF);
                LinearGradient domeGrad = SCREEN_DOME_CACHE.get(domeKey);
                if (domeGrad == null) {
                    if (SCREEN_DOME_CACHE.size() > 32) SCREEN_DOME_CACHE.clear();
                    domeGrad = new LinearGradient(0f, 0f, 0f, Math.max(1f, h * 0.45f),
                            (domeA << 24) | 0xFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
                    SCREEN_DOME_CACHE.put(domeKey, domeGrad);
                }
                FLAT.setShader(domeGrad);
                FLAT.setAlpha(255);
                canvas.drawRoundRect(BOX, r, r, FLAT);
                FLAT.setShader(null);
            }
        }

        // 4. Pressed radial glow
        if (pressGlow > 0.01f) {
            int ga = Math.min(255, Math.round(Math.min(0.32f, pressGlow * 0.24f) * af * 255f));
            if (ga > 0) {
                float rad = Math.max(24f * density, h * 0.72f);
                FLAT.setShader(new RadialGradient(touchX, touchY, rad,
                        (ga << 24) | 0xFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(BOX, r, r, FLAT);
                FLAT.setShader(null);
            }
        }

        // A second inset band for the light leaving the bevel on software canvases.
        float inset = Math.min(0.15f * Math.min(w, h), 3.4f * density);
        if (shine > 0.01f && inset > 1f) {
            RIM.setStyle(Paint.Style.STROKE);
            RIM.setStrokeWidth(inset * 0.70f);
            RIM.setShader(null);
            RIM.setColor((Math.min(90, Math.round(shine * af * 36f)) << 24) | 0xE1F3FF);
            GUARD_BOX.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(GUARD_BOX, Math.max(0f, r - inset), Math.max(0f, r - inset), RIM);
        }

        // 5. Narrow internal dark shoulder (visible against white apps)
        float shoulderStroke = Math.max(1f, 0.85f * density);
        int shoulderA = Math.min(255, Math.round(0.09f * af * 255f));
        if (shoulderA > 0) {
            RIM.setShader(null);
            RIM.setStyle(Paint.Style.STROKE);
            RIM.setStrokeWidth(shoulderStroke);
            RIM.setColor((shoulderA << 24) | 0x060911);
            GUARD_BOX.set(shoulderStroke, shoulderStroke, w - shoulderStroke, h - shoulderStroke);
            canvas.drawRoundRect(GUARD_BOX, Math.max(0f, r - shoulderStroke), Math.max(0f, r - shoulderStroke), RIM);
        }

        // 6. Inset diagonal directional specular edge highlight (cached per geometry)
        if (shine > 0.01f) {
            float line = Math.max(1f, 0.72f * density);
            int rimAlpha = Math.min(255, Math.round(Math.min(1.1f, shine) * af * 255f));
            long rimKey = (((long) Math.round(w) & 0xFFFF) << 32) | (((long) Math.round(h) & 0xFFFF) << 16);
            LinearGradient rimGrad = SCREEN_RIM_CACHE.get(rimKey);
            if (rimGrad == null) {
                if (SCREEN_RIM_CACHE.size() > 48) SCREEN_RIM_CACHE.clear();
                rimGrad = new LinearGradient(0f, 0f, Math.max(1f, w), Math.max(1f, h),
                        new int[]{0xD9FFFFFF, 0x35FFFFFF, 0x08FFFFFF, 0x24FFFFFF, 0xA6FFFFFF},
                        new float[]{0f, 0.20f, 0.47f, 0.76f, 1f},
                        Shader.TileMode.CLAMP);
                SCREEN_RIM_CACHE.put(rimKey, rimGrad);
            }
            RIM.setStyle(Paint.Style.STROKE);
            RIM.setStrokeWidth(line);
            RIM.setShader(rimGrad);
            RIM.setAlpha(rimAlpha);
            GUARD_BOX.set(line * 0.5f, line * 0.5f, w - line * 0.5f, h - line * 0.5f);
            canvas.drawRoundRect(GUARD_BOX, r, r, RIM);
            RIM.setShader(null);
            RIM.setAlpha(255);
        }
    }

    /** Compact opposite-luminance feather centered strictly behind the glyph area. */
    private static void drawEnhancedGlyphBacking(
            Canvas canvas, float w, float h, float density, int letterInk, boolean lightInk, int alpha) {
        float protection = ScreenGlassStyle.computeReadabilityProtection(letterInk, lightInk);
        if (protection <= 0.01f) return;
        float af = Math.max(0, Math.min(255, alpha)) / 255f;
        int centerA = Math.min(255, Math.round(protection * 0.78f * af * 255f));
        if (centerA <= 2) return;
        int rgb = lightInk ? 0x090B12 : 0xFFFFFF;
        // Clamp backing width to glyph footprint so wide spacebars remain see-through across their sides
        float gw = Math.min(w * 0.66f, Math.max(26f * density, h * 0.92f));
        float gh = Math.min(h * 0.62f, 28f * density);
        float cx = w * 0.5f, cy = h * 0.5f;
        float rx = gw * 0.5f, ry = gh * 0.5f;
        GUARD_BOX.set(cx - rx, cy - ry, cx + rx, cy + ry);
        float cr = Math.min(rx, ry);
        GUARD_PAINT.setColor((centerA << 24) | rgb);
        canvas.drawRoundRect(GUARD_BOX, cr, cr, GUARD_PAINT);
    }

    // ---------------------------------------------------------------- continuous ground, mist & live silk sheet

    /**
     * Draws the translucent Optical Silk sheet in Live Silk mode using the exact shared coordinate
     * system across the keyboard root and joined bottom navigation strip.
     */
    static void drawLiveSheet(Canvas canvas, View host, RectF area, int fallback) {
        Look l = look;
        int alpha = Math.max(0, Math.min(255, Math.round(sheetAlpha * 255f)));
        if (sharp == null || l == null || sharpShader == null) {
            FLAT.setShader(null);
            FLAT.setColor((fallback & 0x00FFFFFF) | (alpha << 24));
            canvas.drawRect(area, FLAT);
            return;
        }
        float[] at = origin(host);
        place(sharpShader, sharp, at[0], at[1]);
        FLAT.setShader(sharpShader);
        FLAT.setAlpha(alpha);
        canvas.drawRect(area, FLAT);
        place(sharpShader, sharp, 0, 0);
        FLAT.setShader(null);
        FLAT.setAlpha(255);
    }

    /**
     * Draws the refracting picture or Optical Silk backdrop behind the keyboard and joined bottom
     * navigation strip, with seamless AGSL top mist (toolbar/suggestions) and bottom mist.
     */
    static void ground(Canvas canvas, View host, RectF area, float calmTo, float density, int fallback) {
        Look l = look;
        if (sharp == null || l == null || !canvas.isHardwareAccelerated()) {
            FLAT.setShader(null);
            FLAT.setAlpha(255);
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
        place(sharpShader, sharp, 0, 0);

        boolean fullMist = calmTo >= GlassGroundDrawable.WHOLE * 0.5f;
        float topLine = fullMist ? 0f : (calmTo > 0f ? oy + calmTo : 0f);
        float footLine = footSceneY;
        boolean wantTop = fullMist || (topLine > 0f && l.topMist > 0);
        boolean wantLow = !fullMist && footLine >= 0f && l.lowMist > 0;

        if ((wantTop || wantLow)
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !mistShaderFailed
                && calm != null && topTint != null && low != null && lowTint != null) {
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
                mistShaderFailed = true;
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
                int veilColor = l.lightInk ? 0x50000000 : 0x78FFFFFF;
                FLAT.setColor(veilColor);
                canvas.drawRect(area, FLAT);
            } else if (calmTo > area.top) {
                canvas.drawRect(area.left, area.top, area.right, Math.min(area.bottom, calmTo), FLAT);
            }
            place(calmShader, calm, 0, 0);
        }
        FLAT.setShader(null);
    }
}
