import '@fontsource-variable/inter/wght.css';
import {continueRender, delayRender} from 'remotion';

// OPPO Sans is not redistributable, so Inter stands in for it.
export const FONT = '"Inter Variable", sans-serif';

const handle = delayRender('Loading Inter');
Promise.all([400, 500, 600].map((w) => document.fonts.load(`${w} 40px "Inter Variable"`, 'AaäéZ')))
  .then(() => continueRender(handle));
