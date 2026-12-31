#!/usr/bin/env bash
# Off-device logic tests for the Root tab helpers (pure Java, no Android).
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}"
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
  tests/RootToolsTest.java \
  tests/AppearanceToolsTest.java \
  tests/NavToolsTest.java \
  tests/HubToolsTest.java \
  tests/TypingToolsTest.java \
  tests/SettingsCatalogTest.java
java -cp "$OUT" RootToolsTest
java -cp "$OUT" AppearanceToolsTest
java -cp "$OUT" NavToolsTest
java -cp "$OUT" HubToolsTest
java -cp "$OUT" TypingToolsTest
java -cp "$OUT" SettingsCatalogTest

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
grep -q 'padTop = (int) dp(66)' "$IME" || fail7 "dirty rect does not cover preview popup"
grep -q 'previewNear' "$IME" || fail7 "slide-off preview gating missing"
# final ACTION_UP and glide returns must clear extra-pointer highlight state
[ "$(grep -c 'extraPointers.clear()' "$IME")" -ge 6 ] || fail7 "extraPointers not cleared on all gesture ends"
grep -q '"Sleek ★"' app/src/main/java/com/sleekkeyboard/app/Prefs.java || fail7 "Sleek default theme missing"
grep -rqi 'kitsune' app/src/main/java/ && fail7 "old theme wording in user-facing source"
echo "ok - static audit: stuck preview lifecycle, Sleek default"
