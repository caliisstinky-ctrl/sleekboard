# sleekboard v0.21.0
yeah it's a keyboard. gboard vibes, my code tho. type lab default: flat borderless keys,
coral accent, mono labels, marquee strip. 9 full design presets + theme maker in the
themes tab, 3d key press, mechanical caps + rgb in classic.
vibe coded by cali + cali's musekick.
package `com.sleekkeyboard.app`, installs over the old ones, settings stay.
no internet. like, at all. ever.

new in v0.21.0 — gboard word storage / prediction / toolbar:
- personal dictionary shortcuts: add omw=on my way in prediction
  & dictionary, expands on space like gboard. toggle in settings.
- next-word prediction learns two-word context (thank you -> so)
  on top of bigrams, on-device only.
- correction by word length: short words barely touched, medium
  one clear slip, long words two slips with a clear margin.
- current gboard toolbar behavior in classic+gboard strip mode:
  idle shows emoji/clipboard/settings/voice icons, typing swaps
  in the suggestion strip (typed | fix | alt). toggle in toolbar.
- installs over v0.20.0, same signer, settings/dictionary kept,
  no INTERNET permission.

new in v0.20.0 — type lab + presets + theme maker:
- fresh installs start on type lab exactly as picked (flat
  borderless, coral, suggestion strip + marquee, emoji/settings).
  upgrades keep classic + every setting exactly as left.
- full presets in themes > presets: type lab, crystal caps
  (transparent caps, visible switches, rgb wave, white spacebar),
  arcade deck (chunky neon rows, number row, side toolbar, grid),
  sleek glass, neon outline, mono minimal, studio, clean,
  neon keys, my theme, classic. key shape/layout/toolbar/
  background all change, apply live.
- theme maker in themes > theme maker: keycap shape, background/
  keycap/accent colors, background animation, font, spacing,
  radius, glow — live preview, apply, 3 save slots, reset.
- simple themes are recolors in themes > simple themes, wear in
  classic. mechanical studio palettes/presets load classic too.
- 3d key press: cap depresses, tilts toward your touch, shadow
  shifts. toggle + intensity in themes > presets. one key at a
  time, no allocations, typing path untouched.
- banner/background animation: speed + intensity + off in
  themes. strip/footer only, pauses when keyboard hides.
- installs over v0.19.3, same signer, settings/dictionary/
  emails kept, no INTERNET permission.

new in v0.19.2 — autofill + storage fix:
- inline autofill chips fixed: style bundle had the wrong
  androidX version key + empty v1 style, so password managers
  sent zero chips on logins. correct encoding, themed dark
  chips, replay if chips land before the keyboard view exists.
- saved emails now work in email/username login fields (top
  ones show before you type), prefix tracking from letter one,
  no trailing space after a picked email on logins. password
  fields still learn/suggest nothing, ever.
- words/emails learn on enter, next-field, suggestion pick and
  glide too, not just space. remember-emails is its own toggle.
- "turn everything on" no longer flips incognito on and kills
  learning. dictionary box takes emails, import merges.
- installs over v0.19.1, same signer, settings kept, no internet.

new in v0.19.1 — rgb smooth fade + presets:
- rgb smooth fade toggle (on default): per-key temporal fade +
  5-layer glow falloff, effects melt instead of popping.
  off = raw stepped rgb. 97 settings.
- 12 one-tap presets in the studio (foxfire shrine, phantom
  violet, sakura milk, retro terminal, cyber circuit, sunset
  drift, glacier caps, ember forge, bubblegum pop, mono
  office, aurora night, candy circuit): theme+mode+caps+rgb+
  sound+accents+depth in one tap, original bundles.
- installs over v0.19.0, same signer, settings kept, no internet.

new in v0.19.0 — mechanical redo (brams patterns, my code):
- 3d keycaps default: walls/shadow/matte/dish, sink on tap,
  17 profiles (oem/cherry/sa/dsa/xda/kat/mt3/asa/mda/dss/low/
  choc/flat/pill/round/square/sculpted), depth slider.
- 22 color themes x dark/light/amoled + 54 signature themes
  unlocked by typing (sleek points, 1/key, on-device only).
- rgb backlight: 12 effects, 24 colors, intensity. ticker
  only while visible.
- 14 synthesized mechanical sounds, space/enter/delete each
  their own voice. caps light, staggered entrance, accent
  clusters, spacebar buzz strength. studio in look & size.
- installs over v0.18.9, same signer, settings kept, no
  internet. 96 settings audit clean.

new in v0.18.9 — deep perf pass (the lag was real, found it):
- correction scan was the lag: checking learned words for saved
  misspellings scanned the whole dictionary (with a sort per word)
  once per learned word, per keystroke. measured 29ms/call on a
  desktop JVM with 200 learned words; now 0.33ms (~90x). suspect
  results cached, cheap rejects first, length-bucket scan.
- learned-data writes (dictionary/bigrams/clips) no longer
  invalidate colors/config/flag caches every word; parsed
  dictionary/learned-at/bigrams/blocked/emails cached instead of
  re-split + copied per keystroke (learned-at was O(n^2)).
- no more per-keystroke field IPC for email fragment / calculator
  (tracked locally, calculator gated to numeric typing), no regex
  compiles in typing paths, weights only for real candidates.
- draw/touch: zero-alloc normal tap commit, primitive glide trail,
  squared-distance hit test, cached density/upper-labels/sugg
  index, label fit reused during press animation, smaller anim
  dirty rects, reused invalidate/watchdog/flush objects, buzz
  effect cached.
- build is no longer debuggable (that disables runtime
  optimizations on-device). installs over v0.18.8, same signer,
  settings/dictionary/emails kept, no INTERNET permission.

new in v0.18.7 — long words, clean toolbar, simple settings:

- autocorrect actually corrects long words now: ~350 everyday long
  words added (installation, congratulations, separately,
  embarrassing, relationship, unfortunately...), long-word
  confidence + length/prefix scoring fixed. 31-case long-typo test
  table (autocorect, keybaord, notificaton, unfortunatley,
  freindship, rembering...) all top-hit + confident.
- toolbar cleaned: monochrome glyphs (no color emoji row), muted
  icons with accent hub, hairline under the strip, preview matches
  the real strip. all toolbar controls in one card at the top of
  Toolbar & editing — style, hub side, icon count, order.
- settings simplified, nothing removed: 12 overlapping categories
  -> 8 plain ones (Languages & layout, Look & size, Typing &
  correction, Suggestions & dictionary, Toolbar & editing,
  Clipboard, Emoji & voice, Advanced). flat group headings instead
  of nested collapsibles, compact rows, search understands mic /
  colour / swipe / paste / spelling, result counts, category shown
  on search hits, upgrade reopens your old category. all 92
  settings kept, audit-verified.
- faster: completions scan one first-letter bucket with top-3
  selection (no full-dict scan/sort per keystroke), settings
  preview only where it helps + slider preview coalesced.
- installs over v0.18.6, same signer, settings/dictionary/emails
  kept, no INTERNET permission.

new in v0.18.6 — monet fixed, clean default, flat keys:
- monet actually works: wallpaper colors are read first (some
  roms return a stock dynamic palette no matter the wallpaper,
  which read as broken), system dynamic colors are the fallback.
  stronger tint so a wallpaper change is unmistakable, live
  swatches + hex in monet's options, and appearance toggles now
  repaint the app instantly instead of silently writing the pref.
- default Sleek theme redone: true black panel, violet-glass
  keys (#2A1B4D) that actually stand off the panel (keys and
  panel used to be the same color), lighter pressed/special,
  poppins regular, pink tiny accent only.
- flat gboard-style keys: floor shadow and gloss removed.
  extrusion only on the 3d press presets; idle 3d keycaps is
  now just a thin colored bottom edge. thinner press halo.
- "open animation studio" buttons work: they scroll straight
  to the studio card (before, the page rebuilt at the same
  scroll spot and the studio sat below the fold = looked dead).
- lag: flag() reads cached per pref version (touch/move/draw
  paths), draw colors cached, suggestion stamp is an int hash,
  animation demo stops drawing off-screen and runs 30fps.
- installs over v0.18.5, same signer, settings/dictionary/
  emails stay, no internet.

new in v0.18.5 — snappy like gboard, poppins regular:
- poppins regular everywhere by default (hub + board): medium
  emphasis weight retired and its font file dropped (~150k
  smaller); hierarchy via size/color. ascii-art spacebar labels
  stay monospace for alignment.
- lag hunt, hot paths only: suggestion stamp no longer hashes
  userDict/bigrams/savedEmails, reads ~15 prefs, or does a
  getTextBeforeCursor(96) IPC on every draw/animation frame
  (version counters instead; email fragment read once on cache
  miss). theme/monet colors cached (wallpaper picked up on
  reopen), keyboard config snapshot cached until a pref changes,
  sharedprefs + vibrator/audio cached, typeface preloaded.
- drawing: partial invalidates clip-skip untouched keys (press
  anim / spacebar preset / strip no longer draw all ~45 keys),
  label measure/fit cached per key, fontmetrics reused, hit-test
  allocation-free, move events only hit-test when glide can use
  it, glide trail sampled/capped.
- touch/commit: two-thumb rollover wait 45ms -> ~16ms max,
  press animation default 150% (146ms) -> 200% (110ms, explicit
  slider values kept) on a vsync choreographer ticker,
  learning/bigram writes deferred+coalesced off the space
  commit (flushed on hide), backspace inside a word updates
  local state instead of re-reading the field, smart-punct
  field read only for punct that needs it, diagnostics logging
  off unless a dev toggle is on.
- installs over v0.18.4, same signer, settings/dictionary/
  emails stay, no internet.

new in v0.18.4 — corrections that actually correct:
- autocorrect perfection: dictionary 1.1k -> 3,759 deduped words
  (curated everyday + tech vocab: install/update/settings/version/
  correct/prediction/dictionary/welcome/download/account..., plus
  morphological forms). ranking penalizes first-letter mismatch
  (rember -> remember, not member); confidence is ranked score
  margin + absolute distance, strength setting still modulates.
  typo table 34/34 confident: teh recieve realy happend writting
  finaly helo sory mony hungy keybord mesage instal updte versoin
  setings corect predction dictinary welcom goin makin readin
  thnaks pleese becuse freind tomorow goverment libary langage
  peopel wierd rember. valid cali/phantom/sleek/hello/cat/form/
  from kept. capitalized names checked in the field BEFORE
  correcting. learned substitution typos (hellp) lose immunity;
  explicit star words and names/slang stay kept.
- snappier defaults (explicit settings kept): press animation
  220ms -> 146ms (animSpeed default 100 -> 150), hold delay
  380 -> 300ms, backspace repeat floor 300 -> 240ms, rollover
  flush 80 -> 45ms, field resync 40 -> 16ms, settings search
  debounce 350 -> 180ms. ticker stays 16ms partial-invalidate.
- 15 animated spacebar presets in settings > theme > spacebar
  text/icon: SleekBoard, sparkle sleek, happy face, bear, bad
  apple, cat face, fox ears, twinkle stars, wave, heartbeat,
  moon phases, sparkle cycle, cat blink, loading dots,
  equalizer. animated previews in the picker, animation toggle
  (off = static first frame), pauses when hidden, repaints only
  the spacebar. existing customized label kept on upgrade.
- remember emails: frequent addresses learned in normal text
  fields only (never password/email-login sensitive fields,
  incognito, or learning-off), suggested in the top bar on
  prefix/@, tap inserts full address. manage/delete/clear in
  settings > prediction & dictionary > saved emails. on-device
  only, persists across installs-over with the dictionary.
- settings reorganized gboard-style (original code): languages,
  preferences, theme, typing, glide typing, prediction &
  dictionary, voice typing, clipboard, emoji, toolbar & hub,
  editing & gestures, advanced. category list -> category page,
  search across all. audit: 92 settings, 13 sections, 0
  orphaned, 0 duplicated; clipboard shared settings still once.
- sleek figma tokens: true black bg, #120A24 surface, #1A0F2E
  card, pink #FF6BCE -> violet #A86BFF gradient primary, radius
  24 cards, 48dp touch targets, poppins. figma MCP starter limit
  still blocks canvas writes; spec updated in sleek-design.
- notification/status-bar icon: monochrome fox-ears-over-keyboard
  silhouette matching the app icon, 24dp with 3dp safe-zone
  padding all sides, verified render bounds at 24/48/72/96/144px.
- installs over v0.18.3, same signer, settings/dictionary/
  emails stay, no internet.

new in v0.18.3 — your words stay yours:
- correct on space toggle (typing settings, on by default): off =
  pressing space never replaces your word, shorthand included.
  punctuation still fixes, top bar still offers the fix to tap.
- auto-protect spelled-out words (on by default): backspace and
  retype letters inside a word, undo a fix and space it again, or
  type a capitalized name mid-sentence, and the word is kept exactly
  as typed and starred in your dictionary. hold any top-bar word
  to remove it again (gboard trash style).
- accidentally saved misspellings fixed: likely typos are no longer
  learned, protected at count 2, or predicted. ones already saved
  show with a ? and a did-you-mean in your dictionary, with a
  one-tap "forget misspelled learned words". explicit star words
  and names/slang (cali is not "call") are never flagged.
- predictions: dropped/scrambled-letter subsequence matching
  (kybrd -> keyboard) under the existing spatial scoring.
- default base stays the dark figma-glass clean violet theme.
  installs over v0.18.2, settings/dictionary stay.

new in v0.18.2 — clean ?123 + gboard key style default:
- ?123 is gboard-clean: numbers, symbols, =\< row, bottom row.
  four rows, same height as letters. the ★♥♪ arrow strip that
  used to squash everything as a fifth row is tucked into the
  =\< page as one uniform 10-key row (★♥♪→←↑↓●○◆). custom
  symbols toggle still controls it, off removes it there too.
- gboard key style is the default look: clean violet theme
  (deep violet panel, violet-glass keys, violet accent), flat
  keys with no idle borders, function keys (shift/delete/?123/
  ABC/=\<) flat and darker like gboard, pill spacebar, flat
  suggestion strip with hairline dividers instead of tinted
  pills. key borders setting still turns borders back on.
- installs over v0.18.1, settings stay. explicit theme/border
  choices are untouched; only defaults changed.

new in v0.18.1 — clipboard settings deduped:
- history limit, pinned max, keep-clips-for, auto-delete and clear
  history are shared settings, so they now live once in a single
  "shared clipboard settings" card at the top of settings >
  clipboard.
- each clipboard feature's options (enhancements, longer history,
  pinned, plain paste, quick paste, toolbar, labels, retention)
  show only that feature's own explanation. the same sliders are
  no longer repeated inside every feature, and the section no
  longer repeats them underneath either.
- no pref keys changed: your existing history/pin/retention values
  carry over exactly. installs over v0.18.0, settings stay.

new in v0.18.0 — monet, freeform drag resize, 3d press, poppins:
- monet for real: settings > look & animation > monet (material
  you) derives the whole palette (bg/key/special/text/muted/
  accent) from your wallpaper dynamic colors, dark glass always,
  rides on any theme including imported ones. the monet wallpaper
  theme uses the same full palette now, not just an accent swap.
  wallpaper prominent-color fallback pre-android-12. custom
  accent still beats monet, amoled/frosted still stack on top.
- freeform drag resize like a widget: hub > tools > resize, drag
  the top edge for height, side edges for width, corner handle
  scales height + width + key text together live. dimension pill
  shows % wide / % tall, tap ✓ to finish. keyboard width slider
  (55-100%) in settings > layout & size too. settings persist,
  installs-over keeps everything.
- colored 3d button press: four new presets (23 total) — 3d
  press (cap sinks into colored base), 3d neon depth (edge light
  under the cap), 3d jelly (squash + wobble), 3d prism (cap
  lifts off colored sides). extruded side walls, floor shadow,
  glossy top face. settings > look > 3d keycaps keeps the depth
  visible even idle. animation color modes/palettes drive the
  side-wall colors.
- poppins regular everywhere: keyboard labels, settings, hub,
  demo. medium only for emphasis. bundled offline (ofl), no
  internet as always.
- tests: appearance 205 checks incl. monet derivation + drag
  resize math, full suite + static audits pass.


new in v0.17.0 — settings tabs, no dead options:
- settings is correlating tabs now: typing, layout, look, toolbar
  & hub, clipboard, emoji & voice, privacy, more. one section open
  at a time, search hits every tab, live preview pinned up top,
  no endless scroll. old toolbar & clipboard mega-section split.
- new wired options: suggestion pill count (1-5), click volume,
  key border width, uppercase key labels, spacebar width, emoji
  size, blocked-fixes manager (see/unblock fixes you undid).
- sliders show min/max/default with per-slider reset and a pink
  tip; live preview matches pill count, labels and spacebar width.
- root and dev tabs start hidden on fresh installs now, turn them
  on in settings > more. existing settings stay untouched.
- settings ideas inspired by public gboard, swiftkey, samsung
  keys cafe, heliboard, florisboard and futo docs — original
  sleek code, nothing copied. full audit: SETTINGS_AUDIT_v0.17.0.md

new in v0.16.1 — spacebar + prediction revamp:
- spacebar reliability: the key you touch down on owns the tap,
  finger drift no longer turns space into period/comma, hold-space
  picker is opt-in off by default, cursor swipe needs real travel,
  swipe-down-to-hide is off by default, nearest-center hit testing,
  pointer-order tracking, and typing diagnostics in the bug report.
- prediction/autocorrect: spatial key-distance scoring, bigger
  offline dictionary, learned-word decay, blocked reverted fixes,
  protected names/code/emails/urls, deduped suggestions.
- behavior inspired by public Gboard research, original code.
  no internet, installs over v0.15.4 keeping settings/dictionary.

new in v0.15.4 — one hub button toolbar:
- the toolbar is one ✦ hub button + suggestion pills + hide now,
  not a row of mad buttons. quick paste still rides the pills and
  password-manager autofill chips still get their own row. tap ✦
  for the hub inside the keyboard, hold it for the full app.
- hub tabs: clips / emoji / snips / tools / set. clips is the full
  history with search, pin/unpin, delete, age labels, pinned first,
  and its own settings: keep for 1 hour / 24 hours / 7 days /
  30 days / forever, history max, pinned max, auto-delete expired,
  clear history (pins stay). rules enforce immediately, on new
  clips, and at startup. pins never expire and do not eat the
  history limit. sensitive clips are never stored or previewed.
- emoji: recents, frequent, categories, keyword search, symbols,
  kaomoji, skin-tone picker, backspace in the panel. snippets:
  use/add/edit/delete without leaving the keyboard. tools: voice,
  one-hand, floating, layout, resize, themes, animations,
  incognito, edit actions, switch keyboard, settings, root/dev.
  set: autocorrect/prediction/suggestions/clip/quick-paste toggles,
  toolbar style, hub side, animation preset, theme shortcut.
- opening the hub never moves the keyboard: same height, floating,
  one-hand, custom position and gesture-nav flush bottom. want the
  old pinned buttons? settings > toolbar & clipboard > one-button
  hub toolbar off — icon count/order prefs were kept.
- tests: 85 root + 186 appearance/position + 38 navigation +
  49 hub checks + static audits. hub feel still needs a pixel run.

new in v0.15.3 — navigation mode detection + flush bottom:
- sleekboard detects gesture vs button navigation from window
  insets (tappableElement is the button signal) with the aosp
  navigation_mode setting as fallback. the ime window extends
  behind the navigation area and the panel paints to the physical
  bottom edge, so gesture nav no longer leaves an empty gap below
  the keyboard — just a small capped safe strip under the spacebar
  so it clears the gesture handle.
- button nav (2 or 3 button) reserves exactly the button bar
  height, landscape side bars and display cutouts included, so no
  key sits under the buttons. split-screen / hidden bar reserves
  nothing invented. insets are consumed in one layer only, so
  nothing double-pads.
- your bottom offset, floating lift, one-hand, custom height and
  every other position setting are read, never rewritten, by nav
  adaptation. switching navigation modes with the keyboard open
  adapts live. override in settings > layout & size > navigation
  mode (auto / gesture / buttons); live preview shows the
  effective bottom pad; dev tab shows detected mode, override and
  raw nav/tappable/gesture/cutout insets.
- tests: 85 root + 177 appearance/position + 38 navigation checks
  + static audits. pixel nav-mode switching still needs a real
  on-device run to call it.

new in v0.15.2 — themes/animations fixed properly + dev tab:
- honest bit first: v0.15.1 was only the root tab crash fix. this
  pass is themes and the colorized key press animations working
  with the keyboard properly.
- frosted glass keys are actually see-through in the keyboard now
  (the draw code was stomping the theme alpha back to opaque).
  every theme card previews its real effective colors with
  amoled/frosted/custom accent/monet applied, not just the
  selected one. amoled wins over frosted for the background:
  true black means opaque black, keys stay frosted.
- no more double-layer look: idle keys no longer wear a glow halo
  plus a border (double outline on every key), the halo only
  shows on the pressed/animating key, underglow and sparkles are
  clipped to the key cell, and letters flip readable on bright
  floods (white-on-yellow high contrast pressed key included).
- rapid typing: overlapping two-thumb presses are not dropped,
  every press animates on its own (multi-key state keyed by key
  id, so row rebuilds cannot orphan the release settle), normal
  letter taps no longer rebuild every key object, animation
  repaint is partial (dirty rect, not the whole keyboard), layout
  is cached, and the draw path allocates no gradients/paths/rects.
- theme, animation, accent, monet, amoled/frosted and imported
  theme changes never write position/layout prefs. that is a
  tested contract now, not a hope. live preview matches the real
  keyboard: panel, toolbar, pills, enter, spacebar styling,
  layout, one-hand, floating and bottom padding.
- new dev tab (hideable, everything off by default): live frame
  time/fps, draw/repaint counters, active animations, last key,
  geometry readout, theme effective-color swatches + contrast
  checker, preview-vs-ime colors, visual overlays (key bounds,
  toolbar bounds, animation bounds, touch points), typing debug
  with suggestion sources and autocorrect decision (never
  password/secure text), clipboard/autofill state without
  contents, preference inspector/export/import with sensitive
  values excluded, appearance-only and position-only resets,
  safe mode (animations/overlays off, settings untouched),
  animation test bench with all palettes, error log with
  copy/clear, and the detailed report expanded.
- tests: 85 root checks + 174 appearance/animation/position
  checks + static audits. on-device lag still needs a real pixel
  run to call it.

new in v0.15.1 — root tab crash fix:
- v0.15.0 could crash instantly when the root tab was tapped. the
  root page built every card synchronously in one unguarded pass:
  keyboard enumeration ran four times per page build (with metadata
  bundles), cached root state was read back with raw
  SharedPreferences getters, and several guards caught Exception
  only — so one bad read, wrong-typed cached value, or android-17
  api Error killed the whole app.
- now each root card builds in isolation. if one card hits a bad
  data read it shows an inline plain-english error card with the
  actual exception and stack frames, copyable, and the rest of the
  tab still opens. keyboard enumeration runs once per page build
  and is cached, without metadata bundles. cached root state reads
  are type-safe. root callbacks, confirm dialogs, the watcher and
  the boot receiver are Throwable-guarded, grant or deny.
- opening the root tab still spawns zero su processes; that is now
  covered by a static audit in the test script. only test root or a
  clearly labeled root button asks.
- regression tests: 85 off-device checks plus the static audit.

new in v0.15.0 — optional root tab:
- tabs are home / settings / themes / root now. root extras start
  off, showing the tab asks for nothing, and sleekboard never asks
  for su on launch, on resume or in the background. test root, or a
  root button you tap, is the ask. hide the tab in settings ->
  privacy & system if you do not want it.
- root status: test root (uid 0 is the real check), manager/version
  if detectable (hidden magisk may not name itself), selinux,
  android/build, system/user app, default + enabled keyboards.
  status is cached, so reopening the app never re-asks su.
- keyboard manager: installed/enabled keyboards, make sleekboard
  default, enable sleekboard, switch to selected, system picker/
  settings, force-stop and clear-cache-only for the selected
  keyboard, plus disable/enable another keyboard package with
  guards (never sleekboard, never the only enabled keyboard,
  sleekboard becomes default first if needed, easy re-enable).
- per-app keyboard rules: app package -> keyboard, edit/delete,
  fallback keyboard, manual apply. optional watcher uses usage
  access for the foreground app (never su polling), debounces app
  changes, and only runs root when the rule keyboard differs from
  the current one. off by default, stop button in its notification,
  start-on-boot only if you turn that on too.
- rboard/gboard theme import: root scan of the known theme folders
  or pick a theme zip/pack yourself. theme css colors get converted
  into sleekboard imported themes with preview, save and apply.
  images/gradients are not copied and nothing third-party is baked
  into the apk. image-only themes are reported as unsupported.
- gboard dictionary import: explicit tap + confirm, reads only the
  known personal-dictionary databases (never learned history or
  clipboard), preview first, then merge/dedupe words and shortcuts.
  file picker fallback takes PersonalDictionary.zip/dictionary.txt.
  clipboard import is intentionally left out: too sensitive to do
  cleanly.
- module manager: inventory from module.prop, emoji/font/sound/
  keyboard modules highlighted, open root manager, enable/disable
  via the standard disable flag with reboot note. core root/hiding
  modules are blocked here. nothing gets deleted or marked remove.
- system-app helper: generates a magisk-style module zip with the
  current apk plus install/rollback readme. sleekboard does not
  install it. direct boot is not claimed: settings need first
  unlock, so the ime is not marked directBootAware.
- backup/restore via file picker: settings, dictionary, snippets,
  imported themes, spacebar/animation choices and root rules.
  clipboard history and root on/off state are excluded, so a backup
  can never surprise-enable root. optional root app-data tar backup
  with a contents warning; restore stays manual.
- root diagnostics: copyable plain-english report, last root
  action/result, no dictionary or clipboard contents in it.
- security shape: fixed whitelisted commands only, no typed shell,
  every package/component/module/theme path validated, timeouts,
  confirmations for system-changing stuff, password/incognito
  protections untouched. root paths are untested on-device until
  they get a real pixel run.
83 settings, 75 built-in themes + imported themes, 19 animation presets, optional root + dev tabs.

new in v0.14.0 — settings cleanup + colorized key presses + spacebar:
- patches are just called settings now. one settings tab, eight
  dropdown sections (typing, prediction & dictionary, toolbar &
  clipboard, editing & gestures, layout & size, look & animation,
  emoji & voice, privacy & system), search across all of it, live
  preview up top. tabs are home / settings / themes now, no more
  two settings pages fighting each other. the app is still
  sleekboard, obviously.
- options on anything shows only that thing's controls, with a
  close button. autocorrect options are autocorrect settings:
  gentle/normal/aggressive strength, backspace-undo toggle, learn
  my words, dictionary link. same deal everywhere else.
- audit pass: 92 listed toggles checked end to end. 3 duplicates
  sharing one key (suggestions, favemoji, hide promos) and 7 dead
  toggles that did nothing (custom theme, hide promos, no tracking,
  no kitchen, bug report, side-by-side, feature flags) got removed
  or turned into honest notes. toolbar icon count, key shape and
  paste-plain were not actually wired, now they are. 82 settings
  left, every one read by the keyboard, defaults checked against
  the keyboard code, 22 sliders all wired.
- key press animations: dropdown instead of the giant preset list,
  live demo, 19 presets. new colorized ones: color splash,
  gradient wash, per-key hue, palette cycle, underglow bloom
  (color under the key + tinted keycap, two layers) and sparkle
  burst. color modes: theme accent, my custom color, rainbow,
  or a palette (phantom, neon, fire, galaxy, pastel, ocean).
  speed, intensity and glow sliders all work, one key animates at
  a time so typing stays fast.
- spacebar is yours now: sleekboard text + pink dot, icon only
  (16 glyphs), icon + text, your own custom text, or totally
  blank. size, opacity and color (muted, accent, white, my color)
  controls, live preview, swipe/cursor/long-press unchanged.
- themes: 55 -> 75, search + category chips, previews match what
  actually loads (selected theme shows amoled/frosted/custom
  accent/monet applied), accent ring on the selected one.
  fixed: midnight pink was a near-copy of amoled pink, all black
  and high contrast had invisible black-on-black keys, five light
  themes had washed-out muted/accent text. new: phantom mint and
  peach, ultraviolet, cyber lime, bubblegum pop, deep space,
  sakura night, matcha dark, coffee house, arctic glass, sunset
  strip, lavender milk, charcoal rose, emerald city, royal
  amethyst, candy shop, mono ink, paper light, denim dark, volcano.
  old themes kept their spots, your saved theme still means the
  same theme.
82 settings, 75 themes, 19 animation presets.

new in v0.13.0 — backspace ramp + few-letter prediction:
- hold backspace and it speeds up the longer you hold it: steady
  33ms cadence, rate ramps ~14 to ~60 chars/sec, batched deletes
  (one IPC per tick, no per-character resync/buzz, that was the
  jank). delete fires on press-down like gboard, and holding no
  longer eats a whole word first (slide left still deletes a word).
  toggle: settings -> editing & gestures -> accelerating backspace. off = steady repeat.
- few letters predict now: completions ranked by frequency,
  everyday-word boost, and what fits after your last word
  (learned pairs + common next words). exact prefix first, then
  one-slip fuzzy prefix, so hle still offers hello/help and
  thank + y offers you. completions outrank loose corrections of
  the fragment; corrections fill leftover slots.
- autocorrect scores slips by key distance (neighboring-key typo
  0.5, transposition 0.6, far slip 1.0, gboard/latinime style)
  and only auto-applies with a clear margin over the runner-up.
  two close guesses go in the top bar instead of guessing wrong
  (helo shows help/hello, it does not pick for you). fragments
  under 3 letters are suggested, never auto-replaced.
- dictionary grew to ~1,100 unique words with everyday forms
  (going, getting, making, spelling, experience...) so prediction
  stops coming up empty. still fully offline, no internet.
92 patches.

new in v0.12.1 — scroll + switch colors:
- opening a patch options submenu no longer resets scroll to the top.
  the page rebuild remembers scroll position per tab and restores it
  before first draw (no jump), so the card you tapped stays where it
  was. category chip row keeps the selected chip in view too.
- toggle switches match the theme now: on = accent, off = muted,
  same in patch cards and submenu mini toggles (stock android teal
  is gone). submenu sliders got the accent tint to match settings.

new in v0.12.0 — deep qa cleanup (toolbar / autocorrect / prediction / autofill):
- quick paste chip: copy something and a paste chip shows in the top
  bar (tap = paste, hold = dismiss, expires after 10 min). clipboard
  button gets a pink dot while it's live. clips an app marks sensitive
  (password managers) are never stored or previewed.
- autocorrect: dictionary grew from ~300 to ~900 words, and it no
  longer guesses between two equally-close words (that's how valid
  words got mangled). close-but-ambiguous fixes show in the top bar
  to tap instead. contractions/possessives are left alone, curly
  apostrophes no longer break the word being typed, backspacing into
  the previous word resyncs, tapping elsewhere in the text resyncs,
  shift after a period actually sticks now.
- prediction: learns your word pairs on-device, way more built-in
  next-word pairs, sentence starters after . ! ?, and it shows up
  after space instead of leaving the bar blank. suggestions are
  cached instead of recomputed per pill per frame.
- autofill: chips are z-ordered on top (they could render behind the
  keyboard and look blank), inflate into ordered slots so the pinned
  password-manager action stays first, empty chip rows hide, chips
  survive same-field restarts, and username/email/phone/otp fields
  (no-personalized-learning flag / hint text) get the same
  no-learn treatment as passwords.
- toolbar: taps must end on the pill they started on, gaps between
  keys don't eat taps, long suggestion text shrinks/ellipsizes to
  fit, empty pills don't flash, clip paste keys carry their exact
  text instead of a list index that could shift under you.
91 patches.

new in v0.11.0 — key press animations:
researched press effects across gboard/swiftkey/ios-style/x keyboard/
glyphchemy-style patch sets (pop, ripple, glow, squish, lift, bounce,
slide, fade, grow, rainbow, neon, minimal) and built an original
animation engine. 13 presets in settings with a live looping demo:
Phantom Pop (default), Ripple, Glow Bloom, Squish, Lift, Bounce,
Slide, Fade, Grow, Rainbow Wave, Neon Pulse, Minimal, Off.
customize speed (25-300%), intensity and glow sliders, toolbar
animation toggle, release settle toggle. runs on the real keyboard
at 60fps only while a key is animating, no idle cost. 90 patches.

new in v0.10.0 — everything else that fits offline:
checked gboard, bin0culars (32 gboard patches, mostly rambler/privacy),
jasonwu, stock keyboards and swiftkey for gaps. added, all wired:
- layouts qwertz/azerty/dvorak/colemak + globe key cycling, numeric
  keypad, floating/resize (width + lift), landscape height.
- swipe backspace deletes a word, undo/redo + text case tools in the
  ⋯ menu second page, smart punctuation, auto-space after punctuation.
- emoji categories + recents, kaomoji faces, emoji prediction.
- clipboard retention hours (pins stay), numbered clip labels,
  dictionary import/export, toolbar order presets.
- voice punctuation commands, glide trail, custom accent palette,
  per-app suggestions off.
87 patches total. still not faked, because they need google/microsoft
servers or their code: rambler/gemini voice, ai writing/tone, smart
compose, ocr scan, gif/sticker search, translate, handwriting
recognition, web/ftp clipboard, clipboard sync, zhuyin. no internet.

new in v0.9.0 — toolbar, prediction, submenus:
- bug report fixed: it was one cryptic line (theme=... patches=51/64
  mic=true). now plain english, expanded by default in settings and
  copied the same way: version, phone/android, keyboard on/selected,
  theme, patches on + which are off, prediction/autocorrect, clipboard
  toolbar, size settings, mic, autofill, dictionary/clip counts, and a
  "what went wrong" line to fill in.
- patches have gboard-style options submenus: tap options on any patch
  for its related toggles, sliders and actions (prediction, clipboard,
  toolbar, voice, emoji, privacy, appearance families).
- prediction: next-word guesses after space (thank → you), starters at
  sentence start, own toggle + submenu. completions/autocorrect as before.
- toolbar redo: emoji / clipboard / mic / snippets / settings cluster,
  prediction pills in the middle, ⋯ quick actions (select, copy, cut,
  paste, clipboard, cursor, forward delete, settings), hide. clipboard
  on the toolbar is its own toggle.
- settings live preview at the top: toolbar + keys resize, retext,
  regap and re-corner live while you drag the size sliders.
- main page redo love: quick action cards (patches / clipboard /
  prediction), what's-new card, preview shows the new toolbar.
- 67 patches total now. installs over v0.8.0, settings stay.

new in v0.8.0 — spelled all the way out:
- app words are fully spelled now (your / you're by context, right now,
  and, them, through), still in cali's typing style, just not shortened.
- keyboard spells shorthand out on space: ur → your or you're depending
  on the word before it (the other one sits in the top bar to tap),
  u → you, rn → right now, pls → please, bc → because, idk → I don't
  know, btw, tbh, omw, and more. gonna/wanna keep as typed, with
  going to / want to offered up top. toggle: Settings → Typing → Spell Shorthand Out.
- your typed word sits first in the top bar like gboard (＋word).
  tap it to add it to your dictionary and keep it exactly as typed,
  hold any top-bar word to add or remove it. dictionary words are
  never autocorrected or expanded. Settings → your words manages them.
- next-word guesses after space (thank → you, good → morning, and so on).

new in v0.7.0 — text revamp:
- whole app talks like cali types now. short, casual, no corporate stuff.
  banner, home, patches, themes, settings, toasts, all of it.
- fixed the version pill + debug card still saying old versions lol.

New in v0.5.0 — app UI redo (top-app treatment):
- Night banner: original canvas art (Phantom Violet gradient, starfield,
  crescent moon, pink micro-dot, horizon glow, mini keys) + version pill.
- Pill nav bar, card-based layout everywhere, eyebrow section heads.
- Home: status hero card, numbered setup steps, icon rows (autofill/mic),
  stats row (patches/themes/autocorrect), live keyboard preview card,
  playground test box, gestures + research cards.
- Patches: count hero + All-ON, live search filter, toggle cards
  (title + description + switch, tap card to toggle), category chips.
- Rboard: "rn wearing" hero, 2-column theme grid with key previews,
  accent strips, Loaded badge.
- Settings: preset + one-hand segmented cards, each slider in its own
  card with value pill (thick sliders kept), snippets/backup/debug/
  danger-zone cards. All v0.4 features/settings preserved.

New in v0.4.0:
- Password managers: inline autofill chips above the keyboard (Android 11+,
  supportsInlineSuggestions + onCreateInlineSuggestionsRequest /
  onInlineSuggestionsResponse). Works with the system-selected autofill
  service (1Password / Bitwarden / Google / Proton Pass etc. if set as
  autofill provider). Chips are rendered by the system/provider —
  SleekBoard never sees credential values. Toggle in Settings > Privacy & system;
  off = classic autofill dropdown menu. Home shows autofill status +
  shortcut to Android autofill settings.
- Autocorrect (offline): 158-entry typo map + edit-distance dictionary
  correction on Space/punctuation, ✓ candidate in suggestion strip,
  immediate Backspace undoes a correction, learned words (typed twice)
  are suggested first and never corrected. Never runs in password /
  email / URL / number / no-suggestions fields; clipboard history also
  pauses in sensitive fields.
- Sliders redone thicker: 14dp rounded track, 30dp thumb, 52dp touch
  height, clamped values. Bug fixes: landscape-width and toolbar-count
  sliders now actually wired, one-hand/custom-height toggles gate their
  sliders, grammar double-word warning implemented, current-word seeding
  when tapping into existing text, corrected-word capitalization preserved.

Tabs: Home / Settings (82 settings in 8 dropdown sections, thick sliders,
snippets, dictionary, backup, bug report) / Themes (75 tap-to-load).
Research + honest limits: RESEARCH.md.

setup: install → open → 1 turn it on → 2 pick it → test box (teh + space, ur + space).
Password managers: Android Settings > Passwords & autofill > pick manager,
then tap a login field — chips appear above SleekBoard.
Build: `bash scripts/build-manual.sh`

## v0.17.2 overnight audit (Dec 30 2026)
87 settings / 8 tabs / 12 dropdowns / 5 segmented / 34 slider rows (27 keys, no range drift, defaults in range) re-traced: zero dead. Fixed: UI/bug-report version labels still said v0.17.0 in the v0.17.1 APK; blocked-fix logic blocked the corrected word instead of the fix (now stores typed→corrected pairs, manager shows "teh → the", old plain entries still honored); animation studio notes preset Off keeps the toggle off. Autocorrect: sensitive-field/protected-token/stale-word guards, undo + suppress, strength margins verified in code. Badge: clip/hub pink dot = quick-paste valid (10 min, not incognito/sensitive), clears on paste; long-press hint badges honor Hide Long-Press Accents. Animations: 19 presets, release-settle, 5s hard cap, watchdog + detach cleanup — no stuck path found. Same signer/package, installs-over, no INTERNET.
