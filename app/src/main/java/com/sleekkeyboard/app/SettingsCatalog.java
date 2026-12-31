package com.sleekkeyboard.app;

// v0.18.7 settings organization: eight plain categories instead of
// twelve overlapping ones. Every existing setting/section is kept
// and lives in exactly one category; search spans every category
// and understands everyday synonyms (mic, colour, swipe...).
// Pure logic so catalog integrity is unit-testable off-device.
public class SettingsCatalog {
    public static final String[] TABS = {
        "Languages & layout", "Look & size", "Typing & correction",
        "Suggestions & dictionary", "Toolbar & editing", "Clipboard",
        "Emoji & voice", "Advanced"
    };
    public static final String[] TAB_SUB = {
        "layouts, globe key, number row + keypad",
        "theme, Monet, size, one hand, vibration",
        "autocorrect, shorthand, glide, snippets",
        "suggestions, next word, your words + emails",
        "hub, toolbar buttons, cursor + gestures",
        "clip history, pins, retention, quick paste",
        "emoji, kaomoji, mic + voice typing",
        "autofill, incognito, backup, root + dev"
    };
    public static final String[] TAB_ICONS = {
        "\uD83C\uDF10", "\u25D0", "\u2328", "\uD83D\uDD2E",
        "\u2726", "\uD83D\uDCCB", "\uD83D\uDE00", "\u2692"
    };
    // section -> category index. Each section in exactly one
    // category, so nothing is orphaned or duplicated.
    public static final String[][] SECTION_TAB = {
        {"Languages & layout", "0"},
        {"Preferences", "1"},
        {"Theme", "1"},
        {"Autocorrect", "2"},
        {"Typing aids", "2"},
        {"Glide typing", "2"},
        {"Prediction & dictionary", "3"},
        {"Toolbar & hub", "4"},
        {"Editing & gestures", "4"},
        {"Clipboard", "5"},
        {"Emoji", "6"},
        {"Voice typing", "6"},
        {"Advanced", "7"}
    };
    // v0.18.6 category index -> v0.18.7 category, so an upgrade
    // reopens the same place instead of a random category.
    public static int migrateTab(int oldTab) {
        int[] map = {0, 1, 1, 2, 2, 3, 6, 5, 6, 4, 4, 7};
        return oldTab >= 0 && oldTab < map.length ? map[oldTab] : 2;
    }
    public static int tabForName(String name) {
        if (name != null)
            for (int i = 0; i < TABS.length; i++)
                if (TABS[i].equals(name)) return i;
        return -1;
    }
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
    // Everyday words people actually search for.
    static String aliasFor(String word) {
        if (word.equals("mic") || word.equals("dictation")) return "voice";
        if (word.equals("colour") || word.equals("color")
                || word.equals("wallpaper")) return "monet";
        if (word.equals("swipe")) return "glide";
        if (word.equals("copy") || word.equals("paste")
                || word.equals("clips")) return "clip";
        if (word.equals("fix") || word.equals("spelling")
                || word.equals("spellcheck")) return "autocorrect";
        if (word.equals("size") || word.equals("height")
                || word.equals("bigger")) return "size";
        if (word.equals("sound") || word.equals("buzz")
                || word.equals("haptic")) return "vibration";
        if (word.equals("faces")) return "emoji";
        if (word.equals("private") || word.equals("privacy"))
            return "incognito";
        return null;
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
        for (String word : q.split("\\s+")) {
            if (hay.contains(word)) continue;
            String alias = aliasFor(word);
            if (alias == null || !hay.contains(alias)) return false;
        }
        return true;
    }
}
