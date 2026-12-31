# SleekBoard v0.19.2 — release notes

Autofill + storage fix release. Cali report: "autofill when on
logins etc doesnt show anything, storage for words and emails
seems broke." Both were real, several stacked causes:

- Inline autofill chips never arrived: the AndroidX inline-UI
  style bundle wrote the supported-version list under the wrong
  key ("...VersionUtils.KEY_SUPPORTED_VERSIONS" instead of
  "androidx.autofill.inline.ui.version:key") and shipped an empty
  v1 style bundle missing style_v1=true. Every password manager
  saw "no supported version" and sent zero chips. Fixed encoding
  (verified against AndroidX Autofill 1.1.0 bytecode), dark chip
  style from the active theme, taller 52dp chip row/specs.
- Chips that arrived before the input view existed were dropped;
  now stashed and replayed. Fresh chips (<1.5s, same app) survive
  the field-change clear that used to wipe them.
- Email/username login fields were lumped in with password
  fields: saved emails were never learned or suggested exactly
  where they are needed. Field classification is now split —
  password/OTP/card fields learn and suggest nothing, ever;
  email/username fields show saved addresses (top ones even
  before typing) and learn a complete typed address. Picking a
  saved email in a login field no longer appends a trailing
  space.
- Email prefix tracking only started at "@", so saved emails
  were never suggested by prefix. Fragment now tracks from the
  first letter; suggestions start at 2 chars.
- Words/emails were only learned on space. Enter, tapping
  Next/Login/another field, picking a suggestion, and glide
  typing now learn too; pending learning flushes on hide,
  finish, and destroy.
- Remember Emails no longer secretly requires Learn My Words.
- "Turn everything on" also flipped incognito + always-incognito
  on, silently killing all learning. It now enables default-on
  features only and forces incognito off. If storage still looks
  dead after updating, check Advanced > incognito once.
- Dictionary box accepts a full email (saves to saved emails);
  dictionary import merges instead of wiping; forget-my-words
  also clears learned-at/blocked; dev inspector treats
  savedEmails/learnedAt/blockedWords as sensitive.
- Installs over v0.19.1, same signer, settings/dictionary/emails
  kept, no INTERNET permission. Full test suite + static audits
  pass. Not device-tested: Cali verdict on login chips + storage.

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
