# SleekBoard v0.17.0 — settings audit

Front-to-back top-keyboard research + settings/UI refinement, same
standard as SleekInstaller/SleekLauncher: correlating tabs, no
endless scrolling, missing options added, dead options wired or
removed, sliders/live previews fixed, test and fix bugs.

APK: `~/workspace/your_files/sleekboard-v0.17.0.apk`, 201K,
`com.sleekkeyboard.app`, versionCode 23 / 0.17.0, signer SHA-256
`da8600ae…f966713` identical to v0.16.1, installs over keeping
settings/dictionary, no INTERNET permission. Local only, not
published to GitHub.

## Research

Public docs for Gboard, SwiftKey, Samsung Keyboard + Keys Café,
HeliBoard/OpenBoard, FlorisBoard, AnySoftKeyboard, FUTO Keyboard,
Typewise. Original Sleek code/art only, inspirations credited in
Settings footer and README, no copied code/assets/branding, no
cloud features faked (no INTERNET).

Patterns taken, Sleekified:
- Gboard/SwiftKey/FlorisBoard/FUTO: named settings pages instead of
  one list; toolbar/hub as its own area; clipboard and dictionary
  as first-class sections.
- FUTO: settings search that finds the actual option across every
  page; here search spans all 8 tabs and groups by section.
- HeliBoard: autocorrect confidence levels (already shipped as
  gentle/normal/aggressive), blocked-words visibility (added).
- Samsung Keys Café: live keyboard preview over the controls,
  per-element styling (border width, uppercase labels, spacebar
  width, emoji size added).
- AnySoftKeyboard anti-pattern avoided: deep nesting, no search.
- Typewise hexagon layout: patented, not copied.

Deferred honestly, not faked: drag toolbar editor, drag-resize
handles, per-mode size memory, theme day/night auto, custom theme
creator/photo background, arrow row, assignable gestures, profiles,
typing stats, clipboard smart actions, `:emoji:` inline search,
sound profiles, multilingual dictionary downloads, GIF/translate/
AI proofread/OCR/handwriting (cloud), external glide libraries.

## Tabs

Settings is now 8 correlating tabs (`SettingsCatalog.java`), each
section in exactly one tab, one section open at a time, tab bar
horizontally scrollable with selected tab centered, last tab
persisted (`settingsTab`), search across every tab, live preview
pinned at the top of the page:

| Tab | Sections |
|---|---|
| Typing | Typing, Prediction & dictionary, Editing & gestures |
| Layout | Layout & size |
| Look | Look & animation |
| Toolbar & Hub | Toolbar & hub |
| Clipboard | Clipboard |
| Emoji & Voice | Emoji & voice |
| Privacy | Privacy & system |
| More | Root & dev |

Old "Toolbar & clipboard" mega-section split into Toolbar & hub
(6 settings) and Clipboard (8 settings). 87 visible settings total,
no duplicate keys, every section assigned to exactly one tab
(unit-tested).

## Options added / fixed / removed

Added, all wired UI → pref → IME reader → behavior:
- Suggestion pill count slider 1–5 (`suggCount`, default 3, the old
  fixed count) in Suggestions options; toolbar builds that many
  pills in hub and pinned modes, preview matches.
- Click volume slider 0–100% (`soundVolume`, default 50) in
  Keypress Sound options; `playSoundEffect` volume wired.
- Key border width slider 0–4dp (`borderWidth`, default 1) in Key
  Borders options and Look tab; draw stroke wired.
- Uppercase Key Labels toggle (`patch_upper_labels`, default off)
  in Look; labels only, typing/autocorrect case untouched, preview
  matches.
- Spacebar width slider 70–140% (`spaceWidth`, default 100) in
  Layout; bottom-row weight + layout signature + preview wired.
- Emoji size slider 70–160% (`emojiSize`, default 100) in Emoji
  options and Emoji & Voice tab; emoji panel draw wired.
- Blocked-fixes manager in Prediction & dictionary: see every
  blocked correction, tap to unblock, unblock everything. Before,
  blocked fixes were invisible and uneditable.
- Clipboard history/pinned sliders also surfaced in the Clipboard
  tab extras (same keys, same ranges, no drift).

Fixed:
- Root tab and Dev tab defaulted ON in code (`showRootTab` /
  `showDevTab` default true) despite "off by default" copy. Fresh
  installs now start with both hidden; enable in Settings → More.
  Existing users keep their stored value. Root still spawns zero
  su on tab open (static audit), Dev diagnostics still off inside.
- Slider rows: min/max labels, default readout, per-slider reset
  button, pink micro tip thumb, value pill, live preview refresh
  on every change. 34 slider rows / 27 unique keys, no range drift
  between duplicate rows, every spec default inside range
  (unit-tested).
- Live preview parity: suggestion pill count, uppercase labels,
  spacebar width now reflect in preview; existing height/text/gap/
  corner/one-hand/floating/nav parity kept.

Removed: nothing. Dead audit found zero settings without a reader
and zero default mismatches between Settings UI and IME `flag()`
defaults across all 87 settings. Gated options keep their reason
in copy (hub vs pinned toolbar, frosted alpha not blur, voice mic
permission, autofill manager choice, root/dev off by default).

## Five QA passes

1. Compile/logic: clean manual build, one deprecation warning only.
   Tests: RootTools 85/85, Appearance 186/186, Nav 38/38,
   Hub 49/49, Typing 28/28, SettingsCatalog 93/93 = 479 checks.
2. Dead-toggle audit: 87 settings traced UI → pref → reader,
   zero dead, zero duplicate keys, zero default mismatches,
   dropdown counts verified (19 animation names = 19 descriptions).
3. UI audit: 8 tabs, one section open, search across tabs grouped
   by section, tab persisted, openSetting jumps to the right tab,
   slider min/max/default/reset, preview parity for new options.
4. Data safety: pref keys unchanged for existing options, new keys
   default to old behavior (suggCount 3, soundVolume 50,
   borderWidth 1, spaceWidth 100, emojiSize 100, upper labels off),
   installs over keeping settings/dictionary, backup export/import
   untouched, no INTERNET, autofill still never sees credentials,
   sensitive clips still never stored.
5. Abnormality sweep: corrupt/out-of-range prefs clamped
   (tab, suggCount, sliders, spaceWidth, emojiSize, borderWidth,
   soundVolume), null/unknown section safe, search null-safe,
   typing/space regression suite green (per-pointer, rollover,
   drift, protected tokens, shorthand).

Static audits in `scripts/test-root-tools.sh`: zero su on Root tab
open, partial repaint, nav insets single layer, hub toolbar,
spacebar reliability, plus new v0.17.0 audit (tabs wired, old mega
section gone, root/dev defaults off, new options wired in IME).

## Untested on-device

Tab bar feel at phone width, search grouping, slider reset tap
targets, suggestion counts 1/5 in hub and pinned modes, click
volume audibility, border width look, uppercase labels, spacebar
width extremes, emoji size extremes, blocked-fixes unblock flow,
fresh-install root/dev hidden, install-over preservation.

## First taps

Install over v0.16.1 → Settings → swipe the tab bar (Typing /
Layout / Look / Toolbar & Hub / Clipboard / Emoji & Voice /
Privacy / More) → search "clip" and "root" → Typing tab →
Suggestions options → pill count slider, watch preview → Layout →
spacebar width → Look → uppercase labels + border width → More →
show root/dev tabs if wanted.
