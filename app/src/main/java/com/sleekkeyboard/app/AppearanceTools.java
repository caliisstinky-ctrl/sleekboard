package com.sleekkeyboard.app;

/**
 * Pure appearance/animation math (no Android types) so the theme,
 * contrast, animation-timing and position-preservation rules can be
 * unit-tested off-device. Colors are ARGB ints, same as Android.
 */
public final class AppearanceTools {
    private AppearanceTools() {}

    // ---- color helpers ----
    public static int alphaOf(int c) { return (c >>> 24) & 0xFF; }
    public static int withAlpha(int c, int a) {
        a = Math.max(0, Math.min(255, a));
        return (a << 24) | (c & 0x00FFFFFF);
    }
    /** fg at the given 0..255 alpha composited over opaque bg. */
    public static int blendOver(int fg, int bg, int alpha) {
        float t = Math.max(0, Math.min(255, alpha)) / 255f;
        int r = Math.round(((fg >> 16) & 0xFF) * t + ((bg >> 16) & 0xFF) * (1 - t));
        int g = Math.round(((fg >> 8) & 0xFF) * t + ((bg >> 8) & 0xFF) * (1 - t));
        int b = Math.round((fg & 0xFF) * t + (bg & 0xFF) * (1 - t));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
    public static double luminance(int c) {
        return 0.2126 * lin((c >> 16) & 0xFF)
             + 0.7152 * lin((c >> 8) & 0xFF)
             + 0.0722 * lin(c & 0xFF);
    }
    private static double lin(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }
    public static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        double hi = Math.max(la, lb), lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }
    /**
     * Label color that stays readable on fill: keep the theme's preferred
     * text color when it already contrasts, otherwise flip to whichever
     * of near-black / white contrasts better. This is what stops
     * white-on-yellow (High Contrast pressed key) and dark letters
     * disappearing into bright colorized floods.
     */
    public static int readableLabel(int fill, int preferred) {
        if (contrast(preferred, fill) >= 3.0) return preferred;
        int dark = 0xFF140A24, light = 0xFFFFFFFF;
        return contrast(dark, fill) >= contrast(light, fill) ? dark : light;
    }
    /** HSV -> ARGB without allocating a float[] (draw-path safe). */
    public static int hsv(float hue, float sat, float val) {
        hue = ((hue % 360f) + 360f) % 360f;
        sat = Math.max(0f, Math.min(1f, sat));
        val = Math.max(0f, Math.min(1f, val));
        float c = val * sat;
        float x = c * (1f - Math.abs((hue / 60f) % 2f - 1f));
        float m = val - c;
        float r, g, b;
        if (hue < 60f)       { r = c; g = x; b = 0; }
        else if (hue < 120f) { r = x; g = c; b = 0; }
        else if (hue < 180f) { r = 0; g = c; b = x; }
        else if (hue < 240f) { r = 0; g = x; b = c; }
        else if (hue < 300f) { r = x; g = 0; b = c; }
        else                 { r = c; g = 0; b = x; }
        return 0xFF000000
            | (Math.round((r + m) * 255f) << 16)
            | (Math.round((g + m) * 255f) << 8)
            | Math.round((b + m) * 255f);
    }

    /**
     * Apply the modifier stack to a base 6-color theme
     * (bg, key, special, text, muted, accent). Precedence, highest last:
     * base theme -> Monet accent -> custom accent -> AMOLED bg -> frosted.
     * AMOLED wins over frosted for the background (true black means
     * opaque black); frosted still makes the keys see-through.
     * Never mutates the input array.
     */
    public static int[] applyModifiers(int[] base, Integer monetAccent,
                                       boolean customAccentOn, int customAccent,
                                       boolean amoled, boolean frosted,
                                       int transparencyPct) {
        int[] out = new int[6];
        for (int i = 0; i < 6; i++)
            out[i] = base != null && i < base.length ? base[i] : 0xFF000000;
        if (monetAccent != null) out[5] = monetAccent;
        if (customAccentOn && customAccent != 0) out[5] = customAccent;
        if (frosted) {
            int a = Math.max(30, Math.min(100, transparencyPct));
            out[0] = withAlpha(out[0], Math.round(255 * a / 100f));
            out[1] = withAlpha(out[1], Math.max(40, Math.round(255 * a / 100f) - 30));
        }
        if (amoled) out[0] = 0xFF000000;
        return out;
    }

    // ---- animation timing ----
    public static long animDurationMs(int speedPct) {
        int speed = Math.max(25, Math.min(300, speedPct));
        return Math.max(60, 22000 / speed); // 100% = 220ms
    }
    /**
     * Progress 0..1 for one press. While held it eases toward 1 over the
     * duration and stays there; after release (releaseMs > 0) it settles
     * back to 0, or snaps to 0 immediately when release-settle is off.
     */
    public static float animProgress(long startMs, long releaseMs, long nowMs,
                                     long durationMs, boolean releaseSettle) {
        if (durationMs <= 0) return 0f;
        if (releaseMs > 0) {
            if (!releaseSettle) return 0f;
            float t = (nowMs - releaseMs) / (float) durationMs;
            return t >= 1f ? 0f : Math.max(0f, 1f - t);
        }
        float t = (nowMs - startMs) / (float) durationMs;
        return Math.max(0f, Math.min(1f, t));
    }
    public static boolean animAlive(long startMs, long releaseMs, long nowMs,
                                    long durationMs, boolean releaseSettle,
                                    boolean stillPressed) {
        if (releaseMs > 0)
            return releaseSettle && nowMs - releaseMs < durationMs;
        // Hard cap: even a leaked "still pressed" flag cannot keep an
        // animation (and its highlight) alive past 5s.
        if (nowMs - startMs > 5000) return false;
        return stillPressed || nowMs - startMs < durationMs;
    }
    public static float easeOut(float t) {
        t = Math.max(0f, Math.min(1f, t));
        float u = 1f - t;
        return 1f - u * u * u;
    }
    public static int paletteStepColor(int[] palette, int step) {
        if (palette == null || palette.length == 0) return 0xFFA78BFA;
        return palette[Math.floorMod(step, palette.length)];
    }


    // ---- spacebar text presets (15, animated frame cycles) ----
    // Original small text/icon/ASCII art for the spacebar. Preset 0
    // is the clean current label. Animation is a slow frame cycle
    // (one partial invalidate per frame, paused when hidden);
    // animation off = static first frame. ASCII presets render in a
    // monospace-ish small font, text presets in Poppins.
    public static final String[] SPACE_PRESET_NAMES = {
        "SleekBoard", "sparkle sleek", "happy face", "bear",
        "bad apple", "cat face", "fox ears", "twinkle stars",
        "wave", "heartbeat", "moon phases", "sparkle cycle",
        "cat blink", "loading dots", "equalizer"
    };
    public static final String[][] SPACE_PRESET_FRAMES = {
        {"SleekBoard", "SleekBoard", "SleekBoard \u25cf", "SleekBoard"},
        {"\u2726 sleek \u2726", "\u2727 sleek \u2726", "\u2726 sleek \u2727", "\u2727 sleek \u2727"},
        {"(\u2022\u203f\u2022)", "(\u2022\u203f\u2022)", "(-\u203f-)", "(\u2022\u203f\u2022)"},
        {"\u0295\u2022\u1d25\u2022\u0294", "\u0295\u2022\u1d25\u2022\u0294", "\u0295-\u1d25-\u0294", "\u0295\u2022\u1d25\u2022\u0294"},
        {"\u266a bad apple \u266a", "\u266b bad apple \u266a", "\u266a bad apple \u266b", "\u266b bad apple \u266b"},
        {"\u227d^\u2022\u2a4a\u2022^\u227c", "\u227d^-\u2a4a-^\u227c", "\u227d^\u2022\u2a4a\u2022^\u227c", "\u227d^>\u2a4a<^\u227c"},
        {"/\u1400\u3002\u2348\u3002\u140f\\", "/\u1400\u3002\u2348\u3002\u140f\\", "/\u1400-\u2348-\u140f\\", "/\u1400\u3002\u2348\u3002\u140f\\"},
        {"\u00b7 \u2726 \u00b7 \u2727 \u00b7", "\u2727 \u00b7 \u2726 \u00b7 \u2727", "\u00b7 \u2727 \u00b7 \u2726 \u00b7", "\u2726 \u00b7 \u2727 \u00b7 \u2726"},
        {"~ ~ ~", "~~ ~~", "~~~ ~~~", "~~ ~~"},
        {"\u2665", "\u2665 \u2665", "\u2661 \u2665 \u2661", "\u2665"},
        {"\u25cf", "\u25d0", "\u25cb", "\u25d1"},
        {"\u2726", "\u2727", "\u2736", "\u2727"},
        {"=\u2022\u03c9\u2022=", "=-\u03c9-=", "=\u2022\u03c9\u2022=", "=>\u03c9<="},
        {"loading", "loading.", "loading..", "loading..."},
        {"\u2581\u2583\u2585\u2587", "\u2583\u2585\u2587\u2585", "\u2585\u2587\u2585\u2583", "\u2587\u2585\u2583\u2581"}
    };
    // ASCII-art presets (monospace small); the rest are Poppins text.
    private static final boolean[] SPACE_PRESET_ASCII = {
        false, false, true, true, false, true, true, false,
        true, false, false, false, true, false, true
    };
    public static int clampSpacePreset(int i) {
        return Math.max(0, Math.min(SPACE_PRESET_NAMES.length - 1, i));
    }
    public static boolean spacePresetAscii(int preset) {
        return SPACE_PRESET_ASCII[clampSpacePreset(preset)];
    }
    /** Frame interval: subtle, 2-3 fps, never a busy ticker. */
    public static long spacePresetIntervalMs(int preset) {
        switch (clampSpacePreset(preset)) {
            case 0: return 900;
            case 9: case 14: return 340;
            case 8: case 13: return 420;
            default: return 520;
        }
    }
    public static String spacePresetFrame(int preset, long elapsedMs,
                                          boolean animated) {
        String[] frames = SPACE_PRESET_FRAMES[clampSpacePreset(preset)];
        if (!animated || elapsedMs <= 0) return frames[0];
        long idx = elapsedMs / spacePresetIntervalMs(preset);
        return frames[(int) (idx % frames.length)];
    }

    // ---- position preservation contract ----
    /**
     * Every pref that moves/resizes the keyboard or its pieces. Theme,
     * animation, accent, Monet, AMOLED/frosted and imported-theme
     * changes must never write any of these.
     */
    public static final String[] POSITION_KEYS = {
        "height", "landHeight", "landWidth", "keyText", "gap", "bottom",
        "navModeOverride",
        "corner", "oneHand", "floatWidth", "floatLift", "splitGap",
        "toolbarCount", "toolbarOrder", "toolbarStyle", "hubPosition",
        "layoutIdx", "numberRow",
        "spaceMode", "spaceIcon", "spaceText", "spaceSize",
        "spacePreset", "patch_space_anim",
        "spaceOpacity", "spaceColorMode", "spaceColor",
        "patch_onehand", "patch_floating", "patch_split",
        "patch_custom_height", "patch_land_height", "patch_toolbar_count",
        "patch_toolbar_order", "patch_hub_toolbar", "patch_layouts", "patch_globe",
        "patch_second_toolbar", "patch_full_row", "patch_accessibility", "kbWidthPct",
        "patch_rounded_panel", "patch_key_shape", "patch_space_logo"
    };
    /** Every pref an appearance change is allowed to write. */
    public static final String[] APPEARANCE_KEYS = {
        "theme", "customThemeActive", "customThemeIndex", "customThemes",
        "customAccent", "patch_custom_accent", "patch_amoled",
        "patch_frosted", "transparency", "glow", "patch_borders",
        "animStyle", "patch_key_anim", "animColorMode", "animColor",
        "animPalette", "animSpeed", "animIntensity", "animGlow",
        "patch_anim_toolbar", "patch_anim_release", "patch_monet", "patch_3d_keys",
        "designPreset", "patch_design_anim", "designAnimSpeed",
        "designAnimIntensity", "patch_3d_press", "press3dIntensity",
        "makerShape", "makerBg", "makerKey", "makerAccent",
        "makerAnim", "makerFont", "makerGap", "makerRadius",
        "makerGlow",
        "patch_mech", "mechProfile", "mechDepth", "patch_mech_matte",
        "patch_caps_light", "patch_mech_entrance", "mechAccentKeys",
        "patch_rgb", "patch_rgb_smooth_fade", "rgbEffect", "rgbColor",
        "rgbIntensity", "mechPalette", "mechMode", "mechSound",
        "patch_upper_labels", "borderWidth"
    };
    public static boolean isPositionKey(String k) {
        for (String p : POSITION_KEYS) if (p.equals(k)) return true;
        return false;
    }
    public static boolean isAppearanceKey(String k) {
        for (String p : APPEARANCE_KEYS) if (p.equals(k)) return true;
        return false;
    }

    // ---- Monet (Material You) palette derivation ----
    /** Darken/lighten toward black/white by t 0..1. */
    public static int shade(int c, float t) {
        return blendOver(t >= 0 ? 0xFFFFFFFF : 0xFF000000, c,
                Math.round(Math.abs(t) * 255));
    }
    /**
     * Full 6-color Sleek palette from Monet system colors
     * (accent1/2/3 + neutral1/2 tonal stops). Dark glass always:
     * bg/key/special are deep neutral tints of the wallpaper hue,
     * text stays near-white, accent is the wallpaper accent.
     * Any 0 input falls back to the accent so partial palettes work.
     */
    public static int[] monetPalette(int accent1, int accent2,
                                     int accent3, int neutral1, int neutral2) {
        int a1 = accent1 != 0 ? accent1 : 0xFFA86BFF;
        int a2 = accent2 != 0 ? accent2 : shade(a1, -0.25f);
        int a3 = accent3 != 0 ? accent3 : shade(a1, 0.25f);
        int n1 = neutral1 != 0 ? neutral1 : shade(a1, -0.7f);
        int n2 = neutral2 != 0 ? neutral2 : shade(a1, -0.45f);
        // Strong enough tint that a wallpaper change is unmistakable,
        // still dark glass: bg near-black hue wash, keys clearly
        // lifted from the panel, pressed/special lighter again.
        int bg = blendOver(n1, 0xFF000000, 190);
        int key = blendOver(a1, 0xFF000000, 88);
        if (contrast(0xFFF7F2FF, key) < 5.0) key = shade(key, -0.3f);
        int special = blendOver(a3, 0xFF000000, 115);
        if (contrast(0xFFF7F2FF, special) < 4.0) special = shade(special, -0.3f);
        int text = 0xFFF7F2FF;
        int muted = blendOver(n2, 0xFF000000, 60);
        if (contrast(muted, key) < 2.2) muted = shade(muted, 0.35f);
        int accent = a1;
        if (contrast(accent, key) < 2.5) accent = shade(a1, 0.35f);
        return new int[]{bg, key, special, text, muted, accent};
    }
    /** 3-way fade color: a -> b -> c across t 0..1. */
    public static int fade3(int a, int b, int c, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t < 0.5f ? blendOver(b, a, Math.round(t * 2 * 255))
                        : blendOver(c, b, Math.round((t - 0.5f) * 2 * 255));
    }

    // ---- freeform drag-resize math (widget style) ----
    public static int clampPct(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
    /**
     * Dragging a handle by (dx,dy) px from the start size.
     * mode: 0 top edge (height only), 1 side edge (width only),
     * 2 corner (proportional scale: height+width+text together).
     * Returns {heightPct, widthPct, keyTextPct}, all clamped.
     * Height grows when dragging up (dy negative); width grows
     * dragging outward (dx sign handled by caller per side).
     */
    public static int[] dragResize(int mode, int startH, int startW,
                                   int startText, float dx, float dy,
                                   float viewW, float viewH) {
        float w = Math.max(1f, viewW), h = Math.max(1f, viewH);
        int nh = startH, nw = startW, nt = startText;
        if (mode == 0) {
            nh = clampPct(Math.round(startH - dy / h * startH), 62, 135);
        } else if (mode == 1) {
            nw = clampPct(Math.round(startW + dx / w * 100f), 55, 100);
        } else {
            float scale = 1f + (-dy / h + dx / w) / 2f;
            scale = Math.max(0.55f, Math.min(1.6f, scale));
            nh = clampPct(Math.round(startH * scale), 62, 135);
            nw = clampPct(Math.round(startW * scale), 55, 100);
            nt = clampPct(Math.round(startText * scale), 75, 135);
        }
        return new int[]{nh, nw, nt};
    }
}
