/** Outlines from CouiVectorIcons on the same 24-unit grid. */
export type IconName =
  | 'mic' | 'emoji' | 'shift' | 'shiftOn' | 'backspace' | 'toolbox' | 'return' | 'done' | 'close' | 'clipboard' | 'sticker' | 'gif';

const SHIFT = 'M12 4.95 19.4 12.75H15.2V19.05H8.8V12.75H4.6Z';

const shapes: Record<IconName, React.ReactNode> = {
  mic: (
    <>
      <rect x={8.8} y={3.6} width={6.4} height={10} rx={3.2} />
      <path d="M17.97 13.22A6.1 4.65 0 0 1 6.03 13.22M12 16.9V20.1M9.7 20.2H14.3" />
    </>
  ),
  emoji: (
    <>
      <circle cx={12} cy={12} r={8.4} />
      <circle cx={9.15} cy={10.15} r={1.12} fill="currentColor" stroke="none" />
      <circle cx={14.85} cy={10.15} r={1.12} fill="currentColor" stroke="none" />
      <path d="M15.6 13.97A4 3.8 0 0 1 8.4 13.97" />
    </>
  ),
  shift: <path d={SHIFT} />,
  shiftOn: <path d={SHIFT} fill="currentColor" />,
  backspace: <path d="M3.5 12 8.5 5.9H19.9V18.1H8.5ZM11.3 9.6 16.1 14.4M16.1 9.6 11.3 14.4" />,
  toolbox: (
    <>
      {[4.5, 14.1].flatMap((x) => [4.5, 14.1].map((y) => <rect key={`${x}${y}`} x={x} y={y} width={5.4} height={5.4} rx={1.5} />))}
    </>
  ),
  return: <path d="M18.6 6.6V12.1Q18.6 14.1 16.6 14.1H5.8M9.8 10.1 5.6 14.1 9.8 18.1" />,
  done: <path d="M4.9 12.2 9.6 16.9 19 7.5" strokeWidth={2} />,
  close: <path d="M6.5 6.5 17.5 17.5M17.5 6.5 6.5 17.5" />,
  clipboard: (
    <>
      <rect x={9} y={3} width={6} height={4} rx={1.7} />
      <path d="M9 5H8Q5 5 5 8V18Q5 21 8 21H16Q19 21 19 18V8Q19 5 16 5H15M9 11H15M9 15H14" />
    </>
  ),
  sticker: (
    <>
      <path d="M8 4H16Q20 4 20 8V14L14 20H8Q4 20 4 16V8Q4 4 8 4M14 20V17Q14 14 17 14H20M8 12Q10 14 12 13" />
      <circle cx={9} cy={9} r={1} fill="currentColor" stroke="none" />
      <circle cx={15} cy={9} r={1} fill="currentColor" stroke="none" />
    </>
  ),
  gif: <path d="M8.7 9.66A3.3 3.8 0 1 0 8.31 14.83M6.4 12.2H9.4V15.4M12.4 8.2V15.8M15.6 15.8V8.2H21.2M15.6 12H19.8" />,
};

export const Icon: React.FC<{name: IconName; size: number}> = ({name, size}) => (
  <svg
    width={size}
    height={size}
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth={1.75}
    strokeLinecap="round"
    strokeLinejoin="round"
  >
    {shapes[name]}
  </svg>
);
