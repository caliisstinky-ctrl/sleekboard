# SleekBoard v0.21.0 — release notes

Gboard-style word storage, prediction, correction, toolbar
(functional equivalent, original code, no Google assets).

- Personal dictionary shortcuts (omw -> on my way on space),
  managed in Prediction & dictionary, toggleable.
- Trigram next-word prediction over learned bigrams.
- Short/medium/long correction classes with length-scaled caps.
- Idle icon toolbar <-> typing suggestion strip, Gboard-style.
- Installs over v0.20.0, same signer, no INTERNET.

# SleekBoard v0.20.0 — release notes

Type Lab default + full design presets + theme maker + 3D press.
Cali picks (Jan 2, 2027): Type Lab exact as pictured, text adapted
to real keyboard actions; earlier boards become presets too.

- Fresh install = Type Lab: editorial flat borderless keys, coral
  single accent, mono micro-labels (SUGGESTION / • TYPE LAB /
  TYPE LAB — 01 / FLAT / NO BORDERS), animated marquee light
  strip, suggestion text with coral-underlined middle, emoji +
  settings (hub: clipboard/emoji/snippets/themes/settings).
  Upgrades keep Classic and every existing setting untouched;
  the old look, simple themes, mechanical caps and RGB all live
  in Classic exactly as left.
- 9 full presets + My Theme + Classic in Themes > Presets,
  applying live: Type Lab, Crystal Caps (transparent caps,
  visible pink/blue/purple switches, RGB wave underglow, frosted
  suggestion pills, white pill spacebar), Arcade Deck (chunky
  sculpted caps, neon outline per row, number row, side toolbar,
  animated neon grid, gradient spacebar), Sleek Glass (glass
  violet keys, suggestion pills + icon row, gradient space/enter),
  Neon Outline (neon-outline keys, GIF/Clipboard/Themes chips,
  number row, cyan enter), Mono Minimal (borderless, lime accent,
  icon row, SLEEKBOARD_ACTIVE micro-label, lime enter), Studio
  (violet gradient glass, gradient toolbar pill over aurora,
  white pill spacebar), Clean (flat navy, cyan icon chips,
  Recent emoji/clipboard row, cyan enter), Neon Keys (neon
  outline mechanical keys over grid, number row, icon circles).
  Presets change key shape/layout/toolbar/background — not
  recolors. Simple themes moved to Themes > Simple themes and
  wear in Classic; mechanical palettes/one-taps load Classic.
- Theme maker (Themes > Theme maker): keycap shape (flat/
  rounded/pill/square/sculpted 3D), background/keycap/accent
  color swatches, background animation (still/marquee/RGB wave/
  neon grid/aurora/starfield), font (Poppins/serif/mono/sans),
  spacing, corner radius, glow. Every control previews live,
  Apply wears My Theme, 3 save/apply slots, reset to starter.
- 3D animated key press: pressed cap depresses, tilts toward
  the touch point, squashes and its shadow shifts, driven by
  the existing press animation. Toggle + intensity (0–200%) in
  Themes > Presets. Perf guard: transform on the one animating
  key only, no allocations in the input path, hit rects never
  move, partial repaint unchanged.
- Banner/background animation speed + intensity + off switch in
  Themes. Animation repaints strip/footer bands only (66ms
  ticker), never key rows, and pauses when the keyboard hides.
- Separate Themes tab sub-tabs: Presets / Theme maker / Simple
  themes, live preview pinned on top. No mega-list.
- Installs over v0.19.3, same signer, settings/dictionary/
  emails kept, no INTERNET permission. Full test suite + static
  audits pass. Not device-tested: Cali verdict on feel/look.

# SleekBoard v0.19.3 — release notes

Lag + autocorrect sanity release. Cali report: "keyboard trash,
hard to fuckin type" + "autocorrect cancer." Both real:

Lag (typing competed with the decoration):
- Animated RGB (Wave is the default) full-invalidated the whole
  keyboard every 33ms forever while shown — ~1000 mechanical draw
  ops 30x/sec. Animated effects now tick at 66ms; entrance and
  fade-out stay 33ms. Wave still reads smooth.
- Per-key frame work cut: RGB glow 5 layers -> 3, matte grain
  14 circles + save/clipPath/restore per key -> 5 dots, no clip,
  sheen/shade as inset round rects (same look).
- Wall/shadow/function/matte colors + frame time computed once
  per frame instead of blendOver/luminance/currentTimeMillis
  per key. Entrance math skipped after 700ms.
- Temporal RGB fade map only for cutoff effects
  (reactive/ripple/starlight/rain); continuous effects skip the
  per-key HashMap churn.
- Partial-repaint clip pad 40dp -> 16dp, key invalidate pad
  36dp -> 18dp: a press repaint no longer redraws neighbors.

Autocorrect (stop rewriting how you talk):
- Slang/everyday vocab added to the dictionary: bruh, ight,
  yeet, finna, lowkey, deadass, viper, discord, spotify,
  martinez, glasses, meds, pics, info, prob, def, fav, thru,
  tho, wtf, idk, ngl, smh, laggy, bricked, esim, magisk, akita
  + RC/carrier/ROM/local vocab. These were being rewritten:
  bruh->brush, ight->night, yeet->yet, martinez->marine,
  meds->mess.
- Shorthand force-expansion removed: fr, ngl, rn, u, ur, pls,
  thx, pics, info, msg, appt, addr, wya, hbu, wyd, smh, fyi,
  eta, bc, cuz, idk, tbh, btw, asap, omw, brb, ttyl, lmk, nvm,
  ofc, prob, def, fav, thru, tho, dunno, lemme, gimme, gotcha
  now stay exactly as typed; the spelled-out version is offered
  in the top bar to tap. Only i->I and ure->you're auto-expand.
- pls/thx/msg/goin/makin-style entries removed from the typo-fix
  table for the same reason.
- Confidence: common/context words no longer bypass the score
  margin (that bypass rewrote any slang one edit from a common
  word). Single-candidate long-word fixes tightened
  (martinez->marine shape no longer fires). Real typos still
  fix: teh, trasb->trash, keybord, autocorect, hellp verified
  in tests.

- Installs over v0.19.2, same signer, settings/dictionary/emails
  kept, no INTERNET permission. Full test suite + static audits
  pass. Not device-tested: Cali verdict on typing feel.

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
