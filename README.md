# ColorOS 17 for Gboard

An unofficial Morphe patch for Gboard 18.8.3. It adds a configurable ColorOS 17 interface, Liquid Glass key surfaces, offline Rambler voice typing, and practical Gboard patches.

[Download the latest patch bundle](https://github.com/INDAR-Beurre/coloros17-gboard/releases/latest) · [Install](#install) · [Compatibility](#compatibility-and-privacy)

## Showcase

[![Watch the ColorOS 17 and Liquid Glass showcase](assets/screenshots/showcase-poster.jpg)](publicity/demo.mp4)

**[Watch the full 40-second showcase](publicity/demo.mp4)**

The video shows the settings flow, live keyboard appearance, rounded key surfaces, toolbar, Rambler bar, and Liquid Glass scenes. The poster is a frame from the shipped video. It is linked directly so the presentation stays lightweight while the original video remains available in the repository.

## Current appearance

The project uses a quiet neutral interface around the keyboard. Blue is reserved for controls and links. Amber is reserved for the Amber Sky material. The keyboard scenes provide the color and movement.

| Appearance | Best for | Preview |
| --- | --- | --- |
| **Default Gboard** | Stock Gboard behavior with the extra patches enabled | [Open preview](assets/screenshots/v1.5-light.png) |
| **ColorOS 17 UI** | Frosted panels, configurable key shapes, blur, toolbar treatment, touch light, and Rambler controls | [Open preview](assets/screenshots/hero.png) |
| **Liquid Glass** | Refractive key lenses, curved highlights, background scenes, and per-scene controls | [Open preview](assets/screenshots/liquid-glass-amber-preview.png) |

### Liquid Glass in use

| Amber Sky keyboard | Liquid Glass settings |
| --- | --- |
| ![Amber Sky keyboard in landscape on Android 14](assets/screenshots/amber-sky-landscape.png) | ![Liquid Glass settings screen](assets/screenshots/liquid-glass-settings.png) |

Amber Sky is a real Android 14 emulator capture. The settings screen shows the scene selector and live controls. The full showcase video demonstrates the transitions between these states.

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

## Included Patches

<details>
<summary><code>Use Bluetooth Microphone</code></summary>

Enables the <code>Voice typing &gt; Use Bluetooth microphone</code> setting and its related rollout gate.

</details>

<details>
<summary><code>Latin Globe Key Ignore Interval</code></summary>

Add an independent English globe key ignore interval override for post-typing language-switch delay.

</details>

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
