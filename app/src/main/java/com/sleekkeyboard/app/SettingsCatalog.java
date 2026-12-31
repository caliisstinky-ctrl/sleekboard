package com.sleekkeyboard.app;

// v0.17.0 settings organization. Every setting section lives in
// exactly one correlating tab, so settings is tabs + collapsible
// sections + search instead of one endless scroll. Pure logic so
// the catalog integrity is unit-testable off-device.
public class SettingsCatalog {
    public static final String[] TABS = {
        "Typing", "Layout", "Look", "Toolbar & Hub",
        "Clipboard", "Emoji & Voice", "Privacy", "More"
    };
    public static final String[] TAB_SUB = {
        "autocorrect, prediction, glide, dictionary",
        "height, width, layouts, one hand, floating",
        "themes, borders, animations, spacebar",
        "hub button, toolbar buttons, quick actions",
        "clip history, pins, retention, quick paste",
        "emoji panel, favorites, kaomoji, voice",
        "password chips, incognito, backup, reset",
        "root tab, dev tab, about this build"
    };
    // section -> tab index. Sections keep their old names where the
    // pref keys already exist; only the grouping changed.
    public static final String[][] SECTION_TAB = {
        {"Typing", "0"},
        {"Prediction & dictionary", "0"},
        {"Editing & gestures", "0"},
        {"Layout & size", "1"},
        {"Look & animation", "2"},
        {"Toolbar & hub", "3"},
        {"Clipboard", "4"},
        {"Emoji & voice", "5"},
        {"Privacy & system", "6"},
        {"Root & dev", "7"}
    };
    public static int tabForSection(String section) {
        if (section != null)
            for (String[] row : SECTION_TAB)
                if (row[0].equals(section)) return Integer.parseInt(row[1]);
        return 0;
    }
    public static boolean sectionInTab(String section, int tab) {
        return tabForSection(section) == clampTab(tab);
    }
    public static int clampTab(int tab) {
        return Math.max(0, Math.min(TABS.length - 1, tab));
    }
    // Slider spec integrity: range sane, default inside range.
    public static boolean sliderSpecOk(int min, int max, int def) {
        return min < max && def >= min && def <= max;
    }
    public static int clampSlider(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
    // Suggestion pills: 1..5, default 3 (the old fixed count).
    public static int clampSuggCount(int n) {
        return Math.max(1, Math.min(5, n));
    }
    // Search matches title, description, section or tab name.
    public static boolean matches(String query, String section,
                                  String title, String desc) {
        if (query == null || query.trim().isEmpty()) return true;
        String q = query.trim().toLowerCase(java.util.Locale.US);
        String hay = ((section == null ? "" : section) + " "
            + TABS[tabForSection(section)] + " "
            + (title == null ? "" : title) + " "
            + (desc == null ? "" : desc)).toLowerCase(java.util.Locale.US);
        for (String word : q.split("\\s+"))
            if (!hay.contains(word)) return false;
        return true;
    }
}
