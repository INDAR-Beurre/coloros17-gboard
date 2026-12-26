/** Rows from the ColorOS 17 UI settings page, with its labels, ranges and colors. */
const BLUE = '#3070e8';

export const Card: React.FC<{children: React.ReactNode}> = ({children}) => (
  <div style={{background: '#1a1a1a', borderRadius: 44, padding: '14px 0', width: 700}}>{children}</div>
);

const Row: React.FC<{label: string; value?: string; children: React.ReactNode}> = ({label, value, children}) => (
  <div style={{padding: '20px 36px'}}>
    <div style={{display: 'flex', justifyContent: 'space-between', fontSize: 28, marginBottom: 18, color: 'rgba(255,255,255,0.9)'}}>
      <span>{label}</span>
      <span style={{color: '#6c9dff', fontVariantNumeric: 'tabular-nums'}}>{value}</span>
    </div>
    {children}
  </div>
);

export const Slider: React.FC<{label: string; value: number; min: number; max: number; unit: string}> = (p) => {
  const at = `${((p.value - p.min) / (p.max - p.min)) * 100}%`;
  return (
    <Row label={p.label} value={`${Math.round(p.value)}${p.unit}`}>
      <div style={{position: 'relative', height: 8, margin: '14px 14px', borderRadius: 4, background: '#34353b'}}>
        <div style={{position: 'absolute', inset: 0, right: 'auto', width: at, borderRadius: 4, background: BLUE}} />
        <div
          style={{position: 'absolute', left: at, top: -10, width: 28, height: 28, marginLeft: -14, borderRadius: 14, background: '#fff'}}
        />
      </div>
    </Row>
  );
};

export const Segments: React.FC<{label: string; options: string[]; selected: number}> = ({label, options, selected}) => (
  <Row label={label}>
    <div style={{position: 'relative', display: 'flex', height: 60, borderRadius: 30, background: '#28282c'}}>
      <div
        style={{
          position: 'absolute',
          top: 5,
          bottom: 5,
          left: `calc(${(selected / options.length) * 100}% + 5px)`,
          width: `calc(${100 / options.length}% - 10px)`,
          borderRadius: 25,
          background: BLUE,
        }}
      />
      {options.map((o) => (
        <div key={o} style={{position: 'relative', flex: 1, display: 'grid', placeItems: 'center', fontSize: 24, color: '#fff'}}>
          {o}
        </div>
      ))}
    </div>
  </Row>
);
