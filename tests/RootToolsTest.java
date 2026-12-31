import com.sleekkeyboard.app.RootTools;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Off-device logic tests for RootTools. Run with scripts/test-root-tools.sh. */
public class RootToolsTest {
    static int checks = 0;

    static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError("FAILED: " + name);
        System.out.println("ok - " + name);
    }

    static void expectReject(Runnable r, String name) {
        checks++;
        try {
            r.run();
        } catch (IllegalArgumentException expected) {
            System.out.println("ok - " + name);
            return;
        }
        throw new AssertionError("FAILED (accepted bad input): " + name);
    }

    static byte[] zipOf(String[][] entries) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            for (String[] e : entries) {
                zos.putNextEntry(new ZipEntry(e[0]));
                zos.write(e[1].getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        return out.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        // --- validation / command builders ---
        check(RootTools.validPackage("com.google.android.inputmethod.latin"), "valid package");
        check(!RootTools.validPackage("com.example; rm -rf /"), "shell injection package rejected");
        check(!RootTools.validPackage("com.example$(id)"), "command substitution package rejected");
        check(!RootTools.validPackage("single"), "single-segment package rejected");
        check(!RootTools.validPackage("com..example"), "empty segment package rejected");
        check(RootTools.validComponent("com.sleekkeyboard.app/.SleekImeService"), "valid component");
        check(RootTools.validComponent("com.example.kb/com.example.kb.Ime"), "valid full component");
        check(!RootTools.validComponent("com.example.kb/.Ime; reboot"), "injection component rejected");
        check(!RootTools.validComponent("com.example.kb/.Ime`id`"), "backtick component rejected");
        check(RootTools.validModuleId("rboard-themes"), "valid module id");
        check(!RootTools.validModuleId("../magisk"), "traversal module id rejected");
        check(!RootTools.validModuleId("a/b"), "slash module id rejected");
        check(!RootTools.validModuleId("a;touch"), "injection module id rejected");
        check(RootTools.cmdImeSet("com.sleekkeyboard.app/.SleekImeService")
                .equals("ime enable com.sleekkeyboard.app/.SleekImeService && ime set com.sleekkeyboard.app/.SleekImeService"),
                "ime set command exact");
        check(RootTools.cmdClearCache("com.example.kb").contains("--cache-only"), "clear is cache-only");
        expectReject(() -> RootTools.cmdForceStop("com.example;id"), "force-stop rejects injection");
        expectReject(() -> RootTools.cmdModuleEnabled("../../etc", false), "module toggle rejects traversal");
        expectReject(() -> RootTools.cmdCopyThemeToCache("/etc/passwd",
                "/data/user/0/com.sleekkeyboard.app/cache/root-theme.zip"), "theme copy rejects non-theme path");
        expectReject(() -> RootTools.cmdCopyThemeToCache("/system/etc/gboard_themes/a.zip",
                "/data/user/0/com.other.app/cache/x.zip"), "theme copy rejects foreign cache");
        check(RootTools.validThemePath("/system/etc/gboard_themes/Midnight.zip"), "system theme path ok");
        check(RootTools.validThemePath("/data/adb/modules/rboard-themes/system/etc/gboard_themes/A B.zip"),
                "module theme path ok");
        check(!RootTools.validThemePath("/system/etc/gboard_themes/a.zip;id"), "theme path injection rejected");

        // --- root status / module parsing ---
        RootTools.RootStatus st = RootTools.parseRootStatus(
                "__ID__\nuid=0(root) gid=0(root)\n__SELINUX__\nEnforcing\n" +
                "__MAGISK__\n/sbin/magisk\n31.1:MAGISK\n31.1\n__KERNELSU__\n__APATCH__\n__MODULES__\n9\n__END__");
        check(st.rootOk && st.manager.equals("Magisk") && st.selinux.equals("Enforcing")
                && st.moduleCount == 9, "root status parse");
        RootTools.RootStatus denied = RootTools.parseRootStatus("__ID__\nuid=10123(u0_a123)\n");
        check(!denied.rootOk, "non-root uid detected");

        String inventory =
                "===MODULE===\ndir=emoji-pack\ndisabled=0\nremove=0\nid=emoji-pack\nname=Emoji Pack\nversion=1.2\ndescription=New emoji font\n" +
                "===MODULE===\ndir=vector\ndisabled=0\nremove=0\nid=vector\nname=Vector\ndescription=LSPosed framework\n" +
                "===MODULE===\ndir=bad;id\ndisabled=0\nremove=0\nname=Evil\n" +
                "===MODULE===\ndir=fonty\ndisabled=1\nremove=0\nid=fonty\nname=Fonty\ndescription=A font\n";
        List<RootTools.ModuleInfo> modules = RootTools.parseModuleInventory(inventory);
        check(modules.size() == 3, "module inventory drops invalid id");
        check(modules.get(0).relevant, "relevant modules sort first");
        boolean vectorCritical = false, fontyDisabled = false;
        for (RootTools.ModuleInfo m : modules) {
            if (m.id.equals("vector")) vectorCritical = m.critical;
            if (m.id.equals("fonty")) fontyDisabled = m.disabled && m.relevant;
        }
        check(vectorCritical, "vector flagged critical");
        check(fontyDisabled, "disabled font module parsed");

        // --- IME list + rules + debounce ---
        List<String> enabled = RootTools.parseEnabledImes(
                "com.sleekkeyboard.app/.SleekImeService;123:com.example.kb/.Ime:bad;injection");
        check(enabled.size() == 2 && enabled.get(0).contains("sleekkeyboard"), "enabled ime parse");
        List<RootTools.Rule> rules = RootTools.parseRules(
                "com.example.chat\tcom.example.kb/.Ime\n" +
                "bad;pkg\tcom.example.kb/.Ime\n" +
                "com.example.chat\tcom.sleekkeyboard.app/.SleekImeService\n");
        check(rules.size() == 1 && rules.get(0).imeComponent.contains("sleekkeyboard"),
                "rules dedupe + validate");
        check(RootTools.ruleTarget(rules, "com.example.chat", "")
                .contains("sleekkeyboard"), "rule target hit");
        check(RootTools.ruleTarget(rules, "com.other.app", "com.example.kb/.Ime")
                .equals("com.example.kb/.Ime"), "rule fallback");
        check(RootTools.ruleTarget(rules, "com.other.app", "junk").isEmpty(), "bad fallback ignored");
        String encodedRules = RootTools.encodeRules(rules);
        check(RootTools.parseRules(encodedRules).size() == 1, "rules round-trip");

        RootTools.ForegroundDebouncer debouncer = new RootTools.ForegroundDebouncer(700);
        check(debouncer.accept("com.example.chat", 0) == null, "debounce first sighting waits");
        check(debouncer.accept("com.example.chat", 400) == null, "debounce holds");
        check("com.example.chat".equals(debouncer.accept("com.example.chat", 800)), "debounce fires once stable");
        check(debouncer.accept("com.example.chat", 2000) == null, "debounce does not refire same app");
        check(debouncer.accept("com.example.mail", 2100) == null, "debounce new app waits");
        check(debouncer.accept("com.example.chat", 2200) == null, "debounce flap resets");
        check(debouncer.accept("not a package", 3000) == null, "debounce rejects junk");

        // --- theme parsing ---
        String css = ".keyboard { background-color: #101018; color: #eeeeee; }\n" +
                ".key { background-color: #23232e; color: #f5f5f5; }\n" +
                ".key.enter { background-color: #7c5cff; color: #ffffff; }\n" +
                ".suggestion { color: #9a9aad; }\n" +
                ".toolbar { background-color: #1a1a24; }\n";
        byte[] themeZip = zipOf(new String[][]{
                {"metadata.json", "{\"name\":\"Midnight Test\",\"id\":\"midnight\"}"},
                {"theme.css", css},
                {"preview.png", "not really a png"}
        });
        RootTools.ThemeParseResult parsed = RootTools.parseThemeZip(
                new ByteArrayInputStream(themeZip), "midnight.zip");
        check(parsed.themes.size() == 1, "theme zip parses");
        RootTools.ThemeCandidate theme = parsed.themes.get(0);
        check(theme.name.equals("Midnight Test"), "theme name from metadata");
        check(theme.colors[0] == 0xFF101018, "theme bg from keyboard selector");
        check(theme.colors[1] == 0xFF23232E, "theme key from key selector");
        check(theme.colors[5] == 0xFF7C5CFF || theme.colors[2] == 0xFF7C5CFF,
                "theme accent/special from enter key");

        byte[] pack = zipOf(new String[][]{{"inner.zip", new String(themeZip, StandardCharsets.ISO_8859_1)}});
        // Rebuild pack properly with binary nested zip.
        ByteArrayOutputStream packOut = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(packOut)) {
            zos.putNextEntry(new ZipEntry("inner.zip"));
            zos.write(themeZip);
            zos.closeEntry();
        }
        RootTools.ThemeParseResult packParsed = RootTools.parseThemeZip(
                new ByteArrayInputStream(packOut.toByteArray()), "pack.pack");
        check(packParsed.themes.size() == 1, "theme pack nested zip parses");

        byte[] imageOnly = zipOf(new String[][]{{"bg.png", "pngbytes"}});
        RootTools.ThemeParseResult unsupported = RootTools.parseThemeZip(
                new ByteArrayInputStream(imageOnly), "image.zip");
        check(unsupported.themes.isEmpty() && !unsupported.unsupported.isEmpty(),
                "image-only theme honestly unsupported");
        RootTools.ThemeParseResult garbage = RootTools.parseThemeZip(
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), "junk.zip");
        check(garbage.themes.isEmpty() && !garbage.unsupported.isEmpty(), "garbage theme unsupported");

        String customEncoded = RootTools.encodeCustomThemes(parsed.themes);
        List<RootTools.ThemeCandidate> customBack = RootTools.parseCustomThemes(customEncoded);
        check(customBack.size() == 1 && Arrays.equals(customBack.get(0).colors, theme.colors),
                "custom theme storage round-trip");

        // --- dictionary parse + merge ---
        List<RootTools.DictEntry> entries = RootTools.parseDictionaryText(
                "# Gboard Dictionary version:1\n" +
                "addr\tExample City, ST\ten-US\n" +
                "nihao\t你好\tzh-CN\n" +
                "sleekboard\n" +
                "\n");
        check(entries.size() == 3, "gboard dictionary text parse");
        check(entries.get(0).shortcut.equals("addr") && entries.get(0).word.equals("Example City, ST"),
                "dictionary shortcut/word order");
        RootTools.DictMergeResult merged = RootTools.mergeDictionary(
                "sleekboard:50,hello:10", ";ty=thank you", entries);
        check(merged.userDict.contains("sleekboard:50"), "merge keeps existing counts");
        check(merged.userDict.contains("example:99"), "merge adds phrase words");
        check(merged.addedShortcuts == 2 && merged.snippets.contains(";addr=Example City, ST"),
                "merge adds shortcut snippet");
        check(merged.skippedWords >= 1, "merge counts duplicates as skipped");
        RootTools.DictMergeResult mergedAgain = RootTools.mergeDictionary(
                merged.userDict, merged.snippets, entries);
        check(mergedAgain.addedWords == 0 && mergedAgain.addedShortcuts == 0,
                "merge is idempotent");

        byte[] dictZip = zipOf(new String[][]{
                {"dictionary.txt", "omw\ton my way\ten-US\nphantom\n"}});
        List<RootTools.DictEntry> dictZipEntries = RootTools.parseDictionaryZip(
                new ByteArrayInputStream(dictZip));
        check(dictZipEntries.size() == 2, "dictionary zip parse");

        // --- backup round-trip + exclusions ---
        Map<String, Object> prefs = new LinkedHashMap<>();
        prefs.put("theme", 3);
        prefs.put("patch_autocorrect", true);
        prefs.put("spacebarText", "sleek \"board\"\nline2");
        prefs.put("customThemes", customEncoded);
        prefs.put("rootRules", encodedRules);
        prefs.put("clipHistory", "secret clip");
        prefs.put("rootEnabled", true);
        prefs.put("rootWatcher", true);
        String backup = RootTools.encodeBackup(prefs);
        check(!backup.contains("secret clip"), "backup excludes clipboard history");
        check(!backup.contains("rootEnabled"), "backup excludes root enable state");
        Map<String, Object> restored = RootTools.decodeBackup(backup);
        check(Integer.valueOf(3).equals(restored.get("theme")), "backup int round-trip");
        check(Boolean.TRUE.equals(restored.get("patch_autocorrect")), "backup boolean round-trip");
        check("sleek \"board\"\nline2".equals(restored.get("spacebarText")), "backup string escapes round-trip");
        check(!restored.containsKey("clipHistory") && !restored.containsKey("rootWatcher"),
                "backup restore cannot enable root/watcher");
        boolean rejected = false;
        try { RootTools.decodeBackup("{\"format\":\"nope\",\"prefs\":{}}"); }
        catch (Exception e) { rejected = true; }
        check(rejected, "foreign backup rejected");

        // --- system module zip contents ---
        ByteArrayOutputStream moduleZip = new ByteArrayOutputStream();
        RootTools.writeSystemModuleZip(moduleZip,
                new ByteArrayInputStream("FAKEAPK".getBytes(StandardCharsets.UTF_8)),
                "0.15.1", 17);
        Set<String> names = new HashSet<>();
        String moduleProp = "", readme = "";
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(moduleZip.toByteArray()))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                names.add(e.getName());
                byte[] data = RootTools.readCapped(zis, 1024 * 1024);
                if (e.getName().equals("module.prop")) moduleProp = new String(data, StandardCharsets.UTF_8);
                if (e.getName().equals("README.txt")) readme = new String(data, StandardCharsets.UTF_8);
                if (e.getName().endsWith(".apk"))
                    check(new String(data, StandardCharsets.UTF_8).equals("FAKEAPK"), "module zip carries apk bytes");
            }
        }
        check(names.contains("module.prop") && names.contains("customize.sh")
                && names.contains("META-INF/com/google/android/update-binary")
                && names.contains("META-INF/com/google/android/updater-script")
                && names.contains("system/priv-app/SleekBoard/SleekBoard.apk"),
                "module zip structure complete");
        check(moduleProp.contains("id=sleekboard_system") && moduleProp.contains("author=Cali")
                && moduleProp.contains("versionCode=17"), "module.prop correct");
        check(readme.contains("Rollback") && readme.contains("Direct Boot"),
                "module readme has rollback + direct boot note");

        check(RootTools.decodeBackup(RootTools.encodeBackup(new LinkedHashMap<>())).size() == 1,
                "empty fresh-install backup still valid");
        check(RootTools.cmdCopyDictionaryDb(0,
                "/data/user/0/com.sleekkeyboard.app/cache/root-dictionary-0.db").contains("-wal"),
                "dictionary copy includes WAL sidecar");

        // --- v0.15.1 root-tab crash regression: hostile cached state ---
        // The Root page re-parses cached root data on every open. None
        // of these may throw, whatever a previous build/backup left.
        check(RootTools.parseModuleInventory(null).isEmpty(), "module cache null safe");
        check(RootTools.parseModuleInventory("===MODULE===\ndir=../../etc\nname=x").isEmpty(),
                "module cache traversal id dropped");
        check(RootTools.parseModuleInventory("garbage\n===MODULE===\n===MODULE===\ndir=ok_mod\ndescription="
                + "x".repeat(5000)).size() == 1, "module cache huge description capped");
        check(RootTools.parseRules(null).isEmpty(), "rules null safe");
        check(RootTools.parseRules("no-tab-here\n\t\ncom.example.app\tnot a component").isEmpty(),
                "rules garbage dropped");
        check(RootTools.parseCustomThemes(null).isEmpty(), "custom themes null safe");
        check(RootTools.parseCustomThemes("x\t#ZZZ,#000000,#000000,#000000,#000000,#000000").isEmpty(),
                "custom theme bad color dropped");
        check(RootTools.parseCustomThemes("x\t#FF000000,#FF000000").isEmpty(),
                "custom theme short color list dropped");
        check(RootTools.parseEnabledImes(null).isEmpty(), "enabled imes null safe");
        check(RootTools.parseEnabledImes(";;;::com.example/.Ime;0:").size() == 1,
                "enabled imes subtype suffix parsed");
        check(RootTools.parseRootStatus(null).rootOk == false, "root status null safe");
        check(RootTools.parseRootStatus("__ID__\nuid=0(root)").rootOk, "granted uid 0 parsed");
        check(RootTools.parseRootStatus("Permission denied").rootOk == false, "denied su parsed");
        check(!RootTools.validThemePath("/system/etc/gboard_themes/../../etc/passwd.zip"),
                "theme path traversal rejected");

        System.out.println("\nALL " + checks + " CHECKS PASSED");
    }
}
