package com.sleekkeyboard.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure hub logic: clipboard retention/count pruning, toolbar-mode
 * migration, emoji recents/search/skin tone, and panel paging.
 * No Android types, so all of it is unit-testable off-device.
 */
public final class HubTools {
    private HubTools() {}

    // ---------- toolbar mode ----------
    public static final int TOOLBAR_HUB = 0, TOOLBAR_LEGACY = 1,
            TOOLBAR_GBOARD = 2;
    /**
     * Stored toolbarStyle wins (hub / pinned / Gboard strip). Absent
     * or garbage defaults to the Gboard-style suggestion strip
     * (v0.17.1 direction); hub and pinned stay one setting away and
     * their prefs are never rewritten by the default change.
     */
    public static int toolbarMode(Integer stored) {
        if (stored != null && (stored == TOOLBAR_HUB
                || stored == TOOLBAR_LEGACY)) return stored;
        return TOOLBAR_GBOARD;
    }
    public static int hubPosition(Integer stored) {
        return stored != null && stored == 1 ? 1 : 0; // 0 left, 1 right
    }

    // ---------- clipboard ----------
    public static final class Clip {
        public final String text;
        public final long at;
        public final boolean pinned;
        public Clip(String text, long at, boolean pinned) {
            this.text = text; this.at = at; this.pinned = pinned;
        }
    }

    /** Retention choices in hours; 0 = forever. */
    public static final int[] RETENTION_HOURS = {1, 24, 168, 720, 0};
    public static final String[] RETENTION_NAMES =
            {"1 hour", "24 hours", "7 days", "30 days", "forever"};
    /** Nearest retention choice for a stored hour value (legacy slider). */
    public static int retentionIndex(int hours) {
        if (hours <= 0) return RETENTION_HOURS.length - 1;
        int best = 0;
        for (int i = 0; i < RETENTION_HOURS.length - 1; i++)
            if (Math.abs(RETENTION_HOURS[i] - hours)
                    < Math.abs(RETENTION_HOURS[best] - hours)) best = i;
        return best;
    }
    public static int clampClipLimit(int v) {
        return Math.max(5, Math.min(100, v));
    }
    public static int clampPinnedLimit(int v) {
        return Math.max(0, Math.min(50, v));
    }

    /**
     * Prune history to the rules, newest-first input:
     * - expired unpinned clips go (only when autoDelete is on and
     *   retention is finite); a clip exactly at the cutoff stays.
     * - pinned clips never expire; they are capped separately and do
     *   not eat the history limit. Pins past the pinned cap are
     *   demoted back to history (then subject to history rules).
     * - duplicates collapse to the newest copy; a pinned duplicate
     *   wins over an unpinned one.
     * - unpinned history is capped at limit, oldest dropped first.
     */
    public static List<Clip> pruneClips(List<Clip> in, long now,
            int retentionHours, int limit, int pinnedLimit,
            boolean autoDelete) {
        List<Clip> out = new ArrayList<>();
        if (in == null) return out;
        limit = clampClipLimit(limit);
        pinnedLimit = clampPinnedLimit(pinnedLimit);
        long cutoff = retentionHours > 0
                ? now - retentionHours * 3600000L : Long.MIN_VALUE;
        int pins = 0, history = 0;
        for (Clip c : in) {
            if (c == null || c.text == null || c.text.trim().isEmpty()) continue;
            int dup = -1;
            for (int i = 0; i < out.size(); i++)
                if (out.get(i).text.equals(c.text)) { dup = i; break; }
            if (dup >= 0) {
                // Keep the pinned copy if either is pinned.
                if (c.pinned && !out.get(dup).pinned) {
                    Clip old = out.remove(dup);
                    if (old.pinned) pins--; else history--;
                } else continue;
            }
            boolean pinned = c.pinned && pins < pinnedLimit;
            if (!pinned) {
                if (autoDelete && retentionHours > 0 && c.at < cutoff) continue;
                if (history >= limit) continue;
                history++;
            } else pins++;
            out.add(new Clip(c.text, c.at, pinned));
        }
        return out;
    }

    public static List<Clip> searchClips(List<Clip> in, String query) {
        List<Clip> out = new ArrayList<>();
        if (in == null) return out;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        for (Clip c : in) {
            if (c == null) continue;
            if (q.isEmpty() || c.text.toLowerCase(Locale.US).contains(q))
                out.add(c);
        }
        return out;
    }

    /** Short human age: "now", "5m", "3h", "2d", "old". */
    public static String clipAge(long at, long now) {
        if (at <= 0) return "old";
        long s = Math.max(0, (now - at) / 1000L);
        if (s < 60) return "now";
        if (s < 3600) return (s / 60) + "m";
        if (s < 86400) return (s / 3600) + "h";
        if (s < 86400L * 30) return (s / 86400) + "d";
        return "old";
    }

    // ---------- emoji ----------
    /** Move-to-front recents, deduped, capped. */
    public static List<String> pushRecent(List<String> recents, String emoji,
            int cap) {
        List<String> out = new ArrayList<>();
        if (emoji != null && !emoji.isEmpty()) out.add(emoji);
        if (recents != null)
            for (String e : recents)
                if (e != null && !e.isEmpty() && !out.contains(e)) out.add(e);
        while (out.size() > Math.max(1, cap)) out.remove(out.size() - 1);
        return out;
    }

    /** Keyword search over "emoji keywords" entries. */
    public static List<String> searchEmoji(String[][] entries, String query) {
        List<String> out = new ArrayList<>();
        if (entries == null) return out;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        for (String[] e : entries) {
            if (e == null || e.length == 0 || e[0] == null) continue;
            if (q.isEmpty() || (e.length > 1 && e[1] != null
                    && e[1].toLowerCase(Locale.US).contains(q)))
                if (!out.contains(e[0])) out.add(e[0]);
        }
        return out;
    }

    public static final String[] SKIN_TONES =
            {"", "\uD83C\uDFFB", "\uD83C\uDFFC", "\uD83C\uDFFD",
             "\uD83C\uDFFE", "\uD83C\uDFFF"};
    private static final String TONEABLE =
            "👍👎👏🙏💪👋✋👌✌️🤞🤟🤘👈👉👆👇☝️✊👊🖐️🖖🤙🙌👐🤲🧑👨👩👦👧👶🧒👴👵💁🙋🙇🤦🤷";
    /** Append a skin-tone modifier where the base emoji supports it. */
    public static String applySkinTone(String emoji, int tone) {
        if (emoji == null || tone <= 0 || tone >= SKIN_TONES.length)
            return emoji;
        String base = emoji.replace("\uFE0F", "");
        // Only single-codepoint bases take a modifier cleanly here.
        if (base.codePointCount(0, base.length()) != 1) return emoji;
        if (!TONEABLE.contains(base)) return emoji;
        return base + SKIN_TONES[tone];
    }

    // ---------- panel paging ----------
    public static int pageCount(int items, int perPage) {
        if (perPage <= 0) return 1;
        return Math.max(1, (Math.max(0, items) + perPage - 1) / perPage);
    }
    public static int clampPage(int page, int items, int perPage) {
        return Math.max(0, Math.min(pageCount(items, perPage) - 1, page));
    }
    /** Hub tab index, clamped to Clipboard/Emoji/Snippets/Tools/Settings. */
    public static int clampHubTab(int tab) {
        return Math.max(0, Math.min(4, tab));
    }
}
