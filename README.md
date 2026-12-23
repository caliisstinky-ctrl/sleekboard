![SleekBoard banner](assets/banner.svg)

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
![Version](https://img.shields.io/badge/version-v0.15.1-blue?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-green?style=flat-square)

**A sleek, minimal Android keyboard.**

by **Cali** · vibe coded with Muse, your personal agent · FOSS

[⬇️ Download the latest APK](../../releases/latest) · [📦 All releases](../../releases)

Latest release: **SleekBoard v0.15.1** — download `sleekboard-v0.15.1.apk` from the [v0.15.1 release](../../releases/tag/v0.15.1). v0.15.1 supersedes v0.15.0 and fixes the instant crash when tapping the Root tab after `su` was granted; Root cards are isolated with inline copyable error cards instead of an app crash. Root paths still need on-device confirmation.

</div>

## ✨ Features

- 🎨 **75 themes** — audited and expanded from 55 to 75 in v0.14.0
- ⚙️ **82 wired settings** — every setting audited; dead and duplicate settings removed
- 🗂️ **4 tabs** — Home / Settings / Themes / Root (optional, off by default), with collapsible sections and option-specific submenus
- ⌨️ **Key-press animation** — dropdown with colorized presets/palettes
- ␣ **Spacebar customization** — icon, custom text, or blank
- 🔊 **Key sounds** — click, typewriter, bubble pop, and more
- 📳 **Haptics** — adjustable vibration on every keypress
- 🔣 **Symbols** — full symbol & number layers
- 🌑 **Dark & light** themes for every vibe
- 🪶 **Lightweight** — no account, no tracking, works offline

## Root (optional, v0.15.1)

The **Root** tab is **off by default**. SleekBoard does not prompt for `su` until you explicitly tap **Test root** or run a root action.

- Root status check and keyboard manager
- Per-app keyboard rules with a watcher service
- Rboard theme import and Gboard personal dictionary import
- Root module inventory/manager with safeguards
- System-app module zip generator
- Backup/restore and diagnostics

> Root paths still need on-device testing. Clipboard import is intentionally omitted for privacy, and Direct Boot support is not claimed.

## 📥 Install

1️⃣ Download `sleekboard-v0.15.1.apk` from the [latest release](../../releases/latest)
2️⃣ Open the APK and allow installs from your browser if prompted
3️⃣ Open SleekBoard, enable it in **Settings → Languages & input**, and set it as your default keyboard

## 🛠️ Build from source

```bash
./gradlew assembleDebug
```

Requires Android SDK 34+ and JDK 17.

---

<sub>Made with Muse, your personal agent.</sub>
