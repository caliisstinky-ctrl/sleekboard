import com.sleekkeyboard.app.AppearanceTools;
import com.sleekkeyboard.app.MechTools;

/** Off-device tests for the mechanical layer (pure Java). */
public class MechToolsTest {
    static int checks = 0;
    static void ok(boolean c, String n) {
        checks++;
        if (!c) throw new AssertionError("FAIL: " + n);
    }
    public static void main(String[] args) {
        ok(MechTools.PROFILE_NAMES.length == 17, "17 profiles");
        ok(MechTools.PROFILES.length == 17, "17 profile geometries");
        for (float[] p : MechTools.PROFILES) {
            ok(p[0] > 0 && p[0] <= 7, "depth sane");
            ok(p[1] >= 0 && p[1] < .12f, "inset sane");
            ok(p[3] >= 0 && p[3] <= 1, "dish sane");
        }
        ok(MechTools.THEME_NAMES.length == 22, "22 color themes");
        for (int t = 0; t < 22; t++) for (int m = 0; m < 3; m++) {
            int[] pal = MechTools.themePalette(t, m);
            ok(pal.length == 6, "palette 6 colors");
            ok(AppearanceTools.contrast(pal[3], pal[1]) >= 4.5,
                "text readable theme " + t + " mode " + m);
            if (m == 2) ok(pal[0] == 0xFF000000, "amoled true black");
            if (m == 1) ok(AppearanceTools.luminance(pal[0]) > .6,
                "light mode panel light");
        }
        ok(MechTools.SIGNATURE_COUNT >= 50, "50+ signature themes");
        int prev = -1;
        for (int i = 0; i < MechTools.SIGNATURE_COUNT; i++) {
            ok(MechTools.signatureCost(i) > prev, "costs rise");
            prev = MechTools.signatureCost(i);
            ok(MechTools.signatureName(i).length() > 3, "sig named");
            for (int m = 0; m < 3; m++) {
                int[] pal = MechTools.signaturePalette(i, m);
                ok(AppearanceTools.contrast(pal[3], pal[1]) >= 4.5,
                    "sig text readable " + i + "/" + m);
            }
        }
        ok(!MechTools.signatureUnlocked(0, 0), "locked at 0 pts");
        ok(MechTools.signatureUnlocked(0, MechTools.signatureCost(0)),
            "unlocks at cost");
        ok(MechTools.unlockedCount(0) == 0, "none unlocked at 0");
        ok(MechTools.unlockedCount(10_000_000) == MechTools.SIGNATURE_COUNT,
            "all unlock eventually");

        ok(MechTools.PRESET_NAMES.length == 12, "12 presets");
        java.util.HashSet<String> presetNames =
            new java.util.HashSet<>();
        for (int i = 0; i < MechTools.PRESET_NAMES.length; i++) {
            ok(presetNames.add(MechTools.PRESET_NAMES[i]),
                "preset name unique " + i);
            int[] pr = MechTools.preset(i);
            ok(pr.length == 8, "preset fields " + i);
            ok(pr[0] >= 0 && pr[0] < MechTools.THEME_NAMES.length,
                "preset theme base-only " + i);
            ok(pr[1] >= 0 && pr[1] <= 2, "preset mode " + i);
            ok(pr[2] >= 0 && pr[2] < MechTools.PROFILE_NAMES.length,
                "preset profile " + i);
            ok(pr[3] >= 0 && pr[3] < MechTools.RGB_EFFECTS.length,
                "preset rgb effect " + i);
            ok(pr[4] >= 0 && pr[4] < MechTools.RGB_COLORS.length,
                "preset rgb color " + i);
            ok(pr[5] >= 0 && pr[5] < MechTools.SOUND_NAMES.length,
                "preset sound " + i);
            ok(pr[6] >= 0 && pr[6] <= 3, "preset accent " + i);
            ok(pr[7] >= 30 && pr[7] <= 200, "preset depth " + i);
        }
        ok(MechTools.RGB_EFFECTS.length == 12, "12 rgb effects");
        ok(MechTools.RGB_COLORS.length == 24, "24 rgb colors");
        for (int e = 0; e < 12; e++) {
            int c = MechTools.rgbColor(e, 0xFFA86BFF, .5f, .5f,
                123456L, 120, .1f, 80);
            ok(AppearanceTools.alphaOf(c) >= 0, "rgb alpha sane " + e);
            ok(MechTools.rgbColor(e, 0xFFA86BFF, .5f, .5f,
                123456L, 120, .1f, 0) == 0, "rgb intensity 0 = off");
        }
        ok(MechTools.rgbColor(3, 0xFFA86BFF, .5f, .5f, 0, -1, 0, 80) == 0,
            "reactive dark without press");
        ok(AppearanceTools.alphaOf(MechTools.rgbColor(
            3, 0xFFA86BFF, .5f, .5f, 0, 50, 0f, 100)) > 100,
            "reactive lights on press");
        ok(!MechTools.rgbAnimated(3) && !MechTools.rgbAnimated(9),
            "reactive/static need no ticker");
        ok(MechTools.rgbAnimated(0), "wave animated");
        // smooth fade: partial step, no overshoot, settles, hue kept
        int faded = MechTools.smoothRgb(0, 0xFFA86BFF, 33);
        ok(AppearanceTools.alphaOf(faded) > 40
            && AppearanceTools.alphaOf(faded) < 200,
            "smooth fade-in is gradual");
        ok((faded & 0xFFFFFF) == 0xA86BFF,
            "smooth fade-in borrows target hue");
        int out = MechTools.smoothRgb(0xFFA86BFF, 0, 33);
        ok(AppearanceTools.alphaOf(out) > 100
            && AppearanceTools.alphaOf(out) < 255,
            "smooth fade-out is gradual");
        ok((out & 0xFFFFFF) == 0xA86BFF,
            "smooth fade-out keeps hue");
        int cur = 0;
        for (int i = 0; i < 40; i++)
            cur = MechTools.smoothRgb(cur, 0xFF00E5CC, 33);
        ok(cur == 0xFF00E5CC, "smooth fade settles on target");
        cur = 0xFF00E5CC;
        for (int i = 0; i < 40 && cur != 0; i++)
            cur = MechTools.smoothRgb(cur, 0, 33);
        ok(cur == 0, "smooth fade-out reaches off");
        ok(MechTools.smoothRgb(0xFF112233, 0xFF445566, 0)
            == 0xFF112233, "smooth fade dt0 holds");
        ok(MechTools.smoothRgb(0xFF112233, 0xFF445566, 9999)
            == 0xFF445566, "smooth fade long gap snaps");

        ok(MechTools.SOUND_NAMES.length == 14, "14 sounds");
        for (int snd = 0; snd < 14; snd++) for (int kind = 0; kind < 4; kind++) {
            short[] pcm = MechTools.synthSound(snd, kind, 22050);
            ok(pcm.length > 400 && pcm.length < 6000, "pcm length sane");
            int peak = 0;
            for (short v : pcm) peak = Math.max(peak, Math.abs((int) v));
            ok(peak > 4000, "sound audible " + snd + "/" + kind);
            ok(peak <= 32767, "no clipping overflow");
        }
        short[] space = MechTools.synthSound(0, 1, 22050);
        short[] normal = MechTools.synthSound(0, 0, 22050);
        ok(space.length > normal.length, "space thock longer");
        short[] a = MechTools.synthSound(4, 0, 22050);
        short[] b = MechTools.synthSound(4, 0, 22050);
        ok(a[100] == b[100], "synth deterministic");

        ok(MechTools.entranceProgress(1000, 1000, 0, 0) == 0f,
            "entrance starts hidden");
        ok(MechTools.entranceProgress(1000, 3000, 3, 9) == 1f,
            "entrance completes");
        ok(MechTools.entranceProgress(1000, 1200, 0, 0)
            > MechTools.entranceProgress(1000, 1200, 3, 9),
            "entrance staggers");
        ok(MechTools.sinkDp(2, 1f, 1f) > MechTools.sinkDp(12, 1f, 1f),
            "SA sinks deeper than Flat");
        ok(MechTools.sinkDp(0, 0f, 1f) == 0f, "no sink at rest");
        System.out.println("MechToolsTest ok - " + checks + " checks");
    }
}
