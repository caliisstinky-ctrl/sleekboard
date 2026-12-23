![SleekBoard banner v0.15.3](assets/banner-v0153.svg)

<div align="center">

```text
 .---------------------------.
 | [Q] [W] [E] [R] [T] [Y]   |
 |  [A] [S] [D] [F] [G]      |
 |   [___________]  sleek    |
 '---------------------------'
```

# ⌨️ SleekBoard

![Android](https://img.shields.io/badge/Android-APK-3DDC84?style=flat-square&logo=android&logoColor=white)
![Version](https://img.shields.io/badge/version-v0.15.3-blue?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-green?style=flat-square)

**A sleek, minimal Android keyboard.**

by **Cali** · vibe coded with Muse, your personal agent · FOSS

[⬇️ Download the latest APK](../../releases/latest) · [📦 All releases](../../releases)

Latest release: **SleekBoard v0.15.3** — download `sleekboard-v0.15.3.apk` from the [v0.15.3 release](../../releases/tag/v0.15.3).

</div>

---

## ✨ What's new in v0.15.3

Navigation-mode handling for gesture and button navigation:

- **Navigation-mode detection** — detects gesture vs button navigation.
- **Gesture nav** — keyboard sits flush to the bottom with no empty gap.
- **Button nav** — exact reserve for the navigation buttons.
- **Override** — Auto/Gesture/Buttons override.
- **Dev inset readout** — inspect navigation insets in the Dev tab.
- **Position settings preserved** across navigation-mode changes.
- **Tests** — 85/85 Root + 177/177 appearance/position + 38/38 nav.

Previous: [v0.15.2](../../releases/tag/v0.15.2) — theme/animation/position QA fixes and the hideable Dev tab.

---

## 🎨 Features

- **Typing** — full QWERTY with a number row, shift/caps (double-tap for caps lock), long-press accents on every letter, swipe-to-delete on backspace, auto-capitalization, double-space for a period, and smart punctuation spacing.
- **Predictions & autocorrect** — on-device word suggestions and autocorrect from a built-in dictionary, plus a personal learned dictionary. Long-press a suggestion to forget it; there's an undo bar when autocorrect changes a word.
- **Clipboard** — clipboard history (pin, search, delete) and saved snippets with search and categories.
- **Emoji & GIFs** — searchable emoji picker with skin tones and recents, plus GIF search via Giphy (bring your own API key — it stays on your device).
- **Themes & appearance** — light/dark themes, custom colors, gradients, key shapes, borders, shadows, glow, glass/frosted effects (frosted glass applies in the IME, with theme cards showing effective colors, clipped underglow/sparkles, and contrast-aware labels), a full theme editor with live preview/IME parity, and import/export of theme JSON.
- **Animation** — press/release animations with a fixed release settle, overlapping two-thumb press handling, and dirty-rect animation repaint with draw-path optimization.
- **Layout, position & navigation** — one-handed mode, floating keyboard, split layout, custom position, adjustable height/key size, a number row toggle, and an extra symbols page. Navigation-mode detection (gesture vs button) keeps the keyboard flush to the bottom in gesture nav with no empty gap and reserves exact space in button nav, with an Auto/Gesture/Buttons override. Appearance and navigation changes preserve custom position/layout settings.
- **Dev tab (hideable)** — diagnostics, overlays, typing/theme debug, pref inspector, safe mode, resets, error log, and inset readout.
- **Settings app** — a companion app with five tabs (see below) to configure everything with a live preview.
- **Private by design** — no accounts, no tracking, no analytics. Everything runs on-device; the only network use is GIF search if you add a Giphy key.

---

## 📱 The settings app

Open SleekBoard from your launcher to configure it. Five tabs:

| Tab | What's in it |
|---|---|
| **Setup** | Enable the keyboard, switch to it, test typing, and check permissions |
| **Appearance** | Themes, colors, shapes, borders, shadows, glow, glass, and the theme editor |
| **Typing** | Autocorrect, predictions, learned words, clipboard, snippets, emoji/GIF settings |
| **Layout** | Height, key size, number row, one-handed/floating/split modes, custom position, navigation-mode override |
| **Dev** | Hideable diagnostics, overlays, typing/theme debug, pref inspector, safe mode, resets, error log, and inset readout |

---

## ⬇️ Install

1. Download `sleekboard-v0.15.3.apk` from the [Latest release (v0.15.3)](../../releases/latest).
2. Open the APK and allow installs from your browser/files app if Android asks.
3. Open **SleekBoard** and follow the Setup tab: enable the keyboard in system settings, then switch to it.

> SleekBoard is not on the Play Store — the APK from GitHub Releases is the official download. Updates install over the top; your settings and learned words are kept.

---

## 🛠️ Build from source

Requirements: JDK 17 and the Android SDK (API 35).

```bash
git clone https://github.com/caliisstinky-ctrl/sleekboard.git
cd sleekboard
./gradlew assembleDebug
# APK lands in app/build/outputs/apk/debug/
```

Run the unit tests with:

```bash
./gradlew testDebugUnitTest
```

---

## 🔒 Privacy

SleekBoard collects nothing. Typed text, clipboard history, snippets, and learned words stay on your device. The keyboard works fully offline; GIF search is the only online feature and only runs if you provide your own Giphy API key.

---

## 📄 License

MIT — see [LICENSE](LICENSE). Free and open source; fork it, learn from it, ship your own keyboard.

<div align="center">

Made with ⌨️ and Muse · **SleekBoard v0.15.3**

</div>
