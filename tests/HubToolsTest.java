import com.sleekkeyboard.app.HubTools;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class HubToolsTest {
    static int passed = 0;
    static void ok(boolean cond, String name) {
        if (!cond) throw new AssertionError("FAIL: " + name);
        passed++;
    }
    static HubTools.Clip c(String t, long at, boolean pin) {
        return new HubTools.Clip(t, at, pin);
    }
    static List<String> texts(List<HubTools.Clip> in) {
        List<String> out = new ArrayList<>();
        for (HubTools.Clip c : in) out.add(c.text);
        return out;
    }
    public static void main(String[] args) {
        long now = 100L * 3600000L;
        // toolbar migration
        ok(HubTools.toolbarMode(null) == 2, "absent style defaults to gboard strip");
        ok(HubTools.toolbarMode(0) == 0, "stored hub stays hub");
        ok(HubTools.toolbarMode(1) == 1, "stored legacy stays legacy");
        ok(HubTools.toolbarMode(7) == 2, "garbage style defaults to gboard strip");
        ok(HubTools.toolbarMode(2) == 2, "stored gboard strip stays");
        ok(HubTools.hubPosition(null) == 0, "hub side default left");
        ok(HubTools.hubPosition(1) == 1, "hub side right");
        ok(HubTools.hubPosition(9) == 0, "hub side garbage left");

        // retention choices
        ok(HubTools.retentionIndex(1) == 0, "retention 1h");
        ok(HubTools.retentionIndex(24) == 1, "retention 24h");
        ok(HubTools.retentionIndex(100) == 2, "legacy 100h nearest 7d");
        ok(HubTools.retentionIndex(720) == 3, "retention 30d");
        ok(HubTools.retentionIndex(0) == 4, "retention forever");
        ok(HubTools.clampClipLimit(1) == 5, "clip limit floor");
        ok(HubTools.clampClipLimit(500) == 100, "clip limit cap");
        ok(HubTools.clampPinnedLimit(-1) == 0, "pinned limit floor");
        ok(HubTools.clampPinnedLimit(99) == 50, "pinned limit cap");

        // expiry: exactly at cutoff stays, older goes, pins exempt
        List<HubTools.Clip> in = Arrays.asList(
                c("fresh", now, false),
                c("edge", now - 24L * 3600000L, false),
                c("stale", now - 24L * 3600000L - 1, false),
                c("oldpin", now - 999L * 3600000L, true));
        List<HubTools.Clip> out = HubTools.pruneClips(in, now, 24, 20, 20, true);
        ok(texts(out).equals(Arrays.asList("fresh", "edge", "oldpin")),
                "expiry boundary + pin exempt");
        out = HubTools.pruneClips(in, now, 24, 20, 20, false);
        ok(out.size() == 4, "auto-delete off keeps expired");
        out = HubTools.pruneClips(in, now, 0, 20, 20, true);
        ok(out.size() == 4, "forever keeps everything");

        // history cap: oldest unpinned dropped, pins don't eat the cap
        in = new ArrayList<>();
        in.add(c("pin", now, true));
        for (int i = 0; i < 8; i++) in.add(c("h" + i, now - i, false));
        out = HubTools.pruneClips(in, now, 0, 5, 20, true);
        ok(out.size() == 6 && out.get(0).pinned
                && texts(out).contains("h4") && !texts(out).contains("h5"),
                "history cap excludes pins");

        // pinned cap demotes extra pins to history rules
        in = Arrays.asList(c("p1", now, true), c("p2", now, true),
                c("p3", now, true));
        out = HubTools.pruneClips(in, now, 0, 20, 2, true);
        ok(out.size() == 3 && out.get(0).pinned && out.get(1).pinned
                && !out.get(2).pinned, "pinned cap demotes oldest pin");
        out = HubTools.pruneClips(in, now, 0, 20, 0, true);
        ok(out.size() == 3 && !out.get(0).pinned, "pinned cap zero demotes all");

        // duplicates collapse, pinned copy wins
        in = Arrays.asList(c("dup", now, false), c("dup", now - 5, true),
                c("dup", now - 9, false));
        out = HubTools.pruneClips(in, now, 0, 20, 20, true);
        ok(out.size() == 1 && out.get(0).pinned, "duplicate pinned wins");
        in = Arrays.asList(c("a", now, false), c("a", now - 5, false));
        out = HubTools.pruneClips(in, now, 0, 20, 20, true);
        ok(out.size() == 1 && out.get(0).at == now, "duplicate newest wins");

        // garbage input
        ok(HubTools.pruneClips(null, now, 24, 20, 20, true).isEmpty(),
                "null clips");
        in = Arrays.asList(null, c("", now, false), c("  ", now, false),
                c("real", now, false));
        ok(HubTools.pruneClips(in, now, 0, 20, 20, true).size() == 1,
                "blank clips dropped");

        // search + age
        in = Arrays.asList(c("Hello World", now, false),
                c("goodbye", now, true));
        ok(HubTools.searchClips(in, "hello").size() == 1, "clip search case");
        ok(HubTools.searchClips(in, "").size() == 2, "clip search empty");
        ok(HubTools.searchClips(in, "zzz").isEmpty(), "clip search miss");
        ok(HubTools.clipAge(now, now).equals("now"), "age now");
        ok(HubTools.clipAge(now - 5 * 60000L, now).equals("5m"), "age minutes");
        ok(HubTools.clipAge(now - 3 * 3600000L, now).equals("3h"), "age hours");
        ok(HubTools.clipAge(now - 2 * 86400000L, now).equals("2d"), "age days");
        ok(HubTools.clipAge(0, now).equals("old"), "age unknown");

        // emoji recents / search / skin tone
        List<String> rec = HubTools.pushRecent(
                Arrays.asList("🔥", "😂", "❤️"), "😂", 3);
        ok(rec.equals(Arrays.asList("😂", "🔥", "❤️")), "recent move to front");
        rec = HubTools.pushRecent(rec, "👍", 3);
        ok(rec.equals(Arrays.asList("👍", "😂", "🔥")), "recent cap");
        String[][] entries = {{"🔥", "fire hot"}, {"😂", "laugh funny"},
                {"🔥", "fire again"}, {null, "x"}, {"⭐", null}};
        ok(HubTools.searchEmoji(entries, "fire").equals(Arrays.asList("🔥")),
                "emoji search dedupes");
        ok(HubTools.searchEmoji(entries, "funny").size() == 1, "emoji search hit");
        ok(HubTools.searchEmoji(entries, "zzz").isEmpty(), "emoji search miss");
        ok(HubTools.applySkinTone("👍", 0).equals("👍"), "tone default");
        ok(HubTools.applySkinTone("👍", 3).equals("👍\uD83C\uDFFD"), "tone applied");
        ok(HubTools.applySkinTone("🔥", 3).equals("🔥"), "tone skipped fire");
        ok(HubTools.applySkinTone("❤️", 3).equals("❤️"), "tone skipped heart");
        ok(HubTools.applySkinTone(null, 3) == null, "tone null safe");

        // paging / tabs
        ok(HubTools.pageCount(0, 3) == 1, "pages empty");
        ok(HubTools.pageCount(7, 3) == 3, "pages ceil");
        ok(HubTools.clampPage(9, 7, 3) == 2, "page clamp high");
        ok(HubTools.clampPage(-2, 7, 3) == 0, "page clamp low");
        ok(HubTools.clampHubTab(9) == 4 && HubTools.clampHubTab(-1) == 0,
                "hub tab clamp");

        System.out.println("HubToolsTest: " + passed + "/" + passed + " passed");
    }
}
