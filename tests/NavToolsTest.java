import com.sleekkeyboard.app.NavTools;

/** Off-device tests for navigation-mode classification + bottom reserve. */
public class NavToolsTest {
    static int checks = 0;
    static void ok(boolean cond, String name) {
        checks++;
        if (!cond) throw new AssertionError("FAIL: " + name);
    }
    static int[] v(int l, int t, int r, int b) { return new int[]{l, t, r, b}; }
    static NavTools.Snapshot snap(int[] nav, int[] tap, int[] sys,
                                  int[] man, int[] cut, int setting) {
        return new NavTools.Snapshot(nav, tap, sys, man, cut, setting,
                "test", 0);
    }

    public static void main(String[] args) {
        float d = 2.625f; // Pixel-class density
        int[] zero = v(0, 0, 0, 0);

        // --- classification ---
        // Pixel gesture nav: nav bar strip present, tappable is 0.
        ok(NavTools.classify(v(0, 0, 0, 63), zero, v(0, 0, 0, 63),
                v(0, 0, 0, 63), NavTools.SETTING_GESTURE)
                == NavTools.MODE_GESTURE, "gesture: nav strip, no tappable");
        // 3-button: tappable strip owns taps.
        ok(NavTools.classify(v(0, 0, 0, 126), v(0, 0, 0, 126), zero, zero,
                NavTools.SETTING_3_BUTTON) == NavTools.MODE_BUTTONS,
                "3-button: tappable strip");
        // 2-button likewise.
        ok(NavTools.classify(v(0, 0, 0, 126), v(0, 0, 0, 126), zero, zero,
                NavTools.SETTING_2_BUTTON) == NavTools.MODE_BUTTONS,
                "2-button: tappable strip");
        // Tappable wins over a stale gesture setting.
        ok(NavTools.classify(v(0, 0, 0, 126), v(0, 0, 0, 126), zero, zero,
                NavTools.SETTING_GESTURE) == NavTools.MODE_BUTTONS,
                "tappable beats stale setting");
        // Landscape side button bar.
        ok(NavTools.classify(v(0, 0, 126, 0), v(0, 0, 126, 0), zero, zero,
                NavTools.SETTING_UNKNOWN) == NavTools.MODE_BUTTONS,
                "landscape side buttons");
        // Bar hidden / immersive: setting fallback still classifies.
        ok(NavTools.classify(zero, zero, zero, zero,
                NavTools.SETTING_GESTURE) == NavTools.MODE_GESTURE,
                "hidden bar, gesture setting");
        ok(NavTools.classify(zero, zero, zero, zero,
                NavTools.SETTING_3_BUTTON) == NavTools.MODE_BUTTONS,
                "hidden bar, button setting");
        // No signal at all: unknown, never guessed.
        ok(NavTools.classify(zero, zero, zero, zero,
                NavTools.SETTING_UNKNOWN) == NavTools.MODE_UNKNOWN,
                "no signal is unknown");
        // Gesture insets without a setting value.
        ok(NavTools.classify(zero, zero, v(0, 0, 0, 40), zero,
                NavTools.SETTING_UNKNOWN) == NavTools.MODE_GESTURE,
                "system gestures imply gesture nav");
        // Negative/garbage insets are cleaned, not trusted.
        NavTools.Snapshot dirty = snap(v(-5, 0, 0, -1), v(0, 0, 0, -9),
                zero, zero, zero, NavTools.SETTING_UNKNOWN);
        ok(dirty.navBars[3] == 0 && dirty.tappable[3] == 0,
                "negative insets cleaned to zero");
        ok(dirty.detectedMode() == NavTools.MODE_UNKNOWN,
                "garbage insets do not classify");

        // --- override ---
        ok(NavTools.effectiveMode(NavTools.MODE_GESTURE,
                NavTools.OVERRIDE_AUTO) == NavTools.MODE_GESTURE,
                "auto keeps detected gesture");
        ok(NavTools.effectiveMode(NavTools.MODE_BUTTONS,
                NavTools.OVERRIDE_GESTURE) == NavTools.MODE_GESTURE,
                "forced gesture wins");
        ok(NavTools.effectiveMode(NavTools.MODE_GESTURE,
                NavTools.OVERRIDE_BUTTONS) == NavTools.MODE_BUTTONS,
                "forced buttons wins");

        // --- gesture reserve: flush panel, minimal safe strip ---
        NavTools.Snapshot gesture = snap(v(0, 0, 0, 63), zero,
                v(0, 0, 0, 63), v(0, 0, 0, 63), zero,
                NavTools.SETTING_GESTURE);
        int gReserve = NavTools.bottomReservePx(gesture,
                NavTools.OVERRIDE_AUTO, d);
        ok(gReserve == Math.round(16f * d),
                "gesture reserve capped at 16dp, got " + gReserve);
        ok(gReserve < 63, "gesture reserve smaller than old empty gap");
        ok(NavTools.gestureReservePx(0, d) == 0,
                "no overlap, no invented gesture padding");
        ok(NavTools.gestureReservePx(24, d) == Math.round(8f * d),
                "small overlap keeps 8dp floor");
        ok(NavTools.gestureReservePx(10, d) == 10,
                "reserve never exceeds real overlap");
        // Split-screen / hidden bar: classified gesture, zero reserve.
        NavTools.Snapshot split = snap(zero, zero, zero, zero, zero,
                NavTools.SETTING_GESTURE);
        ok(NavTools.bottomReservePx(split, NavTools.OVERRIDE_AUTO, d) == 0,
                "split-screen gesture reserves nothing");

        // --- button reserve: exact bar height ---
        NavTools.Snapshot buttons = snap(v(0, 0, 0, 126), v(0, 0, 0, 126),
                zero, zero, zero, NavTools.SETTING_3_BUTTON);
        ok(NavTools.bottomReservePx(buttons, NavTools.OVERRIDE_AUTO, d)
                == 126, "buttons reserve exact bar height");
        // Tappable taller than navBars (OEM variance): take the max.
        NavTools.Snapshot buttons2 = snap(v(0, 0, 0, 100), v(0, 0, 0, 126),
                zero, zero, zero, NavTools.SETTING_UNKNOWN);
        ok(NavTools.bottomReservePx(buttons2, NavTools.OVERRIDE_AUTO, d)
                == 126, "buttons reserve max of nav/tappable");
        // Forced buttons with no reported strip: standard estimate.
        ok(NavTools.bottomReservePx(split, NavTools.OVERRIDE_BUTTONS, d)
                == Math.round(48f * d), "forced buttons estimate 48dp");
        // Auto unknown with no strip never invents padding.
        NavTools.Snapshot unknown = snap(zero, zero, zero, zero, zero,
                NavTools.SETTING_UNKNOWN);
        ok(NavTools.bottomReservePx(unknown, NavTools.OVERRIDE_AUTO, d)
                == 0, "auto unknown reserves nothing");
        // Unknown with reported overlap reserves exactly that.
        NavTools.Snapshot unknownOverlap = snap(v(0, 0, 0, 63), zero,
                zero, zero, zero, NavTools.SETTING_UNKNOWN);
        // nav strip with no tappable/setting classifies gesture, capped.
        ok(NavTools.bottomReservePx(unknownOverlap,
                NavTools.OVERRIDE_AUTO, d) == Math.round(16f * d),
                "unlabelled nav strip treated as gesture, capped");

        // --- cutout ---
        NavTools.Snapshot cutBottom = snap(v(0, 0, 0, 63), zero, zero,
                zero, v(0, 0, 0, 90), NavTools.SETTING_GESTURE);
        ok(NavTools.bottomReservePx(cutBottom, NavTools.OVERRIDE_AUTO, d)
                == Math.round(16f * d),
                "gesture cutout still capped, panel flush");

        // --- side reserve ---
        NavTools.Snapshot landButtons = snap(v(0, 0, 126, 0),
                v(0, 0, 126, 0), zero, zero, v(30, 0, 0, 0),
                NavTools.SETTING_3_BUTTON);
        ok(NavTools.sideReservePx(landButtons, NavTools.OVERRIDE_AUTO,
                false) == 126, "landscape right button bar reserved");
        ok(NavTools.sideReservePx(landButtons, NavTools.OVERRIDE_AUTO,
                true) == 30, "landscape cutout reserved");
        NavTools.Snapshot landGesture = snap(zero, zero,
                v(60, 0, 60, 63), v(0, 0, 0, 63), v(30, 0, 0, 0),
                NavTools.SETTING_GESTURE);
        ok(NavTools.sideReservePx(landGesture, NavTools.OVERRIDE_AUTO,
                false) == 0, "gesture back edge does not shrink keyboard");
        ok(NavTools.sideReservePx(landGesture, NavTools.OVERRIDE_AUTO,
                true) == 30, "gesture cutout still reserved");

        // --- effective pad: each layer exactly once ---
        int userBottom = Math.round(4f * d);
        int lift = Math.round(24f * d);
        ok(NavTools.effectiveBottomPadPx(gesture, NavTools.OVERRIDE_AUTO,
                d, userBottom, 0) == gReserve + userBottom,
                "gesture pad = reserve + user bottom, once");
        ok(NavTools.effectiveBottomPadPx(gesture, NavTools.OVERRIDE_AUTO,
                d, userBottom, lift) == gReserve + userBottom + lift,
                "floating lift adds once on top");
        ok(NavTools.effectiveBottomPadPx(buttons, NavTools.OVERRIDE_AUTO,
                d, userBottom, lift) == 126 + userBottom + lift,
                "button pad = exact bar + user layers");
        ok(NavTools.effectiveBottomPadPx(gesture, NavTools.OVERRIDE_AUTO,
                d, -50, -50) == gReserve,
                "negative user layers clamped, never subtract reserve");
        ok(NavTools.effectiveBottomPadPx(null, NavTools.OVERRIDE_AUTO,
                d, userBottom, lift) == userBottom + lift,
                "no snapshot yet: user layers only, no crash");

        // --- snapshot change detection (nav switch while open) ---
        ok(gesture.sameInsets(snap(v(0, 0, 0, 63), zero, v(0, 0, 0, 63),
                v(0, 0, 0, 63), zero, NavTools.SETTING_GESTURE)),
                "identical insets are not a change");
        ok(!gesture.sameInsets(buttons),
                "gesture to buttons is a change");
        ok(!gesture.sameInsets(null), "null snapshot is a change");

        System.out.println("NavToolsTest: " + checks + "/" + checks
                + " checks passed");
    }
}
