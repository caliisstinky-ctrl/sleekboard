#!/usr/bin/env bash
# Off-device logic tests for the Root tab helpers (pure Java, no Android).
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/path/to/jdk17}"
export PATH="$JAVA_HOME/bin:$PATH"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -encoding UTF-8 -d "$OUT" \
  app/src/main/java/com/sleekkeyboard/app/RootTools.java \
  app/src/main/java/com/sleekkeyboard/app/AppearanceTools.java \
  app/src/main/java/com/sleekkeyboard/app/NavTools.java \
  app/src/main/java/com/sleekkeyboard/app/HubTools.java \
  app/src/main/java/com/sleekkeyboard/app/TypingTools.java \
  app/src/main/java/com/sleekkeyboard/app/SettingsCatalog.java \
  app/src/main/java/com/sleekkeyboard/app/MechTools.java \
  app/src/main/java/com/sleekkeyboard/app/DesignTools.java \
  tests/RootToolsTest.java \
  tests/AppearanceToolsTest.java \
  tests/NavToolsTest.java \
  tests/HubToolsTest.java \
  tests/TypingToolsTest.java \
  tests/SettingsCatalogTest.java \
  tests/MechToolsTest.java \
  tests/DesignToolsTest.java
java -cp "$OUT" RootToolsTest
java -cp "$OUT" AppearanceToolsTest
java -cp "$OUT" NavToolsTest
java -cp "$OUT" HubToolsTest
java -cp "$OUT" TypingToolsTest
java -cp "$OUT" SettingsCatalogTest
java -cp "$OUT" MechToolsTest
java -cp "$OUT" DesignToolsTest

# --- v0.15.1 static audit: opening Root must spawn zero su ---
MAIN=app/src/main/java/com/sleekkeyboard/app/MainActivity.java
fail(){ echo "STATIC FAIL: $1"; exit 1; }
# exactly one ProcessBuilder("su"...) in the whole app, inside RootTools.runRoot
[ "$(grep -rn 'ProcessBuilder("su"' app/src/main/java/ | wc -l)" = "1" ] || fail "more than one su spawn site"
grep -q 'ProcessBuilder("su"' app/src/main/java/com/sleekkeyboard/app/RootTools.java || fail "su spawn not in RootTools"
# rootTab() page construction itself contains no root execution
awk '/void rootTab\(int\[\] col\)\{/,/void rootStatusCard/' "$MAIN" > /tmp/sb-roottab.txt
grep -q 'runRoot' /tmp/sb-roottab.txt && fail "rootTab construction calls runRoot"
grep -q 'safeRootCard' /tmp/sb-roottab.txt || fail "rootTab cards not isolated"
# listImes guards Throwable and page build uses the cached enumeration
grep -q 'catch(Throwable ignored)' "$MAIN" || fail "listImes not Throwable-guarded"
[ "$(grep -c 'listImesCached()' "$MAIN")" -ge 4 ] || fail "page construction not using cached IME list"
# safe pref readers used for cached root state
grep -q 'String safeString' "$MAIN" || fail "safeString missing"
grep -q 'getString("root' "$MAIN" && fail "unguarded root pref read remains"
echo "ok - static audit: zero su on root tab open, cards isolated"

# --- v0.15.2 static audit: themes/animations/dev ---
IME=app/src/main/java/com/sleekkeyboard/app/SleekImeService.java
fail2(){ echo "STATIC FAIL: $1"; exit 1; }
# animation ticker repaints a dirty rect, not the whole keyboard, by default
grep -q 'invalidate(dirtyRect)' "$IME" || fail2 "ticker does not partial-invalidate"
# no per-frame gradient/HSV allocations in the IME draw path
grep -q 'new android.graphics.RadialGradient' "$IME" && fail2 "radial gradient allocated in draw"
grep -q 'Color.HSVToColor' "$IME" && fail2 "HSV float[] allocation in draw"
# multi-key animation state, cancelled on hide
grep -q 'ArrayList<Anim> anims' "$IME" || fail2 "multi-key anim state missing"
grep -q 'cancelTransientState' "$IME" || fail2 "hide/detach anim cleanup missing"
# frosted alpha must not be stomped in drawKey
grep -q 'AppearanceTools.alphaOf(baseFill)' "$IME" || fail2 "frosted alpha not preserved"
# theme cards preview effective colors for every theme
grep -q 'Prefs.colorsFor(this,i)' "$MAIN" || fail2 "theme cards not effective-color previews"
# dev tab exists and is hideable
grep -q 'void devTab' "$MAIN" || fail2 "dev tab missing"
grep -q 'showDevTab' "$MAIN" || fail2 "dev tab not hideable"
echo "ok - static audit: partial repaint, no draw allocations, dev tab"

# --- v0.15.3 static audit: navigation mode / bottom edge ---
fail3(){ echo "STATIC FAIL: $1"; exit 1; }
# IME consumes insets in exactly one layer and reads typed insets
grep -q 'setOnApplyWindowInsetsListener' "$IME" || fail3 "ime insets listener missing"
grep -q 'WindowInsets.Type.tappableElement()' "$IME" || fail3 "tappableElement not read"
grep -q 'WindowInsets.Type.navigationBars()' "$IME" || fail3 "navigationBars not read"
grep -q 'WindowInsets.Type.mandatorySystemGestures()' "$IME" || fail3 "mandatory gestures not read"
grep -q 'WindowInsets.CONSUMED' "$IME" || fail3 "insets not consumed (double padding risk)"
grep -q 'setDecorFitsSystemWindows(false)' "$IME" || fail3 "ime window not extended behind nav area"
# nav reserve counted once in measure + draw via effectiveBottomPadPx
[ "$(grep -c 'effectiveBottomPadPx()' "$IME")" -ge 3 ] || fail3 "effective bottom pad not shared by measure/draw"
grep -q 'navModeOverride' "$MAIN" || fail3 "navigation override setting missing"
grep -q 'navReadout()' "$MAIN" || fail3 "nav readout missing from settings/dev"
grep -q '"navModeOverride"' app/src/main/java/com/sleekkeyboard/app/AppearanceTools.java || fail3 "nav override not a position key"
echo "ok - static audit: nav insets single layer, override + readout wired"

# --- v0.15.4 static audit: one-button hub toolbar ---
fail4(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'MODE_HUB = 7' "$IME" || fail4 "hub mode missing"
grep -q 'new Key(mode == MODE_HUB ? "✕" : "✦", "hub")' "$IME" || fail4 "hub button missing"
grep -q 'HubTools.toolbarMode' "$IME" || fail4 "toolbar migration not used"
grep -q 'buildHubRows' "$IME" || fail4 "hub panel missing"
grep -q 'pruneClipsNow' "$IME" || fail4 "clipboard pruning not wired"
grep -q 'primaryClipText()' "$IME" || fail4 "sensitive clip guard missing"
grep -q 'patch_hub_toolbar' "$MAIN" || fail4 "hub setting missing"
grep -q '"toolbarStyle", "hubPosition"' app/src/main/java/com/sleekkeyboard/app/AppearanceTools.java || fail4 "hub prefs not position keys"
echo "ok - static audit: hub toolbar, panel, clipboard pruning"

# --- v0.16.0 static audit: spacebar reliability ---
fail5(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'patch_space_long_picker",false' "$IME" || fail5 "space long picker not opt-in"
grep -q 'drift ignored' "$IME" || fail5 "drift retarget guard missing"
grep -q 'TypingTools.Diag.spaceCommit' "$IME" || fail5 "space diagnostics missing"
grep -q 'isCursorSwipe(spaceAccum,dp(24))' "$IME" || fail5 "cursor swipe threshold missing"
echo "ok - static audit: spacebar reliability guards"

# --- v0.17.0 static audit: settings tabs, no dead options ---
fail6(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'SettingsCatalog.TABS' "$MAIN" || fail6 "settings tabs not wired"
grep -q 'settingsTab' "$MAIN" || fail6 "settings tab not persisted"
grep -q '"Clipboard"' "$MAIN" || fail6 "clipboard section missing"
grep -q 'Toolbar & clipboard' "$MAIN" && fail6 "old mega section remains"
grep -q 'showRootTab",true' "$MAIN" && fail6 "root tab default on"
grep -q 'showDevTab",true' "$MAIN" && fail6 "dev tab default on"
grep -q 'suggCount' "$IME" || fail6 "suggestion count not wired in ime"
grep -q 'soundVolume' "$IME" || fail6 "sound volume not wired"
grep -q 'borderWidth' "$IME" || fail6 "border width not wired"
grep -q 'patch_upper_labels' "$IME" || fail6 "uppercase labels not wired"
grep -q 'spaceWidth' "$IME" || fail6 "spacebar width not wired"
grep -q 'emojiSize' "$IME" || fail6 "emoji size not wired"
grep -q 'blockedWords' "$MAIN" || fail6 "blocked fixes manager missing"
echo "ok - static audit: settings tabs, defaults off, new options wired"

# --- v0.17.1 static audit: stuck preview/highlight lifecycle ---
fail7(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'ACTION_OUTSIDE' "$IME" || fail7 "ACTION_OUTSIDE not handled"
grep -q 'void clearPressedState' "$IME" || fail7 "central pressed cleanup missing"
grep -q 'armPressedWatchdog' "$IME" || fail7 "pressed watchdog missing"
grep -q 'rolloverTap' "$IME" || fail7 "rollover last-finger tap missing"
grep -q 'releaseAnimIfUnheld' "$IME" || fail7 "unheld-only anim release missing"
grep -q 'dp(66)' "$IME" || fail7 "dirty rect does not cover preview popup"
grep -q 'previewNear' "$IME" || fail7 "slide-off preview gating missing"
# final ACTION_UP and glide returns must clear extra-pointer highlight state
[ "$(grep -c 'extraPointers.clear()' "$IME")" -ge 6 ] || fail7 "extraPointers not cleared on all gesture ends"
grep -q '"Sleek ★"' app/src/main/java/com/sleekkeyboard/app/Prefs.java || fail7 "Sleek default theme missing"
grep -rqi 'kitsune' app/src/main/java/ && fail7 "old theme wording in user-facing source"
echo "ok - static audit: stuck preview lifecycle, Sleek default"

# --- v0.18.1 static audit: clipboard shared settings exactly once ---
fail8(){ echo "STATIC FAIL: $1"; exit 1; }
[ "$(grep -c 'miniSlider("history clips to keep"' "$MAIN")" = "1" ] || fail8 "history slider duplicated"
[ "$(grep -c 'miniSlider("pinned clips max"' "$MAIN")" = "1" ] || fail8 "pinned slider duplicated"
[ "$(grep -c 'dropdown("clipRetentionH"' "$MAIN")" = "1" ] || fail8 "retention dropdown duplicated"
[ "$(grep -c 'clear clipboard history (pins stay)' "$MAIN")" = "1" ] || fail8 "clear history duplicated"
grep -q 'clipboardSharedCard(col)' "$MAIN" || fail8 "shared clipboard card not rendered"
grep -q 'sliderInto("history clips to keep"' "$MAIN" && fail8 "section extras repeats history slider"
echo "ok - static audit: clipboard shared settings once"

# --- v0.18.2 static audit: clean ?123 + gboard key style default ---
fail9(){ echo "STATIC FAIL: $1"; exit 1; }
# custom strip must NOT be in the MODE_SYM block, must be in MODE_SYM2
awk '/mode == MODE_SYM\) \{/,/mode == MODE_SYM2/' "$IME" > /tmp/sb-sym.txt
grep -q 'row("★' /tmp/sb-sym.txt && fail9 "custom strip still on ?123 page"
awk '/mode == MODE_SYM2\) \{/,/mode == MODE_EMOJI/' "$IME" > /tmp/sb-sym2.txt
grep -q 'row("★♥♪→←↑↓●○◆",null)' /tmp/sb-sym2.txt || fail9 "custom strip not tucked in =< page"
grep -q 'isFunctionKey' "$IME" || fail9 "gboard function-key style missing"
grep -q 'flag("patch_borders", false)' "$IME" || fail9 "borders not off by default"
grep -q '0xFF000000,0xFF2A1B4D,0xFF3D2670' app/src/main/java/com/sleekkeyboard/app/Prefs.java || fail9 "clean violet default theme missing"
echo "ok - static audit: clean ?123, strip tucked, gboard violet default"

# --- v0.18.3 static audit: space toggle, auto-protect, typo learning ---
fail10(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'patch_correct_on_space' "$IME" || fail10 "correct-on-space not wired in ime"
grep -q 'patch_correct_on_space' "$MAIN" || fail10 "correct-on-space setting missing"
grep -q 'patch_auto_protect' "$IME" || fail10 "auto-protect not wired in ime"
grep -q 'deliberateSpelling' "$IME" || fail10 "spelled-out detection missing"
grep -q 'likelyMisspelling' "$IME" || fail10 "misspelling guard missing in ime"
grep -q 'forget misspelled learned words' "$MAIN" || fail10 "dictionary cleanup missing"
grep -q 'subsequence' "$IME" || fail10 "subsequence prediction missing"
echo "ok - static audit: space toggle, auto-protect, typo guard"

# --- v0.18.4 static audit: corrections, presets, emails, categories, icon ---
fail11(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'rankedCorrections' "$IME" || fail11 "ranked corrections not wired in ime"
grep -q 'correctionConfident' "$IME" || fail11 "ranked confidence not wired"
grep -q 'isCapitalizedName' "$IME" || fail11 "name check before correction missing"
grep -q 'patch_learn_emails' "$IME" || fail11 "email learning not wired in ime"
grep -q 'patch_learn_emails' "$MAIN" || fail11 "remember emails setting missing"
grep -q 'savedEmails' "$MAIN" || fail11 "saved emails manager missing"
grep -q 'clear saved emails' "$MAIN" || fail11 "clear saved emails missing"
grep -q 'SPACE_PRESET_NAMES' "$MAIN" || fail11 "space preset picker missing"
grep -q 'patch_space_anim' "$IME" || fail11 "space preset animation toggle not wired"
grep -q 'spaceTicker' "$IME" || fail11 "space preset ticker missing"
grep -q 'stopSpaceTicker' "$IME" || fail11 "space ticker pause on hide missing"
[ "$(grep -c 'SPACE_PRESET_NAMES = {' app/src/main/java/com/sleekkeyboard/app/AppearanceTools.java)" = "1" ] || fail11 "preset names missing"
grep -q '"Languages & layout", "Look & size", "Typing & correction"' app/src/main/java/com/sleekkeyboard/app/SettingsCatalog.java || fail11 "plain categories missing"
grep -q 'settingsCategoryOpen' "$MAIN" || fail11 "category list/detail missing"
grep -q 'ic_stat_sleekboard' app/src/main/java/com/sleekkeyboard/app/RootWatcherService.java || fail11 "notification icon not wired"
[ -f app/src/main/res/drawable/ic_stat_sleekboard.xml ] || fail11 "notification icon asset missing"
grep -q 'android:width="24dp"' app/src/main/res/drawable/ic_stat_sleekboard.xml || fail11 "notification icon not 24dp"
grep -q '"animSpeed", 200' "$IME" || fail11 "snappy anim default missing"
grep -q '"longDelay",300' "$IME" || grep -q '"longDelay", 300' "$IME" || fail11 "snappy hold default missing"
# every SETTINGS section exists in the catalog, no orphan/dupe keys
python3 - <<'PYEOF' || fail11 "settings category audit"
import re, collections, sys
main = open('app/src/main/java/com/sleekkeyboard/app/MainActivity.java').read()
cat = open('app/src/main/java/com/sleekkeyboard/app/SettingsCatalog.java').read()
settings = re.findall(r'\{"([^"]+)","([^"]+)","([^"]+)","([01])"', main)
sections = set(re.findall(r'\{"([^"]+)", "\d+"\}', cat))
keys = [k for _, _, k, _ in settings]
orphans = [s for s, _, _, _ in settings if s not in sections]
dupes = [k for k, v in collections.Counter(keys).items() if v > 1]
print(f"settings audit: {len(settings)} settings, {len(sections)} sections, orphans={orphans}, dupes={dupes}")
sys.exit(1 if orphans or dupes else 0)
PYEOF
echo "ok - static audit: v0.18.4 corrections/presets/emails/categories/icon"

# --- v0.18.5 static audit: poppins regular + lag hunt ---
fail12(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'poppins_regular' app/src/main/java/com/sleekkeyboard/app/Prefs.java || fail12 "poppins regular missing"
[ ! -f app/src/main/assets/fonts/poppins_medium.ttf ] || fail12 "medium font still bundled"
grep -q 'invalidateColors' app/src/main/java/com/sleekkeyboard/app/Prefs.java || fail12 "colors cache missing"
grep -q 'cfgDirty' "$IME" || fail12 "config cache missing"
grep -q 'keyInClip' "$IME" || fail12 "clip-skip draw missing"
grep -q 'fitLabel' "$IME" || fail12 "label fit cache missing"
grep -q 'deferLearn' "$IME" || fail12 "deferred learning missing"
grep -q 'prefVersion' "$IME" || fail12 "cheap suggestion stamp missing"
grep -q 'Choreographer' "$IME" || fail12 "vsync anim ticker missing"
grep -q 'volatile boolean enabled' app/src/main/java/com/sleekkeyboard/app/TypingTools.java || fail12 "diag gate missing"
echo "ok - static audit: v0.18.5 poppins regular + lag hunt"

# --- v0.18.6 static audit: monet, flat keys, studio scroll, lag ---
fail13(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'getWallpaperColors' app/src/main/java/com/sleekkeyboard/app/Prefs.java || fail13 "monet wallpaper source missing"
grep -q 'openAnimStudio' "$MAIN" || fail13 "animation studio opener missing"
grep -q 'scrollToTag' "$MAIN" || fail13 "studio scroll missing"
grep -q "p.setAlpha((int) (70 + 90" "$IME" && fail13 "key floor shadow still drawn"
grep -q 'glossy top' "$IME" && fail13 "key gloss still drawn"
grep -q 'flagCache' "$IME" || fail13 "flag cache missing"
grep -q 'colCache' "$IME" || fail13 "draw colors cache missing"
grep -q 'case "patch_monet"' "$MAIN" || fail13 "monet live readout missing"
echo "ok - static audit: v0.18.6 monet/flat/studio/lag"

# --- v0.18.7 static audit: long words, clean toolbar, simple settings, lag ---
fail14(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'long typo' tests/TypingToolsTest.java || fail14 "long-word tests missing"
grep -q 'toolbarCard(col)' "$MAIN" || fail14 "toolbar settings card missing"
grep -q 'new Key("◉", "mic")' "$IME" || fail14 "clean mic glyph missing"
grep -q 'groupHeader(sec' "$MAIN" || fail14 "flat settings groups missing"
grep -q 'settingsCategory' "$MAIN" || fail14 "category name persistence missing"
grep -q 'migrateTab' app/src/main/java/com/sleekkeyboard/app/SettingsCatalog.java || fail14 "category migration missing"
grep -q 'DICT_BY_FIRST' "$IME" || fail14 "completion index missing"
grep -q 'previewRun' "$MAIN" || fail14 "preview coalescing missing"
python3 - <<'PYEOF' || fail14 "settings kept audit"
import re, collections, sys
main=open('app/src/main/java/com/sleekkeyboard/app/MainActivity.java').read()
cat=open('app/src/main/java/com/sleekkeyboard/app/SettingsCatalog.java').read()
settings=re.findall(r'\{"([^"]+)","([^"]+)","([^"]+)","([01])"',main)
sections=set(re.findall(r'\{"([^"]+)", "\d+"\}',cat))
keys=[k for _,_,k,_ in settings]
orphans=[s for s,_,_,_ in settings if s not in sections]
dupes=[k for k,v in collections.Counter(keys).items() if v>1]
print(f"v0.18.7 settings audit: {len(settings)} settings kept, {len(sections)} groups, orphans={orphans}, dupes={dupes}")
sys.exit(1 if len(settings)<92 or orphans or dupes else 0)
PYEOF
echo "ok - static audit: v0.18.7 long words/toolbar/settings/lag"

# --- v0.18.9 static audit: deep perf pass ---
fail15(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'SUSPECT_CACHE' app/src/main/java/com/sleekkeyboard/app/TypingTools.java || fail15 "suspect cache missing"
grep -q 'learnedDataKey' "$IME" || fail15 "learned-data pref split missing"
grep -q 'dataVersion' "$IME" || fail15 "dataVersion missing"
grep -q 'emailFragLocal' "$IME" || fail15 "local email fragment missing"
grep -q 'glideAdd' "$IME" || fail15 "primitive glide trail missing"
grep -q 'isWordChars' "$IME" || fail15 "regex-free word check missing"
grep -q 'debuggable="true"' scripts/build-manual.sh && fail15 "build still debuggable"
grep -q 'version-name 0.20.0' scripts/build-manual.sh || fail15 "version not bumped"
echo "ok - static audit: v0.18.9 deep perf pass"

# --- v0.19.0 static audit: mechanical redo ---
fail16(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'MechTools.PROFILES' "$IME" || fail16 "mech profiles not in IME"
grep -q 'rgbColor' "$IME" || fail16 "rgb backlight not in IME"
grep -q 'playMechSound' "$IME" || fail16 "mech sounds missing"
grep -q 'mechStudio(col)' "$MAIN" || fail16 "mech studio missing"
grep -q 'SIGNATURE_COUNT = 54' app/src/main/java/com/sleekkeyboard/app/MechTools.java || fail16 "signature themes missing"
grep -q 'patch_mech' "$MAIN" || fail16 "mech toggle missing"
# no internet, ever
grep -q 'android.permission.INTERNET' app/src/main/AndroidManifest.xml && fail16 "INTERNET permission appeared"
echo "ok - static audit: v0.19.0 mechanical redo"

# --- v0.19.1 static audit: rgb smooth fade ---
fail17(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'smoothRgb' app/src/main/java/com/sleekkeyboard/app/MechTools.java || fail17 "smoothRgb missing"
grep -q 'patch_rgb_smooth_fade' "$IME" || fail17 "smooth fade not wired in IME"
grep -q 'patch_rgb_smooth_fade' "$MAIN" || fail17 "smooth fade toggle missing"
grep -q 'rgbFadeAlive' "$IME" || fail17 "fade-out ticker missing"
grep -q 'PRESET_NAMES' app/src/main/java/com/sleekkeyboard/app/MechTools.java || fail17 "presets missing"
grep -q 'one-tap presets' "$MAIN" || fail17 "preset UI missing"
echo "ok - static audit: v0.19.1 rgb smooth fade + presets"

# --- v0.19.2 static audit: autofill + word/email storage ---
fail18(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'androidx.autofill.inline.ui.version:key' "$IME" || fail18 "inline versions key wrong"
grep -q 'VersionUtils.KEY_SUPPORTED_VERSIONS' "$IME" && fail18 "old wrong inline key remains"
grep -q 'putBoolean("style_v1", true)' "$IME" || fail18 "style_v1 flag missing"
grep -q 'pendingInline' "$IME" || fail18 "pending inline replay missing"
grep -q 'computePasswordField' "$IME" || fail18 "password field split missing"
grep -q 'computeEmailField' "$IME" || fail18 "email field split missing"
grep -q 'learnPendingField' "$IME" || fail18 "learn on enter/finish missing"
grep -q 'empty fragment offers saved emails' tests/TypingToolsTest.java || fail18 "login email tests missing"
grep -q 'patch_incognito",false' "$MAIN" || fail18 "all-on incognito trap not fixed"
grep -q '"savedEmails","learnedAt","blockedWords"' "$MAIN" || fail18 "dev sensitive keys incomplete"
echo "ok - static audit: v0.19.2 autofill + storage"

# --- v0.19.3 static audit: lag + autocorrect sanity ---
fail19(){ echo "STATIC FAIL: $1"; exit 1; }
grep -q 'rgbAnimated(cfgRgbEffect) ? 66' "$IME" || fail19 "rgb ticker not slowed"
grep -q 'frameWallL' "$IME" || fail19 "frame mech color cache missing"
grep -q 'fadeFx' "$IME" || fail19 "rgb fade map gating missing"
grep -q 'slang kept' tests/TypingToolsTest.java || fail19 "slang tests missing"
grep -q 'offer-only' "$IME" || fail19 "slang expansion not offer-only"
echo "ok - static audit: v0.19.3 lag + autocorrect sanity"

# --- v0.20.0 static audit: design presets, theme maker, 3d press ---
fail20(){ echo "STATIC FAIL: $1"; exit 1; }
DESIGN=app/src/main/java/com/sleekkeyboard/app/DesignTools.java
for name in "Type Lab" "Crystal Caps" "Arcade Deck" "Sleek Glass" "Neon Outline" "Mono Minimal" "Studio" "Clean" "Neon Keys" "My Theme" "Classic"; do
  grep -q "\"$name\"" "$DESIGN" || fail20 "preset missing: $name"
done
grep -q 'defaultPreset' "$DESIGN" || fail20 "fresh/upgrade default logic missing"
grep -q 'Prefs.designPreset(this)' "$IME" || fail20 "ime migration not first"
grep -q 'buildDesignToolbar' "$IME" || fail20 "preset toolbars missing"
grep -q 'drawPresetKey' "$IME" || fail20 "preset keycaps missing"
grep -q 'drawDesignBackground' "$IME" || fail20 "preset backgrounds missing"
grep -q 'designTicker' "$IME" || fail20 "strip ticker missing"
grep -q 'stopDesignTicker' "$IME" || fail20 "ticker pause on hide missing"
grep -q 'patch_design_anim' "$IME" || fail20 "animation off switch not wired in ime"
grep -q 'designAnimSpeed' "$IME" || fail20 "animation speed not wired in ime"
grep -q 'designAnimIntensity' "$IME" || fail20 "animation intensity not wired in ime"
grep -q 'patch_3d_press' "$IME" || fail20 "3d press toggle not wired in ime"
grep -q 'press3dIntensity' "$IME" || fail20 "3d press intensity not wired in ime"
grep -q 'pressTiltDeg' "$IME" || fail20 "3d press tilt missing"
grep -q 'designCard(col)' "$MAIN" || fail20 "preset picker missing"
grep -q 'makerCard(col)' "$MAIN" || fail20 "theme maker missing"
for key in makerShape makerBg makerKey makerAccent makerAnim makerFont makerGap makerRadius makerGlow; do
  grep -q "\"$key\"" "$MAIN" || fail20 "maker control missing in app: $key"
  grep -q "\"$key\"" "$IME" || grep -q "\"$key\"" app/src/main/java/com/sleekkeyboard/app/Prefs.java || fail20 "maker control not wired in ime/prefs: $key"
done
grep -q 'makerSlot' "$MAIN" || fail20 "maker save slots missing"
grep -q 'reset theme maker' "$MAIN" || fail20 "maker reset missing"
grep -q 'themesSubTab' "$MAIN" || fail20 "themes sub-tabs missing"
grep -q 'previewKeyboard(col,sub==1' "$MAIN" || fail20 "maker live preview missing"
grep -q 'android.permission.INTERNET' app/src/main/AndroidManifest.xml && fail20 "INTERNET permission appeared"
echo "ok - static audit: v0.20.0 design presets, theme maker, 3d press"
