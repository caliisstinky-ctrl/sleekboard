package com.sleekkeyboard.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;
import java.util.zip.*;

/**
 * Root helpers with a deliberately tiny surface area.
 *
 * Nothing in here accepts a user-typed shell command. Every command is
 * built from a fixed template plus an identifier that was either
 * enumerated by Android or passed a strict pattern check. This class is
 * mostly pure Java so the parsers/builders can be tested off-device.
 */
public final class RootTools {
    private RootTools() {}

    // ------------------------------------------------------------------
    // Validation + fixed command builders
    // ------------------------------------------------------------------
    private static final Pattern PACKAGE_RE =
            Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$");
    private static final Pattern COMPONENT_RE =
            Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+/" +
                    "(\\.?[a-zA-Z_$][a-zA-Z0-9_$]*)(\\.[a-zA-Z_$][a-zA-Z0-9_$]*)*$");
    private static final Pattern MODULE_RE =
            Pattern.compile("^[a-zA-Z][a-zA-Z0-9._-]{0,127}$");
    private static final Pattern THEME_PATH_RE = Pattern.compile(
            "^/(system|product|system/product|vendor|odm)/etc/gboard_themes/[A-Za-z0-9._+ -]+\\.zip$" +
            "|^/data/adb/modules/[a-zA-Z][a-zA-Z0-9._-]*/system/(product/)?etc/gboard_themes/[A-Za-z0-9._+ -]+\\.zip$" +
            "|^/data/user/0/com\\.google\\.android\\.inputmethod\\.latin/files/themes/[A-Za-z0-9._+ -]+\\.zip$" +
            "|^/data/data/com\\.google\\.android\\.inputmethod\\.latin/files/themes/[A-Za-z0-9._+ -]+\\.zip$");

    public static boolean validPackage(String s) {
        return s != null && s.length() <= 255 && PACKAGE_RE.matcher(s).matches();
    }

    public static boolean validComponent(String s) {
        if (s == null || s.length() > 512 || !COMPONENT_RE.matcher(s).matches()) return false;
        String pkg = s.substring(0, s.indexOf('/'));
        return validPackage(pkg);
    }

    public static boolean validModuleId(String s) {
        return s != null && MODULE_RE.matcher(s).matches()
                && !s.contains("..") && !s.equals(".") && !s.equals("..");
    }

    public static boolean validThemePath(String s) {
        return s != null && s.length() <= 512 && THEME_PATH_RE.matcher(s).matches()
                && !s.contains("..") && !s.contains("'") && !s.contains("\n");
    }

    private static String needPackage(String pkg) {
        if (!validPackage(pkg)) throw new IllegalArgumentException("bad package name");
        return pkg;
    }

    private static String needComponent(String component) {
        if (!validComponent(component)) throw new IllegalArgumentException("bad keyboard component");
        return component;
    }

    private static String needModule(String id) {
        if (!validModuleId(id)) throw new IllegalArgumentException("bad module id");
        return id;
    }

    public static String cmdImeEnable(String component) {
        return "ime enable " + needComponent(component);
    }

    public static String cmdImeSet(String component) {
        String c = needComponent(component);
        return "ime enable " + c + " && ime set " + c;
    }

    public static String cmdForceStop(String pkg) {
        return "am force-stop " + needPackage(pkg);
    }

    public static String cmdClearCache(String pkg) {
        // Cache only. There is intentionally no clear-data builder.
        return "pm clear --cache-only " + needPackage(pkg);
    }

    public static String cmdPackageEnabled(String pkg, boolean enabled) {
        return "pm " + (enabled ? "enable " : "disable ") + needPackage(pkg);
    }

    public static String cmdModuleEnabled(String id, boolean enabled) {
        String m = needModule(id);
        return enabled
                ? "rm -f /data/adb/modules/" + m + "/disable"
                : "touch /data/adb/modules/" + m + "/disable";
    }

    /** Fixed root-status probe. No caller-controlled text. */
    public static String cmdRootStatus() {
        return "echo __ID__; id; echo __SELINUX__; getenforce 2>/dev/null; " +
                "echo __MAGISK__; command -v magisk 2>/dev/null; magisk -v 2>/dev/null; magisk --version 2>/dev/null; " +
                "echo __KERNELSU__; command -v ksud 2>/dev/null; ksud --version 2>/dev/null; " +
                "echo __APATCH__; command -v apd 2>/dev/null; apd --version 2>/dev/null; " +
                "echo __MODULES__; ls -1 /data/adb/modules 2>/dev/null | wc -l; " +
                "echo __END__";
    }

    /** Fixed module inventory command. module.prop is data, never executed. */
    public static String cmdModuleInventory() {
        return "for d in /data/adb/modules/*; do [ -d \"$d\" ] || continue; " +
                "echo ===MODULE===; echo \"dir=$(basename \"$d\")\"; " +
                "if [ -f \"$d/disable\" ]; then echo disabled=1; else echo disabled=0; fi; " +
                "if [ -f \"$d/remove\" ]; then echo remove=1; else echo remove=0; fi; " +
                "cat \"$d/module.prop\" 2>/dev/null; echo; done";
    }

    /** Fixed theme locations only. Returns paths, one per line. */
    public static String cmdThemeScan() {
        return "for d in /system/etc/gboard_themes /product/etc/gboard_themes " +
                "/system/product/etc/gboard_themes /vendor/etc/gboard_themes /odm/etc/gboard_themes " +
                "/data/user/0/com.google.android.inputmethod.latin/files/themes " +
                "/data/data/com.google.android.inputmethod.latin/files/themes; do " +
                "[ -d \"$d\" ] && ls -1 \"$d\"/*.zip 2>/dev/null; done; " +
                "ls -1 /data/adb/modules/*/system/etc/gboard_themes/*.zip " +
                "/data/adb/modules/*/system/product/etc/gboard_themes/*.zip 2>/dev/null; true";
    }

    /**
     * Copy one already-validated theme zip into SleekBoard's cache.
     * The destination is supplied by Android (getCacheDir), then checked
     * to be inside this app's own cache before use.
     */
    public static String cmdCopyThemeToCache(String sourcePath, String cacheFile) {
        if (!validThemePath(sourcePath)) throw new IllegalArgumentException("bad theme path");
        if (!validOwnCacheFile(cacheFile)) throw new IllegalArgumentException("bad cache path");
        return "cp '" + sourcePath + "' '" + cacheFile + "' && chmod 600 '" + cacheFile + "'";
    }

    public static boolean validOwnCacheFile(String path) {
        return path != null && path.matches(
                "^/data/(user/0|data)/com\\.sleekkeyboard\\.app/cache/[A-Za-z0-9._-]+$");
    }

    /** Fixed dictionary database candidates. No learned-history/clipboard DBs. */
    public static final String[] DICTIONARY_DB_PATHS = {
            "/data/user/0/com.android.providers.userdictionary/databases/user_dict.db",
            "/data/user/0/com.google.android.inputmethod.latin/databases/PersonalDictionary.db"
    };

    public static String cmdCopyDictionaryDb(int index, String cacheFile) {
        if (index < 0 || index >= DICTIONARY_DB_PATHS.length)
            throw new IllegalArgumentException("bad dictionary source");
        if (!validOwnCacheFile(cacheFile)) throw new IllegalArgumentException("bad cache path");
        String src = DICTIONARY_DB_PATHS[index];
        // Include WAL sidecars when present so recent words are not missed.
        return "cp '" + src + "' '" + cacheFile + "' && chmod 600 '" + cacheFile + "'; " +
                "cp '" + src + "-wal' '" + cacheFile + "-wal' 2>/dev/null; " +
                "cp '" + src + "-shm' '" + cacheFile + "-shm' 2>/dev/null; " +
                "chmod 600 '" + cacheFile + "-wal' '" + cacheFile + "-shm' 2>/dev/null; true";
    }

    public static String cmdDictionaryDbPresence() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < DICTIONARY_DB_PATHS.length; i++) {
            if (i > 0) sb.append("; ");
            sb.append("if [ -f '").append(DICTIONARY_DB_PATHS[i])
                    .append("' ]; then echo ").append(i).append("=1; else echo ")
                    .append(i).append("=0; fi");
        }
        return sb.toString();
    }

    /** Optional root backup of SleekBoard's own data, cache excluded. */
    public static String cmdRootDataBackup(String cacheFile) {
        if (!validOwnCacheFile(cacheFile)) throw new IllegalArgumentException("bad cache path");
        return "rm -f /data/local/tmp/sleekboard-root-backup.tar && " +
                "tar -cf /data/local/tmp/sleekboard-root-backup.tar -C /data/user/0 " +
                "--exclude=com.sleekkeyboard.app/cache " +
                "--exclude=com.sleekkeyboard.app/code_cache " +
                "com.sleekkeyboard.app && cp /data/local/tmp/sleekboard-root-backup.tar '" +
                cacheFile + "' && chmod 600 '" + cacheFile +
                "' && rm -f /data/local/tmp/sleekboard-root-backup.tar";
    }

    // ------------------------------------------------------------------
    // Root process runner: explicit calls only, hard timeout, capped I/O
    // ------------------------------------------------------------------
    public static final class Result {
        public final boolean ok;
        public final int exitCode;
        public final String output;
        public final String error;
        public final boolean timedOut;

        Result(boolean ok, int exitCode, String output, String error, boolean timedOut) {
            this.ok = ok; this.exitCode = exitCode; this.output = output;
            this.error = error; this.timedOut = timedOut;
        }
    }

    public static Result runRoot(String command, int timeoutSeconds) {
        if (command == null || command.trim().isEmpty())
            return new Result(false, -1, "", "empty root command", false);
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            final Process proc = p;
            final StringBuilder out = new StringBuilder();
            Thread reader = new Thread(() -> {
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                    char[] buf = new char[4096];
                    int n;
                    while ((n = br.read(buf)) > 0) {
                        synchronized (out) {
                            if (out.length() < 262144) out.append(buf, 0, Math.min(n, 262144 - out.length()));
                        }
                    }
                } catch (IOException ignored) {}
            });
            reader.setDaemon(true);
            reader.start();
            boolean done = p.waitFor(Math.max(3, Math.min(60, timeoutSeconds)), TimeUnit.SECONDS);
            if (!done) {
                p.destroy();
                try { p.waitFor(2, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
                if (p.isAlive()) p.destroyForcibly();
                return new Result(false, -1, snapshot(out),
                        "root command timed out after " + timeoutSeconds + " seconds", true);
            }
            reader.join(1500);
            int code = p.exitValue();
            String output = snapshot(out).trim();
            return new Result(code == 0, code, output,
                    code == 0 ? "" : firstLine(output, "root command failed with code " + code), false);
        } catch (Exception e) {
            return new Result(false, -1, "", plainError(e), false);
        } finally {
            if (p != null && p.isAlive()) p.destroyForcibly();
        }
    }

    private static String snapshot(StringBuilder sb) {
        synchronized (sb) { return sb.toString(); }
    }

    public static String plainError(Throwable e) {
        if (e == null) return "something went wrong";
        String m = e.getMessage();
        if (m == null || m.trim().isEmpty()) m = e.getClass().getSimpleName();
        if (m.toLowerCase(Locale.US).contains("permission denied"))
            return "root was denied or is not available";
        if (m.toLowerCase(Locale.US).contains("no such file"))
            return "that file or command was not found";
        return m.trim();
    }

    public static String firstLine(String s, String fallback) {
        if (s == null || s.trim().isEmpty()) return fallback;
        String[] lines = s.trim().split("\\R");
        for (String line : lines) if (!line.trim().isEmpty()) return line.trim();
        return fallback;
    }

    // ------------------------------------------------------------------
    // Root status + module inventory parsing
    // ------------------------------------------------------------------
    public static final class RootStatus {
        public boolean rootOk;
        public String uidLine = "";
        public String selinux = "unknown";
        public String manager = "not detected";
        public String managerVersion = "";
        public int moduleCount = -1;
    }

    public static RootStatus parseRootStatus(String output) {
        RootStatus st = new RootStatus();
        if (output == null) return st;
        String section = "";
        List<String> magisk = new ArrayList<>(), ksu = new ArrayList<>(), apatch = new ArrayList<>();
        for (String raw : output.split("\\R")) {
            String line = raw.trim();
            if (line.startsWith("__") && line.endsWith("__")) { section = line; continue; }
            if (line.isEmpty()) continue;
            switch (section) {
                case "__ID__":
                    st.uidLine = line;
                    st.rootOk = line.contains("uid=0");
                    break;
                case "__SELINUX__":
                    if (line.equalsIgnoreCase("Enforcing") || line.equalsIgnoreCase("Permissive")
                            || line.equalsIgnoreCase("Disabled")) st.selinux = line;
                    break;
                case "__MAGISK__": magisk.add(line); break;
                case "__KERNELSU__": ksu.add(line); break;
                case "__APATCH__": apatch.add(line); break;
                case "__MODULES__":
                    try { st.moduleCount = Integer.parseInt(line.replaceAll("[^0-9-]", "")); }
                    catch (Exception ignored) {}
                    break;
                default: break;
            }
        }
        if (!magisk.isEmpty()) {
            st.manager = "Magisk";
            st.managerVersion = joinNonPath(magisk);
        } else if (!ksu.isEmpty()) {
            st.manager = "KernelSU";
            st.managerVersion = joinNonPath(ksu);
        } else if (!apatch.isEmpty()) {
            st.manager = "APatch";
            st.managerVersion = joinNonPath(apatch);
        }
        return st;
    }

    private static String joinNonPath(List<String> lines) {
        List<String> keep = new ArrayList<>();
        for (String s : lines) if (!s.startsWith("/") && !keep.contains(s)) keep.add(s);
        return String.join(" ", keep).trim();
    }

    public static final class ModuleInfo {
        public String id = "", name = "", version = "", author = "", description = "";
        public boolean disabled, removePending, relevant, critical;

        public String displayName() { return name.isEmpty() ? id : name; }
    }

    public static List<ModuleInfo> parseModuleInventory(String output) {
        List<ModuleInfo> list = new ArrayList<>();
        if (output == null) return list;
        ModuleInfo cur = null;
        for (String raw : output.split("\\R")) {
            String line = raw.trim();
            if (line.equals("===MODULE===")) {
                if (cur != null && validModuleId(cur.id)) list.add(cur);
                cur = new ModuleInfo();
                continue;
            }
            if (cur == null || line.isEmpty()) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim().toLowerCase(Locale.US);
            String value = line.substring(eq + 1).trim();
            switch (key) {
                case "dir": if (cur.id.isEmpty()) cur.id = value; break;
                case "id": if (validModuleId(value)) cur.id = value; break;
                case "name": cur.name = cap(value, 120); break;
                case "version": cur.version = cap(value, 60); break;
                case "author": cur.author = cap(value, 80); break;
                case "description": cur.description = cap(value, 240); break;
                case "disabled": cur.disabled = value.equals("1"); break;
                case "remove": cur.removePending = value.equals("1"); break;
                default: break;
            }
        }
        if (cur != null && validModuleId(cur.id)) list.add(cur);
        for (ModuleInfo m : list) {
            String hay = (m.id + " " + m.name + " " + m.description).toLowerCase(Locale.US);
            m.relevant = containsAny(hay, "emoji", "font", "sound", "keyboard", "gboard",
                    "rboard", "theme", "icon pack", "key press", "keypress");
            m.critical = containsAny(hay, "zygisk", "lsposed", "vector", "shamiko",
                    "hide my applist", "hidemyapplist", "hma-oss", "tricky store",
                    "play integrity", "safetynet", "riru", "kernelsu", "apatch");
        }
        list.sort((a, b) -> {
            if (a.relevant != b.relevant) return a.relevant ? -1 : 1;
            return a.displayName().compareToIgnoreCase(b.displayName());
        });
        return list;
    }

    private static boolean containsAny(String hay, String... needles) {
        for (String n : needles) if (hay.contains(n)) return true;
        return false;
    }

    private static String cap(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ------------------------------------------------------------------
    // IME helpers + per-app rules
    // ------------------------------------------------------------------
    public static List<String> parseEnabledImes(String setting) {
        List<String> out = new ArrayList<>();
        if (setting == null) return out;
        for (String part : setting.split(":")) {
            String c = part.trim();
            // Enabled setting may append ;subtype ids after the component.
            int semi = c.indexOf(';');
            if (semi >= 0) c = c.substring(0, semi);
            if (validComponent(c) && !out.contains(c)) out.add(c);
        }
        return out;
    }

    public static final class Rule {
        public String appPackage = "";
        public String imeComponent = "";
        public Rule() {}
        public Rule(String appPackage, String imeComponent) {
            this.appPackage = appPackage; this.imeComponent = imeComponent;
        }
    }

    /** Rules are stored as package<TAB>component lines; both are validated. */
    public static String encodeRules(List<Rule> rules) {
        StringBuilder sb = new StringBuilder();
        if (rules != null) for (Rule r : rules) {
            if (r == null || !validPackage(r.appPackage) || !validComponent(r.imeComponent)) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(r.appPackage).append('\t').append(r.imeComponent);
        }
        return sb.toString();
    }

    public static List<Rule> parseRules(String raw) {
        List<Rule> out = new ArrayList<>();
        if (raw == null) return out;
        for (String line : raw.split("\\R")) {
            String[] p = line.trim().split("\t", -1);
            if (p.length != 2) continue;
            if (!validPackage(p[0]) || !validComponent(p[1])) continue;
            boolean exists = false;
            for (Rule r : out) if (r.appPackage.equals(p[0])) { r.imeComponent = p[1]; exists = true; }
            if (!exists) out.add(new Rule(p[0], p[1]));
            if (out.size() >= 200) break;
        }
        return out;
    }

    public static String ruleTarget(List<Rule> rules, String appPackage, String fallback) {
        if (rules != null && validPackage(appPackage)) {
            for (Rule r : rules) if (r.appPackage.equals(appPackage)) return r.imeComponent;
        }
        return validComponent(fallback) ? fallback : "";
    }

    /** Debounces foreground-app changes so the watcher never thrashes su. */
    public static final class ForegroundDebouncer {
        private String pending = "", stable = "";
        private long pendingSince = 0;
        private final long holdMs;
        public ForegroundDebouncer(long holdMs) { this.holdMs = Math.max(0, holdMs); }

        /** Returns a package once it has stayed foreground long enough. */
        public String accept(String pkg, long nowMs) {
            if (!validPackage(pkg)) return null;
            if (pkg.equals(stable)) { pending = pkg; pendingSince = nowMs; return null; }
            if (!pkg.equals(pending)) { pending = pkg; pendingSince = nowMs; return null; }
            if (nowMs - pendingSince >= holdMs) { stable = pkg; return pkg; }
            return null;
        }

        public String stable() { return stable; }
        public void reset() { pending = ""; stable = ""; pendingSince = 0; }
    }

    // ------------------------------------------------------------------
    // Custom themes: storage format + Rboard/Gboard zip parsing
    // ------------------------------------------------------------------
    public static final class ThemeCandidate {
        public String name = "Imported theme";
        public String source = "";
        public int[] colors = new int[6]; // bg, key, special, text, muted, accent
        public String note = "";
    }

    public static final class ThemeParseResult {
        public final List<ThemeCandidate> themes = new ArrayList<>();
        public final List<String> unsupported = new ArrayList<>();
    }

    /** Custom themes persist as name<TAB>#AARRGGBB,... lines in prefs. */
    public static String encodeCustomThemes(List<ThemeCandidate> themes) {
        StringBuilder sb = new StringBuilder();
        if (themes != null) for (ThemeCandidate t : themes) {
            if (t == null || t.colors == null || t.colors.length != 6) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(sanitizeThemeName(t.name)).append('\t');
            for (int i = 0; i < 6; i++) {
                if (i > 0) sb.append(',');
                sb.append(String.format(Locale.US, "#%08X", t.colors[i]));
            }
        }
        return sb.toString();
    }

    public static List<ThemeCandidate> parseCustomThemes(String raw) {
        List<ThemeCandidate> out = new ArrayList<>();
        if (raw == null) return out;
        for (String line : raw.split("\\R")) {
            String[] p = line.split("\t", -1);
            if (p.length != 2) continue;
            String[] cols = p[1].split(",", -1);
            if (cols.length != 6) continue;
            ThemeCandidate t = new ThemeCandidate();
            t.name = sanitizeThemeName(p[0]);
            t.source = "saved in SleekBoard";
            boolean ok = true;
            for (int i = 0; i < 6; i++) {
                Integer c = parseColor(cols[i].trim());
                if (c == null) { ok = false; break; }
                t.colors[i] = c;
            }
            if (ok) out.add(t);
            if (out.size() >= 200) break;
        }
        return out;
    }

    public static String sanitizeThemeName(String name) {
        if (name == null) return "Imported theme";
        String s = name.replaceAll("[\\t\\r\\n]+", " ").trim();
        if (s.isEmpty()) s = "Imported theme";
        return cap(s, 60);
    }

    public static ThemeParseResult parseThemeZip(InputStream in, String sourceName) {
        ThemeParseResult result = new ThemeParseResult();
        try {
            byte[] all = readCapped(in, 25 * 1024 * 1024);
            parseThemeBytes(all, sourceName == null ? "theme file" : sourceName, result, 0);
        } catch (Exception e) {
            result.unsupported.add((sourceName == null ? "theme file" : sourceName) +
                    ": could not read it (" + plainError(e) + ")");
        }
        return result;
    }

    private static void parseThemeBytes(byte[] bytes, String source, ThemeParseResult result, int depth) {
        if (depth > 2) {
            result.unsupported.add(source + ": nested too deep");
            return;
        }
        String metadata = "";
        StringBuilder css = new StringBuilder();
        int entries = 0;
        boolean sawZip = false;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                sawZip = true;
                if (++entries > 300) {
                    result.unsupported.add(source + ": too many files inside");
                    return;
                }
                String name = e.getName() == null ? "" : e.getName();
                String lower = name.toLowerCase(Locale.US);
                if (e.isDirectory()) continue;
                if (lower.endsWith(".zip") || lower.endsWith(".pack")) {
                    byte[] nested = readCapped(zis, 10 * 1024 * 1024);
                    parseThemeBytes(nested, source + " / " + baseName(name), result, depth + 1);
                } else if (lower.endsWith("metadata.json") || lower.endsWith("theme.json")) {
                    metadata = new String(readCapped(zis, 1024 * 1024), StandardCharsets.UTF_8);
                } else if (lower.endsWith(".css")) {
                    if (css.length() < 2 * 1024 * 1024) {
                        css.append('\n').append(new String(
                                readCapped(zis, 1024 * 1024), StandardCharsets.UTF_8));
                    } else {
                        drain(zis);
                    }
                } else {
                    drain(zis);
                }
            }
        } catch (Exception ex) {
            result.unsupported.add(source + ": not a readable theme zip (" + plainError(ex) + ")");
            return;
        }
        if (!sawZip) {
            result.unsupported.add(source + ": not a zip theme");
            return;
        }
        if (css.length() == 0) {
            // A pack of nested themes legitimately has no CSS at this level.
            if (result.themes.isEmpty())
                result.unsupported.add(source + ": no theme CSS found (image-only themes cannot be converted)");
            return;
        }
        ThemeCandidate t = themeFromCss(metadata, css.toString(), source);
        if (t == null) result.unsupported.add(source + ": CSS had too few usable colors");
        else result.themes.add(t);
    }

    private static String baseName(String path) {
        int i = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return i >= 0 ? path.substring(i + 1) : path;
    }

    private static ThemeCandidate themeFromCss(String metadata, String css, String source) {
        Map<Integer, Integer> frequency = new HashMap<>();
        Map<String, List<Integer>> roleScores = new HashMap<>();
        // selector { property: value; ... }
        Matcher blocks = Pattern.compile("([^{}]+)\\{([^{}]+)\\}").matcher(css);
        while (blocks.find()) {
            String selector = blocks.group(1).toLowerCase(Locale.US);
            String body = blocks.group(2);
            for (String decl : body.split(";")) {
                int colon = decl.indexOf(':');
                if (colon <= 0) continue;
                String prop = decl.substring(0, colon).trim().toLowerCase(Locale.US);
                String value = decl.substring(colon + 1);
                for (int color : colorsIn(value)) {
                    frequency.put(color, frequency.getOrDefault(color, 0) + 1);
                    String role = roleFor(selector, prop);
                    if (role != null) roleScores.computeIfAbsent(role, k -> new ArrayList<>()).add(color);
                }
            }
        }
        if (frequency.size() < 3) return null;

        Integer bg = pickRole(roleScores, "bg", frequency);
        Integer key = pickRole(roleScores, "key", frequency);
        Integer special = pickRole(roleScores, "special", frequency);
        Integer text = pickRole(roleScores, "text", frequency);
        Integer muted = pickRole(roleScores, "muted", frequency);
        Integer accent = pickRole(roleScores, "accent", frequency);

        List<Integer> byFreq = new ArrayList<>(frequency.keySet());
        byFreq.sort((a, b) -> frequency.get(b) - frequency.get(a));
        if (bg == null) bg = byFreq.get(0);
        if (key == null) key = firstDifferent(byFreq, bg, lighten(bg, 0.08f));
        if (special == null) special = firstDifferent(byFreq, bg, key, lighten(key, 0.10f));
        if (accent == null) accent = mostSaturated(byFreq, bg, key);
        if (text == null) text = readableOn(key);
        if (muted == null) muted = blend(text, bg, 0.45f);

        ThemeCandidate t = new ThemeCandidate();
        t.name = themeNameFromMetadata(metadata, source);
        t.source = source;
        t.colors[0] = opaque(bg);
        t.colors[1] = opaque(distinctFrom(key, bg));
        t.colors[2] = opaque(distinctFrom(special, bg));
        t.colors[3] = opaque(ensureReadable(text, t.colors[1]));
        t.colors[4] = opaque(ensureMuted(muted, t.colors[0], t.colors[3]));
        t.colors[5] = opaque(accent);
        t.note = "colors converted from theme CSS; images/gradients are not copied";
        return t;
    }

    private static String roleFor(String selector, String prop) {
        boolean bgProp = prop.contains("background") || prop.equals("bgcolor");
        boolean textProp = prop.equals("color") || prop.contains("text") || prop.contains("label");
        // Selector only: "background-color" as a property must not make
        // every key declaration look like a keyboard-container declaration.
        String s = selector;
        if (containsAny(prop, "accent", "primary")) return "accent";
        if (prop.contains("keyboard") && (bgProp || prop.contains("bg"))) return "bg";
        if (prop.contains("key") && (bgProp || prop.contains("bg"))) return "key";
        if (containsAny(s, "enter", "action", "accent", "primary", "selected", "pressed", "highlight"))
            return bgProp ? "accent" : (textProp ? "text" : "accent");
        if (containsAny(s, "shift", "delete", "backspace", "function", "special", "spacebar", "space-bar"))
            return bgProp ? "special" : (textProp ? "text" : "special");
        if (containsAny(s, "hint", "secondary", "muted", "toolbar", "suggestion", "icon"))
            return textProp ? "muted" : (bgProp ? "special" : "muted");
        // "keyboard" contains "key", so the container check must come first.
        if (containsAny(s, "keyboard", "panel", "container", "body", "background", "strip"))
            return bgProp ? "bg" : (textProp ? "muted" : "bg");
        if (containsAny(s, "key", "button", "keycap"))
            return bgProp ? "key" : (textProp ? "text" : "key");
        if (textProp) return "text";
        if (bgProp) return "bg";
        return null;
    }

    private static Integer pickRole(Map<String, List<Integer>> roles, String role,
                                    Map<Integer, Integer> frequency) {
        List<Integer> colors = roles.get(role);
        if (colors == null || colors.isEmpty()) return null;
        Map<Integer, Integer> counts = new HashMap<>();
        for (int c : colors) counts.put(c, counts.getOrDefault(c, 0) + 1);
        Integer best = null;
        int bestScore = -1;
        for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
            int score = e.getValue() * 10 + frequency.getOrDefault(e.getKey(), 0);
            if (score > bestScore) { bestScore = score; best = e.getKey(); }
        }
        return best;
    }

    private static String themeNameFromMetadata(String metadata, String source) {
        if (metadata != null) {
            for (String field : new String[]{"name", "title", "id"}) {
                Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]{1,80})\"")
                        .matcher(metadata);
                if (m.find()) return sanitizeThemeName(m.group(1));
            }
        }
        String base = baseName(source == null ? "Imported theme" : source)
                .replaceAll("(?i)\\.(zip|pack)$", "").replace('_', ' ').replace('-', ' ').trim();
        return sanitizeThemeName(base.isEmpty() ? "Imported theme" : base);
    }

    public static List<Integer> colorsIn(String value) {
        List<Integer> out = new ArrayList<>();
        if (value == null) return out;
        Matcher hex = Pattern.compile("#([0-9a-fA-F]{3,8})\\b").matcher(value);
        while (hex.find()) {
            Integer c = parseColor("#" + hex.group(1));
            if (c != null) out.add(c);
        }
        Matcher rgb = Pattern.compile("rgba?\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})")
                .matcher(value);
        while (rgb.find()) {
            int r = clamp255(Integer.parseInt(rgb.group(1)));
            int g = clamp255(Integer.parseInt(rgb.group(2)));
            int b = clamp255(Integer.parseInt(rgb.group(3)));
            out.add(0xFF000000 | (r << 16) | (g << 8) | b);
        }
        return out;
    }

    public static Integer parseColor(String s) {
        if (s == null) return null;
        String v = s.trim();
        if (!v.startsWith("#")) return null;
        String h = v.substring(1);
        try {
            if (h.length() == 3) {
                int r = Integer.parseInt(h.substring(0, 1), 16) * 17;
                int g = Integer.parseInt(h.substring(1, 2), 16) * 17;
                int b = Integer.parseInt(h.substring(2, 3), 16) * 17;
                return 0xFF000000 | (r << 16) | (g << 8) | b;
            }
            if (h.length() == 6) return (int) (0xFF000000L | Long.parseLong(h, 16));
            if (h.length() == 8) {
                long n = Long.parseLong(h, 16);
                // CSS #RRGGBBAA vs Android #AARRGGBB: storage uses Android order.
                // Heuristic: a leading FF is alpha; otherwise treat as CSS order.
                if ((n >>> 24) == 0xFF) return (int) n;
                long rgb = n >>> 8;
                long a = n & 0xFF;
                if (a == 0) a = 0xFF;
                return (int) ((a << 24) | rgb);
            }
        } catch (NumberFormatException ignored) {}
        return null;
    }

    private static int clamp255(int v) { return Math.max(0, Math.min(255, v)); }
    private static int opaque(int c) { return 0xFF000000 | (c & 0x00FFFFFF); }
    private static double luminance(int c) {
        return (0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255)) / 255.0;
    }
    private static int readableOn(int bg) { return luminance(bg) > 0.55 ? 0xFF111111 : 0xFFF5F5F5; }
    private static int ensureReadable(int text, int key) {
        return Math.abs(luminance(text) - luminance(key)) >= 0.35 ? text : readableOn(key);
    }
    private static int ensureMuted(int muted, int bg, int text) {
        if (Math.abs(luminance(muted) - luminance(bg)) >= 0.18) return muted;
        return blend(text, bg, 0.45f);
    }
    private static int distinctFrom(int color, int bg) {
        if (Math.abs(luminance(color) - luminance(bg)) >= 0.04) return color;
        return luminance(bg) > 0.5 ? darken(bg, 0.10f) : lighten(bg, 0.10f);
    }
    private static int blend(int a, int b, float amountOfB) {
        int r = Math.round(((a >> 16) & 255) * (1 - amountOfB) + ((b >> 16) & 255) * amountOfB);
        int g = Math.round(((a >> 8) & 255) * (1 - amountOfB) + ((b >> 8) & 255) * amountOfB);
        int bl = Math.round((a & 255) * (1 - amountOfB) + (b & 255) * amountOfB);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
    private static int lighten(int c, float f) { return blend(c, 0xFFFFFFFF, f); }
    private static int darken(int c, float f) { return blend(c, 0xFF000000, f); }
    private static int firstDifferent(List<Integer> colors, int exclude, int fallback) {
        for (int c : colors) if (c != exclude) return c;
        return fallback;
    }
    private static int firstDifferent(List<Integer> colors, int a, int b, int fallback) {
        for (int c : colors) if (c != a && c != b) return c;
        return fallback;
    }
    private static int mostSaturated(List<Integer> colors, int bg, int key) {
        int best = 0xFFA78BFA;
        double bestScore = -1;
        for (int c : colors) {
            if (c == bg || c == key) continue;
            int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
            int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
            double score = max == 0 ? 0 : (max - min) / (double) max;
            if (score > bestScore) { bestScore = score; best = c; }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // Dictionary import parsing + merge
    // ------------------------------------------------------------------
    public static final class DictEntry {
        public String word = "";
        public String shortcut = "";
        public DictEntry(String word, String shortcut) {
            this.word = word == null ? "" : word.trim();
            this.shortcut = shortcut == null ? "" : shortcut.trim();
        }
    }

    public static final class DictMergeResult {
        public String userDict = "";
        public String snippets = "";
        public int addedWords, skippedWords, addedShortcuts, skippedShortcuts;
    }

    /**
     * Gboard export format is shortcut TAB word TAB locale, with plain
     * word-only lines also possible. A leading header line is ignored.
     */
    public static List<DictEntry> parseDictionaryText(String text) {
        List<DictEntry> out = new ArrayList<>();
        if (text == null) return out;
        for (String rawLine : text.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\t", -1);
            if (p.length >= 2 && !p[1].trim().isEmpty()) {
                out.add(new DictEntry(p[1].trim(), p[0].trim()));
            } else if (p.length == 1) {
                out.add(new DictEntry(p[0].trim(), ""));
            }
            if (out.size() >= 10000) break;
        }
        return out;
    }

    public static List<DictEntry> parseDictionaryZip(InputStream in) throws IOException {
        byte[] all = readCapped(in, 10 * 1024 * 1024);
        // Plain dictionary.txt picked directly.
        String asText = new String(all, StandardCharsets.UTF_8);
        if (!looksLikeZip(all)) return parseDictionaryText(asText);
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(all))) {
            ZipEntry e;
            int entries = 0;
            while ((e = zis.getNextEntry()) != null) {
                if (++entries > 50) break;
                String name = e.getName() == null ? "" : e.getName().toLowerCase(Locale.US);
                if (name.endsWith("dictionary.txt") || name.endsWith(".txt")) {
                    return parseDictionaryText(new String(
                            readCapped(zis, 5 * 1024 * 1024), StandardCharsets.UTF_8));
                }
                drain(zis);
            }
        }
        return new ArrayList<>();
    }

    private static boolean looksLikeZip(byte[] b) {
        return b.length >= 4 && b[0] == 'P' && b[1] == 'K';
    }

    public static DictMergeResult mergeDictionary(String existingUserDict, String existingSnippets,
                                                  List<DictEntry> entries) {
        DictMergeResult result = new DictMergeResult();
        Map<String, Integer> words = new TreeMap<>();
        if (existingUserDict != null && !existingUserDict.isEmpty()) {
            for (String part : existingUserDict.split(",")) {
                int i = part.lastIndexOf(':');
                if (i > 0) {
                    try { words.put(part.substring(0, i), Integer.parseInt(part.substring(i + 1))); }
                    catch (Exception ignored) {}
                }
            }
        }
        Map<String, String> snippets = new LinkedHashMap<>();
        StringBuilder otherSnippetLines = new StringBuilder();
        if (existingSnippets != null) {
            for (String line : existingSnippets.split("\\R")) {
                String t = line.trim();
                int eq = t.indexOf('=');
                if (t.startsWith(";") && eq > 1) snippets.put(t.substring(1, eq).trim(), t.substring(eq + 1));
                else if (!t.isEmpty()) {
                    if (otherSnippetLines.length() > 0) otherSnippetLines.append('\n');
                    otherSnippetLines.append(line);
                }
            }
        }
        if (entries != null) for (DictEntry entry : entries) {
            if (entry == null) continue;
            // Phrases become individual dictionary words; SleekBoard's
            // user dictionary is single-word by design.
            boolean anyWord = false;
            for (String token : entry.word.toLowerCase(Locale.US).split("\\s+")) {
                String w = token.replaceAll("^[^a-z']+|[^a-z']+$", "");
                if (!w.matches("[a-z][a-z']{0,39}")) continue;
                anyWord = true;
                if (words.containsKey(w)) result.skippedWords++;
                else { words.put(w, 99); result.addedWords++; }
            }
            if (!anyWord && entry.shortcut.isEmpty()) result.skippedWords++;

            String shortcut = entry.shortcut.trim().toLowerCase(Locale.US);
            String expansion = entry.word.trim().replaceAll("[\\r\\n]+", " ");
            if (!shortcut.isEmpty()) {
                if (shortcut.matches("[a-z0-9_-]{1,24}") && !expansion.isEmpty()
                        && expansion.length() <= 200 && !snippets.containsKey(shortcut)) {
                    snippets.put(shortcut, expansion);
                    result.addedShortcuts++;
                } else {
                    result.skippedShortcuts++;
                }
            }
        }
        StringBuilder dict = new StringBuilder();
        for (Map.Entry<String, Integer> e : words.entrySet()) {
            if (dict.length() > 0) dict.append(',');
            dict.append(e.getKey()).append(':').append(e.getValue());
        }
        result.userDict = dict.toString();
        StringBuilder sn = new StringBuilder(otherSnippetLines);
        for (Map.Entry<String, String> e : snippets.entrySet()) {
            if (sn.length() > 0) sn.append('\n');
            sn.append(';').append(e.getKey()).append('=').append(e.getValue());
        }
        result.snippets = sn.toString();
        return result;
    }

    // ------------------------------------------------------------------
    // Portable backup (flat typed prefs, tiny self-contained JSON codec)
    // ------------------------------------------------------------------
    private static final Set<String> BACKUP_EXCLUDE = new HashSet<>(Arrays.asList(
            "clipHistory", "clipTimes", "pinnedClips",
            "rootEnabled", "rootWatcher", "rootBoot",
            "rootStatusText", "rootManager", "rootManagerVersion", "rootSelinux",
            "rootOk", "rootTestedAt", "rootLastAction", "rootLastResult", "rootLastAt",
            "rootModuleCache", "rootThemeScanCache", "rootWatcherStatus"));

    public static boolean backupKeyAllowed(String key) {
        return key != null && key.matches("[A-Za-z0-9_.-]{1,80}") && !BACKUP_EXCLUDE.contains(key);
    }

    public static String encodeBackup(Map<String, ?> prefs) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"format\": \"sleekboard-backup-v1\",\n  \"prefs\": {");
        boolean first = true;
        List<String> keys = new ArrayList<>();
        if (prefs != null) keys.addAll(prefs.keySet());
        boolean anyAllowed = false;
        for (String k : keys) if (backupKeyAllowed(k)) { anyAllowed = true; break; }
        if (!anyAllowed) {
            // Fresh install with nothing stored yet still exports a valid file.
            Map<String, Object> withMarker = new LinkedHashMap<>();
            if (prefs != null) withMarker.putAll(prefs);
            withMarker.put("sleekboardBackup", "v1");
            prefs = withMarker;
            keys = new ArrayList<>(prefs.keySet());
        }
        Collections.sort(keys);
        for (String key : keys) {
            if (!backupKeyAllowed(key)) continue;
            Object value = prefs.get(key);
            String type, encoded;
            if (value instanceof Boolean) { type = "boolean"; encoded = value.toString(); }
            else if (value instanceof Integer) { type = "int"; encoded = value.toString(); }
            else if (value instanceof Long) { type = "long"; encoded = value.toString(); }
            else if (value instanceof Float) { type = "float"; encoded = value.toString(); }
            else if (value instanceof String) { type = "string"; encoded = jsonString((String) value); }
            else if (value instanceof Set) {
                type = "stringSet";
                StringBuilder arr = new StringBuilder("[");
                boolean f = true;
                for (Object o : (Set<?>) value) {
                    if (!(o instanceof String)) continue;
                    if (!f) arr.append(", ");
                    arr.append(jsonString((String) o));
                    f = false;
                }
                encoded = arr.append(']').toString();
            } else continue;
            if (!first) sb.append(',');
            first = false;
            sb.append("\n    ").append(jsonString(key)).append(": {\"type\": ")
                    .append(jsonString(type)).append(", \"value\": ").append(encoded).append('}');
        }
        sb.append("\n  }\n}\n");
        return sb.toString();
    }

    public static Map<String, Object> decodeBackup(String json) throws IOException {
        if (json == null || json.length() > 5 * 1024 * 1024)
            throw new IOException("backup file is missing or too large");
        JsonReader r = new JsonReader(json);
        Map<String, Object> root = r.readObject();
        r.requireEnd();
        if (!"sleekboard-backup-v1".equals(root.get("format")))
            throw new IOException("that is not a SleekBoard backup");
        Object prefsObj = root.get("prefs");
        if (!(prefsObj instanceof Map)) throw new IOException("backup has no settings in it");
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) prefsObj).entrySet()) {
            String key = String.valueOf(e.getKey());
            if (!backupKeyAllowed(key) || !(e.getValue() instanceof Map)) continue;
            Map<?, ?> item = (Map<?, ?>) e.getValue();
            String type = String.valueOf(item.get("type"));
            Object value = item.get("value");
            try {
                switch (type) {
                    case "boolean": if (value instanceof Boolean) out.put(key, value); break;
                    case "int": if (value instanceof Number) out.put(key, ((Number) value).intValue()); break;
                    case "long": if (value instanceof Number) out.put(key, ((Number) value).longValue()); break;
                    case "float": if (value instanceof Number) out.put(key, ((Number) value).floatValue()); break;
                    case "string": if (value instanceof String) out.put(key, value); break;
                    case "stringSet":
                        if (value instanceof List) {
                            Set<String> set = new LinkedHashSet<>();
                            for (Object o : (List<?>) value) if (o instanceof String) set.add((String) o);
                            out.put(key, set);
                        }
                        break;
                    default: break;
                }
            } catch (Exception ignored) {}
            if (out.size() >= 1000) break;
        }
        if (out.isEmpty()) throw new IOException("backup had no usable settings");
        return out;
    }

    private static String jsonString(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) sb.append(String.format(Locale.US, "\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    private static final class JsonReader {
        private final String s;
        private int pos;
        JsonReader(String s) { this.s = s; }
        Map<String, Object> readObject() throws IOException {
            skipWs(); expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek('}')) { pos++; return map; }
            while (true) {
                skipWs();
                String key = readString();
                skipWs(); expect(':');
                map.put(key, readValue());
                skipWs();
                if (peek(',')) { pos++; continue; }
                expect('}');
                return map;
            }
        }
        private Object readValue() throws IOException {
            skipWs();
            if (pos >= s.length()) throw new IOException("backup file ended early");
            char c = s.charAt(pos);
            if (c == '{') return readObject();
            if (c == '[') return readArray();
            if (c == '"') return readString();
            if (s.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
            if (s.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
            if (s.startsWith("null", pos)) { pos += 4; return null; }
            int start = pos;
            while (pos < s.length() && "-+0123456789.eE".indexOf(s.charAt(pos)) >= 0) pos++;
            if (start == pos) throw new IOException("backup file is not valid JSON");
            String n = s.substring(start, pos);
            try {
                if (n.contains(".") || n.contains("e") || n.contains("E")) return Double.parseDouble(n);
                return Long.parseLong(n);
            } catch (NumberFormatException e) {
                throw new IOException("backup file has a bad number");
            }
        }
        private List<Object> readArray() throws IOException {
            expect('[');
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek(']')) { pos++; return list; }
            while (true) {
                list.add(readValue());
                skipWs();
                if (peek(',')) { pos++; continue; }
                expect(']');
                return list;
            }
        }
        private String readString() throws IOException {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                if (pos >= s.length()) break;
                char e = s.charAt(pos++);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (pos + 4 > s.length()) throw new IOException("bad unicode escape in backup");
                        sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        pos += 4;
                        break;
                    default: throw new IOException("bad escape in backup");
                }
            }
            throw new IOException("backup file ended inside a string");
        }
        private void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }
        private boolean peek(char c) { return pos < s.length() && s.charAt(pos) == c; }
        private void expect(char c) throws IOException {
            if (!peek(c)) throw new IOException("backup file is not valid JSON");
            pos++;
        }
        void requireEnd() throws IOException {
            skipWs();
            if (pos != s.length()) throw new IOException("backup file has extra junk after the JSON");
        }
    }

    // ------------------------------------------------------------------
    // Magisk system-app module zip generation (never auto-installed)
    // ------------------------------------------------------------------
    public static void writeSystemModuleZip(OutputStream out, InputStream apk,
                                            String versionName, int versionCode) throws IOException {
        if (apk == null) throw new IOException("could not read the SleekBoard APK");
        String version = versionName == null ? "0.15.4" : versionName.replaceAll("[^0-9A-Za-z._-]", "");
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            zipText(zos, "module.prop",
                    "id=sleekboard_system\n" +
                    "name=SleekBoard System Keyboard\n" +
                    "version=v" + version + "\n" +
                    "versionCode=" + Math.max(1, versionCode) + "\n" +
                    "author=Cali\n" +
                    "description=Installs SleekBoard as a system priv-app. Generated by SleekBoard; review before flashing.\n");
            zipText(zos, "customize.sh",
                    "#!/system/bin/sh\n" +
                    "ui_print \"- SleekBoard system keyboard\"\n" +
                    "ui_print \"- Reboot after install, then pick SleekBoard in keyboard settings\"\n" +
                    "set_perm_recursive \"$MODPATH/system\" 0 0 0755 0644\n");
            zipText(zos, "META-INF/com/google/android/updater-script", "#MAGISK\n");
            zipText(zos, "META-INF/com/google/android/update-binary",
                    "#!/sbin/sh\n" +
                    "umask 022\n" +
                    "ui_print() { echo \"$1\"; }\n" +
                    "require_new_magisk() {\n" +
                    "  ui_print \"*******************************\"\n" +
                    "  ui_print \" Please install Magisk v20.4+! \"\n" +
                    "  ui_print \"*******************************\"\n" +
                    "  exit 1\n" +
                    "}\n" +
                    "OUTFD=$2\n" +
                    "ZIPFILE=$3\n" +
                    "mount /data 2>/dev/null\n" +
                    "[ -f /data/adb/magisk/util_functions.sh ] || require_new_magisk\n" +
                    ". /data/adb/magisk/util_functions.sh\n" +
                    "[ $MAGISK_VER_CODE -lt 20400 ] && require_new_magisk\n" +
                    "install_module\n" +
                    "exit 0\n");
            zipText(zos, "README.txt",
                    "SleekBoard system keyboard module\n" +
                    "=================================\n\n" +
                    "What this does:\n" +
                    "- Places SleekBoard at system/priv-app/SleekBoard/SleekBoard.apk\n" +
                    "- It does not change your settings or dictionary by itself.\n" +
                    "- Direct Boot is not guaranteed: SleekBoard settings live in\n" +
                    "  credential-encrypted storage, so it may still appear only\n" +
                    "  after first unlock.\n\n" +
                    "Install:\n" +
                    "1. Back up SleekBoard settings first (Root tab > backup).\n" +
                    "2. Install this zip in Magisk/KernelSU/APatch module manager.\n" +
                    "3. Reboot.\n" +
                    "4. Pick SleekBoard in Android keyboard settings.\n" +
                    "5. If Android shows both a user copy and system copy, keep the\n" +
                    "   one that has your settings; uninstalling the user copy is\n" +
                    "   optional and should only be done after checking.\n\n" +
                    "Rollback:\n" +
                    "- Disable or remove the sleekboard_system module in your root\n" +
                    "  manager, reboot, then reinstall the normal SleekBoard APK\n" +
                    "  if needed. Your exported backup can restore settings.\n");
            zos.putNextEntry(new ZipEntry("system/priv-app/SleekBoard/SleekBoard.apk"));
            byte[] buf = new byte[65536];
            int n;
            long total = 0;
            while ((n = apk.read(buf)) > 0) {
                total += n;
                if (total > 100L * 1024 * 1024) throw new IOException("APK is unexpectedly huge");
                zos.write(buf, 0, n);
            }
            zos.closeEntry();
        }
    }

    private static void zipText(ZipOutputStream zos, String name, String text) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(text.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    // ------------------------------------------------------------------
    // Small IO helpers with caps (zip-bomb / huge-file guards)
    // ------------------------------------------------------------------
    public static byte[] readCapped(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (out.size() + n > maxBytes) throw new IOException("file is too large");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static void drain(InputStream in) throws IOException {
        byte[] buf = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > 25L * 1024 * 1024) throw new IOException("theme entry is too large");
        }
    }
}
