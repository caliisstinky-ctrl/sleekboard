# SleekBoard v0.19.1 — release notes

- RGB smooth fade (new toggle, on by default): backlight colors
  now melt between frames instead of popping — per-key temporal
  fade (~90ms) plus 5-layer spatial glow falloff, so hard effect
  edges (starlight, rain, reactive/ripple cutoffs) fade out
  smoothly. Ticker runs 33ms while fading, stops when settled.
  Off = original raw stepped effects, 2 hard glow layers.
  Toggle in Mechanical Studio + Theme settings
  ("RGB Smooth Fade", 97 settings total).
- 12 one-tap theme presets (original Sleek bundles, in the
  Mechanical Studio): Foxfire Shrine, Phantom Violet, Sakura
  Milk, Retro Terminal, Cyber Circuit, Sunset Drift, Glacier
  Caps, Ember Forge, Bubblegum Pop, Mono Office, Aurora Night,
  Candy Circuit. Each sets theme + mode + keycap profile + RGB
  effect/color + switch sound + accent keys + cap depth in one
  tap. Base themes only — signature unlocks are never bypassed.
- Installs over v0.19.0, same signer, settings/dictionary/emails
  kept, no INTERNET permission. MechToolsTest 840 checks; full
  suite + static audits pass. Not device-tested: Cali verdict
  on fade feel.

# SleekBoard v0.19.0 — release notes

Mechanical redo. Patterns researched from Brams Keyboard's public
listing; every palette, profile geometry, effect and sound is
original Sleek code (no Brams code/art/recordings).

- 3D keycaps by default: side walls, floor shadow, matte grain,
  top sheen, sculpted dish shading. Caps sink into their base
  when tapped. Hit targets never move.
- 17 keycap profiles: OEM, Cherry, SA, DSA, XDA, KAT, MT3, ASA,
  MDA, DSS, Low Profile, Choc, Flat, Pill, Round, Square,
  Sculpted. Depth slider, matte toggle.
- 22 color themes, each in Dark / Light / AMOLED, plus your
  existing Sleek themes untouched ("back to my sleek theme").
- 54 signature themes unlocked by typing: Sleek Points earn
  1/key, early unlocks land fast, later ones grind. Points and
  total keys typed shown in the studio. All on-device.
- RGB backlight: 12 effects (Wave, Waterfall, Breathing,
  Reactive, Ripple, Starlight, Rain, Fire, Rainbow Roll, Static,
  Pulse Rows, Aurora), 24 colors, intensity slider. Ticker runs
  only while the keyboard is visible.
- 14 synthesized mechanical sounds (Mechanical, Magnetic,
  Aluminum, Cushioned, Springy, Creamy Linear, Tactile Bump,
  Clicky Blue, Thock, Typewriter, Membrane, Silent Red,
  PBT Clack, Retro Beep). Space thocks lower/longer, enter
  brighter, delete duller. No recordings, generated PCM.
- Caps lock light on shift, animated staggered key entrance,
  accent-key clusters (none / enter / enter+shift+delete /
  all function + space), separate spacebar vibration strength.
- Mechanical Studio card in Look & size > Theme, under themes.
  96 settings, audit clean, no orphans/dupes.
- Installs over v0.18.9, same signer, settings/dictionary/emails
  kept, no INTERNET permission. MechToolsTest 711 checks; full
  suite + static audits pass. Not device-tested: Cali verdict
  on sink feel, RGB lag, sound levels.
