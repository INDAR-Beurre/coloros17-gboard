import {useLayoutEffect, useRef} from 'react';

const RES = 4;

const smooth = (lo: number, hi: number, x: number) => {
  const t = Math.min(1, Math.max(0, (x - lo) / (hi - lo)));
  return t * t * (3 - 2 * t);
};

/** Drawn after device recordings of Gboard's Rambler bar: a blue floor glow with plumes of white diamonds. */
export const LightBar: React.FC<{width: number; height: number; time: number; open: number; level: number}> = ({
  width,
  height,
  time,
  open,
  level,
}) => {
  const ref = useRef<HTMLCanvasElement>(null);

  useLayoutEffect(() => {
    const ctx = ref.current!.getContext('2d')!;
    ctx.setTransform(RES, 0, 0, RES, 0, 0);
    ctx.clearRect(0, 0, width, height);
    if (open <= 0) return;

    ctx.save();
    ctx.beginPath();
    ctx.roundRect(0, 0, width, height, [0, 0, 24, 24]);
    ctx.clip();

    const reach = height * (0.45 + 0.4 * level);
    const glow = ctx.createLinearGradient(0, height, 0, height - reach);
    glow.addColorStop(0, `rgba(150,186,255,${0.95 * open})`);
    glow.addColorStop(0.09, `rgba(84,138,250,${0.9 * open})`);
    glow.addColorStop(0.38, `rgba(48,112,232,${0.5 * open})`);
    glow.addColorStop(1, 'rgba(48,112,232,0)');
    ctx.fillStyle = glow;
    ctx.fillRect(0, 0, width, height);

    const pitch = 3.6;
    const plumes = [0, 1, 2, 3].map((i) => ({
      x: width * (0.2 + 0.2 * i) + Math.sin(time * 0.9 + i * 2.1) * 26,
      lean: Math.sin(time * 0.6 + i * 1.7) * 0.9,
      width: 20 + 9 * Math.sin(time * 1.3 + i * 1.1),
      power: 0.65 + 0.35 * Math.sin(time * 2.1 + i * 2.6),
    }));
    for (let row = 0; row * pitch * 0.5 < height; row++) {
      const y = height - row * pitch * 0.5;
      const up = 1 - y / height;
      for (let x = row % 2 ? pitch / 2 : 0; x < width; x += pitch) {
        let v = 0;
        for (const p of plumes) {
          const dx = (x - p.x - p.lean * up * height) / (p.width * (0.7 + up * 0.9));
          v += Math.exp(-dx * dx * 1.6) * p.power;
        }
        v *= smooth(1.1, 0.1, up) * (0.25 + 0.9 * level) * open;
        v *= smooth(48, 90, x) * smooth(48, 90, width - x);
        const size = pitch * 0.46 * Math.min(1, v * 1.25);
        if (size < 0.3) continue;
        ctx.fillStyle = `rgba(255,255,255,${Math.min(0.95, 0.15 + v * 0.85)})`;
        ctx.beginPath();
        ctx.moveTo(x, y - size);
        ctx.lineTo(x + size, y);
        ctx.lineTo(x, y + size);
        ctx.lineTo(x - size, y);
        ctx.fill();
      }
    }
    ctx.restore();
  }, [width, height, time, open, level]);

  return <canvas ref={ref} width={width * RES} height={height * RES} style={{position: 'absolute', inset: 0, width, height}} />;
};
