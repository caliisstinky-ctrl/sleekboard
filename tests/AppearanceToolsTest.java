import com.sleekkeyboard.app.AppearanceTools;
import java.util.HashMap;
import java.util.Map;

/** Off-device tests for theme/animation/position rules (pure Java). */
public class AppearanceToolsTest {
    static int checks = 0;
    static void ok(boolean cond, String name) {
        checks++;
        if (!cond) throw new AssertionError("FAIL: " + name);
    }
    static void close(double a, double b, double eps, String name) {
        ok(Math.abs(a - b) <= eps, name + " (" + a + " vs " + b + ")");
    }
    public static void main(String[] args) {
        // --- contrast / readable labels ---
        close(AppearanceTools.contrast(0xFF000000, 0xFFFFFFFF), 21.0, 0.1,
                "black/white contrast is 21");
        // High Contrast pressed key: white text on yellow must flip dark.
        int label = AppearanceTools.readableLabel(0xFFFFFF00, 0xFFFFFFFF);
        ok(AppearanceTools.contrast(label, 0xFFFFFF00) >= 3.0,
                "white-on-yellow label flips readable");
        // Good theme text stays untouched.
        ok(AppearanceTools.readableLabel(0xFF171221, 0xFFF5F0FF) == 0xFFF5F0FF,
                "readable preferred label kept");
        // Bright pastel flood gets a dark letter, dark flood keeps light.
        ok(AppearanceTools.contrast(
                AppearanceTools.readableLabel(0xFFFFB7D5, 0xFFF5F0FF),
                0xFFFFB7D5) >= 3.0, "pastel flood label readable");
        ok(AppearanceTools.readableLabel(0xFF2A1B45, 0xFFF5F0FF) == 0xFFF5F0FF,
                "dark flood label kept");

        // --- blend / alpha ---
        ok(AppearanceTools.blendOver(0xFFFFFFFF, 0xFF000000, 255) == 0xFFFFFFFF,
                "blend full alpha");
        ok(AppearanceTools.blendOver(0xFFFFFFFF, 0xFF000000, 0) == 0xFF000000,
                "blend zero alpha");
        ok(AppearanceTools.alphaOf(AppearanceTools.withAlpha(0xFFA78BFA, 90)) == 90,
                "withAlpha round-trip");

        // --- hsv (no-alloc replacement) ---
        ok(AppearanceTools.hsv(0, 1, 1) == 0xFFFF0000, "hsv red");
        ok(AppearanceTools.hsv(120, 1, 1) == 0xFF00FF00, "hsv green");
        ok(AppearanceTools.hsv(240, 1, 1) == 0xFF0000FF, "hsv blue");
        ok(AppearanceTools.hsv(360, 1, 1) == AppearanceTools.hsv(0, 1, 1),
                "hsv wraps");
        ok(AppearanceTools.hsv(-120, 1, 1) == AppearanceTools.hsv(240, 1, 1),
                "hsv negative wraps");

        // --- modifier precedence ---
        int[] base = {0xFF101018, 0xFF1E1E26, 0xFF343442,
                      0xFFF2F2F7, 0xFF9A9AA8, 0xFF8AB4FF};
        int[] out = AppearanceTools.applyModifiers(base, 0xFF00FF00,
                false, 0, false, false, 70);
        ok(out[5] == 0xFF00FF00, "monet accent applies");
        out = AppearanceTools.applyModifiers(base, 0xFF00FF00,
                true, 0xFFFF5CA8, false, false, 70);
        ok(out[5] == 0xFFFF5CA8, "custom accent beats monet");
        out = AppearanceTools.applyModifiers(base, null,
                false, 0, true, true, 70);
        ok(out[0] == 0xFF000000, "amoled bg is opaque true black over frosted");
        ok(AppearanceTools.alphaOf(out[1]) < 255, "frosted keys stay see-through");
        out = AppearanceTools.applyModifiers(base, null,
                false, 0, false, true, 70);
        ok(AppearanceTools.alphaOf(out[0]) == Math.round(255 * 0.70f),
                "frosted bg alpha from slider");
        ok(base[0] == 0xFF101018 && base[5] == 0xFF8AB4FF,
                "applyModifiers never mutates the base theme");
        out = AppearanceTools.applyModifiers(null, null, false, 0, false, false, 70);
        ok(out.length == 6, "null base still yields 6 colors");

        // --- animation timing ---
        ok(AppearanceTools.animDurationMs(100) == 220, "100% speed = 220ms");
        ok(AppearanceTools.animDurationMs(300) == 73, "300% speed faster");
        ok(AppearanceTools.animDurationMs(25) == 880, "25% speed slower");
        ok(AppearanceTools.animDurationMs(9999) == AppearanceTools.animDurationMs(300),
                "speed clamped high");
        close(AppearanceTools.animProgress(1000, 0, 1000, 220, true), 0, 0.001,
                "progress starts at 0");
        close(AppearanceTools.animProgress(1000, 0, 1110, 220, true), 0.5, 0.01,
                "progress halfway");
        close(AppearanceTools.animProgress(1000, 0, 9999, 220, true), 1, 0.001,
                "held press stays at 1");
        close(AppearanceTools.animProgress(1000, 2000, 2110, 220, true), 0.5, 0.01,
                "release settles back");
        close(AppearanceTools.animProgress(1000, 2000, 9999, 220, true), 0, 0.001,
                "release finishes at 0");
        close(AppearanceTools.animProgress(1000, 2000, 2010, 220, false), 0, 0.001,
                "release-settle off snaps to 0");
        ok(AppearanceTools.animAlive(1000, 0, 3000, 220, true, true),
                "held animation stays alive");
        ok(!AppearanceTools.animAlive(1000, 0, 9999, 220, true, true),
                "leaked held flag cannot keep animation alive past 5s cap");
        ok(!AppearanceTools.animAlive(1000, 2000, 9999, 220, true, false),
                "settled animation dies");
        ok(!AppearanceTools.animAlive(1000, 2000, 2010, 220, false, false),
                "no-settle animation dies on release");
        close(AppearanceTools.easeOut(0), 0, 0.001, "easeOut 0");
        close(AppearanceTools.easeOut(1), 1, 0.001, "easeOut 1");
        ok(AppearanceTools.easeOut(0.5f) > 0.5f, "easeOut front-loaded");

        // --- palette cycling bounds ---
        int[] pal = {1, 2, 3, 4};
        ok(AppearanceTools.paletteStepColor(pal, 0) == 1, "palette step 0");
        ok(AppearanceTools.paletteStepColor(pal, 5) == 2, "palette wraps");
        ok(AppearanceTools.paletteStepColor(pal, -1) == 4, "palette negative wraps");
        ok(AppearanceTools.paletteStepColor(null, 3) == 0xFFA78BFA,
                "palette null fallback");
        ok(AppearanceTools.paletteStepColor(new int[0], 3) == 0xFFA78BFA,
                "palette empty fallback");

        // --- position preservation contract ---
        // Simulate a prefs map, apply every appearance edit, and prove
        // every position value is byte-for-byte unchanged.
        Map<String, Object> prefs = new HashMap<>();
        for (String k : AppearanceTools.POSITION_KEYS) prefs.put(k, "pos-" + k);
        Map<String, Object> before = new HashMap<>(prefs);
        for (String k : AppearanceTools.APPEARANCE_KEYS) {
            ok(!AppearanceTools.isPositionKey(k),
                    "appearance key is not a position key: " + k);
            prefs.put(k, "new-appearance-value");
        }
        for (String k : AppearanceTools.POSITION_KEYS) {
            ok(!AppearanceTools.isAppearanceKey(k),
                    "position key is not an appearance key: " + k);
            ok(before.get(k).equals(prefs.get(k)),
                    "position preserved through appearance edits: " + k);
        }
        // Appearance-only reset removes only appearance keys.
        for (String k : AppearanceTools.APPEARANCE_KEYS) prefs.remove(k);
        for (String k : AppearanceTools.POSITION_KEYS)
            ok(prefs.containsKey(k), "appearance reset keeps position: " + k);
        // Position-only reset removes only position keys.
        prefs.put("theme", 3);
        for (String k : AppearanceTools.POSITION_KEYS) prefs.remove(k);
        ok(Integer.valueOf(3).equals(prefs.get("theme")),
                "position reset keeps theme");


        // --- Monet palette derivation ---
        int[] mp = AppearanceTools.monetPalette(0xFFB388FF, 0xFFCE93D8,
                0xFFFF8FBF, 0xFF2A2438, 0xFF8A8296);
        ok(mp.length == 6, "monet palette has 6 colors");
        ok(AppearanceTools.luminance(mp[0]) < 0.05, "monet bg is dark glass");
        ok(AppearanceTools.contrast(mp[3], mp[1]) >= 4.5, "monet text readable on keys");
        ok(AppearanceTools.contrast(mp[5], mp[1]) >= 2.0, "monet accent visible on keys");
        int[] mp0 = AppearanceTools.monetPalette(0, 0, 0, 0, 0);
        ok(mp0[5] != 0 && AppearanceTools.contrast(mp0[3], mp0[1]) >= 4.5,
                "monet partial palette falls back readable");
        int[] mpBlue = AppearanceTools.monetPalette(0xFF448AFF, 0, 0, 0, 0);
        ok(mpBlue[5] != mp[5], "monet accent follows wallpaper hue");
        ok(AppearanceTools.fade3(0xFF000000, 0xFFFF0000, 0xFFFFFFFF, 0f) == 0xFF000000,
                "fade3 start");
        ok(AppearanceTools.fade3(0xFF000000, 0xFFFF0000, 0xFFFFFFFF, 1f) == 0xFFFFFFFF,
                "fade3 end");

        // --- freeform drag resize ---
        int[] rTop = AppearanceTools.dragResize(0, 86, 100, 94, 0, -100, 1000, 500);
        ok(rTop[0] > 86 && rTop[1] == 100 && rTop[2] == 94, "top drag = height only");
        int[] rSide = AppearanceTools.dragResize(1, 86, 80, 94, 100, 0, 1000, 500);
        ok(rSide[1] == 90 && rSide[0] == 86, "side drag = width only");
        int[] rCorner = AppearanceTools.dragResize(2, 86, 80, 94, 100, -50, 1000, 500);
        ok(rCorner[0] > 86 && rCorner[1] > 80 && rCorner[2] > 94,
                "corner drag scales height+width+text together");
        int[] rClamp = AppearanceTools.dragResize(2, 130, 100, 130, 9999, -9999, 1000, 500);
        ok(rClamp[0] == 135 && rClamp[1] == 100 && rClamp[2] == 135,
                "corner drag clamps to max");
        int[] rMin = AppearanceTools.dragResize(0, 70, 60, 80, 0, 9999, 1000, 500);
        ok(rMin[0] == 62, "height drag clamps to min");

        // --- spacebar presets: exactly 15, animated, static off ---
        ok(AppearanceTools.SPACE_PRESET_NAMES.length == 15, "15 space presets");
        ok(AppearanceTools.SPACE_PRESET_FRAMES.length == 15, "15 preset frame sets");
        for (int i = 0; i < 15; i++) {
            ok(AppearanceTools.SPACE_PRESET_FRAMES[i].length >= 3,
                    "preset frames " + AppearanceTools.SPACE_PRESET_NAMES[i]);
            ok(AppearanceTools.spacePresetFrame(i, 0, false)
                    .equals(AppearanceTools.SPACE_PRESET_FRAMES[i][0]),
                    "preset static first frame " + i);
            ok(AppearanceTools.spacePresetIntervalMs(i) >= 300,
                    "preset interval subtle " + i);
        }
        ok(!AppearanceTools.spacePresetFrame(7, 520, true)
                .equals(AppearanceTools.spacePresetFrame(7, 0, true)),
                "preset animates");
        ok(AppearanceTools.clampSpacePreset(99) == 14, "preset clamp high");
        ok(AppearanceTools.clampSpacePreset(-2) == 0, "preset clamp low");
        ok(AppearanceTools.spacePresetFrame(0, 0, false).equals("SleekBoard"),
                "preset 0 clean default");
        // snappy default: 150% = 146ms (was 100% = 220ms default)
        ok(AppearanceTools.animDurationMs(150) == 146, "snappy default duration");

        System.out.println("AppearanceToolsTest: " + checks + "/" + checks + " checks passed");
    }
}
