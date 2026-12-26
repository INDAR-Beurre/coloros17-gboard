import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {Card, Segments, Slider} from './Controls';
import {FONT} from './fonts';
import {KB} from './Keyboard';
import {Phone, PHONE} from './Phone';
import {DICTATION, HEADLINE, headlineLength, ramp, SCENE, track, typedMessage} from './timeline';
import {ACCENT, AUTO_KEY_OPACITY, DEFAULTS} from './tokens';

const LEFT = 120;

const ink = (dark: boolean) =>
  dark ? {stage: '#090b10', title: '#f3f6fb', body: '#a9b3c3'} : {stage: '#e4eef8', title: '#10233b', body: '#48617c'};

/** Visible between two frames, easing in from below and out in place. */
const presence = (frame: number, from: number, to: number, fade = 14) => {
  const enter = ramp(frame, from, fade + 6);
  return {opacity: enter * (1 - ramp(frame, to - fade, fade)), transform: `translateY(${(1 - enter) * 28}px)`};
};

const Caption: React.FC<{dark: boolean; from: number; to: number; top: number; title: string; body: string; children?: React.ReactNode}> = ({
  dark,
  from,
  to,
  top,
  title,
  body,
  children,
}) => {
  const frame = useCurrentFrame();
  if (frame < from || frame >= to) return null;
  const c = ink(dark);
  return (
    <div style={{position: 'absolute', left: LEFT, top, width: 740, ...presence(frame, from, to)}}>
      <div style={{fontSize: 92, fontWeight: 600, letterSpacing: '-0.035em', lineHeight: 1.04, color: c.title}}>{title}</div>
      <div style={{fontSize: 36, lineHeight: 1.42, color: c.body, marginTop: 26, maxWidth: 660}}>{body}</div>
      {children}
    </div>
  );
};

const Headline: React.FC<{dark: boolean}> = ({dark}) => {
  const frame = useCurrentFrame();
  if (frame >= SCENE.glass + 10) return null;
  const c = ink(dark);
  const typing = headlineLength(frame);
  const caret = frame < 92 && (typing < HEADLINE.length || Math.floor(frame / 9) % 2 === 0);
  return (
    <div style={{position: 'absolute', top: 84, width: '100%', textAlign: 'center', opacity: 1 - ramp(frame, SCENE.glass - 12, 14)}}>
      <div style={{fontSize: 132, fontWeight: 600, letterSpacing: '-0.04em', lineHeight: 1.1, color: c.title, height: 146}}>
        {HEADLINE.slice(0, typing)}
        <span style={{display: 'inline-block', width: 6, height: 112, margin: '0 -3px -14px', background: '#2965db', opacity: caret ? 1 : 0}} />
        <span style={{opacity: 0}}>{HEADLINE.slice(typing)}</span>
      </div>
      <div style={{fontSize: 38, color: c.body, marginTop: 14, ...presence(frame, 80, 10_000)}}>
        The ColorOS 17 keyboard look, as a patch for Gboard
      </div>
    </div>
  );
};

/** Color behind the floating keyboard in the first and last shot, so the glass has something to blur. */
const Wallpaper: React.FC<{dark: boolean; opacity: number}> = ({dark, opacity}) => {
  const t = useCurrentFrame() / 30;
  const colors = dark ? ['#1f5fe0', '#0c8f86', '#c4456a'] : ['#5aa2ff', '#ffc27a', '#58c9b4'];
  const ribbons = [
    {y: 690, sway: 70, width: 150, speed: 0.5},
    {y: 850, sway: -90, width: 170, speed: 0.4},
    {y: 1010, sway: 60, width: 140, speed: 0.6},
  ];
  return (
    <svg width={1920} height={1080} style={{position: 'absolute', opacity}}>
      {ribbons.map((r, i) => {
        const a = r.sway * Math.sin(t * r.speed + i);
        const b = r.sway * Math.cos(t * r.speed + i * 2);
        return (
          <path
            key={i}
            d={`M-100 ${r.y + a}C400 ${r.y - 190 + b} 700 ${r.y + 200 + a} 1060 ${r.y + b}S1700 ${r.y - 170 + a} 2020 ${r.y + 60 + b}`}
            fill="none"
            stroke={colors[i]}
            strokeWidth={r.width}
          />
        );
      })}
    </svg>
  );
};

const World: React.FC<{dark: boolean}> = ({dark}) => {
  const frame = useCurrentFrame();
  const c = ink(dark);

  // The phone's position is its bottom left corner on the stage.
  const home = {x: 1040, y: 1040, s: 1.84};
  const hero = {x: 960 - KB.width * 1.18, y: 1130, s: 2.36};
  const macro = {x: 910, y: 1590, s: 4.1};
  const stops: [number, typeof home][] = [
    [SCENE.glass - 12, hero],
    [SCENE.glass + 26, home],
    [SCENE.contour, home],
    [SCENE.contour + 34, macro],
    [SCENE.custom - 14, macro],
    [SCENE.custom + 22, home],
    [SCENE.end, home],
    [SCENE.end + 36, hero],
  ];
  const cam = (axis: keyof typeof home) => track(frame, stops.map(([f, s]) => [f, s[axis]]));
  const rise = (1 - ramp(frame, 0, 26)) * 500;
  const app = track(frame, [[SCENE.glass - 8, 0], [SCENE.glass + 18, 1], [SCENE.end, 1], [SCENE.end + 22, 0]]);

  const scroll = track(frame, [
    [SCENE.glass + 20, 60],
    [SCENE.glass + 62, 420],
    [SCENE.glass + 72, 420],
    [SCENE.glass + 120, 830],
    [SCENE.theme + 60, 830],
    [SCENE.theme + 100, 960],
    [SCENE.custom + 30, 960],
    [SCENE.custom + 130, 1080],
    [SCENE.rambler, 1080],
    [SCENE.rambler + 40, 1290],
  ]);

  const C = SCENE.custom;
  const contour = track(frame, [
    [SCENE.contour + 34, DEFAULTS.contour],
    [SCENE.contour + 52, 0],
    [SCENE.contour + 62, 0],
    [SCENE.contour + 92, 100],
    [C, 100],
    [C + 20, DEFAULTS.contour],
  ]);
  const keyCorner = track(frame, [[C + 32, 11], [C + 50, 18], [C + 58, 18], [C + 78, 5], [C + 170, 5], [C + 188, 11]]);
  const keyOpacity = track(frame, [[C + 84, AUTO_KEY_OPACITY], [C + 108, 45], [C + 170, 45], [C + 188, AUTO_KEY_OPACITY]]);
  const source = track(frame, [[C + 116, 2], [C + 124, 3], [C + 142, 3], [C + 150, 4]]);
  const blue = dark ? ACCENT.blueDark : ACCENT.blueLight;
  const accent = [0, 1, 2].map((i) =>
    Math.round(
      track(frame, [
        [C + 116, blue[i]],
        [C + 124, ACCENT.rose[i]],
        [C + 142, ACCENT.rose[i]],
        [C + 150, ACCENT.custom[i]],
        [C + 170, ACCENT.custom[i]],
        [C + 188, blue[i]],
      ]),
    ),
  ) as [number, number, number];

  const turn = DICTATION.findLast((d) => frame >= d.start - 14);
  const rambler = turn ? track(frame, [[turn.start - 14, 0], [turn.start - 4, 1], [turn.confirm, 1], [turn.confirm + 8, 0]]) : 0;
  const speaking = turn && frame < turn.confirm ? ramp(frame, turn.start, 6) : 0;
  const level = speaking * (0.62 + 0.24 * Math.sin(frame * 0.42) + 0.14 * Math.sin(frame * 0.97 + 1));
  const inserted = turn && frame >= turn.confirm + 6 && frame < SCENE.end + 20 ? turn.clean : typedMessage(frame);

  return (
    <AbsoluteFill style={{background: c.stage, fontFamily: FONT, overflow: 'hidden'}}>
      <Wallpaper dark={dark} opacity={1 - app} />
      <div
        style={{
          position: 'absolute',
          left: 0,
          top: 0,
          transform: `translate(${cam('x')}px, ${cam('y') - PHONE.height * cam('s') + rise}px) scale(${cam('s')})`,
          transformOrigin: '0 0',
        }}
      >
        <Phone
          scroll={scroll}
          app={app}
          field={inserted}
          keyboard={{
            dark,
            accent,
            contour,
            keyCorner,
            keyOpacity: dark && frame > C + 84 && frame < C + 188 ? keyOpacity : undefined,
            shift: headlineLength(frame) <= 1 && frame < SCENE.glass,
            rambler,
            level,
            confirmPress: turn ? track(frame, [[turn.confirm - 5, 0], [turn.confirm - 1, 1], [turn.confirm + 5, 0]]) : 0,
          }}
        />
      </div>

      <Headline dark={dark} />
      <Caption
        dark={dark}
        from={SCENE.glass + 16}
        to={SCENE.theme + 4}
        top={350}
        title="Frosted glass"
        body="The app behind the keyboard shows through, blurred live as it scrolls."
      />
      <Caption
        dark={dark}
        from={SCENE.theme + 4}
        to={SCENE.contour + 8}
        top={350}
        title="Light and dark"
        body="Match the system, or keep one theme all day."
      />
      <Caption
        dark={dark}
        from={SCENE.contour + 20}
        to={SCENE.custom}
        top={250}
        title="Contour glow"
        body="A fine line of light along the edges of the panel, keys and toolbar."
      >
        <div style={{marginTop: 48}}>
          <Card>
            <Slider label="Contour intensity" value={contour} min={0} max={100} unit="%" />
          </Card>
        </div>
      </Caption>
      <Caption
        dark={dark}
        from={SCENE.custom + 12}
        to={SCENE.rambler}
        top={130}
        title="Tune it live"
        body="A ColorOS 17 UI page sits inside Gboard’s own settings."
      >
        <div style={{marginTop: 44}}>
          <Card>
            <Slider label="Key corner radius" value={keyCorner} min={4} max={18} unit="dp" />
            <Slider label="Keycap glass opacity" value={keyOpacity} min={8} max={95} unit="%" />
            <Segments label="Accent source" options={['Monet', 'Normal', 'Blue', 'Rose', 'Custom']} selected={source} />
          </Card>
        </div>
      </Caption>
      <Caption
        dark={dark}
        from={SCENE.rambler + 8}
        to={SCENE.end + 4}
        top={170}
        title="Offline Rambler"
        body="Dictate without a connection. One optional speech pack covers English, German and French."
      />
      {DICTATION.map((d, i) => {
        const to = DICTATION[i + 1] ? DICTATION[i + 1].start - 4 : SCENE.end + 4;
        if (frame < d.start - 10 || frame >= to) return null;
        const words = d.spoken.split(' ');
        const said = Math.ceil(ramp(frame, d.start, 1) * ((frame - d.start) / (d.confirm - d.start - 14)) * words.length);
        const cleaned = ramp(frame, d.confirm, 10);
        return (
          <div key={d.language} style={{position: 'absolute', left: LEFT, top: 590, width: 740, ...presence(frame, d.start - 10, to, 8)}}>
            <div style={{fontSize: 28, color: '#6c9dff'}}>Spoken in {d.language}</div>
            <div style={{fontSize: 46, lineHeight: 1.35, color: c.title, marginTop: 14}}>
              {words.map((w, n) => (
                <span key={n} style={{opacity: n >= said ? 0 : d.dropped.includes(n) ? 1 - cleaned * 0.68 : 1}}>
                  <span style={d.dropped.includes(n) && cleaned > 0.5 ? {textDecoration: 'line-through 3px'} : undefined}>{w}</span>{' '}
                </span>
              ))}
            </div>
          </div>
        );
      })}

      {frame >= SCENE.end + 20 && (
        <div style={{position: 'absolute', top: 62, width: '100%', textAlign: 'center', ...presence(frame, SCENE.end + 20, 10_000)}}>
          <div style={{fontSize: 104, fontWeight: 600, letterSpacing: '-0.035em', lineHeight: 1.1, color: c.title}}>
            ColorOS 17 for Gboard
          </div>
          <div style={{fontSize: 38, color: c.title, marginTop: 20}}>github.com/INDAR-Beurre/coloros17-gboard</div>
          <div style={{fontSize: 27, lineHeight: 1.45, color: c.body, marginTop: 18}}>
            Unofficial open source patch for Gboard 18.8.3, applied with Morphe Manager.
            <br />
            Not affiliated with Google, OPPO or Morphe. Interface redrawn in code.
          </div>
        </div>
      )}
    </AbsoluteFill>
  );
};

export const Demo: React.FC = () => {
  const frame = useCurrentFrame();
  const wipe = ramp(frame, SCENE.theme + 22, 44);
  const edge = -500 + wipe * 2920;
  return (
    <AbsoluteFill>
      {wipe < 1 && <World dark={false} />}
      {wipe > 0 && (
        <AbsoluteFill style={wipe < 1 ? {clipPath: `polygon(0 0, ${edge + 400}px 0, ${edge}px 1080px, 0 1080px)`} : undefined}>
          <World dark />
        </AbsoluteFill>
      )}
    </AbsoluteFill>
  );
};
