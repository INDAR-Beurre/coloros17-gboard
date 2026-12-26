/** Values from ColorOs17Palette, ColorOs17Prefs and HctColorUtil. Keep them in sync with the patch. */
export type Rgba = [r: number, g: number, b: number, a: number];

export type Palette = {
  dark: boolean;
  panel: Rgba;
  letter: Rgba;
  modifier: Rgba;
  modifierActive: Rgba;
  space: Rgba;
  pill: Rgba;
  popup: Rgba;
  text: string;
  hint: string;
  /** Rim and inner glow alphas at 100% contour intensity. */
  panelLight: [line: number, glow: number];
  keyLight: [line: number, glow: number];
  pillLight: [line: number, glow: number];
  actionLight: [line: number, glow: number];
};

/** The dark letter key opacity that "auto" resolves to, in percent. */
export const AUTO_KEY_OPACITY = 80;

export const DEFAULTS = {
  blurPx: 56,
  panelCorner: 28,
  keyCorner: 11,
  contour: 80,
};

export const palette = (dark: boolean, keyOpacity?: number): Palette => {
  const face = (auto: number) => (keyOpacity === undefined ? auto : Math.round((keyOpacity * 255) / 100));
  const letter = face(228);
  return dark
    ? {
        dark,
        panel: [18, 20, 25, 212],
        letter: [47, 52, 62, face(204)],
        modifier: [62, 68, 80, face(224)],
        modifierActive: [89, 98, 117, 255],
        space: [47, 52, 62, face(204)],
        pill: [42, 46, 56, face(204)],
        popup: [35, 35, 38, 242],
        text: 'rgba(255,255,255,0.95)',
        hint: 'rgba(255,255,255,0.62)',
        panelLight: [0.22, 0.04],
        keyLight: [0.125, 0.078],
        pillLight: [0.13, 0.078],
        actionLight: [0.1, 0],
      }
    : {
        dark,
        panel: [220, 234, 248, 198],
        letter: [249, 252, 255, letter],
        modifier: [215, 232, 249, Math.max(120, letter * 0.82)],
        modifierActive: [255, 255, 255, 245],
        space: [248, 251, 255, Math.min(244, letter + 6)],
        pill: [238, 246, 255, Math.max(180, letter * 0.94)],
        popup: [255, 255, 255, 250],
        text: 'rgba(0,0,0,0.9)',
        hint: 'rgba(64,91,118,0.54)',
        panelLight: [0.7, 0.17],
        keyLight: [0.7, 0.14],
        pillLight: [0.74, 0.15],
        actionLight: [0.3, 0],
      };
};

export const ACCENT = {
  blueDark: [48, 112, 232],
  blueLight: [41, 101, 219],
  rose: [255, 46, 147],
  custom: [0, 194, 122],
} satisfies Record<string, [number, number, number]>;

export const css = ([r, g, b, a]: Rgba) => `rgba(${r},${g},${b},${a / 255})`;
