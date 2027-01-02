package com.sleekkeyboard.app;

/**
 * Full design presets (v0.20.0, Cali's Jan 2 2027 pick).
 *
 * Type Lab is the fresh-install default, exactly as picked:
 * editorial flat borderless keys, coral single accent, mono
 * micro-labels, animated marquee light strip, calm space.
 * Crystal Caps and Arcade Deck are the other two concepts as
 * full dev-made presets (key shape + layout + toolbar +
 * background all change, not a recolor). Classic is the
 * pre-v0.20 keyboard untouched: every simple theme, mechanical
 * profile, RGB effect and toolbar style the user already set
 * lives there and comes back exactly as left.
 *
 * Pure Java (no Android imports) so the preset math is unit
 * tested off-device. Animation here is banner/strip/background
 * only: the IME partial-invalidates the strip + footer, never
 * the key rows, so typing never competes with decoration.
 */
public final class DesignTools {
    private DesignTools() {}

    public static final int TYPE_LAB = 0;
    public static final int CRYSTAL_CAPS = 1;
    public static final int ARCADE_DECK = 2;
    public static final int CLASSIC = 3;
    public static final int SLEEK_GLASS = 4;
    public static final int NEON_OUTLINE = 5;
    public static final int MONO_MINIMAL = 6;
    public static final int STUDIO = 7;
    public static final int CLEAN = 8;
    public static final int NEON_KEYS = 9;
    public static final int CUSTOM = 10;
    public static final int COUNT = 11;
    /** Display order in the Themes tab: Cali's pick first. */
    public static final int[] ORDER = {
        TYPE_LAB, CRYSTAL_CAPS, ARCADE_DECK, SLEEK_GLASS,
        NEON_OUTLINE, MONO_MINIMAL, STUDIO, CLEAN, NEON_KEYS,
        CUSTOM, CLASSIC
    };

    public static final String[] NAMES = {
        "Type Lab", "Crystal Caps", "Arcade Deck", "Classic",
        "Sleek Glass", "Neon Outline", "Mono Minimal", "Studio",
        "Clean", "Neon Keys", "My Theme"
    };
    public static final String[] SUBS = {
        "flat, borderless keys • coral accent • suggestions, "
            + "clipboard + settings up top",
        "transparent caps, visible switches • rgb wave glow • "
            + "frosted suggestion bar, white spacebar",
        "chunky sculpted caps • neon outline per row • number "
            + "row + side toolbar, animated grid",
        "your setup exactly as you left it • simple themes, "
            + "mechanical caps + rgb live here",
        "translucent violet glass keys • suggestion pills + icon "
            + "row • gradient spacebar + enter",
        "dark keys, neon outline glow • clipboard + themes chips "
            + "• number row, cyan enter",
        "flat + borderless, maximum calm • lime accent • "
            + "clipboard, emoji, mic + settings row",
        "violet gradient glass keys • gradient toolbar pill over "
            + "aurora • white pill spacebar",
        "flat navy keys, cyan icon chips • recent emoji + "
            + "clipboard row • cyan enter",
        "mechanical neon-outline keys over animated grid • "
            + "number row • icon circles + suggestions",
        "your theme-maker build • shape, colors, background, "
            + "font, spacing + glow, all yours"
    };
    // Mono micro-labels, text adapted to what the keys actually do.
    public static final String TYPE_LAB_FOOTER =
        "TYPE LAB — 01 / FLAT / NO BORDERS";
    public static final String TYPE_LAB_STRIP_LEFT = "SUGGESTION";
    public static final String TYPE_LAB_STRIP_RIGHT = "• TYPE LAB";

    public static int clamp(int preset) {
        return preset < 0 || preset >= COUNT ? TYPE_LAB : preset;
    }

    /**
     * Fresh install (no saved settings at all) starts on Type Lab.
     * An upgrade with anything already saved keeps Classic, so an
     * update never re-skins a keyboard somebody already set up.
     */
    public static int defaultPreset(boolean hasSavedSettings) {
        return hasSavedSettings ? CLASSIC : TYPE_LAB;
    }

    public static boolean isFullPreset(int preset) {
        return clamp(preset) != CLASSIC;
    }

    /**
     * Palette slots match Prefs: bg, key, pressed, text, muted,
     * accent. Classic returns null: its colors come from the
     * user's simple theme / mechanical palette as before.
     */
    public static int[] palette(int preset) {
        switch (clamp(preset)) {
            case TYPE_LAB:
                return new int[]{0xFF0A0A0B, 0xFF0A0A0B, 0xFF211C1C,
                    0xFFF2EDE6, 0xFF8E8A84, 0xFFFF4B3E};
            case CRYSTAL_CAPS:
                return new int[]{0xFF0B1030, 0xFF1B2150, 0xFF3D2A7A,
                    0xFFFFFFFF, 0xFFB9BEE8, 0xFFB45CFF};
            case ARCADE_DECK:
                return new int[]{0xFF070812, 0xFF14142B, 0xFF2A1B4D,
                    0xFFFFFFFF, 0xFF9AA3C7, 0xFFFF3EA5};
            case SLEEK_GLASS:
                return new int[]{0xFF12102E, 0xFF2E2766, 0xFF453A8A,
                    0xFFF5F0FF, 0xFFB8ADD1, 0xFFA86BFF};
            case NEON_OUTLINE:
                return new int[]{0xFF0D1226, 0xFF141A36, 0xFF1E2A52,
                    0xFFF2F7FF, 0xFF9AA8C7, 0xFF22D3EE};
            case MONO_MINIMAL:
                return new int[]{0xFF0A0A0A, 0xFF0A0A0A, 0xFF1E1E1A,
                    0xFFF2F2EC, 0xFF8E8E84, 0xFFA3E635};
            case STUDIO:
                return new int[]{0xFF171038, 0xFF4B2E9E, 0xFF6440C4,
                    0xFFFFFFFF, 0xFFC4B5F0, 0xFFFF5CA8};
            case CLEAN:
                return new int[]{0xFF0E2233, 0xFF1B3448, 0xFF274A63,
                    0xFFF2F7FA, 0xFF9AB4C4, 0xFF38BDF8};
            case NEON_KEYS:
                return new int[]{0xFF0A1024, 0xFF141C3A, 0xFF22305E,
                    0xFFFFFFFF, 0xFF9AA8C7, 0xFFFF7A45};
            default:
                return null; // Classic + My Theme (maker palette)
        }
    }

    /** Suggestion-strip height: Type Lab carries its micro-label
     *  row above the suggestions, exactly like the concept. */
    public static int toolbarDp(int preset) {
        int total = 0;
        for (int h : toolbarRowsDp(preset)) total += h;
        return total;
    }

    /**
     * Suggestion-strip rows top to bottom, as each concept draws
     * them: pills + icon row (Sleek Glass), suggestions + chips
     * (Neon Outline), suggestions + icons + micro-label (Mono),
     * gradient pill + suggestions (Studio), icon chips + recent
     * + suggestions (Clean), icon circles + suggestions
     * (Neon Keys). Type Lab's 62dp row carries its micro-label
     * strip above the suggestions inside the same row.
     */
    public static int[] toolbarRowsDp(int preset) {
        switch (clamp(preset)) {
            case TYPE_LAB: return new int[]{62};
            case CRYSTAL_CAPS:
            case ARCADE_DECK:
            case CUSTOM: return new int[]{52};
            case SLEEK_GLASS: return new int[]{42, 44};
            case NEON_OUTLINE: return new int[]{40, 46};
            case MONO_MINIMAL: return new int[]{38, 40, 26};
            case STUDIO: return new int[]{52, 40};
            case CLEAN: return new int[]{44, 42, 38};
            case NEON_KEYS: return new int[]{48, 40};
            default: return new int[]{44};
        }
    }

    /** Strip under the bottom row: Type Lab micro-label, Crystal
     *  wave, Arcade grid floor. Classic keeps its old height. */
    public static int footerDp(int preset) {
        switch (clamp(preset)) {
            case TYPE_LAB: return 22;
            case CRYSTAL_CAPS:
            case ARCADE_DECK:
            case CUSTOM: return 16;
            default: return 0;
        }
    }

    /** Arcade Deck forces its number row; the others keep the
     *  user's number-row setting (off by default, as picked). */
    public static boolean forcesNumberRow(int preset) {
        int p = clamp(preset);
        return p == ARCADE_DECK || p == NEON_OUTLINE
            || p == NEON_KEYS;
    }

    /**
     * Arcade neon outline per row, counted from the bottom row:
     * bottom purple, letter rows pink/magenta, number + top
     * letter row cyan — the concept's row glow.
     */
    public static int arcadeRowAccent(int rowFromBottom) {
        if (rowFromBottom <= 0) return 0xFF8B5CFF;
        if (rowFromBottom == 1) return 0xFFFF3EA5;
        if (rowFromBottom == 2) return 0xFFFF4B8A;
        return 0xFF22D3EE;
    }

    /** Crystal switch colors cycle pink / blue / purple across
     *  the board, like the visible switches in the concept. */
    public static int crystalSwitchColor(int column) {
        switch (Math.floorMod(column, 3)) {
            case 0: return 0xFFFF4B9A;
            case 1: return 0xFF3E8BFF;
            default: return 0xFF9A5CFF;
        }
    }

    // ---- strip / background animation math --------------------
    // Speed is a percent (100 = concept pace). Phase wraps 0..1;
    // the IME only repaints strip + footer on the ticker.

    public static int clampSpeed(int speedPct) {
        return Math.max(25, Math.min(300, speedPct));
    }

    public static int clampIntensity(int intensityPct) {
        return Math.max(0, Math.min(150, intensityPct));
    }

    /** One marquee/wave/grid cycle per ~3.6s at 100% speed. */
    public static float phase(long nowMs, int speedPct) {
        double cycleMs = 3600.0 * 100.0 / clampSpeed(speedPct);
        double t = (nowMs % (long) cycleMs) / cycleMs;
        return (float) (t < 0 ? t + 1 : t);
    }

    /** Alpha scaled by the intensity slider, 0..255. */
    public static int alpha(int baseAlpha, int intensityPct) {
        int a = Math.round(baseAlpha
            * clampIntensity(intensityPct) / 100f);
        return Math.max(0, Math.min(255, a));
    }

    public static boolean animRunning(boolean enabled,
                                      int intensityPct, int preset) {
        return enabled && clampIntensity(intensityPct) > 0
            && isFullPreset(preset);
    }

    /**
     * RGB wave color at horizontal position x01 (0..1) for a
     * given phase: violet -> pink -> cyan across the board,
     * travelling with the phase. Pure math, no allocation.
     */
    private static final int[] WAVE_STOPS = {
        0xFF7C3AED, 0xFFFF3EA5, 0xFF22D3EE, 0xFF7C3AED};
    public static int waveColor(float x01, float phase) {
        float t = x01 - phase;
        t = t - (float) Math.floor(t);
        // three stops: violet, pink, cyan, back to violet
        // (static: this runs per key on Crystal Caps, no allocs)
        int[] stops = WAVE_STOPS;
        float seg = t * 3f;
        int i = Math.min(2, (int) seg);
        float f = seg - i;
        return lerpColor(stops[i], stops[i + 1], f);
    }

    public static int lerpColor(int a, int b, float f) {
        f = Math.max(0f, Math.min(1f, f));
        int r = Math.round(((a >> 16) & 0xFF)
            + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * f);
        int g = Math.round(((a >> 8) & 0xFF)
            + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * f);
        int bl = Math.round((a & 0xFF)
            + ((b & 0xFF) - (a & 0xFF)) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Marquee head position 0..1: light travels left to right
     *  across the Type Lab strip, then wraps. */
    public static float marqueeHead(float phase) {
        return phase - (float) Math.floor(phase);
    }

    /** Brightness of the marquee at x01: a glowing head with a
     *  fading tail behind it, dim track elsewhere. 0..1. */
    public static float marqueeGlow(float x01, float phase) {
        float head = marqueeHead(phase);
        float d = head - x01;
        if (d < 0) d += 1f; // tail wraps around the strip
        if (d > 0.45f) return 0.08f;
        float g = 1f - d / 0.45f;
        return 0.08f + 0.92f * g * g;
    }

    // ---- theme maker (My Theme) -------------------------------
    public static final String[] MAKER_SHAPES = {
        "Flat borderless", "Rounded", "Pill", "Square",
        "Sculpted 3D"
    };
    public static final int SHAPE_FLAT = 0, SHAPE_ROUNDED = 1,
        SHAPE_PILL = 2, SHAPE_SQUARE = 3, SHAPE_SCULPTED = 4;
    public static final String[] MAKER_BACKGROUNDS = {
        "Still", "Marquee strip", "RGB wave", "Neon grid",
        "Aurora", "Starfield"
    };
    public static final int BG_STILL = 0, BG_MARQUEE = 1,
        BG_WAVE = 2, BG_GRID = 3, BG_AURORA = 4, BG_STARS = 5;
    public static final String[] MAKER_FONTS = {
        "Poppins", "Serif editorial", "Mono", "System sans"
    };
    public static final int FONT_POPPINS = 0, FONT_SERIF = 1,
        FONT_MONO = 2, FONT_SANS = 3;
    /** Maker defaults: a finished look before touching anything. */
    public static final int MAKER_DEF_SHAPE = SHAPE_ROUNDED;
    public static final int MAKER_DEF_BG = 0xFF0B0B14;
    public static final int MAKER_DEF_KEY = 0xFF23233A;
    public static final int MAKER_DEF_ACCENT = 0xFFFF5CA8;
    public static final int MAKER_DEF_ANIM = BG_AURORA;
    public static final int MAKER_DEF_FONT = FONT_POPPINS;
    public static final int MAKER_DEF_GAP = 4;
    public static final int MAKER_DEF_RADIUS = 12;
    public static final int MAKER_DEF_GLOW = 40;

    public static int clampMakerShape(int v) {
        return Math.max(0, Math.min(MAKER_SHAPES.length - 1, v));
    }
    public static int clampMakerBg(int v) {
        return Math.max(0, Math.min(MAKER_BACKGROUNDS.length - 1, v));
    }
    public static int clampMakerFont(int v) {
        return Math.max(0, Math.min(MAKER_FONTS.length - 1, v));
    }

    // ---- 3D animated key press --------------------------------
    // The pressed cap depresses, tilts toward the touch point and
    // its shadow shifts, driven by the existing press-animation
    // progress. Pure math here; the IME applies it as a canvas
    // transform on the one animating key only, no allocations in
    // the input path, and it can be toggled off entirely.
    public static int clampPressIntensity(int pct) {
        return Math.max(0, Math.min(200, pct));
    }
    /** Cap sink in dp at press progress e (0..1 eased). */
    public static float pressSinkDp(float e, int intensityPct) {
        return 2.4f * e * clampPressIntensity(intensityPct) / 100f;
    }
    /** Tilt in degrees toward the touch: offset01 is -1..1
     *  across the key, capped so letters stay readable. */
    public static float pressTiltDeg(float offset01, float e,
                                     int intensityPct) {
        float o = Math.max(-1f, Math.min(1f, offset01));
        return 2.6f * o * e * clampPressIntensity(intensityPct)
            / 100f;
    }
    /** Vertical squash as the cap bottoms out. */
    public static float pressScaleY(float e, int intensityPct) {
        return 1f - 0.055f * e
            * clampPressIntensity(intensityPct) / 100f;
    }
    /** Shadow travel in dp as the cap sinks toward its base. */
    public static float pressShadowDp(float e, int intensityPct) {
        return 3.2f * e * clampPressIntensity(intensityPct) / 100f;
    }
}
