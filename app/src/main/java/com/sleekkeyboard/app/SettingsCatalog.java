package com.sleekkeyboard.app;

// v0.18.4 settings organization: clean categorized list in the
// spirit of Gboard's settings structure (Languages, Preferences,
// Theme, Typing, Glide, Voice, Clipboard, Emoji, Advanced...),
// adapted to Sleek features, original code. Every setting section
// lives in exactly one category; search spans every category.
// Pure logic so catalog integrity is unit-testable off-device.
public class SettingsCatalog {
    public static final String[] TABS = {
        "Languages", "Preferences", "Theme", "Typing",
        "Glide typing", "Prediction & dictionary", "Voice typing",
        "Clipboard", "Emoji", "Toolbar & hub",
        "Editing & gestures", "Advanced"
    };
    public static final String[] TAB_SUB = {
        "layouts, globe key, numeric keypad",
        "size, one hand, floating, vibration, popup",
        "themes, spacebar presets, animations, borders",
        "autocorrect, shorthand, punctuation, snippets",
        "swipe through the letters, trail",
        "suggestions, next word, your words + emails",
        "mic, voice punctuation, compact toolbar",
        "clip history, pins, retention, quick paste",
        "emoji panel, favorites, kaomoji, size",
        "hub button, toolbar buttons, quick actions",
        "cursor, swipe tricks, backspace, undo",
        "autofill, incognito, backup, root + dev tabs"
    };
    public static final String[] TAB_ICONS = {
        "\uD83C\uDF10", "\u2699", "\u25D0", "\u2328",
        "\u3030", "\uD83D\uDD2E", "\uD83C\uDFA4",
        "\uD83D\uDCCB", "\uD83D\uDE00", "\u2726",
        "\u270E", "\u2692"
    };
    // section -> category index. Each section in exactly one
    // category, so nothing is orphaned or duplicated.
    public static final String[][] SECTION_TAB = {
        {"Languages & layout", "0"},
        {"Preferences", "1"},
        {"Theme", "2"},
        {"Autocorrect", "3"},
        {"Typing aids", "3"},
        {"Glide typing", "4"},
        {"Prediction & dictionary", "5"},
        {"Voice typing", "6"},
        {"Clipboard", "7"},
        {"Emoji", "8"},
        {"Toolbar & hub", "9"},
        {"Editing & gestures", "10"},
        {"Advanced", "11"}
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
    // Search matches title, description, section or category name.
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
