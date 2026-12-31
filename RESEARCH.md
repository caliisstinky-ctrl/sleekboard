# Gboard Clone Research — Sleek Keyboard v0.3.0 (Dec 23, 2026)
Original code only. No Gboard code/assets/themes copied. No bypass/unlock of Google services.

## Most up-to-date version with 30+ patches
- Gboard **18.8.3.1022711984-release-arm64-v8a** — bin0culars patches **32 Gboard patches**
  https://github.com/bin0culars/bin0culars-patches
  (Rambler/voice, free cursor, full keyboard, grammar, height, clipboard, rounded corners, swipe-down-space, toolbar count, touch-hold numbers, split, etc.)
- **jasonwu1994/Gboard-patches** ("that guy") — 40+ features:
  Project-built: Dictionaries/Predictions, Clipboard Enhancements, Web Clipboard, Floating Web Search,
  Custom Theme (Rboard repo), Frosted Glass, FTP Server, Long-Press Editing, Hide Long-Press Accents,
  Toolbar Editing Buttons, Snippets & Scripts, Second Toolbar Row, Incognito Toggle, Custom Symbols,
  Simple Calculator, Swipe Down Dismiss, Shift+Backspace Forward Delete, Spacebar Logo, Rounded Panel,
  Emoji Tab Order, Backup & Restore.
  Feature unlocks: Vibration Intensity, AI Writing Tools, Advanced Voice, OCR, Up-Flick Uppercase,
  Inline Autofill, Grammar Checker, Smart Compose, Key Shape, Emoji Kitchen, Bluetooth Mic,
  Cursor Trackpad, Split Keyboard, Accessibility Layout, Clipboard Limit, Toolbar Count, Developer Options, Package Rename.
  Taiwan: Zhuyin slide/toggle/bottom-row.
  https://github.com/jasonwu1994/Gboard-patches
- havaem fork adds Custom Stickers, Text Expander, Per-App Language/Suggestions.
  https://github.com/havaem/Gboard-patches

## Implemented as working toggles (54, feature flags default ON)
Appearance / Typing / Clipboard / Editing / Voice / Privacy / Emoji / Layout / System categories in Patches tab.
Each toggle wired in IME/settings: frosted transparency, AMOLED, borders, second toolbar, glide, suggestions,
number row, long-press, up-flick, autocap, double-space, grammar-lite, calculator, snippets/text-expander,
custom symbols, vibration intensity, sound, popup, clipboard limit/pin/plain, toolbar editing, long-press editing,
forward delete, free cursor/trackpad, swipe-hide/dismiss, voice+beep+autopunct, incognito, emoji/favemoji,
split, full row, accessibility, one-hand, custom height, backup/restore JSON, bug report.

## Not included (honest)
Server/Google-code features cannot run in offline original clone: Rambler/Gemini voice, AI Writing Tools,
OCR scan, Smart Compose, Emoji Kitchen, GIF/sticker search, inline autofill, Bluetooth-mic flag,
Web Clipboard/FTP servers, custom stickers, Zhuyin, dictionaries downloads, developer flag editor.
No INTERNET permission.

## Rboard themes
Rboard packs: 100+ themes (AMOLED, MIUI/Poco, Veu, Windows/Xbox, iOS dark/transparent, gradients,
SwiftKey/Allo, neon, TWRP pink, MD2 AMOLED, SwiftBlack, Razer, glass/ninja).
https://xdaforums.com/t/outdated-module-rboard-themes-module-more-themes-for-gboard.3840354/
Implemented: 55 original palettes, category filter, mini-key preview, tap-to-load instantly.

## Jasonwu Morphe own category (v0.3.0)
Patches tab has a dedicated **Jasonwu Morphe** category chip containing his
project-built + unlock equivalents (frosted glass, custom/Rboard theme,
clipboard, snippets/text expander, calculator, toolbar/second row, incognito,
custom symbols, rounded panel, spacebar logo, backup, vibration, up-flick,
grammar, key shape, trackpad, split, accessibility, dictionaries, emoji order,
side-by-side package). Feature flags default ON.

## v0.10.0 gap pass (gboard / bin0culars / stock / swiftkey)
bin0culars 32 Gboard patches rechecked: beep, calmer/compact rambler,
package rename, custom height, free cursor, full keyboard, grammar,
hide tips, keep capitals, landscape width, longer clipboard, no kitchen,
plain paste, rounded corners, seamless voice, split width, swipe-down
space, toolbar count, touch-hold numbers, trackpad in split — equivalents
already in SleekBoard; rambler-only items are Google-code/server and not
faked. SwiftKey/stock gaps added in v0.10.0: layouts, numpad, floating,
landscape height, swipe-delete-word, undo/redo, case tools, smart
punctuation, emoji categories/recents/kaomoji/prediction, clip retention,
voice commands, glide trail, custom accent, per-app suggestions,
globe key, toolbar order, dictionary import/export.

## v0.11.0 key-press animations
Researched: Gboard popup/highlight, SwiftKey column preview, iOS balloon,
Samsung plate, X Keyboard (ripple/squish/lift/glow), Quill Flow
(grow/pop/slide/fade), GLYPHCHEMY glass press blooms/rainbow trails,
M3 Expressive spring scale. Implemented original canvas engine:
13 presets, speed/intensity/glow, toolbar + release toggles, live demo.

## v0.13.0 correction/prediction research notes
Gboard-feel correction is three layers: language model (n-gram context),
personal dictionary (learned words/pairs), and a keyboard spatial model
(typos scored by key distance). Open references: AOSP LatinIME /
HeliBoard native dictionary (Patricia trie, ProximityInfo spatial
scoring, frequency + context), Slide keyboard (trie-pruned weighted
decoder, candidates ranked against completions of the same prefix,
refusal to correct dictionary words/fragments), Presage-style
linear-interpolation n-gram scoring. SleekBoard original implementation
of the same ideas at small scale: weighted edit distance with
adjacent-key 0.5 / transposition 0.6 costs, log-frequency + everyday
boost + bigram context ranking, completions before loose corrections,
auto-apply only on a clear margin. A full AOSP-size open wordlist
(~100k+) is the known gap vs Gboard; current dictionary ~1,100 unique
words keeps the APK tiny and offline. Sources: github.com/robertg761/slide,
github.com/tribixbite/CleverKeys, deepwiki HeliBoard native dictionary core.

## v0.14.0 settings cleanup + colorized key press research (Dec 23, 2026)
Checked bin0culars (32 Gboard patches, v1.26.0 list: rambler/privacy/
layout, no key-press color effects) and jasonwu1994/Gboard-patches
(current README: frosted glass, custom theme, vibration intensity,
key shape; no colorized key-press animation). The recently added
colorized/custom key press effects Cali saw are in jasonwu forks:
- vortexnode/GboardSamsung (downstream fork of jasonwu1994/Gboard-patches)
  v4.20.0 "Keys Cafe-style Key Press Visual Effects": 8 keyboard
  underlay effects rendered beneath the key grid + suggestion strip,
  6 keycap color effects behind crisp letters, independent 4-color
  palettes, HSV color picker, live-animated studio previews.
  https://github.com/vortexnode/GboardSamsung
- srwi/GinType (based on jasonwu1994 architecture): typing effects —
  color-cycling swipe trails, glitter/particle bursts, key highlights
  (neon glow, plasma pulse, soft fill), palettes (rainbow, neon,
  fire, galaxy, pastel), particle count/size/speed/lifetime.
  https://github.com/srwi/gintype
SleekBoard original equivalent (no code/assets copied): two-layer
underglow bloom (radial color under the key + tinted keycap, letter
crisp), color splash, gradient wash across the keycap, per-key hue,
palette cycle (each press steps the palette), sparkle burst.
Color modes: theme accent / custom color / rainbow / 4-color palette
(phantom, neon, fire, galaxy, pastel, ocean). Dropdown preset picker
with live demo, speed/intensity/glow, single-key animation only.

Settings audit (v0.14.0): 92 listed toggles checked against IME/Prefs
reads and defaults. Removed 3 duplicate entries sharing keys
(suggestions, patch_favemoji, patch_hide_promos) and 7 dead toggles
(patch_custom_theme, patch_hide_promos, patch_no_tracking,
patch_no_kitchen, patch_bugreport, patch_sidebyside, patch_flags —
facts/actions, not switches; now honest notes/actions in place).
Wired previously-dead patch_toolbar_count (off = stock five),
patch_key_shape (off = near-square keys), patch_paste_plain (plain
text commit instead of rich paste). Added autocorrect strength
(margin 0.95/0.55/0.25) + backspace-undo toggle, spacebar
text/icon/custom/blank with size/opacity/color. Result: 82 settings,
all read by IME/Prefs, defaults match, 22 sliders wired.
Themes: 55 audited (contrast text/key, muted/bg, accent/bg; duplicate
scan), 5 fixed (midnight pink near-duplicate, all black + high
contrast invisible keys, light-theme muted/accent contrast on iOS
Light, Hazy Summer, Marshmallow Blue, Material Light, Catppuccin
Latte), 20 appended (75 total, append-only so saved indices hold).

## v0.15.0 root keyboard tooling research + SleekBoard root design (Dec 23, 2026)
Public root keyboard tooling is mostly mods around Gboard rather than
mainstream keyboard apps using root themselves:
- Rboard Theme Manager (DerTyp7214/RboardThemeManagerV3): root for
  Gboard themes, click sounds, hidden flags, preferences and props.
  Themes live as zips (CSS + metadata.json) under
  /system/etc/gboard_themes and module mirrors; .pack files are zips
  of theme zips. SleekBoard converts CSS colors only, copies no assets.
- KeyFlux (NawafCode/KeyFlux): LSPosed module for hidden Gboard flags,
  expanded clipboard history, privacy controls, macros, per-app
  behavior; Vector 2.2+ / libxposed API 102.
- Gboard+ (kvmy666/Gboard): LSPosed clipboard vault, shortcuts,
  cursor/trackpad tools; verified on OxygenOS, Pixel not guaranteed.
- KeyboardGPT: hooks multiple keyboards for AI completions/formatting,
  root/LSPosed or LSPatch routes.
- Gboard Lite (artproducer/gboardlite): Magisk/KernelSU module that
  installs a streamlined Gboard as a system app. Treated cautiously:
  system-level keyboard replacement.
- Root emoji/font modules change rendering system-wide, including in
  keyboards. Key Mapper expert mode uses root/ADB/Shizuku for
  physical-key remapping.
Root does not improve autocorrect/prediction by itself. Useful
SleekBoard root extras: theme/dictionary import, per-app switching,
system-app setup, emoji/font/sound module management, backup/restore.

Formats used:
- Gboard dictionary export: PersonalDictionary.zip containing
  dictionary.txt, header "# Gboard Dictionary version:1", tab-separated
  shortcut / word / locale. Android user dictionary DB:
  /data/user/0/com.android.providers.userdictionary/databases/user_dict.db
  (words table). Gboard may keep PersonalDictionary.db under its
  databases dir. Binary .dict personal/learned-history files are not
  imported: learned history is broader typing history and a privacy risk.
- Magisk modules: /data/adb/modules/<id>/module.prop (id pattern
  ^[a-zA-Z][a-zA-Z0-9._-]+$); empty "disable" flag disables on next
  boot, removing it re-enables; "remove" marks removal (SleekBoard
  never writes it). Changes need reboot.
- IME shell: ime enable/set/disable <component>, ime list. Components
  come from InputMethodManager enumeration and are strictly validated.

SleekBoard root design (original code, nothing copied):
- Root extras off by default; su only on explicit Test root / root
  button taps, plus the opt-in per-app watcher on real app changes.
  No su on launch/resume, no background polling, no sticky service,
  boot receiver inert unless watcher + start-on-boot both enabled.
- Fixed whitelisted command templates only; identifiers validated
  against system enumeration + strict patterns; timeouts; cached
  status/inventory/scan; plain-English results; last-action log with
  no sensitive contents; confirmations for system-changing actions.
- Theme CSS color inference with contrast safeguards; unsupported
  (image-only) themes reported honestly. Dictionary import previews
  before merging; clipboard import omitted on purpose.
- System-app module zip is generated, never auto-installed; IME is
  not directBootAware because settings are credential-encrypted.
- Off-device logic tests: tests/RootToolsTest.java via
  scripts/test-root-tools.sh (validation/injection, parsers, theme
  conversion, dictionary merge, backup round-trip, module zip).
  Root paths still need an on-device Pixel run.

## v0.15.2 theme/animation/dev audit (Dec 23, 2026)
Abnormalities found by code audit and fixed:
- Frosted theme alpha was overridden to opaque in IME drawKey, so
  frosted keys never looked frosted on the real keyboard while the
  app preview showed them see-through.
- Theme cards only showed effective colors for the selected theme;
  unselected cards ignored AMOLED/frosted/custom accent/Monet that
  would apply on tap. Now every card resolves through the same
  modifier stack (base -> Monet -> custom accent -> frosted ->
  AMOLED opaque bg) as the IME.
- Single animation slot keyed by Key object: rapid presses replaced
  each other, and build() on every tap recreated key objects so the
  release-settle animation matched no drawn key. Now multi-key,
  id-keyed, capped at 8, cancelled on hide/detach.
- Extra touch pointers were ignored, dropping overlapping two-thumb
  presses. Extra pointers now commit simple taps.
- Animation ticker invalidated the whole keyboard every 16ms;
  now dirty-rect partial repaint (dev flag can force full redraw).
- Draw path allocated RectF/Path/RadialGradient/LinearGradient and
  HSV float[] per key per frame; now scratch objects, cached
  gradient + matrix, layered-rect underglow, allocation-free HSV.
- Idle keys drew glow halo + border = double outline; halo is now
  pressed/animating only, borders follow theme luminance.
- Label contrast: readableLabel flips letters on bright floods and
  the High Contrast yellow pressed key. All 75 themes audited:
  worst text/key, pressed-label, muted/bg, accent/bg contrast is
  3.79:1 after the fix.
- AnimDemoView invalidated forever (even detached) and ignored the
  glow slider; now visibility-gated with IME-parity rendering.
- Position preservation is a tested contract: appearance keys and
  position keys are disjoint sets in AppearanceTools, and the test
  proves appearance edits/resets leave position values untouched.
- Dev tab added: diagnostics, overlays, typing/clip/autofill state
  without contents, pref inspector with sensitive exclusions,
  appearance/position resets, safe mode, test bench, error log.
  All off by default; overlays/stats add no typing cost while off.

## v0.15.3 navigation-mode / bottom-edge audit (Dec 23, 2026)
Problem: Cali uses gesture navigation on his Pixel 6 and there was
empty space below SleekBoard. The IME never read WindowInsets and
never extended behind the navigation area, so the system placed the
input view above the gesture bar and the strip below the panel was
dead space owned by neither keyboard nor theme.

Detection (WindowInsets-first, no Pixel hardcoding):
- tappableElement non-zero = button navigation (2/3-button). This is
  Android's documented edge-to-edge signal: tappableElement is 0 in
  gesture navigation, non-zero in button navigation.
- Settings.Secure "navigation_mode" fallback (0=3-button, 1=2-button,
  2=gesture, AOSP) when insets are inconclusive (bar hidden).
- navigationBars/systemGestures/mandatorySystemGestures present with
  no tappable strip = gesture. No signal = unknown; reserve only the
  reported overlap, never an invented gap.
- AOSP ThemedNavBarKeyboard sample informed the window model:
  IME-owned nav layout (LAYOUT_HIDE_NAVIGATION | LAYOUT_STABLE,
  transparent nav bar, contrast enforcement off) with manual inset
  handling, vs system-owned placement above the bar. Original code.

Behavior:
- Panel background paints to the physical bottom edge in both modes.
- Gesture: reserve = clamp(2/3 of overlap, 8dp floor, 16dp cap),
  never more than the real overlap; zero overlap (split-screen,
  hidden bar) reserves zero. Spacebar clears the gesture handle,
  panel stays flush, no fake nav gap.
- Buttons: reserve = max(navigationBars, tappableElement, cutout)
  bottom, exact bar height. Forced-buttons override with no reported
  strip estimates 48dp; auto mode never invents padding.
- Landscape side button bars and cutouts reserve on the side;
  gesture back-swipe edges do not shrink the keyboard (taps are
  guaranteed to reach the window there).
- Single inset layer: root input view consumes insets; KbView adds
  nav reserve + user bottom offset + floating lift exactly once in
  both onMeasure and onDraw. Nav adaptation never writes position
  prefs; navModeOverride is a position key, so appearance resets
  preserve it and position resets clear it.
- Insets listener + onConfigurationChanged + onWindowShown
  requestApplyInsets handle nav-mode switches while open, rotation,
  and app switches without keyboard jump beyond the real inset delta.
- Settings > Layout & size: Auto/Gesture/Buttons override + readout.
  Live preview spacer/label include effective nav reserve. Dev tab:
  detected/override/effective mode, raw navBars/tappable/
  systemGestures/mandatory/cutout LTRB, reserve and effective pad.
- Tests: tests/NavToolsTest.java (38 checks) via
  scripts/test-root-tools.sh, plus static audit for the single-layer
  inset handling. On-device Pixel nav switching untested at delivery.


## v0.15.4 one-button hub toolbar
Cali asked for one Gboard-like button instead of many toolbar
buttons, opening clipboard settings/history, emoji, and the rest.
Implemented as original SleekBoard design (✦ hub, no Gboard code or
assets): hub + suggestion pills + hide by default; in-keyboard
Clipboard/Emoji/Snippets/Tools/Settings panel at the same keyboard
height/position/nav insets. Clipboard retention choices 1h/24h/7d/
30d/forever, separate history and pinned caps, pinned clips exempt
from expiry and from the history cap, duplicates collapse to the
newest (pinned copy wins), pruning runs at startup, on new clips,
and immediately when a clipboard setting changes. Sensitive-marked
clips are never stored or previewed, including via the ;clip
snippet. Legacy pinned toolbar remains available; pre-v0.15.4
installs migrate to the hub while toolbar count/order prefs are
preserved untouched for switching back. Hub search and snippet
add/edit type into the panel query, never into the app field.


## v0.16.0 Gboard behavior research
Public sources: Google Machine Intelligence Behind Gboard, Google
support word suggestions/undo, spatial model personalization paper.
Implemented originally/offline: spatial+lexicon+bigram scoring,
confidence margins, verbatim/completion/next-word strip, revert
learning/blocking, personal dictionary, glide/cursor/delete gestures,
clipboard/emoji/voice options already present. Online GIF/Translate/
cloud proofread intentionally omitted for no-INTERNET.


## Brams Keyboard (researched Dec 31, 2026)

Public listing (AppBrain mirror of Play) + review coverage.
Brams by Adrien Maciel, com.adrienmaciel.bramskeyboard, launched
Sep 2026, 1960s German industrial design. Patterns copied into
SleekBoard v0.19.0 as original code (MechTools.java):

- 3D keys: shadows, side walls, matte texture, sink on tap
- 17 keycap shapes incl. OEM/SA/DSA/XDA/KAT/MT3 profiles
- 22 color themes x light/dark/AMOLED
- 50+ signature themes unlocked by typing with points
- Adjustable backlight, 12 RGB effects (wave/waterfall/
  breathing/reactive/ripple/starlight/rain/fire...), 24 colors
- Caps lock light, animated key entrance, rounded top corners
- Adjustable height/spacing, one-handed (already in SleekBoard)
- 14 mechanical sounds, space/enter/delete distinct, adjustable
  vibration with separate spacebar strength
- Privacy: no tracking, typing never leaves device (already
  SleekBoard: no INTERNET at all)

Not copied: code, art, recordings, branding, language packs,
translation/voice models, points economy/branding. Sounds are
synthesized PCM; palettes/profiles/effects are ours.
Sources: appbrain.com/app/brams-keyboard, amajjii.com review.
