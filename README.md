<p align="center">
  <img src="assets/screenshots/hero.png" alt="ColorOS 17 for Gboard: the keyboard in light and dark mode" width="100%"/>
</p>

<p align="center">
  <a href="https://github.com/INDAR-Beurre/coloros17-gboard/releases/latest"><img src="https://img.shields.io/github/v/release/INDAR-Beurre/coloros17-gboard?style=for-the-badge&label=latest&color=2563ff" alt="Latest release"/></a>
  <a href="#install"><img src="https://img.shields.io/badge/install-3_steps-8b3dff?style=for-the-badge" alt="Install in 3 steps"/></a>
  <a href="publicity/demo.mp4"><img src="https://img.shields.io/badge/watch-demo-ff4f9a?style=for-the-badge" alt="Watch the demo"/></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPLv3-10b981?style=for-the-badge" alt="GPLv3 license"/></a>
</p>

<h3 align="center">Switch between Default Gboard, ColorOS 17 frosted glass, and iOS 26 / Panta Liquid Glass (with live Screen Glass blur through your apps) — each with its own full settings screen ✨</h3>

<p align="center">
  <img src="assets/screenshots/features.png" alt="Frosted glass, light and dark, glowing edges, voice typing, works offline, customizable" width="100%"/>
</p>

## 🎬 See it move

<p align="center">
  <a href="publicity/demo.mp4"><img src="publicity/demo-preview.webp" alt="Animated demo of the keyboard" width="100%"/></a>
  <br/><sub>Animated recreation · <a href="publicity/demo.mp4">full video, 40 s</a></sub>
</p>

## 🎙️ Just talk

<p align="center">
  <img src="assets/screenshots/v1.5.1-dictation.png" alt="Voice typing in light and dark mode" width="100%"/>
  <br/><sub>Real screenshots from an Android 14 emulator</sub>
</p>

**No internet?** Open **Gboard Settings → UI & Patches → Voice Typing & Rambler** and download a speech pack (188 or 222 MB) once. English, German and French.

## Included Patches

Everything you need is selected by default. Extras such as cursor control, snippets and a longer clipboard can be toggled in Morphe. [See the full list](patches-list.json).

<details>
<summary><code>Use Bluetooth Microphone</code></summary>

Enables the <code>Voice typing &gt; Use Bluetooth microphone</code> setting and its related rollout gate.

</details>

<details>
<summary><code>Latin Globe Key Ignore Interval</code></summary>

Add an independent English globe key ignore interval override for post-typing language-switch delay.

</details>

<a id="install"></a>

## 🚀 Get it

<p align="center">
  <img src="assets/screenshots/steps.png" alt="1. Add the source. 2. Patch Gboard. 3. Switch keyboard." width="100%"/>
</p>

<p align="center">
  <a href="https://morphe.software/add-source?github=INDAR-Beurre/coloros17-gboard"><img src="https://img.shields.io/badge/%2B_Add_to_Morphe-2563ff?style=for-the-badge" alt="Add to Morphe"/></a>
</p>

You need [Morphe Manager](https://morphe.software/) and the Gboard XAPK **`18.8.3.1022711984-release-arm64-v8a`** (other versions won't work). Your normal Gboard stays installed.

## 📱 Good to know

| | |
| :-- | :-- |
| 🌫️ **Blur** | Android 12 or newer |
| 💡 **Glow and voice light bar** | Best on Android 13 or newer |
| ✈️ **Offline voice** | 64-bit ARM phone, Android 9 or newer |
| 🔋 **Battery saver** | Switches to solid colors |

> [!IMPORTANT]
> This is an **unofficial, modified keyboard**, not affiliated with Google, OPPO or Morphe. A keyboard sees everything you type, so only install it from a source you trust. It includes a signature bypass so voice typing can work. Online voice typing sends audio to Google.

<details>
<summary><b>🛠️ Build it yourself</b></summary>

With JDK 21 and the Android SDK (`ANDROID_HOME` set):

```bash
./gradlew :patches:generatePatchesList :patches:buildAndroid
```

The bundle lands in `patches/build/libs/`.

</details>

<details>
<summary><b>💜 Credits</b></summary>

A GPLv3 derivative of [`lunar-os/coloros17-gboard-patches`](https://github.com/lunar-os/coloros17-gboard-patches), [GboardWu](https://github.com/jasonwu1994/Gboard-patches), and [Panta-Morphe](https://github.com/nanbeimerco/Panta-Morphe) / [Panta Keyboard](https://github.com/imaimayo/panta-keyboard-android) (Liquid Glass shader, building on `glisse` and `liquid-glass`). Please report problems here, not to them.

Also thanks to [Morphe](https://morphe.software/), [QVAC TranscribePsy2](https://huggingface.co/qvac/TranscribePsy2-250M-EU-sub-ggufs), [qvac-fabric-speech.cpp](https://github.com/tetherto/qvac-fabric-speech.cpp) ([notices](native/offline-rambler/)), [`COUI-Kit`](https://github.com/ItosEO/COUI-Kit) and [`one-dialer`](https://github.com/syedarhamraza/one-dialer).

[GPLv3](LICENSE) · [NOTICE](NOTICE)

</details>
