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
        "spaceOpacity", "spaceColorMode", "spaceColor",
        "patch_onehand", "patch_floating", "patch_split",
        "patch_custom_height", "patch_land_height", "patch_toolbar_count",
        "patch_toolbar_order", "patch_hub_toolbar", "patch_layouts", "patch_globe",
        "patch_second_toolbar", "patch_full_row", "patch_accessibility",
        "patch_rounded_panel", "patch_key_shape", "patch_space_logo"
    };
    /** Every pref an appearance change is allowed to write. */
    public static final String[] APPEARANCE_KEYS = {
        "theme", "customThemeActive", "customThemeIndex", "customThemes",
        "customAccent", "patch_custom_accent", "patch_amoled",
        "patch_frosted", "transparency", "glow", "patch_borders",
        "animStyle", "patch_key_anim", "animColorMode", "animColor",
        "animPalette", "animSpeed", "animIntensity", "animGlow",
        "patch_anim_toolbar", "patch_anim_release"
    };
    public static boolean isPositionKey(String k) {
        for (String p : POSITION_KEYS) if (p.equals(k)) return true;
        return false;
    }
    public static boolean isAppearanceKey(String k) {
        for (String p : APPEARANCE_KEYS) if (p.equals(k)) return true;
        return false;
    }
}
