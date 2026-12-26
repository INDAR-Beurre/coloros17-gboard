# Demo video

| File | Use |
| --- | --- |
| [`demo.mp4`](demo.mp4) | Full video, 1920 × 1080 at 30 fps, no audio |
| [`demo-preview.webp`](demo-preview.webp) | Smaller looping version for the main README |
| [`demo/`](demo/) | [Remotion](https://www.remotion.dev/) source |

## Render

You need Node 20 or newer, npm, and an `ffmpeg` built with libwebp.

```bash
publicity/demo/render.sh
```

This installs the locked dependencies, checks the types and replaces both files above. Remotion downloads its own headless browser on the first run. Set `REMOTION_BROWSER` to use an installed Chrome Headless Shell instead. Extra arguments go to `remotion render`, for example `--concurrency=2` on a machine with little memory.

To edit the video with a live preview, run `npm ci` and `npm run studio` in `publicity/demo`.

## What is real

The interface is redrawn in code. It is not a screen recording.

- **Colors and defaults** in [`tokens.ts`](demo/src/tokens.ts) come from `ColorOs17Palette`, `ColorOs17Prefs` and `HctColorUtil`. Update them when the palette changes.
- **Contour glow** in [`contour.ts`](demo/src/contour.ts) is a port of the shader in `CouiContourShaderEngine`.
- **Icons** in [`Icon.tsx`](demo/src/Icon.tsx) use the outlines from `CouiVectorIcons`.
- **Dictation results** are the output of this repository's `DictationCleaner` for the spoken lines shown. No speech recognition runs in the video, and its timing does not represent recognition speed.
- **The light bar** is an approximation drawn after device recordings of Gboard's own animation.
- **The font** is Inter, because OPPO Sans cannot be redistributed.

Remotion is free for individuals and small companies. Larger companies need a [license](https://www.remotion.dev/license) to render the video.
