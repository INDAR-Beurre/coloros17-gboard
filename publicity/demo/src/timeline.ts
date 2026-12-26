import {Easing, interpolate} from 'remotion';

export const FPS = 30;

export const SCENE = {
  title: 0,
  glass: 125,
  theme: 260,
  contour: 365,
  custom: 500,
  rambler: 690,
  end: 1075,
};
export const DURATION = 1205;

const EASE = Easing.bezier(0.65, 0, 0.2, 1);

/** Eased keyframes: `[[frame, value], ...]`, held at both ends. */
export const track = (frame: number, keys: [number, number][]) =>
  interpolate(frame, keys.map((k) => k[0]), keys.map((k) => k[1]), {
    easing: EASE,
    extrapolateLeft: 'clamp',
    extrapolateRight: 'clamp',
  });

export const ramp = (frame: number, from: number, length: number) => track(frame, [[from, 0], [from + length, 1]]);

export type Press = {frame: number; key: string};

export const HEADLINE = 'Gboard, but glass.';
const HEADLINE_START = 16;
const STEP = 4;

const keyFor = (c: string) => (c === ' ' ? 'space' : c.toLowerCase());

export const headlineLength = (frame: number) =>
  Math.min(HEADLINE.length, Math.max(0, Math.floor((frame - HEADLINE_START) / STEP) + 1));

const typed = (text: string, start: number, step: number): Press[] =>
  [...text].map((c, i) => ({frame: start + i * step, key: keyFor(c)}));

/** Every key press in the video. */
export const PRESSES: Press[] = [
  ...typed(HEADLINE, HEADLINE_START, STEP),
  ...typed('sweet', SCENE.contour + 66, 12),
  ...typed(' deal', SCENE.custom + 40, 16),
  {frame: SCENE.custom + 150, key: 'enter'},
];

/** What the message field holds between the headline and the dictation scene. Enter sends it. */
export const typedMessage = (frame: number) =>
  PRESSES.reduce((text, p) => {
    if (p.frame < SCENE.glass || p.frame > frame) return text;
    return p.key === 'enter' ? '' : text + (p.key === 'space' ? ' ' : p.key);
  }, '');

/**
 * `clean` is the unedited output of DictationCleaner.clean(spoken, "", locale) from this repository.
 * Run it again before changing any of these lines.
 * `dropped` marks the spoken words that are gone from it.
 */
export const DICTATION = [
  {
    language: 'English',
    spoken: "Um, let's meet on Tuesday, no, Wednesday at, uh, the station.",
    clean: "Let's meet on Wednesday at the station.",
    dropped: [0, 4, 5, 8],
    start: SCENE.rambler + 40,
    confirm: SCENE.rambler + 112,
  },
  {
    language: 'German',
    spoken: 'Ähm, wir treffen uns am Dienstag, nein, am Mittwoch.',
    clean: 'Wir treffen uns am Mittwoch.',
    dropped: [0, 4, 5, 6],
    start: SCENE.rambler + 176,
    confirm: SCENE.rambler + 230,
  },
  {
    language: 'French',
    spoken: 'Euh, on se voit mardi, non, mercredi.',
    clean: 'On se voit mercredi.',
    dropped: [0, 4, 5],
    start: SCENE.rambler + 290,
    confirm: SCENE.rambler + 330,
  },
];
