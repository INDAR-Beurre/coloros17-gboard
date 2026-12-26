<h1 align="center">ColorOS 17 for Gboard</h1>

<p align="center">
  A patch that gives Gboard the frosted glass look of ColorOS 17's Breeno Keyboard,<br/>
  with Rambler voice typing that also works offline.
</p>

<p align="center">
  <a href="https://github.com/INDAR-Beurre/coloros17-gboard/releases/latest"><img src="https://img.shields.io/github/v/release/INDAR-Beurre/coloros17-gboard?label=release&color=3070e8" alt="Latest release"/></a>
  <a href="https://github.com/INDAR-Beurre/coloros17-gboard/actions/workflows/ci.yml"><img src="https://github.com/INDAR-Beurre/coloros17-gboard/actions/workflows/ci.yml/badge.svg" alt="CI status"/></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPLv3-3070e8" alt="GPLv3 license"/></a>
</p>

<p align="center">
  <a href="publicity/demo.mp4"><img src="publicity/demo-preview.webp" alt="Demo: the keyboard in light and dark mode, the contour glow, live settings and offline dictation" width="100%"/></a>
</p>

<p align="center">
  <a href="publicity/demo.mp4">Watch in full quality</a> (40 seconds, no sound). This <a href="publicity/">Remotion animation</a> recreates the interface in code.
</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="#features">Features</a> ·
  <a href="#offline-setup">Offline setup</a> ·
  <a href="#compatibility">Compatibility</a> ·
  <a href="#safety-and-privacy">Safety and privacy</a> ·
  <a href="#build-from-source">Build</a>
</p>

## Install

You need [Morphe Manager](https://morphe.software/) and the Gboard XAPK, version `18.8.3.1022711984-release-arm64-v8a`. Other versions are not supported.

1. Open [Add this source to Morphe](https://morphe.software/add-source?github=INDAR-Beurre/coloros17-gboard) on your phone. You can also go to **Morphe Manager → Sources → + → Remote** and enter `INDAR-Beurre/coloros17-gboard`.
2. Select **Gboard**, leave **ColorOS 17 UI + Rambler** checked, then patch and install. No second source is needed.
3. Turn on **Gboard ColorOS 17** in Android's keyboard settings, switch to it, and allow the microphone if you want voice typing.
4. Review Google's first-use notice for Rambler. To dictate without Google, see [Offline setup](#offline-setup).
5. Open **Gboard Settings → ColorOS 17 UI** to change the look.

The patched app installs next to your existing Gboard as `dev.coloros17.gboard`. The **Package name** and **App name** patch options change that. Use `com.google.android.inputmethod.latin` only for root-mounting.

> [!NOTE]
> If you installed an earlier version together with the `Gboard-patches` source, remove that second source before patching.

## Features

### Look

See v1.5.0 on the Android 14 emulator in [light mode](assets/screenshots/v1.5-light.png) and [dark mode](assets/screenshots/v1.5-dark.png).

![Dictation bar in v1.5.1, light and dark](assets/screenshots/v1.5.1-dictation.png)

![Toolbox, main keyboard and emoji panel in dark and light glass](assets/screenshots/preview.png)

- **Frosted glass:** live blur of the app behind the keyboard, rounded top corners and a seamless gesture bar.
- **Light and dark:** follows the system, or stays on the theme you pick.
- **Contour glow:** light along the edges of the panel, keys and toolbar buttons.
- **Icons and font:** ColorOS-style outline icons, and OPPO Sans when your device has it.
- **Matching panels:** the toolbox, emoji, GIF and sticker tabs, text editing, clipboard, translate, voice bar and one-handed mode share the same glass.

### Settings

**Gboard Settings → ColorOS 17 UI** applies changes live and has a text field to try them in.

| Setting | Choices |
| --- | --- |
| **Effects** | Full, Balanced or Solid |
| **Glass** | Blur radius, panel opacity, key opacity, key corners and panel corners |
| **Lighting** | Contour intensity, with separate switches for the panel edge and the keys |
| **Enter key** | ColorOS blue by default. Also wallpaper color (Monet), rose, a custom color or plain key glass |
| **Rambler light bar** | Blue, Enter key color, wallpaper color or custom |
| **Layout** | Key font size, side margin, toolbar alignment and number hints |
| **Motion** | Key springs, touch light, glow on nearby keys and key popups |
| **OPPO haptics** | Off by default. Needs a supported OPPO or OnePlus device |

### Voice typing and clipboard

- **Rambler voice typing:** GboardWu's Advanced Voice Typing is built in and Rambler is selected from the start. Gboard's own light bar plays across the toolbar while you speak. **Gboard Settings → Voice typing** switches between Rambler and Standard.
- **Offline Rambler:** one optional speech pack covers English, German and French on the device.
- **Clipboard:** each text clip can hold 20,000 characters by default and expires after one hour. Change both in **Gboard Settings → Patches → Clipboard**. Android's system clipboard and individual apps can have lower limits.

## Included Patches

The default selection also adds GboardWu settings for cursor movement, toolbar buttons, snippets, vibration and more. You can deselect any of them in Morphe Manager. Web Clipboard and the LAN FTP server are off by default. [`patches-list.json`](patches-list.json) lists every patch and its default.

<details>
<summary><code>Use Bluetooth Microphone</code></summary>

Enables the <code>Voice typing &gt; Use Bluetooth microphone</code> setting and its related rollout gate.

</details>

<details>
<summary><code>Latin Globe Key Ignore Interval</code></summary>

Add an independent English globe key ignore interval override for post-typing language-switch delay.

</details>

## Offline setup

1. Open **Gboard Settings → ColorOS 17 UI → Offline Rambler**. Choose **Compact** (188 MB, Q4) or **Higher accuracy** (222 MB, Q5). Alternatively, import the exact [Q4](https://huggingface.co/qvac/TranscribePsy2-250M-EU-sub-ggufs/resolve/f1e93df6b578d31f9f48a74b588f3de6c7206cab/transcribepsy2-250m-eu-sub-q4_0-imat.gguf) or [Q5](https://huggingface.co/qvac/TranscribePsy2-250M-EU-sub-ggufs/resolve/f1e93df6b578d31f9f48a74b588f3de6c7206cab/transcribepsy2-250m-eu-sub-q5_0-imat.gguf) GGUF file. Keep the app open until verification completes. Changing packs replaces the old one after the download passes a size and SHA-256 check.
2. Leave **Rambler** selected under **Voice typing**. With a working local speech engine and a verified pack, Rambler uses on-device recognition when there’s no validated internet connection. To try it while connected, choose **Prefer on-device even when online**. This controls Rambler routing only. Other Gboard features can still access the network.
3. Speak, then tap **✓** to finish or **✕** to discard. On-device processing uses the existing light bar, including Gboard's own device-dependent colors. Use **Remove speech pack** to reclaim storage.

The speech model recognizes multiple languages automatically. The local cleaner handles fillers, restarts, explicit corrections, spoken line breaks, numbers and simple lists in English, German and French. It uses rules and can miss ambiguous corrections. It does not include a generative rewriting model. Offline recognition needs the pack installed before losing connectivity. A session that started online may still require a retry if connectivity drops.

## Compatibility

| Requirement | Support |
| --- | --- |
| **Gboard** | `18.8.3.1022711984-release-arm64-v8a` (XAPK) only |
| **Blur** | Android 12+ with cross-window blur enabled. Otherwise the keyboard uses a tinted background |
| **Contour and touch light shaders** | Android 13+. Older versions use a software fallback |
| **Rambler light bar** | Android 13+ |
| **Online Rambler** | Depends on Google's service |
| **Offline Rambler** | Android 9+ on a 64-bit ARM device, with one verified speech pack |
| **OPPO haptics** | OPPO and OnePlus devices with an OPlus linear motor |

With **Save power** on, which is the default, battery saver switches the keyboard to solid surfaces. Turning off system animations also turns off the key motion and touch light.

## Safety and privacy

- **This is a modified keyboard.** It is unofficial and not affiliated with Google, OPPO or Morphe. Like any keyboard, it handles everything you type, so install it only from a source you trust or [build it yourself](#build-from-source).
- **It bypasses a signature check.** Rambler's feature checks fail in a re-signed app, so the main patch includes GboardWu's signature bypass.
- **Your original Gboard stays.** With the default package name, you can switch back in Android's keyboard settings or uninstall the patched app at any time.
- **Online Rambler sends audio to Google.** **Prefer on-device even when online** requests local processing. If the pack is missing or the ARM64 library fails to load, Gboard can use its usual online recognizer. To keep a session offline, disconnect before dictating.
- **On-device covers Rambler only.** Other Gboard features can still use the network.
- **Speech packs are checked.** Downloads come from Hugging Face and are installed only if their size and SHA-256 hash match.

## Build from source

You need JDK 21 and the Android SDK, with `ANDROID_HOME` pointing to it.

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
./gradlew :patches:generatePatchesList :patches:buildAndroid
```

The patch bundle is written to `patches/build/libs/patches-<version>.mpp`.

To patch and install over ADB, run `scripts/setup-tools.sh` once and then `scripts/dev-deploy.sh`. The setup script expects a clean Gboard XAPK at `tools/base/gboard-18.8.3.xapk`, or pulls it from the connected phone's Download folder. The result installs separately as `dev.coloros17.gboard.dev`.

The offline speech libraries are prebuilt. [`native/offline-rambler/build.sh`](native/offline-rambler/build.sh) rebuilds them with the Android NDK.

To render the demo again, run `publicity/demo/render.sh`. See [`publicity/`](publicity/) for details.

## Credits

This repository is a GPLv3 derivative of two projects. It is not affiliated with or endorsed by either maintainer, so please report problems with this patch here and not to them.

- [`lunar-os/coloros17-gboard-patches`](https://github.com/lunar-os/coloros17-gboard-patches) — the ColorOS 17 interface
- [`jasonwu1994/Gboard-patches`](https://github.com/jasonwu1994/Gboard-patches) (GboardWu) v5.1.1 — Advanced Voice Typing / Rambler and the optional extras
- [Morphe](https://morphe.software/)
- [QVAC TranscribePsy2 250M EU sub](https://huggingface.co/qvac/TranscribePsy2-250M-EU-sub-ggufs) and [qvac-fabric-speech.cpp](https://github.com/tetherto/qvac-fabric-speech.cpp). See [native build and notices](native/offline-rambler/) for the pinned runtime, Apache-2.0 and MIT licenses.
- [`ItosEO/COUI-Kit`](https://github.com/ItosEO/COUI-Kit)
- [`syedarhamraza/one-dialer`](https://github.com/syedarhamraza/one-dialer)

## License

Licensed under the [GPLv3](LICENSE). See [NOTICE](NOTICE) for the additional terms that apply to the included code.
