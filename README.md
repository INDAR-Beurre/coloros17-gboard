# ColorOS 17 for Gboard

An unofficial Morphe patch for Gboard 18.8.3. It adds a configurable ColorOS 17 interface, Liquid Glass key surfaces, offline Rambler voice typing, and practical Gboard patches.

## Preview

| Mode | Description |
| --- | --- |
| Default Gboard | Gboard's regular theme and behavior. |
| ColorOS 17 | Frosted surfaces with configurable colors, blur, key shape, toolbar treatment, touch light, and Rambler controls. |
| Liquid Glass | Curved key lenses with refraction, magnification, bevel, chromatic fringe, highlights, press glow, and configurable backgrounds. |

![ColorOS 17 keyboard preview](assets/screenshots/hero.png)

![Liquid Glass and ColorOS 17 features](assets/screenshots/features.png)

![Liquid Glass optical key preview](assets/screenshots/liquid-glass-amber-preview.png)

The optical preview is rendered from the Android shader with the Amber Sky field. It is a renderer preview rather than a device capture.

![Settings and installation flow](assets/screenshots/steps.png)

An animated demonstration is available at [publicity/demo.mp4](publicity/demo.mp4).

## Liquid Glass backgrounds

Liquid Glass includes 14 built-in choices.

| Preset | Character |
| --- | --- |
| Screen Glass | Transparent keyboard-space material with procedural optical reflections. Android composites the app behind the IME after the keyboard is drawn, so this mode does not capture arbitrary app pixels. |
| Amber Sky | Warm foliage with a blue-sky opening. |
| Live Silk | Live blurred content behind a translucent silk surface. |
| Obsidian Silk | Dark, high-contrast silk. |
| Studio Silver | Neutral studio light. |
| Monet Silk | Cool painterly light. |
| Amber Light | Warm amber light field. |
| Midnight Aurora | Dark blue and violet light. |
| Champagne | Soft neutral gold. |
| Citrus | Bright citrus artwork. |
| Waves | Blue wave artwork. |
| Night | Dark artwork with cool highlights. |
| Petals | Floral artwork. |
| Dusk | Warm evening artwork. |

You can import custom photos and tune crop, zoom, position, dimming, and optical treatment. Each appearance has its own settings screen. Liquid Glass values are retained per background.

## Liquid Glass controls

- Refraction bend and bevel width
- Background and popup blur
- Chromatic fringe and vibrancy
- Dome magnification and edge shine
- Key press glow and motion pull
- Ink mode, letter color, and readability tone
- Top toolbar and bottom navigation mist
- Vibration and automatic Rambler color matching

The Rambler bar can follow the active Liquid Glass scene automatically. Manual color modes remain available.

## Voice typing

Open **Gboard Settings → UI & Patches → Voice Typing & Rambler** to install an offline speech pack. English, German, and French packs are supported. After installation, Rambler can transcribe without sending audio to an online service.

## Additional Gboard patches

The bundle contains 42 patches, including clipboard enhancements, cursor trackpad mode, split keyboard, OCR, toolbar editing buttons, snippets and scripts, custom symbols, Emoji Kitchen browsing, AI writing tools, and voice microphone options. The complete generated list is in [patches-list.json](patches-list.json).

## Install

1. Install [Morphe Manager](https://morphe.software/).
2. Add this repository as a Morphe source with the [Add to Morphe link](https://morphe.software/add-source?github=INDAR-Beurre/coloros17-gboard), or download the latest `.mpp` from [GitHub Releases](https://github.com/INDAR-Beurre/coloros17-gboard/releases).
3. Patch the Gboard XAPK `18.8.3.1022711984-release-arm64-v8a` and install the generated package.
4. Enable **Gboard ColorOS 17** in Android's input-method picker.
5. Open Gboard Settings → **UI & Patches** to choose an appearance.

Your original Gboard installation remains available. Keep a copy before patching so you can restore it if needed.

## Compatibility and privacy

| Requirement | Details |
| --- | --- |
| Gboard | `18.8.3.1022711984-release-arm64-v8a` |
| Android | Android 12 or newer for the complete blur experience |
| Architecture | 64-bit ARM is required for the supplied Gboard target |
| Voice packs | Android 9 or newer, subject to the selected speech pack |
| Battery saver | The renderer can fall back to solid surfaces |

This is an unofficial modified keyboard. It is not affiliated with Google, OPPO, or Morphe. A keyboard can process everything you type. Install modified keyboards only from a source you trust. The patch uses a signature bypass so the patched package can provide its added features. Online Gboard voice typing remains subject to Google's network and privacy behavior.

## Build from source

Requirements are JDK 21 and the Android SDK with ANDROID_HOME set.

    ./gradlew :patches:generatePatchesList :patches:buildAndroid

The generated bundle is written to `patches/build/libs/`.

## Credits and license

This GPLv3 project builds on [lunar-os/coloros17-gboard-patches](https://github.com/lunar-os/coloros17-gboard-patches), [Gboard-patches](https://github.com/jasonwu1994/Gboard-patches), [Panta-Morphe](https://github.com/nanbeimerco/Panta-Morphe), [Panta Keyboard](https://github.com/imaimayo/panta-keyboard-android), and the projects listed in [NOTICE](NOTICE).

Licensed under the [GNU General Public License v3](LICENSE).
