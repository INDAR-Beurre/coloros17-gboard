/**
 * CONTOUR_AGSL from CouiContourShaderEngine, evaluated on the CPU.
 *
 * The shader mixes white over the key fill by `lightAlpha`. This returns that white layer on its own,
 * so a slider can fade it without rendering it again. The 0.7% dither is left out.
 */
const DENSITY = 2.75;
const OVERSAMPLE = 1.5;

export type Style = 'key' | 'circle' | 'panel' | 'action';

const clamp = (x: number, lo = 0, hi = 1) => Math.min(hi, Math.max(lo, x));
const mix = (a: number, b: number, t: number) => a + (b - a) * t;
const smooth = (lo: number, hi: number, x: number) => {
  const t = clamp((x - lo) / (hi - lo));
  return t * t * (3 - 2 * t);
};

const squircle = (x: number, y: number, hw: number, hh: number, r: number, n: number) => {
  const qx = Math.abs(x) - hw + r;
  const qy = Math.abs(y) - hh + r;
  if (qx > 0 && qy > 0) return (qx ** n + qy ** n) ** (1 / n) - r;
  return Math.max(qx, qy) - r;
};

type Surface = {w: number; h: number; radius: number; style: Style; line: number; glow: number};

const lightAt = (fx: number, fy: number, s: Surface) => {
  const {w, h, style} = s;
  const hw = w / 2;
  const hh = h / 2;
  const minHalf = Math.min(hw, hh);
  const isCircle = style === 'circle';
  const isPanel = style === 'panel';
  const px = fx - hw;
  const py = fy - hh;
  const topR = Math.min(s.radius, minHalf);
  const radius = isPanel && py >= 0 ? 0 : topR;
  const d = squircle(px, py, hw, hh, radius, isCircle || (!isPanel && topR >= minHalf - 0.75) ? 2 : 2.85);
  const coverage = 1 - smooth(-1.1, 0.65, d);
  if (coverage <= 0.001) return 0;

  const topW = Math.max(isPanel ? 4 : isCircle ? 5.2 : 5, (isPanel ? 2 : isCircle ? 2.7 : 2.6) * DENSITY);
  const botW = isPanel ? 5 : Math.max(isCircle ? 7.2 : 6.8, (isCircle ? 3.8 : 3.5) * DENSITY);
  const topA = clamp(s.line);
  const botA = isPanel ? 0 : clamp(s.line * (style === 'action' ? 0.65 : 1.12));
  const depth = Math.max(
    4,
    isPanel
      ? Math.min(h * 0.42, 11 * DENSITY)
      : isCircle
        ? Math.min(minHalf * 0.92, 15 * DENSITY)
        : Math.min(minHalf * 0.75, 12 * DENSITY),
  );
  const sideMin = isCircle ? 0.07 : 0.1;
  const ny = clamp(py / hh, -1, 1);
  const nx = clamp(Math.abs(px) / hw);
  const yNorm = clamp(fy / h);

  let dirTop: number;
  let dirBot: number;
  if (isPanel) {
    dirTop =
      (1 - smooth(0, Math.max(topR * 1.18, 22), fy)) * (1 - smooth(0.42, 0.86, yNorm)) * mix(1, 0.34, smooth(0.64, 1, nx));
    dirBot = 0;
  } else if (isCircle) {
    const len = Math.hypot(px, py) || 1;
    const dot = (-0.08 * px - 0.997 * py) / len;
    dirTop = mix(sideMin, 1, smooth(-0.05, 0.96, dot));
    dirBot = mix(sideMin, 1, smooth(-0.08, 0.96, -dot));
  } else {
    const mid = (1 - smooth(0.32, 0.94, Math.abs(ny))) * smooth(0.62, 0.98, nx);
    const side = mix(1, sideMin, mid);
    dirTop = (1 - smooth(-0.84, 0.14, ny)) * side;
    dirBot = smooth(-0.14, 0.84, ny) * side;
  }

  const outer = 1 - smooth(-2.45, 0.65, d);
  const topIn = smooth(-topW, -1.1, d);
  const topBevel = (topIn ** 1.8 * 0.68 + topIn * 0.32) * outer;
  const botIn = smooth(-botW, -1.1, d);
  const botBevel = (botIn ** 1.65 * 0.62 + botIn * 0.38) * outer;
  const crisp = (1 - smooth(-1.55, 0.35, d)) * smooth(-2.45, -0.5, d);
  const crispTop = style === 'action' ? 2.55 : isPanel ? 0.88 : 0.72;
  const crispBot = style === 'action' ? 1.05 : 0.62;
  const rim = clamp(
    topBevel * dirTop * topA + botBevel * dirBot * botA + crisp * (dirTop * topA * crispTop + dirBot * botA * crispBot),
    0,
    0.88,
  );

  const band = smooth(-depth, 0, d);
  const curve = band ** 1.95 * 0.72 + band * 0.28;
  const glowDir = isPanel
    ? (1 - smooth(0.02, 0.42, yNorm)) * mix(1, 0.3, smooth(0.62, 1, nx))
    : isCircle
      ? smooth(-0.3, 0.96, ny) * 0.96 + (1 - smooth(-0.96, 0.3, ny)) * 0.28
      : smooth(-0.22, 0.96, ny) * 0.92 + (1 - smooth(-0.96, 0.22, ny)) * 0.36;
  const inner = clamp(curve * glowDir * s.glow, 0, 0.4);
  return clamp(rim + inner * (1 - rim)) * coverage;
};

const cache = new Map<string, string>();

/** White light layer for a surface. Sizes are in dp. */
export const contourLight = (wDp: number, hDp: number, radiusDp: number, style: Style, [line, glow]: [number, number]) => {
  const key = [wDp, hDp, radiusDp.toFixed(1), style, line, glow].join(':');
  const hit = cache.get(key);
  if (hit) return hit;
  const s: Surface = {w: wDp * DENSITY, h: hDp * DENSITY, radius: Number(radiusDp.toFixed(1)) * DENSITY, style, line, glow};
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(s.w * OVERSAMPLE);
  canvas.height = Math.round(s.h * OVERSAMPLE);
  const ctx = canvas.getContext('2d')!;
  const image = ctx.createImageData(canvas.width, canvas.height);
  for (let y = 0; y < canvas.height; y++) {
    for (let x = 0; x < canvas.width; x++) {
      const a = lightAt(((x + 0.5) * s.w) / canvas.width, ((y + 0.5) * s.h) / canvas.height, s);
      const i = (y * canvas.width + x) * 4;
      image.data[i] = image.data[i + 1] = image.data[i + 2] = 255;
      image.data[i + 3] = Math.round(a * 255);
    }
  }
  ctx.putImageData(image, 0, 0);
  const url = canvas.toDataURL();
  cache.set(key, url);
  return url;
};
