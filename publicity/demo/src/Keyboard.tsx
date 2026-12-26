import {useCurrentFrame} from 'remotion';
import {contourLight, type Style} from './contour';
import {FONT} from './fonts';
import {Icon, type IconName} from './Icon';
import {LightBar} from './LightBar';
import {FPS, PRESSES} from './timeline';
import {css, DEFAULTS, palette, type Rgba} from './tokens';

/** Everything here is in dp, measured from a 411 dp wide device. */
export const KB = {width: 411, height: 306, toolbar: 53};

const KEY = {w: 35, h: 44.6, pitch: 40.45, left: 5.8, top: 59, row: 53.7};
/** The runtime casts light on keys up to 64 dp from the finger. */
const LIGHT_RADIUS = 64;

type KeyDef = {
  id: string;
  x: number;
  y: number;
  w: number;
  role: 'letter' | 'modifier' | 'space' | 'enter';
  icon?: IconName;
  label?: string;
  hint?: string;
};

const row = (letters: string, y: number, left: number, hints = false): KeyDef[] =>
  [...letters].map((id, i) => ({
    id,
    x: left + i * KEY.pitch,
    y: KEY.top + y * KEY.row,
    w: KEY.w,
    role: 'letter',
    label: id,
    hint: hints ? String((i + 1) % 10) : undefined,
  }));

const bottom = KEY.top + 3 * KEY.row;
const KEYS: KeyDef[] = [
  ...row('qwertyuiop', 0, KEY.left, true),
  ...row('asdfghjkl', 1, KEY.left + KEY.pitch / 2),
  {id: 'shift', x: KEY.left, y: KEY.top + 2 * KEY.row, w: 55, role: 'modifier', icon: 'shift'},
  ...row('zxcvbnm', 2, KEY.left + KEY.pitch * 1.5),
  {id: 'delete', x: 349.8, y: KEY.top + 2 * KEY.row, w: 55.4, role: 'modifier', icon: 'backspace'},
  {id: 'symbols', x: KEY.left, y: bottom, w: 55, role: 'modifier', label: '?123'},
  {id: ',', x: KEY.left + KEY.pitch * 1.5, y: bottom, w: KEY.w, role: 'modifier', label: ','},
  {id: 'emoji', x: KEY.left + KEY.pitch * 2.5, y: bottom, w: KEY.w, role: 'modifier', icon: 'emoji'},
  {id: 'space', x: KEY.left + KEY.pitch * 3.5, y: bottom, w: 156.4, role: 'space'},
  {id: '.', x: 309.4, y: bottom, w: KEY.w, role: 'modifier', label: '.'},
  {id: 'enter', x: 349.8, y: bottom, w: 55.4, role: 'enter', icon: 'return'},
];

const HOLD = 3;

/** Critically damped press, then the runtime's "Normal" release spring (0.215 s, bounce 0.2). */
const pressAmount = (frame: number, id: string) => {
  const last = PRESSES.filter((p) => p.key === id && p.frame <= frame).at(-1);
  if (!last) return 0;
  const t = frame - last.frame;
  if (t <= HOLD) return Math.min(1, (t + 1) / 2);
  const s = (t - HOLD) / FPS;
  const omega = (2 * Math.PI) / 0.215;
  const zeta = 0.8;
  const damped = omega * Math.sqrt(1 - zeta * zeta);
  return Math.exp(-zeta * omega * s) * (Math.cos(damped * s) + ((zeta * omega) / damped) * Math.sin(damped * s));
};

export type KeyboardProps = {
  dark: boolean;
  accent: [number, number, number];
  shift?: boolean;
  keyCorner?: number;
  keyOpacity?: number;
  contour?: number;
  /** 0 shows the toolbar, 1 shows the Rambler light bar. */
  rambler?: number;
  level?: number;
  confirmPress?: number;
};

const Surface: React.FC<{
  w: number;
  h: number;
  radius: number;
  style: Style;
  fill: Rgba;
  light: [number, number];
  contour: number;
}> = ({w, h, radius, style, fill, light, contour}) => (
  <>
    <div style={{position: 'absolute', inset: 0, borderRadius: radius, background: css(fill)}} />
    <img
      alt=""
      src={contourLight(w, h, radius, style, light)}
      style={{position: 'absolute', inset: 0, width: w, height: h, opacity: contour / 100}}
    />
  </>
);

export const Keyboard: React.FC<KeyboardProps> = ({
  dark,
  accent,
  shift = false,
  keyCorner = DEFAULTS.keyCorner,
  keyOpacity,
  contour = DEFAULTS.contour,
  rambler = 0,
  level = 0,
  confirmPress = 0,
}) => {
  const frame = useCurrentFrame();
  const p = palette(dark, keyOpacity);
  const radius = DEFAULTS.panelCorner;
  const lit = KEYS.map((k) => ({k, amount: Math.max(0, pressAmount(frame, k.id))})).filter((l) => l.amount > 0.02);

  const circle = (x: number, icon: IconName, opacity: number, fill: Rgba = p.pill, color = p.text, scale = 1) =>
    opacity > 0 && (
      <div
        key={`${icon}${x}`}
        style={{position: 'absolute', left: x - 17.5, top: 12, width: 35, height: 35, opacity, transform: `scale(${scale})`}}
      >
        <Surface w={35} h={35} radius={17.5} style="circle" fill={fill} light={p.pillLight} contour={contour} />
        <div style={{position: 'absolute', inset: 0, display: 'grid', placeItems: 'center', color}}>
          <Icon name={icon} size={22} />
        </div>
      </div>
    );

  return (
    <div style={{position: 'absolute', inset: 0, fontFamily: FONT, color: p.text}}>
      <div
        style={{
          position: 'absolute',
          inset: 0,
          borderRadius: `${radius}px ${radius}px 0 0`,
          background: css(p.panel),
          // Android's 56 px radius on a 2.75x screen is a sigma of about 12 dp.
          backdropFilter: 'blur(12px)',
        }}
      />
      <img
        alt=""
        src={contourLight(KB.width, 61.6, radius, 'panel', p.panelLight)}
        style={{position: 'absolute', top: 0, left: 0, width: KB.width, height: 61.6, opacity: contour / 100}}
      />

      {rambler > 0 && (
        <LightBar width={KB.width} height={KB.toolbar} time={frame / FPS} open={rambler} level={level} />
      )}
      {(['toolbox', 'sticker', 'gif', 'clipboard', 'mic'] as const).map((icon, i) =>
        circle(23.3 + i * 91.1, icon, 1 - rambler),
      )}
      {circle(23.3, 'close', rambler)}
      {circle(387.7, 'done', rambler, [...accent, 255], '#fff', 1 - confirmPress * 0.1)}

      {KEYS.map((k) => {
        const amount = pressAmount(frame, k.id);
        const cx = k.x + k.w / 2;
        const cy = k.y + KEY.h / 2;
        const isEnter = k.role === 'enter';
        const active = k.id === 'shift' && shift;
        const fill: Rgba = isEnter
          ? [...accent, 255]
          : active
            ? p.modifierActive
            : k.role === 'letter'
              ? p.letter
              : k.role === 'space'
                ? p.space
                : p.modifier;
        const glows = isEnter
          ? []
          : lit
              .map(({k: from, amount: a}) => ({
                x: from.x + from.w / 2 - k.x,
                y: from.y + KEY.h / 2 - k.y,
                a: a * (from === k ? 1 : 0.7),
                near: Math.hypot(from.x + from.w / 2 - cx, from.y + KEY.h / 2 - cy) < LIGHT_RADIUS,
              }))
              .filter((g) => g.near);
        return (
          <div
            key={k.id}
            style={{
              position: 'absolute',
              left: k.x,
              top: k.y,
              width: k.w,
              height: KEY.h,
              transform: `scale(${1 - amount * 0.06})`,
            }}
          >
            {!dark && (
              <div
                style={{position: 'absolute', inset: '1px 1.2px -0.9px', borderRadius: keyCorner, background: 'rgba(0,0,0,0.08)'}}
              />
            )}
            <Surface
              w={k.w}
              h={KEY.h}
              radius={keyCorner}
              style={isEnter ? 'action' : 'key'}
              fill={fill}
              light={isEnter ? p.actionLight : p.keyLight}
              contour={contour}
            />
            {glows.map((g, i) => (
              <div
                key={i}
                style={{
                  position: 'absolute',
                  inset: 0,
                  borderRadius: keyCorner,
                  background: `radial-gradient(circle ${LIGHT_RADIUS}px at ${g.x}px ${g.y}px, ${
                    dark ? `rgba(255,255,255,${0.2 * g.a})` : `rgba(41,101,219,${0.16 * g.a})`
                  }, transparent)`,
                }}
              />
            ))}
            <div
              style={{
                position: 'absolute',
                inset: 0,
                display: 'grid',
                placeItems: 'center',
                fontSize: k.id === 'symbols' ? 16 : 23,
                color: isEnter ? '#fff' : p.text,
                paddingBottom: k.role === 'letter' ? 2 : 0,
              }}
            >
              {k.icon ? (
                <Icon name={active ? 'shiftOn' : k.icon} size={24} />
              ) : shift && k.role === 'letter' ? (
                k.label!.toUpperCase()
              ) : (
                k.label
              )}
            </div>
            {k.hint && (
              <div style={{position: 'absolute', top: 2.5, right: 4.5, fontSize: 9, color: p.hint}}>{k.hint}</div>
            )}
          </div>
        );
      })}

      {lit
        .filter(({k}) => k.role === 'letter')
        .map(({k, amount}) => (
          <div
            key={k.id}
            style={{
              position: 'absolute',
              left: k.x - 3,
              top: k.y - 52,
              width: k.w + 6,
              height: 48,
              borderRadius: keyCorner + 2,
              background: css(p.popup),
              opacity: Math.min(1, amount * 1.4),
              boxShadow: '0 3px 8px rgba(0,0,0,0.18)',
              display: 'grid',
              placeItems: 'center',
              fontSize: 27,
            }}
          >
            {shift ? k.label!.toUpperCase() : k.label}
          </div>
        ))}
      <div
        style={{
          position: 'absolute',
          left: (KB.width - 108) / 2,
          bottom: 8,
          width: 108,
          height: 3.5,
          borderRadius: 2,
          background: dark ? 'rgba(255,255,255,0.85)' : 'rgba(0,0,0,0.7)',
        }}
      />
    </div>
  );
};
