import {Composition} from 'remotion';
import {Demo} from './Demo';
import {DURATION, FPS} from './timeline';
import './fonts';

export const Root: React.FC = () => (
  <Composition id="Demo" component={Demo} width={1920} height={1080} fps={FPS} durationInFrames={DURATION} />
);
