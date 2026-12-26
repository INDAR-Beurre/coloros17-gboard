import {FONT} from './fonts';
import {KB, Keyboard, type KeyboardProps} from './Keyboard';

/** dp */
export const PHONE = {width: KB.width, height: 700};

type Message = {text?: string; side: 'in' | 'out'; color?: string; photo?: number};

const CHAT: Message[] = [
  {text: 'Morning! Did you book the train?', side: 'in'},
  {text: 'Yes, two window seats', side: 'out', color: '#1f6bff'},
  {photo: 0, side: 'in'},
  {text: 'This is the view from the cabin', side: 'in'},
  {text: 'OK I am packing right now', side: 'out', color: '#0fa968'},
  {text: 'Bring the red jacket, it gets cold by the water', side: 'in', color: '#e5484d'},
  {photo: 1, side: 'out'},
  {text: 'Already in the bag', side: 'out', color: '#f08c00'},
  {text: 'And the good coffee', side: 'in'},
  {text: 'Obviously', side: 'out', color: '#1f6bff'},
];

const SCENES = [
  {sky: '#ffb454', sun: '#fff1c9', far: '#e0633f', near: '#7d2f4d', water: '#f58a4b'},
  {sky: '#5cc8f2', sun: '#ffffff', far: '#2f8f83', near: '#14594f', water: '#1d7fc4'},
];

const Photo: React.FC<{i: number}> = ({i}) => {
  const c = SCENES[i];
  return (
    <svg width={236} height={158} viewBox="0 0 236 158" style={{display: 'block', borderRadius: 20}}>
      <rect width={236} height={158} fill={c.sky} />
      <circle cx={168} cy={52} r={20} fill={c.sun} />
      <path d="M0 92 46 48 84 82 122 40 176 88 206 66 236 90V120H0Z" fill={c.far} />
      <rect y={108} width={236} height={50} fill={c.water} />
      <path d="M0 104Q50 92 96 112T200 126 236 120V158H0Z" fill={c.near} />
    </svg>
  );
};

const Chat: React.FC<{dark: boolean; scroll: number}> = ({dark, scroll}) => (
  <div style={{position: 'absolute', left: 14, right: 14, top: -scroll, display: 'flex', flexDirection: 'column', gap: 10}}>
    {[...CHAT, ...CHAT, ...CHAT].map((m, i) => (
      <div
        key={i}
        style={{
          alignSelf: m.side === 'in' ? 'flex-start' : 'flex-end',
          maxWidth: 270,
          ...(m.photo === undefined && {
            padding: '10px 15px',
            borderRadius: 20,
            background: m.color ?? (dark ? '#2a2d34' : '#e3e8ee'),
            color: m.color || dark ? '#fff' : '#16202c',
            fontSize: 16,
            lineHeight: 1.35,
          }),
        }}
      >
        {m.photo === undefined ? m.text : <Photo i={m.photo} />}
      </div>
    ))}
  </div>
);

export const Phone: React.FC<{
  keyboard: KeyboardProps;
  scroll: number;
  /** 0 leaves only the keyboard, floating on the stage. */
  app: number;
  field?: string;
}> = ({keyboard, scroll, app, field = ''}) => {
  const {dark} = keyboard;
  return (
    <div style={{position: 'absolute', width: PHONE.width, height: PHONE.height, fontFamily: FONT}}>
      <div
        style={{
          position: 'absolute',
          inset: -7,
          borderRadius: 47,
          background: dark ? '#23262d' : '#b9c6d4',
          boxShadow: dark ? '0 0 0 1px #3a3e47' : '0 0 0 1px #a4b3c3, 0 18px 40px rgba(28,58,94,0.22)',
          opacity: app,
        }}
      />
      <div style={{position: 'absolute', inset: 0, borderRadius: 40, overflow: 'hidden'}}>
        <div style={{position: 'absolute', inset: 0, background: dark ? '#0c0d11' : '#fbfcfe', opacity: app}}>
          <Chat dark={dark} scroll={scroll} />
          <div
            style={{
              position: 'absolute',
              left: 12,
              right: 12,
              bottom: KB.height + 10,
              minHeight: 48,
              boxSizing: 'border-box',
              padding: '12px 18px',
              borderRadius: 24,
              background: dark ? '#24262c' : '#ffffff',
              boxShadow: '0 2px 10px rgba(0,0,0,0.18)',
              fontSize: 17,
              lineHeight: '24px',
              color: field ? (dark ? '#fff' : '#16202c') : dark ? '#8d929c' : '#728092',
            }}
          >
            {field || 'Message'}
          </div>
        </div>
        <div style={{position: 'absolute', left: 0, bottom: 0, width: KB.width, height: KB.height}}>
          <Keyboard {...keyboard} />
        </div>
      </div>
    </div>
  );
};
