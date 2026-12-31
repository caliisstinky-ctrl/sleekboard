package com.sleekkeyboard.app;

/**
 * Mechanical-keyboard layer, original Sleek code.
 * Patterns researched from Brams Keyboard's public listing
 * (3D sinking keycaps, keycap profiles, color themes in
 * light/dark/AMOLED, signature themes unlocked by typing,
 * RGB backlight effects, mechanical sounds with distinct
 * space/enter/delete, caps light, animated entrance).
 * No Brams code, art, sounds or text are used: every palette,
 * profile geometry, effect and synthesized sound here is ours.
 * Pure logic (no Android types) so it unit-tests off-device.
 */
public final class MechTools {
    private MechTools() {}

    // ---- 17 keycap profiles -------------------------------------
    // depthDp: idle extrusion; topInset: fraction of key width the
    // cap top is inset from the base (trapezoid walls); corner:
    // radius multiplier vs the corner slider; dish: 0 flat top,
    // 1 deep sculpted dish shading.
    public static final String[] PROFILE_NAMES = {
        "OEM", "Cherry", "SA", "DSA", "XDA", "KAT", "MT3",
        "ASA", "MDA", "DSS", "Low Profile", "Choc", "Flat",
        "Pill", "Round", "Square", "Sculpted"
    };
    // {depthDp, topInset, cornerMul, dish}
    public static final float[][] PROFILES = {
        {4.5f, .055f, 1.0f, .35f}, // OEM
        {4.0f, .050f, .8f, .45f},  // Cherry
        {6.5f, .085f, 1.5f, .9f},  // SA tall + dished
        {3.5f, .040f, 1.3f, .15f}, // DSA uniform low
        {3.8f, .045f, 1.4f, .25f}, // XDA wide top
        {5.5f, .070f, 1.2f, .7f},  // KAT
        {6.0f, .080f, 1.1f, 1.0f}, // MT3 deep dish
        {5.0f, .065f, 1.6f, .8f},  // ASA rounded SA
        {4.2f, .055f, 1.2f, .5f},  // MDA
        {4.8f, .060f, 1.0f, .65f}, // DSS
        {2.2f, .030f, .9f, .1f},   // Low Profile
        {1.8f, .025f, .8f, .05f},  // Choc
        {1.2f, .010f, .7f, 0f},    // Flat
        {3.2f, .040f, 2.6f, .2f},  // Pill
        {3.6f, .060f, 3.2f, .55f}, // Round
        {4.4f, .045f, .25f, .3f},  // Square
        {5.2f, .075f, 1.0f, .85f}, // Sculpted
    };
    public static int clampProfile(int i) {
        return Math.max(0, Math.min(PROFILE_NAMES.length - 1, i));
    }

    // ---- 22 color themes x light/dark/AMOLED --------------------
    // Each: {accent, specialTint} — bg/key/text derive from mode,
    // so every theme genuinely exists in all three modes.
    public static final String[] THEME_NAMES = {
        "Ember Orange", "Signal Red", "Violet Glass", "Teal Wave",
        "Lime Punch", "Bubblegum", "Cobalt", "Amber Glow",
        "Mint Chip", "Coral Reef", "Ultraviolet", "Skyline",
        "Magenta Pop", "Forest", "Gold Foil", "Ice Blue",
        "Peach Sorbet", "Grape Soda", "Cyan Circuit", "Rosewood",
        "Mono Ink", "Phantom Pink"
    };
    public static final int[][] THEME_SEEDS = {
        {0xFFFF7A18, 0xFF3A2410}, {0xFFE53935, 0xFF3A1414},
        {0xFFA86BFF, 0xFF2A1B4D}, {0xFF00BFA5, 0xFF0E2E2A},
        {0xFF9CCC1C, 0xFF26330E}, {0xFFFF6FB5, 0xFF38182A},
        {0xFF3D6BFF, 0xFF16244A}, {0xFFFFB300, 0xFF382A0E},
        {0xFF2EE6A8, 0xFF10332A}, {0xFFFF6B57, 0xFF3A1E18},
        {0xFF7C4DFF, 0xFF241447}, {0xFF38BDF8, 0xFF12303F},
        {0xFFFF2E9A, 0xFF3A1030}, {0xFF43A047, 0xFF16301C},
        {0xFFDAA521, 0xFF33280E}, {0xFF7FD4FF, 0xFF1A2E3D},
        {0xFFFF9E64, 0xFF3A2517}, {0xFF9D4EDD, 0xFF2B1740},
        {0xFF00D4FF, 0xFF0E2A33}, {0xFFE8A0BF, 0xFF33202A},
        {0xFFEDEDED, 0xFF262626}, {0xFFFF5CA8, 0xFF33122A},
    };
    public static final String[] MODE_NAMES = {"Dark", "Light", "AMOLED"};

    /** 6-color palette {bg,key,special,text,muted,accent}. */
    public static int[] themePalette(int theme, int mode) {
        int t = Math.max(0, Math.min(THEME_NAMES.length - 1, theme));
        int accent = THEME_SEEDS[t][0], tint = THEME_SEEDS[t][1];
        if (mode == 1) { // light: paper panel, white caps
            int key = 0xFFFFFFFF;
            int special = AppearanceTools.blendOver(accent, 0xFFFFFFFF, 46);
            int text = 0xFF1C1A24;
            int muted = 0xFF6B6779;
            int acc = AppearanceTools.contrast(accent, key) >= 2.6
                ? accent : AppearanceTools.shade(accent, -0.3f);
            return new int[]{0xFFE9E7EF, key, special, text, muted, acc};
        }
        if (mode == 2) { // AMOLED: true black, tinted caps
            int key = AppearanceTools.blendOver(tint, 0xFF000000, 200);
            int special = AppearanceTools.blendOver(accent, 0xFF000000, 84);
            return new int[]{0xFF000000, key, special, 0xFFF5F0FF,
                0xFF9D92B8, accent};
        }
        // dark: deep tinted panel, lifted caps
        int bg = AppearanceTools.blendOver(tint, 0xFF000000, 150);
        int key = AppearanceTools.blendOver(tint, 0xFF000000, 235);
        key = AppearanceTools.blendOver(0xFFFFFFFF, key, 14);
        int special = AppearanceTools.blendOver(accent, bg, 72);
        return new int[]{bg, key, special, 0xFFF5F0FF, 0xFFB0A6C9, accent};
    }

    // ---- 54 signature themes, unlocked by typing ----------------
    private static final String[] SIG_A = {
        "Velvet", "Neon", "Solar", "Lunar", "Candy", "Static",
        "Velour", "Chrome", "Sakura", "Midnight", "Ember", "Glacier"
    };
    private static final String[] SIG_B = {
        "Foxfire", "Drift", "Bloom", "Circuit", "Mirage", "Summit"
    };
    public static final int SIGNATURE_COUNT = 54;
    public static String signatureName(int i) {
        int n = Math.max(0, Math.min(SIGNATURE_COUNT - 1, i));
        return SIG_A[n % SIG_A.length] + " " + SIG_B[(n / SIG_A.length) % SIG_B.length]
            + (n >= SIG_A.length * SIG_B.length ? " II" : "");
    }
    /** Sleek Points needed. Early ones land fast, later ones grind. */
    public static int signatureCost(int i) {
        int n = Math.max(0, Math.min(SIGNATURE_COUNT - 1, i));
        return 150 + n * 220 + n * n * 14;
    }
    public static boolean signatureUnlocked(int i, long points) {
        return points >= signatureCost(i);
    }
    public static int unlockedCount(long points) {
        int c = 0;
        for (int i = 0; i < SIGNATURE_COUNT; i++)
            if (signatureUnlocked(i, points)) c++;
        return c;
    }
    /** Deterministic original palette per signature theme. */
    public static int[] signaturePalette(int i, int mode) {
        int n = Math.max(0, Math.min(SIGNATURE_COUNT - 1, i));
        float hue = (n * 47f + 265f) % 360f;
        int accent = AppearanceTools.hsv(hue, .78f, 1f);
        int tint = AppearanceTools.hsv((hue + 24f) % 360f, .62f, .30f);
        int saveA = THEME_SEEDS[0][0];
        // reuse mode derivation with a temp seed via direct build
        if (mode == 1) {
            int special = AppearanceTools.blendOver(accent, 0xFFFFFFFF, 52);
            int acc = AppearanceTools.contrast(accent, 0xFFFFFFFF) >= 2.6
                ? accent : AppearanceTools.shade(accent, -0.3f);
            return new int[]{0xFFE9E7EF, 0xFFFFFFFF, special,
                0xFF1C1A24, 0xFF6B6779, acc};
        }
        if (mode == 2) {
            int key = AppearanceTools.blendOver(tint, 0xFF000000, 205);
            int special = AppearanceTools.blendOver(accent, 0xFF000000, 88);
            return new int[]{0xFF000000, key, special, 0xFFF5F0FF,
                0xFF9D92B8, accent};
        }
        int bg = AppearanceTools.blendOver(tint, 0xFF000000, 155);
        int key = AppearanceTools.blendOver(0xFFFFFFFF,
            AppearanceTools.blendOver(tint, 0xFF000000, 238), 14);
        int special = AppearanceTools.blendOver(accent, bg, 76);
        if (saveA == 0) return null; // unreachable, keeps seeds honest
        return new int[]{bg, key, special, 0xFFF5F0FF, 0xFFB0A6C9, accent};
    }

    // ---- 12 one-tap presets (original Sleek bundles) ------------
    // Each bundles a whole look: {theme, mode, profile, rgbEffect,
    // rgbColorIdx, sound, accentKeys, depthPct}. Base themes only,
    // so presets never bypass signature unlocks.
    public static final String[] PRESET_NAMES = {
        "Foxfire Shrine", "Phantom Violet", "Sakura Milk",
        "Retro Terminal", "Cyber Circuit", "Sunset Drift",
        "Glacier Caps", "Ember Forge", "Bubblegum Pop",
        "Mono Office", "Aurora Night", "Candy Circuit"
    };
    public static final int[][] PRESETS = {
        // theme,mode,profile,rgbFx,rgbColor,sound,accent,depth
        {21,2,16,11,0,8,1,115},   // Foxfire Shrine: phantom pink amoled sculpted aurora thock
        {2,2,0,0,1,0,1,100},     // Phantom Violet: violet amoled OEM wave
        {17,1,7,2,0,5,2,90},     // Sakura Milk: peach light ASA breathing creamy
        {13,0,11,9,5,13,0,70},   // Retro Terminal: forest choc static retro beep
        {18,2,15,8,4,7,3,110},   // Cyber Circuit: cyan amoled square rainbow clicky
        {9,0,6,0,9,4,2,120},     // Sunset Drift: coral MT3 wave springy
        {15,1,3,1,3,1,1,85},     // Glacier Caps: ice light DSA waterfall magnetic
        {0,0,2,7,10,6,3,130},    // Ember Forge: ember SA fire tactile
        {5,1,13,5,12,3,2,95},    // Bubblegum Pop: pink light pill starlight cushioned
        {20,1,12,9,22,11,0,60},  // Mono Office: mono light flat static silent
        {3,2,14,11,4,9,1,105},   // Aurora Night: teal amoled round aurora membrane
        {12,0,8,6,13,2,3,100},   // Candy Circuit: magenta MDA rain aluminum
    };
    public static int[] preset(int i) {
        int n = Math.max(0, Math.min(PRESET_NAMES.length - 1, i));
        return PRESETS[n].clone();
    }

    // ---- RGB backlight: 12 effects, 24 colors -------------------
    public static final String[] RGB_EFFECTS = {
        "Wave", "Waterfall", "Breathing", "Reactive", "Ripple",
        "Starlight", "Rain", "Fire", "Rainbow Roll", "Static",
        "Pulse Rows", "Aurora"
    };
    public static final int[] RGB_COLORS = {
        0xFFFF5CA8, 0xFFA86BFF, 0xFF7C4DFF, 0xFF38BDF8, 0xFF00E5CC,
        0xFF2EE6A8, 0xFF9CCC1C, 0xFFFFD60A, 0xFFFFB300, 0xFFFF7A18,
        0xFFFF5722, 0xFFE53935, 0xFFFF2E9A, 0xFFD500F9, 0xFF651FFF,
        0xFF3D6BFF, 0xFF00B0FF, 0xFF1DE9B6, 0xFF76FF03, 0xFFFFEA00,
        0xFFFF9100, 0xFFFF3D00, 0xFFFFFFFF, 0xFFB388FF
    };
    /**
     * One temporal smooth-fade step for RGB: exponential approach
     * toward target (tau ~90ms), so hard effect thresholds
     * (starlight/rain/reactive cutoffs) melt instead of popping.
     * dt<=0 holds, long gaps snap. Fading in from transparent
     * borrows the target hue (no dark dip); fading out keeps the
     * old hue while alpha falls.
     */
    public static int smoothRgb(int prev, int target, long dtMs) {
        if (prev == target || dtMs > 400) return target;
        if (dtMs <= 0) return prev;
        float f = 1f - (float) Math.exp(-dtMs / 90f);
        int pa = AppearanceTools.alphaOf(prev);
        int ta = AppearanceTools.alphaOf(target);
        int from = pa == 0 ? target : prev;
        int to = ta == 0 ? prev : target;
        int a = Math.round(pa + (ta - pa) * f);
        if (a <= 2 && ta == 0) return 0;
        int r = Math.round(((from >> 16) & 0xFF)
            + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * f);
        int g = Math.round(((from >> 8) & 0xFF)
            + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * f);
        int b = Math.round((from & 0xFF)
            + ((to & 0xFF) - (from & 0xFF)) * f);
        int out = (a << 24) | (r << 16) | (g << 8) | b;
        // snap the last invisible step so tickers can stop
        return Math.abs(a - ta) <= 2 && ta > 0 ? target : out;
    }
    public static boolean rgbAnimated(int effect) {
        return effect != 3 && effect != 9; // reactive/static need no ticker
    }
    /**
     * Backlight color+alpha for a key at normalized (x,y).
     * pressAgeMs/pressDist feed Reactive/Ripple (-1 = no press).
     * Returns ARGB; alpha already scaled by intensity 0..100.
     */
    public static int rgbColor(int effect, int base, float x, float y,
                               long nowMs, long pressAgeMs,
                               float pressDist, int intensity) {
        int inten = Math.max(0, Math.min(100, intensity));
        if (inten == 0) return 0;
        float t = nowMs / 1000f;
        float level;
        int color = base;
        switch (Math.max(0, Math.min(RGB_EFFECTS.length - 1, effect))) {
            case 0: { // wave: hue + brightness roll left->right
                float ph = x * 2.2f - t * .55f;
                level = .45f + .55f * (0.5f + 0.5f * (float) Math.sin(ph * 6.283f));
                color = AppearanceTools.hsv(ph * 160f, .8f, 1f);
                break; }
            case 1: { // waterfall: columns fall
                float ph = y * 1.6f + x * .35f - t * .9f;
                level = .35f + .65f * (0.5f + 0.5f * (float) Math.sin(ph * 6.283f));
                color = AppearanceTools.hsv(200f + x * 120f, .8f, 1f);
                break; }
            case 2: // breathing
                level = .25f + .75f * (0.5f + 0.5f * (float) Math.sin(t * 2.4f));
                break;
            case 3: // reactive: only near a fresh press
                if (pressAgeMs < 0 || pressAgeMs > 650) return 0;
                level = (1f - pressAgeMs / 650f)
                    * Math.max(0f, 1f - pressDist * 2.6f);
                break;
            case 4: { // ripple ring from last press
                if (pressAgeMs < 0 || pressAgeMs > 1100) return 0;
                float ring = pressAgeMs / 1100f * 1.15f;
                level = Math.max(0f, 1f - Math.abs(pressDist - ring) * 5f)
                    * (1f - pressAgeMs / 1100f);
                break; }
            case 5: { // starlight: deterministic twinkle per key
                int seed = (int) (x * 977 + y * 613);
                float tw = (float) Math.sin(t * (1.6f + (seed % 7) * .37f)
                    + seed * 1.7f);
                level = tw > .55f ? (tw - .55f) / .45f : .06f;
                color = 0xFFFFFFFF;
                break; }
            case 6: { // rain: fast falling streaks
                float ph = y * 2.4f - t * 2.6f + (x * 13f % 1f);
                float frac = ph - (float) Math.floor(ph);
                level = frac < .22f ? 1f - frac / .22f : .05f;
                color = AppearanceTools.hsv(205f, .75f, 1f);
                break; }
            case 7: { // fire: bottom hot, flicker
                int seed = (int) (x * 733 + y * 389);
                float fl = .55f + .45f * (float) Math.sin(
                    t * 11f + seed * 2.3f) * (float) Math.sin(t * 5.7f + seed);
                level = Math.max(.08f, y * y * fl);
                color = AppearanceTools.hsv(8f + y * 38f, .92f, 1f);
                break; }
            case 8: // rainbow roll
                level = .85f;
                color = AppearanceTools.hsv(x * 300f + t * 90f, .82f, 1f);
                break;
            case 9: level = .8f; break; // static
            case 10: { // pulse rows
                float ph = y * 3f - t * 1.4f;
                level = .3f + .7f * (0.5f + 0.5f * (float) Math.sin(ph * 6.283f));
                break; }
            default: { // aurora: slow green-violet curtains
                float ph = x * 1.4f + (float) Math.sin(t * .35f + y * 2f);
                level = .35f + .6f * (0.5f + 0.5f * (float) Math.sin(ph * 6.283f));
                color = AppearanceTools.hsv(130f + x * 150f
                    + 40f * (float) Math.sin(t * .5f), .8f, 1f);
                break; }
        }
        int alpha = Math.round(255f * Math.max(0f, Math.min(1f, level))
            * inten / 100f);
        return AppearanceTools.withAlpha(color, alpha);
    }

    // ---- 14 mechanical sounds, synthesized ----------------------
    // Original PCM synthesis (no recordings): a short pitched
    // thock + filtered noise click, parameters per switch feel.
    public static final String[] SOUND_NAMES = {
        "Mechanical", "Magnetic", "Aluminum", "Cushioned", "Springy",
        "Creamy Linear", "Tactile Bump", "Clicky Blue", "Thock",
        "Typewriter", "Membrane", "Silent Red", "PBT Clack",
        "Retro Beep"
    };
    // {baseHz, decayMs, noiseMix, pitchDrop}
    static final float[][] SOUND_PARAMS = {
        {185, 65, .55f, .55f}, {240, 45, .35f, .7f}, {320, 80, .5f, .8f},
        {140, 90, .25f, .5f}, {210, 110, .4f, .45f}, {165, 75, .3f, .6f},
        {195, 55, .65f, .6f}, {420, 40, .85f, .85f}, {120, 95, .35f, .5f},
        {380, 60, .9f, .75f}, {150, 70, .2f, .55f}, {175, 50, .12f, .65f},
        {265, 58, .6f, .7f}, {880, 45, .05f, 1f},
    };
    public static int clampSound(int i) {
        return Math.max(0, Math.min(SOUND_NAMES.length - 1, i));
    }
    /**
     * Mono 16-bit PCM at sampleRate. keyKind: 0 normal, 1 space
     * (lower+longer), 2 enter (brighter), 3 delete (duller).
     * Deterministic noise (seeded) so tests are stable.
     */
    public static short[] synthSound(int sound, int keyKind, int sampleRate) {
        float[] prm = SOUND_PARAMS[clampSound(sound)];
        float hz = prm[0], decayMs = prm[1], noise = prm[2], drop = prm[3];
        if (keyKind == 1) { hz *= .62f; decayMs *= 1.5f; }
        else if (keyKind == 2) { hz *= 1.28f; decayMs *= 1.15f; }
        else if (keyKind == 3) { hz *= .82f; noise *= .7f; }
        int n = Math.max(64, (int) (sampleRate * decayMs / 1000f));
        short[] out = new short[n];
        long seed = 0x5EEDL + clampSound(sound) * 131L + keyKind * 17L;
        float lp = 0f;
        for (int i = 0; i < n; i++) {
            float tt = i / (float) sampleRate;
            float env = (float) Math.exp(-3.2f * i / n);
            float f = hz * (drop + (1f - drop) * (float) Math.exp(-tt * 90f));
            double ph = 2 * Math.PI * f * tt;
            float tone = (float) (Math.sin(ph) + .35f * Math.sin(ph * 2.7f));
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float white = ((seed >>> 40) & 0xFFFF) / 32768f - 1f;
            lp += .32f * (white - lp); // one-pole lowpass = matte click
            float clickEnv = (float) Math.exp(-14f * i / n);
            float v = env * tone * (1f - noise) + clickEnv * lp * noise * 1.6f;
            v = Math.max(-1f, Math.min(1f, v * .8f));
            out[i] = (short) (v * 32767f);
        }
        return out;
    }

    // ---- entrance + sink math -----------------------------------
    /** Staggered key entrance: 0..1 progress for a key. */
    public static float entranceProgress(long shownAtMs, long nowMs,
                                         int row, int col) {
        if (shownAtMs <= 0) return 1f;
        long delay = row * 36L + col * 14L;
        float t = (nowMs - shownAtMs - delay) / 190f;
        return Math.max(0f, Math.min(1f, t));
    }
    /** Cap sink in dp for a press progress 0..1. */
    public static float sinkDp(int profile, float prog, float depthScale) {
        float depth = PROFILES[clampProfile(profile)][0]
            * Math.max(.3f, Math.min(2f, depthScale));
        return depth * .82f * AppearanceTools.easeOut(prog);
    }
}
