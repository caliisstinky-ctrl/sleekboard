package com.sleekkeyboard.app;

/**
 * Pure navigation-mode / bottom-inset math (no Android types) so the
 * gesture-vs-button classification and effective padding rules can be
 * unit-tested off-device.
 *
 * Detection contract, in priority order:
 *  1. A non-zero tappableElement inset means the system owns taps in
 *     that strip: button navigation (2-button or 3-button). Android's
 *     edge-to-edge guidance uses exactly this signal: tappableElement
 *     is 0 in gesture navigation and non-zero in button navigation.
 *  2. The AOSP Settings.Secure "navigation_mode" fallback
 *     (0 = 3-button, 1 = 2-button, 2 = gesture) when insets are
 *     inconclusive, e.g. the bar is temporarily hidden.
 *  3. A navigationBars / systemGestures / mandatorySystemGestures
 *     inset with no tappable strip means gesture navigation.
 *  4. Otherwise unknown (immersive, split-screen window that does not
 *     reach the bottom, older Android): reserve only the actual
 *     overlap reported by insets, never an invented gap.
 *
 * The IME window extends behind the navigation area and the panel
 * background paints to the physical bottom edge. The reserve computed
 * here is the empty strip below the bottom key row, inside that panel:
 *  - gesture: a capped, minimal safe strip so the spacebar clears the
 *    gesture handle without recreating the old empty gap;
 *  - buttons: exactly the button-bar height so no key sits under the
 *    buttons;
 *  - unknown: exactly the reported overlap.
 * The user's own bottom-offset and floating-lift preferences are added
 * on top by the caller and are never rewritten by nav adaptation.
 */
public final class NavTools {
    private NavTools() {}

    public static final int MODE_UNKNOWN = 0;
    public static final int MODE_GESTURE = 1;
    public static final int MODE_BUTTONS = 2;

    public static final int OVERRIDE_AUTO = 0;
    public static final int OVERRIDE_GESTURE = 1;
    public static final int OVERRIDE_BUTTONS = 2;

    /** Settings.Secure navigation_mode values (AOSP). */
    public static final int SETTING_UNKNOWN = -1;
    public static final int SETTING_3_BUTTON = 0;
    public static final int SETTING_2_BUTTON = 1;
    public static final int SETTING_GESTURE = 2;

    /** Immutable inset snapshot, all values in pixels, L/T/R/B order. */
    public static final class Snapshot {
        public final int[] navBars;
        public final int[] tappable;
        public final int[] systemGestures;
        public final int[] mandatoryGestures;
        public final int[] cutout;
        public final int settingMode;
        public final String source;
        public final long atMs;

        public Snapshot(int[] navBars, int[] tappable, int[] systemGestures,
                        int[] mandatoryGestures, int[] cutout,
                        int settingMode, String source, long atMs) {
            this.navBars = clean(navBars);
            this.tappable = clean(tappable);
            this.systemGestures = clean(systemGestures);
            this.mandatoryGestures = clean(mandatoryGestures);
            this.cutout = clean(cutout);
            this.settingMode = settingMode;
            this.source = source == null ? "" : source;
            this.atMs = atMs;
        }

        private static int[] clean(int[] v) {
            int[] out = new int[4];
            if (v != null) {
                for (int i = 0; i < 4 && i < v.length; i++)
                    out[i] = Math.max(0, v[i]);
            }
            return out;
        }

        public int detectedMode() {
            return classify(navBars, tappable, systemGestures,
                    mandatoryGestures, settingMode);
        }

        public boolean sameInsets(Snapshot other) {
            if (other == null) return false;
            return eq(navBars, other.navBars) && eq(tappable, other.tappable)
                    && eq(systemGestures, other.systemGestures)
                    && eq(mandatoryGestures, other.mandatoryGestures)
                    && eq(cutout, other.cutout)
                    && settingMode == other.settingMode;
        }

        private static boolean eq(int[] a, int[] b) {
            for (int i = 0; i < 4; i++) if (a[i] != b[i]) return false;
            return true;
        }
    }

    /** Latest snapshot seen by the IME (or the settings activity). */
    public static volatile Snapshot lastSnapshot = null;

    private static boolean any(int[] v) {
        return v != null && (v[0] > 0 || v[1] > 0 || v[2] > 0 || v[3] > 0);
    }

    public static int classify(int[] navBars, int[] tappable,
                               int[] systemGestures,
                               int[] mandatoryGestures, int settingMode) {
        if (any(tappable)) return MODE_BUTTONS;
        if (settingMode == SETTING_3_BUTTON
                || settingMode == SETTING_2_BUTTON) return MODE_BUTTONS;
        if (settingMode == SETTING_GESTURE) return MODE_GESTURE;
        if (any(navBars) || any(systemGestures)
                || any(mandatoryGestures)) return MODE_GESTURE;
        return MODE_UNKNOWN;
    }

    public static int effectiveMode(int detectedMode, int override) {
        if (override == OVERRIDE_GESTURE) return MODE_GESTURE;
        if (override == OVERRIDE_BUTTONS) return MODE_BUTTONS;
        return detectedMode;
    }

    public static String modeName(int mode) {
        switch (mode) {
            case MODE_GESTURE: return "gesture";
            case MODE_BUTTONS: return "buttons";
            default: return "unknown";
        }
    }

    public static String overrideName(int override) {
        switch (override) {
            case OVERRIDE_GESTURE: return "gesture (forced)";
            case OVERRIDE_BUTTONS: return "buttons (forced)";
            default: return "auto";
        }
    }

    /**
     * Minimal safe strip below the bottom row in gesture mode.
     * overlapPx is the real navigation-area height overlapping the IME
     * window; density converts the 8dp floor / 16dp cap. No overlap
     * (split-screen, hidden bar) means no invented padding.
     */
    public static int gestureReservePx(int overlapPx, float density) {
        if (overlapPx <= 0) return 0;
        float d = density > 0 ? density : 1f;
        int floor = Math.round(8f * d);
        int cap = Math.round(16f * d);
        int scaled = Math.round(overlapPx * 2f / 3f);
        return Math.min(overlapPx, Math.max(floor, Math.min(cap, scaled)));
    }

    /**
     * Bottom reserve in pixels for the effective mode. density is only
     * used for the gesture cap/floor and for the forced-buttons
     * estimate when the system reports no button strip at all.
     */
    public static int bottomReservePx(Snapshot s, int override,
                                      float density) {
        if (s == null) return 0;
        float d = density > 0 ? density : 1f;
        int mode = effectiveMode(s.detectedMode(), override);
        int navBottom = s.navBars[3];
        int tapBottom = s.tappable[3];
        int cutBottom = s.cutout[3];
        if (mode == MODE_BUTTONS) {
            int exact = Math.max(navBottom, Math.max(tapBottom, cutBottom));
            if (exact > 0) return exact;
            // Forced buttons with no reported strip: reserve a standard
            // button-bar height rather than letting keys slide under
            // buttons the insets failed to describe. Auto mode never
            // invents this; it only happens on an explicit override.
            if (override == OVERRIDE_BUTTONS) return Math.round(48f * d);
            return 0;
        }
        if (mode == MODE_GESTURE) {
            int overlap = Math.max(navBottom,
                    Math.max(s.mandatoryGestures[3], cutBottom));
            // A tappable strip should not exist in gesture mode; if an
            // OEM reports one anyway and the user forced gesture, the
            // capped reserve still applies by their choice.
            return gestureReservePx(overlap, d);
        }
        // Unknown: reserve exactly the reported overlap, nothing more.
        return Math.max(navBottom, Math.max(tapBottom, cutBottom));
    }

    /**
     * Side reserve (left/right) for landscape button bars and display
     * cutouts. Gesture back-swipe edges do not shrink the keyboard:
     * taps are guaranteed to reach the window there.
     */
    public static int sideReservePx(Snapshot s, int override,
                                    boolean left) {
        if (s == null) return 0;
        int i = left ? 0 : 2;
        int mode = effectiveMode(s.detectedMode(), override);
        if (mode == MODE_GESTURE) return s.cutout[i];
        return Math.max(s.navBars[i],
                Math.max(s.tappable[i], s.cutout[i]));
    }

    /**
     * Total empty strip below the bottom key row: nav reserve plus the
     * user's own bottom offset and floating lift, each exactly once.
     */
    public static int effectiveBottomPadPx(Snapshot s, int override,
                                           float density, int userBottomPx,
                                           int floatLiftPx) {
        return bottomReservePx(s, override, density)
                + Math.max(0, userBottomPx)
                + Math.max(0, floatLiftPx);
    }
}
