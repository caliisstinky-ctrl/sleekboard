package com.sleekkeyboard.app;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.graphics.Color;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InlineSuggestion;
import android.view.inputmethod.InlineSuggestionsRequest;
import android.view.inputmethod.InlineSuggestionsResponse;
import android.text.InputType;
import android.util.Size;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.inline.InlineContentView;
import android.widget.inline.InlinePresentationSpec;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * SleekBoard - original implementation, inspired by public ideas from
 * Rboard themes (custom themes, Monet, blur/glass look) and Morphe Gboard
 * patches (frosted glass, clipboard enhancements, toolbar editing buttons,
 * key shape, vibration control). No Gboard code or assets used.
 */
public class SleekImeService extends InputMethodService {
    static final int MODE_ALPHA = 0, MODE_SYM = 1, MODE_SYM2 = 2, MODE_EMOJI = 3, MODE_CLIP = 4, MODE_NUMPAD = 5, MODE_KAOMOJI = 6, MODE_HUB = 7;
    int mode = MODE_ALPHA;
    boolean shift = false, caps = false;
    String currentWord = "";
    String currentWordTyped = ""; // exact case as typed/in field
    KbView view;
    LinearLayout rootView, inlineRow;
    HorizontalScrollView inlineScroll;
    String prevWord = "", prevPrevWord = "", lastCorrected = null, lastOriginal = null, suppressWord = null, lastEnding = " ";
    boolean sentenceStart = true;
    // quick paste: most recent copy, offered as a chip in the top bar
    String quickPasteText = null, lastSeenClip = null, quickPasteDismissed = null;
    long quickPasteAt = 0; long lastSpaceAt=0; boolean lastWasCorrection=false;
    int wordEdits=0; // backspaces inside the word being typed (spelled-out signal)
    int inlineGen = 0;
    String lastEditorKey = "";
    final Handler mainHandler = new Handler(Looper.getMainLooper());
    List<String> suggCache = null;
    int suggCacheStamp = Integer.MIN_VALUE;
    // Cheap cache invalidation: prefVersion bumps on ANY pref write
    // (listener below), fieldVersion on any word-state change. The
    // suggestion stamp used to hash the whole dictionary/bigram/email
    // strings and do a getTextBeforeCursor IPC on every draw frame.
    volatile int prefVersion = 0;
    // Learned-data writes (dictionary/bigrams/clips/emails) bump only
    // dataVersion: they used to bump prefVersion + cfgDirty, so every
    // word learned invalidated flag cache, colors (Monet wallpaper
    // read) and the ~40-pref config snapshot on the next draw.
    volatile int dataVersion = 0;
    int fieldVersion = 0;
    static boolean learnedDataKey(String k) {
        return k != null && (k.equals("userDict") || k.equals("learnedAt")
            || k.equals("bigrams") || k.equals("blockedWords")
            || k.equals("savedEmails") || k.equals("clipHistory")
            || k.equals("clipPinned") || k.equals("clipTimes")
            || k.equals("favEmoji") || k.equals("recentEmoji")
            || k.equals("emojiFreq") || k.equals("snippets")
            || k.equals("noSuggestApps"));
    }
    boolean cachedSensitive = false;
    boolean cachedPasswordField = false;
    boolean cachedEmailField = false;
    boolean cachedNoLearning = false;
    // Inline autofill response that arrived before the input view
    // existed; replayed from onCreateInputView instead of dropped.
    InlineSuggestionsResponse pendingInline = null;
    long inlineShownAt = 0;
    Vibrator cachedVibrator = null;
    android.media.AudioManager cachedAudio = null;
    // Learning/bigram/email writes are deferred off the space-commit
    // path (parse + serialize + apply() x3 used to block the frame
    // that should show the committed word). Coalesced, flushed on hide.
    final java.util.ArrayList<Runnable> pendingLearn = new java.util.ArrayList<>();
    boolean learnScheduled = false;
    void deferLearn(Runnable r) {
        pendingLearn.add(r);
        if (learnScheduled) return;
        learnScheduled = true;
        mainHandler.postDelayed(() -> {
            learnScheduled = false;
            java.util.ArrayList<Runnable> run =
                new java.util.ArrayList<>(pendingLearn);
            pendingLearn.clear();
            for (Runnable x : run) { try { x.run(); } catch (Exception ignored) {} }
        }, 300);
    }
    void flushLearn() {
        if (pendingLearn.isEmpty()) return;
        java.util.ArrayList<Runnable> run =
            new java.util.ArrayList<>(pendingLearn);
        pendingLearn.clear();
        for (Runnable x : run) { try { x.run(); } catch (Exception ignored) {} }
    }
    SpeechRecognizer recognizer;
    ClipboardManager clipboard;
    ClipboardManager.OnPrimaryClipChangedListener clipListener;
    // Dev diagnostics snapshot (written only when dev stats are on).
    static volatile long devDraws = 0, devTickerInvalidates = 0;
    static volatile float devFrameMs = 0, devWorstMs = 0;
    static volatile int devActiveAnims = 0, devInlineChips = 0;
    static volatile String devLastKey = "", devGeometry = "", devTyping = "";
    static volatile String devClipState = "", devImeColors = "";
    static volatile String devNavState = "";
    SharedPreferences.OnSharedPreferenceChangeListener prefListener;
    // Appearance/layout keys only: typing writes (dictionary, clips,
    // bigrams) must never trigger a keyboard rebuild mid-word.
    static boolean appearanceOrLayoutKey(String k) {
        return k != null && ((k.startsWith("dev_") && !k.equals("devErrorLog"))
                || AppearanceTools.isAppearanceKey(k)
                || AppearanceTools.isPositionKey(k)
                || k.equals("patch_popup") || k.equals("patch_hide_accents")
                || k.equals("patch_voice_compact") || k.equals("patch_clip_enhance")
                || k.equals("patch_emoji") || k.equals("patch_voice")
                || k.equals("patch_snippets") || k.equals("patch_backup")
                || k.equals("patch_clip_toolbar") || k.equals("patch_toolbar_menu")
                || k.equals("toolbarStyle") || k.equals("hubPosition")
                || k.equals("patch_hub_toolbar") || k.equals("emojiTone"));
    }

    static final String[] DICT = TypingTools.DICTIONARY;

    @Override public void onCreate() {
        super.onCreate();
        // Design preset migration first, before anything can write
        // a pref: fresh install = Type Lab, upgrade = Classic.
        Prefs.designPreset(this);
        Prefs.preloadTypeface(this);
        TypingTools.Diag.enabled = Prefs.b(this, "dev_typing_debug", false)
            || Prefs.b(this, "dev_frame_stats", false);
        try { cachedVibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE); }
        catch (Exception ignored) {}
        try { cachedAudio = (android.media.AudioManager)
            getSystemService(Context.AUDIO_SERVICE); } catch (Exception ignored) {}
        clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipListener = new ClipboardManager.OnPrimaryClipChangedListener() {
            @Override public void onPrimaryClipChanged() {
                saveClip();
                refreshQuickPaste(true);
                if (view != null) view.refresh();
            }
        };
        try { clipboard.addPrimaryClipChangedListener(clipListener); } catch (Exception ignored) {}
        pruneClipsNow(); // retention/count rules apply from startup
        // Theme/animation/position changes made in the app apply to the
        // live keyboard immediately, with no stale colors and no need to
        // reopen it. Only appearance/layout keys refresh; position prefs
        // themselves are never rewritten by an appearance change.
        prefListener = (sp, key) -> {
            if (learnedDataKey(key)) { dataVersion++; return; }
            prefVersion++;
            if (view != null) view.cfgDirty = true;
            if (!appearanceOrLayoutKey(key)) return;
            Prefs.invalidateColors();
            if (rootView != null) rootView.setBackgroundColor(Prefs.colors(this)[0]);
            applyNavWindowStyle();
            if (view != null) view.refresh();
        };
        try { Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefListener); }
        catch (Exception ignored) {}
    }

    @Override public void onDestroy() {
        flushLearn(); flushMechPoints();
        try { if (clipboard != null) clipboard.removePrimaryClipChangedListener(clipListener); } catch (Exception ignored) {}
        try { if (recognizer != null) recognizer.destroy(); } catch (Exception ignored) {}
        try { if (prefListener != null)
            Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefListener); }
        catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override public View onCreateInputView() {
        view = new KbView(this);
        rootView = new LinearLayout(this);
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(Prefs.colors(this)[0]);
        inlineRow = new LinearLayout(this);
        inlineRow.setOrientation(LinearLayout.HORIZONTAL);
        inlineRow.setPadding(dpPx(6), dpPx(4), dpPx(6), dpPx(4));
        inlineScroll = new HorizontalScrollView(this);
        inlineScroll.setHorizontalScrollBarEnabled(false);
        inlineScroll.addView(inlineRow);
        inlineScroll.setVisibility(View.GONE);
        rootView.addView(inlineScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dpPx(56)));
        rootView.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // Single inset layer: the IME window extends behind the
        // navigation area (panel paints to the physical bottom, no
        // empty gap in gesture mode) and KbView reserves exactly one
        // nav strip below the bottom row. Nothing else pads for nav.
        rootView.setOnApplyWindowInsetsListener((v, insets) -> {
            handleNavInsets(insets);
            return WindowInsets.CONSUMED;
        });
        applyNavWindowStyle();
        rootView.post(() -> {
            try { rootView.requestApplyInsets(); } catch (Throwable ignored) {}
        });
        if (pendingInline != null) {
            InlineSuggestionsResponse pending = pendingInline;
            pendingInline = null;
            onInlineSuggestionsResponse(pending);
        }
        return rootView;
    }
    int dpPx(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    // ---- navigation mode / bottom-edge adaptation (v0.15.3) ----
    // Gesture nav: panel flush to the bottom, minimal safe strip under
    // the spacebar. Button nav: exact button-bar reserve. Detection is
    // WindowInsets-first (tappableElement) with the AOSP
    // Settings.Secure navigation_mode fallback. See NavTools.
    int navSettingMode() {
        try {
            return Settings.Secure.getInt(getContentResolver(),
                    "navigation_mode", NavTools.SETTING_UNKNOWN);
        } catch (Throwable ignored) {
            return NavTools.SETTING_UNKNOWN;
        }
    }

    void applyNavWindowStyle() {
        try {
            Window w = getWindow() != null ? getWindow().getWindow() : null;
            if (w == null) return;
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 29)
                w.setNavigationBarContrastEnforced(false);
            if (Build.VERSION.SDK_INT >= 30)
                w.setDecorFitsSystemWindows(false);
            if (rootView != null) {
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                // Dark nav icons on light themes, light icons on dark.
                if (AppearanceTools.luminance(Prefs.colors(this)[0]) > 0.5)
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                rootView.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {}
    }

    void handleNavInsets(WindowInsets insets) {
        if (insets == null) return;
        try {
            int[] nav = new int[4], tap = new int[4], sys = new int[4];
            int[] man = new int[4], cut = new int[4];
            if (Build.VERSION.SDK_INT >= 30) {
                copyInsets(insets.getInsets(WindowInsets.Type.navigationBars()), nav);
                copyInsets(insets.getInsets(WindowInsets.Type.tappableElement()), tap);
                copyInsets(insets.getInsets(WindowInsets.Type.systemGestures()), sys);
                copyInsets(insets.getInsets(
                        WindowInsets.Type.mandatorySystemGestures()), man);
                copyInsets(insets.getInsets(WindowInsets.Type.displayCutout()), cut);
            } else {
                // API 26-29: no typed insets. System window bottom is
                // the nav overlap; classification leans on the
                // navigation_mode setting fallback.
                nav[0] = Math.max(0, insets.getSystemWindowInsetLeft());
                nav[1] = Math.max(0, insets.getSystemWindowInsetTop());
                nav[2] = Math.max(0, insets.getSystemWindowInsetRight());
                nav[3] = Math.max(0, insets.getSystemWindowInsetBottom());
                if (insets.getDisplayCutout() != null) {
                    cut[0] = Math.max(0, insets.getDisplayCutout().getSafeInsetLeft());
                    cut[1] = Math.max(0, insets.getDisplayCutout().getSafeInsetTop());
                    cut[2] = Math.max(0, insets.getDisplayCutout().getSafeInsetRight());
                    cut[3] = Math.max(0, insets.getDisplayCutout().getSafeInsetBottom());
                }
            }
            NavTools.Snapshot snap = new NavTools.Snapshot(nav, tap, sys, man,
                    cut, navSettingMode(), "ime", System.currentTimeMillis());
            NavTools.Snapshot prev = NavTools.lastSnapshot;
            NavTools.lastSnapshot = snap;
            int override = Prefs.i(this, "navModeOverride", 0);
            float density = getResources().getDisplayMetrics().density;
            devNavState = navStateText(snap, override, density);
            boolean changed = prev == null || !snap.sameInsets(prev);
            if (changed && view != null) view.refresh();
        } catch (Throwable ignored) {}
    }

    static void copyInsets(android.graphics.Insets in, int[] out) {
        if (in == null) return;
        out[0] = Math.max(0, in.left);
        out[1] = Math.max(0, in.top);
        out[2] = Math.max(0, in.right);
        out[3] = Math.max(0, in.bottom);
    }

    static String insetText(int[] v) {
        return v[0] + "," + v[1] + "," + v[2] + "," + v[3];
    }

    String navStateText(NavTools.Snapshot snap, int override, float density) {
        int detected = snap.detectedMode();
        int effective = NavTools.effectiveMode(detected, override);
        int reserve = NavTools.bottomReservePx(snap, override, density);
        int userBottom = dpPx(Math.max(0, Prefs.bottom(this)));
        int lift = flag("patch_floating", false)
                ? dpPx(Math.max(0, Prefs.i(this, "floatLift", 24))) : 0;
        return "detected=" + NavTools.modeName(detected)
                + " override=" + NavTools.overrideName(override)
                + " effective=" + NavTools.modeName(effective)
                + " source=" + snap.source
                + " settingMode=" + snap.settingMode
                + "\nnavBars(L,T,R,B)=" + insetText(snap.navBars)
                + " tappable=" + insetText(snap.tappable)
                + "\nsystemGestures=" + insetText(snap.systemGestures)
                + " mandatory=" + insetText(snap.mandatoryGestures)
                + " cutout=" + insetText(snap.cutout)
                + "\nnavReserve=" + reserve + "px ("
                + Math.round(reserve / Math.max(1f, density)) + "dp)"
                + " userBottom=" + userBottom + "px"
                + " floatLift=" + lift + "px"
                + " effectiveBottomPad=" + (reserve + userBottom + lift) + "px";
    }

    @Override public void onConfigurationChanged(
            android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyNavWindowStyle();
        if (rootView != null) {
            try { rootView.requestApplyInsets(); } catch (Throwable ignored) {}
        }
        // Rotation mid-press: old key objects/rects are stale; drop
        // pressed/preview instead of drawing it at old coordinates.
        if (view != null) view.cancelTransientState();
        if (view != null) view.refresh();
    }

    @Override public void onWindowShown() {
        super.onWindowShown();
        applyNavWindowStyle();
        if (rootView != null) {
            try { rootView.requestApplyInsets(); } catch (Throwable ignored) {}
        }
        refreshQuickPaste(false);
        Prefs.invalidateColors();
        if (view != null) { view.cfgDirty = true; view.shownAt = System.currentTimeMillis(); view.cancelTransientState(); }
        if (view != null) view.refresh();
    }
    @Override public void onWindowHidden() {
        flushLearn(); flushMechPoints();
        // No animation ticker, pressed key, glide or repeat may outlive
        // the window: that was idle battery drain plus a stale pressed
        // key waiting on the next open.
        if (view != null) view.cancelTransientState();
        super.onWindowHidden();
    }
    @Override public void onFinishInputView(boolean finishingInput) {
        if (view != null) view.cancelTransientState();
        if (finishingInput) {
            // Tapping Next / Login / another field used to throw away
            // the word or email just typed: it was only learned on
            // space, so storage looked broken. Learn it now, while
            // the old field classification still applies.
            learnPendingField();
            flushLearn();
            clearInline(); lastEditorKey = "";
        }
        super.onFinishInputView(finishingInput);
    }
    @Override public void onUpdateSelection(int oldSelStart, int oldSelEnd,
            int newSelStart, int newSelEnd, int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                candidatesStart, candidatesEnd);
        // Tapping elsewhere in the text (or an autofill/paste landing) must
        // resync the word we think is being typed, or suggestions and
        // autocorrect act on a stale word and delete the wrong characters.
        if (candidatesStart == -1 && newSelStart == newSelEnd) {
            syncFromField();
            if (view != null) view.invalidate();
        }
    }
    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        mode = MODE_ALPHA; caps = false; currentWord = ""; prevWord = ""; wordEdits=0;
        if (view != null) {
            view.hubSearchTarget = -1; view.snippetStage = -1;
            view.hubQuery = ""; view.hubClipSettings = false;
        }
        lastCorrected = null; lastOriginal = null; suppressWord = null;
        sentenceStart = true;
        cachedSensitive = computeSensitive(info);
        cachedPasswordField = computePasswordField(info);
        cachedEmailField = computeEmailField(info);
        cachedNoLearning = info != null
            && (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        fieldVersion++;
        // Keep autofill chips when the same field restarts (rotation/refocus);
        // the platform does not always resend them. Clear on a field change.
        String editorKey = info == null ? "" : (info.packageName + ":" + info.fieldId + ":" + info.inputType);
        // A response for the new field can land just before this
        // callback; clearing then would wipe fresh chips and the
        // platform will not resend them. Keep chips younger than
        // 1.5s in the same app, clear genuinely stale ones.
        boolean sameApp = lastEditorKey.startsWith(
                (info == null || info.packageName == null ? "" : info.packageName) + ":");
        if (!editorKey.equals(lastEditorKey)
                && !(sameApp && System.currentTimeMillis() - inlineShownAt < 1500))
            clearInline();
        lastEditorKey = editorKey;
        shift = false;
        syncFromField();
        pruneClipsNow();
        if (!sensitiveField()) saveClip();
        refreshQuickPaste(false);
        if (rootView != null) rootView.setBackgroundColor(Prefs.colors(this)[0]);
        if (view != null) view.refresh();
    }
    // Rebuild currentWord/prevWord/sentenceStart from the text before the
    // cursor. This is the single source of truth after taps, deletes,
    // pastes, autofill, and cursor moves.
    void syncFromField() {
        try {
            InputConnection c = ic();
            CharSequence before = c != null ? c.getTextBeforeCursor(96, 0) : null;
            if (before == null || before.length() == 0) {
                if (!currentWord.isEmpty() || !prevWord.isEmpty()) fieldVersion++;
                currentWord = ""; currentWordTyped = ""; prevWord = ""; sentenceStart = true;
                emailFragLocal = "";
                if (flag("patch_autocap", true) && !sensitiveField()) shift = true;
                return;
            }
            String b = before.toString().replace('\u2019', '\'');
            emailFragLocal = TypingTools.emailFragment(b);
            int i = b.length();
            while (i > 0 && (Character.isLetter(b.charAt(i - 1)) || b.charAt(i - 1) == '\'')) i--;
            String head = b.substring(0, i);
            String headTrim = head.trim();
            if (i < b.length() && (i == 0 || !Character.isDigit(b.charAt(i - 1)))) {
                currentWord = b.substring(i).toLowerCase();
                currentWordTyped = b.substring(i);
                String[] parts = headTrim.toLowerCase().split("[^a-z']+");
                prevWord = parts.length > 0 && !parts[parts.length - 1].isEmpty()
                        ? parts[parts.length - 1] : "";
                sentenceStart = headTrim.isEmpty() || headTrim.endsWith(".")
                        || headTrim.endsWith("!") || headTrim.endsWith("?");
            } else {
                currentWord = "";
                String t = b.trim();
                String[] parts = t.toLowerCase().split("[^a-z']+");
                prevWord = parts.length > 0 ? parts[parts.length - 1] : "";
                sentenceStart = t.isEmpty() || t.endsWith(".") || t.endsWith("!") || t.endsWith("?");
                if (sentenceStart && flag("patch_autocap", true) && !sensitiveField()) shift = true;
            }
            fieldVersion++;
        } catch (Exception ignored) {}
    }
    void syncSoon() {
        mainHandler.postDelayed(() -> { syncFromField(); if (view != null) view.invalidate(); }, 16);
    }

    // ---------- password managers: inline autofill (Android 11+) ----------
    // Chips are rendered by the system/password manager (InlineContentView);
    // SleekBoard never sees the credential values. Turning the toggle off
    // returns null here, so Android falls back to the classic autofill menu.
    boolean autofillInlineOn() {
        return Build.VERSION.SDK_INT >= 30 && flag("patch_autofill_inline", true);
    }
    // AndroidX inline-UI v1, encoded by hand so no AndroidX
    // dependency is needed. The exact keys matter: providers call
    // UiVersions.getVersions(style), which reads the version list
    // from "androidx.autofill.inline.ui.version:key" -- NOT the
    // VersionUtils constant name this used to write, which made
    // every password manager see "no supported version" and send
    // zero chips on logins. BundledStyle.isValid() also requires
    // style_v1=true inside the v1 bundle; an empty bundle is
    // invalid even with the version list fixed.
    static final String INLINE_V1 = "androidx.autofill.inline.ui.version:v1";
    static final String INLINE_VERSIONS_KEY =
            "androidx.autofill.inline.ui.version:key";
    Bundle inlineStyles() {
        int[] col = Prefs.colors(this);
        Bundle chip = new Bundle();
        chip.putInt("background_color", col[1] == 0 ? 0xFF17111F : col[1]);
        chip.putIntArray("padding",
                new int[]{dpPx(12), dpPx(6), dpPx(12), dpPx(6)});
        chip.putIntArray("layout_margin",
                new int[]{dpPx(3), dpPx(2), dpPx(3), dpPx(2)});
        Bundle title = new Bundle();
        title.putInt("text_color", col[3] == 0 ? 0xFFFFFFFF : col[3]);
        title.putFloat("text_size", 14f);
        title.putInt("text_size_unit", 2); // COMPLEX_UNIT_SP
        Bundle subtitle = new Bundle();
        subtitle.putInt("text_color", col[4] == 0 ? 0xFFB8AEC9 : col[4]);
        subtitle.putFloat("text_size", 12f);
        subtitle.putInt("text_size_unit", 2);
        Bundle v1 = new Bundle();
        v1.putBoolean("style_v1", true);
        v1.putBundle("chip_style", chip);
        v1.putBundle("title_style", title);
        v1.putBundle("subtitle_style", subtitle);
        v1.putBundle("single_icon_chip_style", chip);
        Bundle styles = new Bundle();
        styles.putBundle(INLINE_V1, v1);
        ArrayList<String> versions = new ArrayList<>();
        versions.add(INLINE_V1);
        styles.putStringArrayList(INLINE_VERSIONS_KEY, versions);
        return styles;
    }
    @Override public InlineSuggestionsRequest onCreateInlineSuggestionsRequest(Bundle uiExtras) {
        if (!autofillInlineOn()) return null;
        try {
            // If the platform says which inline UI versions it supports and
            // v1 is not among them, decline so Android uses the classic
            // autofill menu instead of a request no provider can fill.
            if (uiExtras != null) {
                java.util.ArrayList<String> supported = uiExtras.getStringArrayList(
                        INLINE_VERSIONS_KEY);
                if (supported != null && !supported.isEmpty()
                        && !supported.contains(INLINE_V1))
                    return null;
            }
            List<InlinePresentationSpec> specs = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                specs.add(new InlinePresentationSpec.Builder(
                        new Size(dpPx(i == 0 ? 48 : 72), dpPx(44)),
                        new Size(dpPx(320), dpPx(52)))
                        .setStyle(inlineStyles()).build());
            }
            InlinePresentationSpec tooltip = new InlinePresentationSpec.Builder(
                    new Size(dpPx(72), dpPx(44)), new Size(dpPx(320), dpPx(52)))
                    .setStyle(inlineStyles()).build();
            return new InlineSuggestionsRequest.Builder(specs)
                    .setMaxSuggestionCount(5)
                    .setInlineTooltipPresentationSpec(tooltip)
                    .build();
        } catch (Exception e) { return null; }
    }
    @Override public boolean onInlineSuggestionsResponse(InlineSuggestionsResponse response) {
        if (!autofillInlineOn() || response == null) return false;
        try {
            List<InlineSuggestion> list = new ArrayList<>(response.getInlineSuggestions());
            if (list.isEmpty()) { clearInline(); return false; }
            // pinned (usually the password-manager action) first
            java.util.Collections.sort(list, (a, b) -> {
                boolean pa = a.getInfo() != null && a.getInfo().isPinned();
                boolean pb = b.getInfo() != null && b.getInfo().isPinned();
                return pa == pb ? 0 : (pa ? -1 : 1);
            });
            if (inlineRow == null || inlineScroll == null) {
                pendingInline = response;
                return true;
            }
            final int gen = ++inlineGen;
            inlineShownAt = System.currentTimeMillis();
            inlineRow.removeAllViews();
            inlineScroll.setVisibility(View.VISIBLE);
            final int[] pending = {0};
            final int[] shown = {0};
            int count = Math.min(5, list.size());
            devInlineChips = count;
            for (int idx = 0; idx < count; idx++) {
                InlineSuggestion sug = list.get(idx);
                // Placeholder slot per chip, in order: inflate callbacks are
                // async and can land out of order, which used to scramble
                // the pinned action away from the front.
                final LinearLayout slot = new LinearLayout(this);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dpPx(52));
                slp.setMargins(dpPx(3), 0, dpPx(3), 0);
                slot.setLayoutParams(slp);
                inlineRow.addView(slot);
                pending[0]++;
                sug.inflate(this, new Size(dpPx(320), dpPx(52)), getMainExecutor(),
                        content -> {
                            if (gen != inlineGen || inlineRow == null) return;
                            pending[0]--;
                            if (content == null) {
                                inlineRow.removeView(slot);
                            } else {
                                // InlineContentView is a SurfaceView: without
                                // z-order-on-top the chips render behind the
                                // keyboard window and look blank/invisible.
                                try { content.setZOrderedOnTop(true); } catch (Exception ignored) {}
                                content.setLayoutParams(new LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.WRAP_CONTENT, dpPx(52)));
                                slot.addView(content);
                                shown[0]++;
                            }
                            if (pending[0] == 0 && shown[0] == 0) clearInline();
                        });
            }
            return true;
        } catch (Exception e) { clearInline(); return false; }
    }
    void clearInline() {
        inlineGen++;
        devInlineChips = 0;
        pendingInline = null;
        inlineShownAt = 0;
        try {
            if (inlineRow != null) inlineRow.removeAllViews();
            if (inlineScroll != null) inlineScroll.setVisibility(View.GONE);
        } catch (Exception ignored) {}
    }

    // Fields where autocorrect/suggestions/learning must stay out:
    // passwords, email, URLs, numbers, and no-suggestions fields.
    boolean sensitiveField() { return cachedSensitive; }
    boolean computeSensitive(EditorInfo ei) {
        try {
            if (ei == null) return false;
            int type = ei.inputType;
            if ((type & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) return true;
            int cls = type & InputType.TYPE_MASK_CLASS;
            if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                    || cls == InputType.TYPE_CLASS_DATETIME) return true;
            // Hint text / field name catch credential fields that only
            // label themselves (no-personalized-learning is handled
            // separately below: search boxes set it too, and killing
            // suggestions there would be wrong).
            String hint = ((ei.hintText != null ? ei.hintText.toString() : "") + " "
                    + (ei.fieldName != null ? ei.fieldName : "")).toLowerCase();
            if (hint.contains("password") || hint.contains("username")
                    || hint.contains("user name") || hint.contains("e-mail")
                    || hint.contains("email") || hint.contains("one-time")
                    || hint.contains("otp") || hint.contains("verification code")
                    || hint.contains("credit card") || hint.contains("card number"))
                return true;
            int var = type & InputType.TYPE_MASK_VARIATION;
            return var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                    || var == InputType.TYPE_TEXT_VARIATION_URI
                    || var == InputType.TYPE_TEXT_VARIATION_FILTER;
        } catch (Exception e) { return false; }
    }

    boolean learningBlocked() {
        return sensitiveField() || incognito() || cachedNoLearning;
    }
    // Password / OTP / card fields: nothing learned, nothing
    // suggested, ever. Email / username fields are sensitive for
    // autocorrect and word learning, but they are exactly where
    // saved-email suggestions and email learning belong -- lumping
    // them in with passwords made email storage look broken.
    boolean passwordField() { return cachedPasswordField; }
    boolean emailField() { return cachedEmailField && !cachedPasswordField; }
    boolean computePasswordField(EditorInfo ei) {
        try {
            if (ei == null) return false;
            int var = ei.inputType & InputType.TYPE_MASK_VARIATION;
            if (var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                    || var == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
                return true;
            String hint = ((ei.hintText != null ? ei.hintText.toString() : "") + " "
                    + (ei.fieldName != null ? ei.fieldName : "")).toLowerCase();
            return hint.contains("password") || hint.contains("one-time")
                    || hint.contains("otp") || hint.contains("verification code")
                    || hint.contains("credit card") || hint.contains("card number")
                    || hint.contains("cvv") || hint.contains("pin code");
        } catch (Exception e) { return false; }
    }
    boolean computeEmailField(EditorInfo ei) {
        try {
            if (ei == null) return false;
            int var = ei.inputType & InputType.TYPE_MASK_VARIATION;
            if (var == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
                return true;
            String hint = ((ei.hintText != null ? ei.hintText.toString() : "") + " "
                    + (ei.fieldName != null ? ei.fieldName : "")).toLowerCase();
            return hint.contains("email") || hint.contains("e-mail")
                    || hint.contains("username") || hint.contains("user name");
        } catch (Exception e) { return false; }
    }

    // ---------- clipboard history (local only, capped) ----------
    // Storage: clipHistory/clipTimes hold every kept clip (pinned and
    // not, newest first); clipPinned is the pinned subset. Retention
    // and count rules live in HubTools.pruneClips and run on startup,
    // on every new clip, and whenever a clipboard setting changes.
    int clipLimit() {
        return HubTools.clampClipLimit(
                flag("patch_clip_long", true) ? Prefs.i(this, "clipLimit", 20) : 20);
    }
    int clipPinnedLimit() {
        return HubTools.clampPinnedLimit(Prefs.i(this, "clipPinnedLimit", 20));
    }
    int clipRetentionH() {
        return HubTools.RETENTION_HOURS[HubTools.retentionIndex(
                Prefs.i(this, "clipRetentionH", 24))];
    }
    List<HubTools.Clip> clipEntriesRaw() {
        List<HubTools.Clip> out = new ArrayList<>();
        java.util.Set<String> pins = new java.util.HashSet<>();
        String pr = Prefs.sp(this).getString("clipPinned", "");
        if (pr != null && !pr.isEmpty())
            for (String x : pr.split("\u0001")) if (!x.isEmpty()) pins.add(x);
        String raw = Prefs.sp(this).getString("clipHistory", "");
        String tr = Prefs.sp(this).getString("clipTimes", "");
        String[] times = (tr == null || tr.isEmpty()) ? new String[0] : tr.split(",");
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (raw != null && !raw.isEmpty()) {
            String[] parts = raw.split("\u0001");
            for (int i = 0; i < parts.length; i++) {
                String t = parts[i];
                if (t.trim().isEmpty() || !seen.add(t)) continue;
                long at = 0;
                if (i < times.length)
                    try { at = Long.parseLong(times[i]); } catch (Exception ignored) {}
                out.add(new HubTools.Clip(t, at, pins.contains(t)));
            }
        }
        // Legacy pins that never landed in history still show up.
        if (pr != null && !pr.isEmpty())
            for (String x : pr.split("\u0001"))
                if (!x.isEmpty() && seen.add(x))
                    out.add(new HubTools.Clip(x, 0, true));
        return out;
    }
    void storeClips(List<HubTools.Clip> clips) {
        StringBuilder sb = new StringBuilder(), tb = new StringBuilder(),
                pb = new StringBuilder();
        for (HubTools.Clip c : clips) {
            if (sb.length() > 0) { sb.append('\u0001'); tb.append(','); }
            sb.append(c.text); tb.append(c.at);
            if (c.pinned) {
                if (pb.length() > 0) pb.append('\u0001');
                pb.append(c.text);
            }
        }
        Prefs.sp(this).edit().putString("clipHistory", sb.toString())
                .putString("clipTimes", tb.toString())
                .putString("clipPinned", pb.toString()).apply();
    }
    List<HubTools.Clip> pruneClipsNow() {
        List<HubTools.Clip> raw = clipEntriesRaw();
        List<HubTools.Clip> kept = HubTools.pruneClips(raw,
                System.currentTimeMillis(), clipRetentionH(), clipLimit(),
                clipPinnedLimit(), flag("patch_clip_retention", true));
        boolean changed = kept.size() != raw.size();
        if (!changed)
            for (int i = 0; i < kept.size(); i++)
                if (!kept.get(i).text.equals(raw.get(i).text)
                        || kept.get(i).pinned != raw.get(i).pinned) {
                    changed = true; break;
                }
        if (changed) storeClips(kept);
        return kept;
    }
    List<HubTools.Clip> clipEntries() { return pruneClipsNow(); }
    List<String> clipHistory() {
        List<String> out = new ArrayList<>();
        for (HubTools.Clip c : clipEntries()) out.add(c.text);
        return out;
    }
    // Primary clip text, or null. Clips the source app marked sensitive
    // (password managers do this) are never stored or previewed.
    String primaryClipText() {
        try {
            if (clipboard == null || !clipboard.hasPrimaryClip()) return null;
            ClipData cd = clipboard.getPrimaryClip();
            if (cd == null || cd.getItemCount() == 0) return null;
            try {
                android.os.PersistableBundle ex = cd.getDescription() != null
                        ? cd.getDescription().getExtras() : null;
                if (ex != null && ex.getBoolean("android.content.extra.IS_SENSITIVE", false))
                    return null;
            } catch (Exception ignored) {}
            CharSequence t = cd.getItemAt(0).coerceToText(this);
            if (t == null) return null;
            String s = t.toString();
            if (s.trim().isEmpty() || s.length() > 4000) return null;
            return s;
        } catch (Exception e) { return null; }
    }
    boolean quickPasteValid() {
        return quickPasteText != null && flag("patch_quick_paste", true)
                && !incognito() && !sensitiveField()
                && System.currentTimeMillis() - quickPasteAt < 10 * 60 * 1000L;
    }
    void refreshQuickPaste(boolean fromListener) {
        String text = primaryClipText();
        if (text == null) {
            if (fromListener) quickPasteText = null;
            return;
        }
        if (fromListener) {
            // An explicit new copy always re-offers, even of the same text.
            quickPasteDismissed = null;
            lastSeenClip = text;
            quickPasteText = text;
            quickPasteAt = System.currentTimeMillis();
            return;
        }
        if (!text.equals(lastSeenClip)) {
            lastSeenClip = text;
            if (!text.equals(quickPasteDismissed)) {
                quickPasteText = text;
                quickPasteAt = System.currentTimeMillis();
            }
        } else if (quickPasteText == null && !text.equals(quickPasteDismissed)
                && quickPasteAt == 0) {
            quickPasteText = text;
            quickPasteAt = System.currentTimeMillis();
        }
    }
    void saveClip() {
        if (learningBlocked()) return;
        if (!flag("patch_clip_enhance", true)) return; // history off
        try {
            String s = primaryClipText(); // sensitive clips never land here
            if (s == null) return;
            List<HubTools.Clip> clips = new ArrayList<>();
            boolean wasPinned = false;
            for (HubTools.Clip c : clipEntriesRaw()) {
                if (c.text.equals(s)) wasPinned = c.pinned;
                else clips.add(c);
            }
            clips.add(0, new HubTools.Clip(s,
                    System.currentTimeMillis(), wasPinned));
            storeClips(HubTools.pruneClips(clips,
                    System.currentTimeMillis(), clipRetentionH(), clipLimit(),
                    clipPinnedLimit(), flag("patch_clip_retention", true)));
        } catch (Exception ignored) {}
    }
    List<String> pinnedClips() {
        List<String> out = new ArrayList<>();
        for (HubTools.Clip c : clipEntries()) if (c.pinned) out.add(c.text);
        return out;
    }
    void togglePin(String text) {
        if (!flag("patch_clip_pin", true)) { toast("pinned clipboard is off in settings"); return; }
        if (clipPinnedLimit() == 0) { toast("pinned max is 0, raise it in clip settings"); return; }
        List<HubTools.Clip> clips = new ArrayList<>();
        HubTools.Clip target = null;
        for (HubTools.Clip c : clipEntriesRaw()) {
            if (c.text.equals(text)) target = c; else clips.add(c);
        }
        if (target == null) return;
        // The clip you just pinned goes first so the pinned cap demotes
        // the oldest pin, never the one you just tapped.
        clips.add(0, new HubTools.Clip(target.text,
                target.at > 0 ? target.at : System.currentTimeMillis(),
                !target.pinned));
        storeClips(HubTools.pruneClips(clips, System.currentTimeMillis(),
                clipRetentionH(), clipLimit(), clipPinnedLimit(),
                flag("patch_clip_retention", true)));
    }
    void deleteClip(String text) {
        List<HubTools.Clip> clips = new ArrayList<>();
        for (HubTools.Clip c : clipEntriesRaw())
            if (!c.text.equals(text)) clips.add(c);
        storeClips(clips);
        if (text != null && text.equals(quickPasteText)) quickPasteText = null;
    }
    /** Clear history; pins stay. */
    void clearClips() {
        List<HubTools.Clip> clips = new ArrayList<>();
        for (HubTools.Clip c : clipEntriesRaw()) if (c.pinned) clips.add(c);
        storeClips(clips);
    }
    void openAppTab(String tabName) {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tabName != null) i.putExtra("tab", tabName);
            startActivity(i);
        } catch (Exception ignored) {}
    }

    // ---------- input actions ----------
    InputConnection ic() { return getCurrentInputConnection(); }
    static boolean isNumericWord(String w) {
        if (w == null || w.isEmpty()) return false;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if (!((c >= '0' && c <= '9') || c == '.')) return false;
        }
        return true;
    }
    // Locally tracked email fragment: emailFragmentFromField() did a
    // getTextBeforeCursor(96) IPC on every suggestion compute (every
    // keystroke). Track it in commit/delete; syncFromField (cursor
    // taps, paste, autofill) reseeds it from the field.
    String emailFragLocal = "";
    void trackEmailFrag(String s) {
        if (s == null) return;
        // Track from the first letter, not from "@": the old version
        // only started at "@", so the fragment was empty for the
        // whole local part and saved emails were never suggested
        // by prefix -- the main way anyone would use them.
        if (s.length() == 1) {
            char c = s.charAt(0);
            if (Character.isLetterOrDigit(c) || "._%+-@".indexOf(c) >= 0) {
                if (c == '@' && emailFragLocal.contains("@")) emailFragLocal = "";
                else emailFragLocal += s;
                if (emailFragLocal.length() > 96)
                    emailFragLocal = emailFragLocal.substring(
                            emailFragLocal.length() - 96);
                return;
            }
            emailFragLocal = "";
            return;
        }
        // Multi-char commit (paste/voice/snippet): keep a trailing
        // fragment if the text ends inside an address, else reset.
        emailFragLocal = TypingTools.emailFragment(s);
    }

    void commit(String s) {
        InputConnection c = ic(); if (c == null) return;
        trackEmailFrag(s);
        // text expander on space
        if(s.equals(" ")&&currentWord.startsWith(";")){String ex=expandSnippet(currentWord);if(ex!=null){c.deleteSurroundingText(currentWord.length(),0);c.commitText(ex+" ",1);TypingTools.Diag.spaceCommit("snippet");currentWord="";syncFromField();if(view!=null)view.invalidate();return;}}
        // double-space period
        if(s.equals(" ")&&flag("patch_double_space",true)&&System.currentTimeMillis()-lastSpaceAt<600&&!lastWasCorrection){
            CharSequence before=c.getTextBeforeCursor(2,0);
            if(before!=null&&before.length()==2&&before.charAt(1)==' '&&Character.isLetterOrDigit(before.charAt(0))){
                c.deleteSurroundingText(1,0);c.commitText(". ",1);TypingTools.Diag.spaceCommit("double-space-period");currentWord="";sentenceStart=true;if(flag("patch_autocap",true)){shift=true;}if(view!=null)view.build();if(view!=null)view.invalidate();return;}
        }
        boolean wasShift = shift || caps;
        if ((s.equals(" ") || s.equals(".") || s.equals(",") || s.equals("!") || s.equals("?") || s.equals(";") || s.equals(":"))
                && currentWord.length() >= 1 && !currentWord.startsWith(";")) {
            if (autocorrectCommit(s, wasShift)) return;
        }
        if (flag("patch_smart_punct", true) && !sensitiveField()
                && (s.equals("\"") || s.equals("'") || s.equals("-") || s.equals("."))) {
            try {
                CharSequence b4 = c.getTextBeforeCursor(2, 0);
                String bb = b4 == null ? "" : b4.toString();
                if (s.equals("\"")) s = (bb.isEmpty() || bb.endsWith(" ") || bb.endsWith("\n")) ? "\u201c" : "\u201d";
                else if (s.equals("'") && !bb.isEmpty() && Character.isLetter(bb.charAt(bb.length() - 1))) s = "\u2019";
                else if (s.equals("-") && bb.endsWith("-")) { c.deleteSurroundingText(1, 0); s = "\u2014"; }
                else if (s.equals(".") && bb.endsWith("..")) { c.deleteSurroundingText(2, 0); s = "\u2026"; }
            } catch (Exception ignored) {}
        }
        if (!s.equals(" ")) { lastCorrected = null; lastOriginal = null; }
        if ((s.equals(" ") || s.equals(".") || s.equals(",") || s.equals("!") || s.equals("?"))
                && !currentWord.isEmpty()) prevWord = currentWord;
        if (s.equals(".") || s.equals("!") || s.equals("?")) sentenceStart = true;
        else if (s.equals(" ") || s.equals(",") || s.equals(";") || s.equals(":")) sentenceStart = false;
        c.commitText(s, 1); if(s.equals(" "))TypingTools.Diag.spaceCommit("normal word="+currentWord); lastSpaceAt=System.currentTimeMillis(); lastWasCorrection=false;
        if (flag("patch_auto_space_punct", false) && !sensitiveField()
                && (s.equals(".") || s.equals(",") || s.equals("!") || s.equals("?") || s.equals(";") || s.equals(":"))) {
            c.commitText(" ", 1);
        }
        if(flag("patch_autocap",true)&&(s.equals(".")||s.equals("!")||s.equals("?")))shift=true;
        if (s.length() > 1) learnEmailsIn(s);
        if (s.length() == 1 && Character.isLetterOrDigit(s.charAt(0))) { currentWord += s.toLowerCase(); currentWordTyped += s; }
        else if (s.equals("'") || s.equals("\u2019")) { currentWord += "'"; currentWordTyped += "'"; }
        else if (s.equals(";") && currentWord.isEmpty()) currentWord = ";"; // snippet start
        else if (s.length() == 1 && "+-*/.".contains(s)
                && isNumericWord(currentWord)) currentWord += s; // calculator / decimal
        else if (s.length() > 1) syncFromField(); // paste, voice, emoji, snippet
        else currentWord = "";
        fieldVersion++;
        if (view != null) view.invalidateToolbar();
    }
    void deleteOne() {
        InputConnection c = ic(); if (c == null) return;
        // Immediate backspace after an autocorrect reverts to what you typed.
        if (flag("patch_autocorrect_undo", true) && lastCorrected != null && lastOriginal != null && currentWord.isEmpty()) {
            try {
                String tail = lastCorrected + lastEnding;
                CharSequence before = c.getTextBeforeCursor(tail.length(), 0);
                if (before != null && before.toString().equals(tail)) {
                    c.deleteSurroundingText(tail.length(), 0);
                    c.commitText(lastOriginal, 1);
                    currentWord = lastOriginal;
                    suppressWord = lastOriginal; if(flag("patch_block_reverted",true))blockWord(lastOriginal+">"+lastCorrected.toLowerCase());
                    lastCorrected = null; lastOriginal = null;
                    if (view != null) view.invalidate();
                    return;
                }
            } catch (Exception ignored) {}
            lastCorrected = null; lastOriginal = null;
        }
        if(!currentWord.isEmpty())wordEdits++;
        if (!emailFragLocal.isEmpty())
            emailFragLocal = emailFragLocal.substring(0, emailFragLocal.length() - 1);
        CharSequence sel = c.getSelectedText(0);
        if (sel != null && sel.length() > 0) {
            c.commitText("", 1);
            syncFromField();
        } else {
            c.deleteSurroundingText(1, 0);
            if (currentWord.length() > 1) {
                // Inside the word being typed: local state is exact,
                // no getTextBeforeCursor IPC per backspace (Gboard
                // tracks the composing word locally too).
                currentWord = currentWord.substring(0, currentWord.length() - 1);
                if (currentWordTyped.length() > 0)
                    currentWordTyped = currentWordTyped.substring(
                        0, currentWordTyped.length() - 1);
                fieldVersion++;
            } else if (currentWord.length() == 1) {
                currentWord = ""; currentWordTyped = "";
                fieldVersion++;
            } else {
                // Deleting a separator / into the previous word:
                // resync so suggestions/autocorrect stay alive.
                syncFromField();
            }
        }
        if (view != null) view.invalidateToolbar();
    }
    // Batched delete for held backspace: one IPC per tick, no field
    // resync per character (that was the jank). Caller syncs on release.
    void deleteChars(int n) {
        if (n <= 0) return;
        InputConnection c = ic(); if (c == null) return;
        lastCorrected = null; lastOriginal = null;
        if(!currentWord.isEmpty())wordEdits++;
        CharSequence sel = c.getSelectedText(0);
        if (sel != null && sel.length() > 0) { c.commitText("", 1); syncFromField(); return; }
        c.deleteSurroundingText(n, 0);
        if (n < emailFragLocal.length())
            emailFragLocal = emailFragLocal.substring(0, emailFragLocal.length() - n);
        else emailFragLocal = "";
        if (n < currentWord.length()) currentWord = currentWord.substring(0, currentWord.length() - n);
        else currentWord = "";
    }
    void deleteWord() {
        InputConnection c = ic(); if (c == null) return;
        CharSequence before = c.getTextBeforeCursor(64, 0);
        if (before == null || before.length() == 0) { deleteOne(); return; }
        String b = before.toString();
        int i = b.length();
        while (i > 0 && b.charAt(i - 1) == ' ') i--;
        while (i > 0 && b.charAt(i - 1) != ' ' && b.charAt(i - 1) != '\n') i--;
        c.deleteSurroundingText(b.length() - i, 0);
        syncFromField();
        if (view != null) view.invalidateToolbar();
    }
    void enter() {
        InputConnection c = ic(); if (c == null) return;
        learnPendingField();
        flushLearn();
        EditorInfo ei = getCurrentInputEditorInfo();
        int action = ei != null ? (ei.imeOptions & EditorInfo.IME_MASK_ACTION) : EditorInfo.IME_ACTION_NONE;
        boolean noEnter = ei != null && (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
        if (!noEnter && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            c.performEditorAction(action);
        } else {
            c.commitText("\n", 1);
        }
        currentWord = ""; prevWord = ""; sentenceStart = true;
        fieldVersion++;
        if (flag("patch_autocap", true) && !sensitiveField()) shift = true;
        if (view != null) view.invalidateToolbar();
    }
    void editAction(int id) {
        InputConnection c = ic(); if (c == null) return;
        if (id == android.R.id.paste && flag("patch_paste_plain", true)) {
            // plain text only, no rich formatting riding along
            try {
                ClipData cd = clipboard != null ? clipboard.getPrimaryClip() : null;
                if (cd != null && cd.getItemCount() > 0) {
                    CharSequence t = cd.getItemAt(0).coerceToText(this);
                    if (t != null) { c.commitText(t.toString(), 1); syncSoon(); return; }
                }
            } catch (Exception ignored) {}
        }
        // android.R.id.selectAll / copy / cut / paste
        c.performContextMenuAction(id);
        if (id == android.R.id.paste || id == android.R.id.cut) syncSoon();
        if (id == android.R.id.copy || id == android.R.id.cut) {
            mainHandler.postDelayed(() -> { saveClip(); refreshQuickPaste(true);
                if (view != null) view.refresh(); }, 60);
        }
    }
    void moveCursor(int dir) {
        InputConnection c = ic(); if (c == null) return;
        int code = dir < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
        c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        syncSoon();
    }

    // ---------- autocorrect (offline, original) ----------
    static final java.util.Map<String,String> FIXES = TypingTools.FIXES;
    static final java.util.Set<String> DICT_SET = new java.util.HashSet<>(java.util.Arrays.asList(DICT));
    // Completion index: dictionary positions by first letter, built
    // once. A keystroke scans one letter bucket (~1/20 of the dict)
    // instead of all 3,759 words + fuzzy distance on most of them.
    static final java.util.Map<Character, java.util.List<Integer>> DICT_BY_FIRST =
        new java.util.HashMap<>();
    static {
        for (int i = 0; i < DICT.length; i++) {
            if (DICT[i].isEmpty()) continue;
            char c = DICT[i].charAt(0);
            java.util.List<Integer> bucket = DICT_BY_FIRST.get(c);
            if (bucket == null) {
                bucket = new java.util.ArrayList<>();
                DICT_BY_FIRST.put(c, bucket);
            }
            bucket.add(i);
        }
    }
    // Parsed-data caches (v0.18.9): userDict() copied the whole map
    // per call (3+ per keystroke), learnedAt() re-split the whole
    // learnedAt string per word (rankedFor called it for EVERY
    // learned word: O(n^2) substrings per keystroke), blockedWords()
    // re-split per scan. Parse once per raw-string change; writers
    // refresh the cache directly. Callers must not mutate the
    // returned map except the dictionary writers, which save after.
    String userDictRawCache = null;
    java.util.Map<String,Integer> userDictCache = null;
    java.util.Map<String,Integer> userDict() {
        String raw = Prefs.sp(this).getString("userDict", "");
        if (userDictCache != null && raw != null && raw.equals(userDictRawCache))
            return userDictCache;
        java.util.Map<String,Integer> m = new java.util.HashMap<>();
        if (raw != null && !raw.isEmpty()) for (String e : raw.split(",")) {
            int i = e.lastIndexOf(':');
            if (i > 0) try { m.put(e.substring(0, i), Integer.parseInt(e.substring(i + 1))); } catch (Exception ignored) {}
        }
        userDictRawCache = raw;
        userDictCache = m;
        return m;
    }
    String learnedAtRawCache = null;
    java.util.Map<String,Long> learnedAtCache = null;
    java.util.Map<String,Long> learnedAtMap(){
        String raw=Prefs.sp(this).getString("learnedAt","");
        if(learnedAtCache!=null&&raw!=null&&raw.equals(learnedAtRawCache))
            return learnedAtCache;
        java.util.Map<String,Long> m=new java.util.HashMap<>();
        if(raw!=null&&!raw.isEmpty())for(String e:raw.split(",")){int i=e.lastIndexOf(':');
            if(i>0)try{m.put(e.substring(0,i),Long.parseLong(e.substring(i+1)));}catch(Exception ignored){}}
        learnedAtRawCache=raw;learnedAtCache=m;return m;
    }
    long learnedAt(String w){
        Long v=learnedAtMap().get(w);
        return v==null?0:v;
    }
    String blockedRawCache = null;
    java.util.Set<String> blockedCache = null;
    java.util.Set<String> blockedWords(){
        String raw=Prefs.sp(this).getString("blockedWords","");
        if(blockedCache!=null&&raw!=null&&raw.equals(blockedRawCache))
            return blockedCache;
        java.util.Set<String> out=new java.util.HashSet<>();
        if(raw!=null&&!raw.isEmpty())out.addAll(java.util.Arrays.asList(raw.split(",")));
        blockedRawCache=raw;blockedCache=out;return out;
    }
    void blockWord(String w){
        java.util.Set<String> b=blockedWords(); b.add(w.toLowerCase());
        String joined=String.join(",",b);
        blockedRawCache=joined;blockedCache=b;
        Prefs.sp(this).edit().putString("blockedWords",joined).apply();
        TypingTools.Diag.log("blocked correction/suggestion "+w);
    }
    // Accidentally saved misspelling? (learned, not explicit, one slip
    // from a real word.) Those must not get protected or predicted.
    String suspectFix(String w,int count){
        return TypingTools.likelyMisspelling(w,count,DICT_SET,FIXES);
    }
    boolean suspectLearned(String w){
        Integer n=userDict().get(w);
        return n!=null&&suspectFix(w,n)!=null;
    }
    // ---- saved emails: frequent addresses, on-device only ----
    // Learned in normal and email/username fields: never password,
    // OTP or card fields, never incognito, never when learning is off.
    // Stored in the same prefs file as the dictionary, so installs-
    // over keeps them; manage/delete in settings > dictionary.
    String emailFragmentFromField() {
        // Local tracking first; the field IPC only runs when local
        // state says an email may be in progress but is incomplete
        // (e.g. right after a cursor tap into an address, where
        // syncFromField already reseeded from the field anyway).
        if (emailFragLocal.contains("@")) return emailFragLocal;
        return emailFragLocal;
    }
    String emailFragmentFromFieldIpc() {
        try {
            InputConnection c = ic();
            CharSequence before = c != null ? c.getTextBeforeCursor(96, 0) : null;
            emailFragLocal = TypingTools.emailFragment(
                before == null ? "" : before.toString());
            return emailFragLocal;
        } catch (Exception e) { return emailFragLocal; }
    }
    boolean emailLearningOn() {
        // Remember Emails is its own toggle (it used to also require
        // Learn My Words, so turning words off silently killed
        // email storage). Email/username fields learn; password,
        // OTP and card fields never do.
        return flag("patch_learn_emails", true)
            && !passwordField() && !incognito() && !cachedNoLearning;
    }
    // Learn whatever complete word/email is sitting in the field
    // right now. Called on enter, field finish, and suggestion
    // picks -- the paths that used to discard it unlearned.
    void learnPendingField() {
        try {
            String local = emailFragLocal;
            String frag = emailFragmentFromFieldIpc();
            if (!TypingTools.isEmail(frag) && TypingTools.isEmail(local))
                frag = local;
            if (TypingTools.isEmail(frag)) { learnEmail(frag); return; }
            if (!currentWord.isEmpty() && !emailFragLocal.contains("@")) {
                final String w = currentWord, pb = prevWord;
                deferLearn(() -> { learnWord(w); recordBigram(pb, w); });
            }
        } catch (Exception ignored) {}
    }
    void learnEmail(String email) {
        if (!emailLearningOn() || !TypingTools.isEmail(email)) return;
        java.util.List<TypingTools.EmailEntry> entries =
            TypingTools.parseEmails(Prefs.sp(this).getString("savedEmails", ""));
        entries = TypingTools.learnEmail(entries, email,
            System.currentTimeMillis(), 50);
        String raw = TypingTools.serializeEmails(entries);
        emailsCache = entries; emailsRawCache = raw;
        Prefs.sp(this).edit().putString("savedEmails", raw).apply();
    }
    void learnEmailsIn(String text) {
        if (!emailLearningOn() || text == null || !text.contains("@")) return;
        for (String e : TypingTools.extractEmails(text)) learnEmail(e);
    }
    String emailsRawCache = null;
    java.util.List<TypingTools.EmailEntry> emailsCache = null;
    java.util.List<TypingTools.EmailEntry> savedEmailEntries() {
        String raw = Prefs.sp(this).getString("savedEmails", "");
        if (emailsCache != null && raw != null && raw.equals(emailsRawCache))
            return emailsCache;
        emailsCache = TypingTools.parseEmails(raw);
        emailsRawCache = raw;
        return emailsCache;
    }
    java.util.List<String> emailSuggestions(String fragment) {
        if (!flag("patch_learn_emails", true) || passwordField() || incognito())
            return new ArrayList<>();
        return TypingTools.rankEmails(fragment, savedEmailEntries(),
            System.currentTimeMillis(), suggCount());
    }
    void learnWord(String w) {
        if (!flag("patch_learn_words", true) || learningBlocked()) return;
        if (w.length() < 3 || !TypingTools.isWordChars(w)) return;
        if (EXPAND.containsKey(w) || w.equals("ur")) return;
        // Never learn a likely typo: that is how a misspelling used to
        // get saved, then protected, then predicted forever. Explicit
        // add (tap typed word / dictionary) still saves anything.
        Integer existing=userDict().get(w);
        if((existing==null||existing<90)&&suspectFix(w,existing==null?0:existing)!=null){
            TypingTools.Diag.log("not learning likely typo "+w);return;
        }
        java.util.Map<String,Integer> m = userDict();
        m.put(w, Math.min(99, (m.containsKey(w) ? m.get(w) : 0) + 1));
        if (m.size() > 400) { // drop least-used
            String worst = null; int min = Integer.MAX_VALUE;
            for (java.util.Map.Entry<String,Integer> e : m.entrySet())
                if (e.getValue() < min) { min = e.getValue(); worst = e.getKey(); }
            if (worst != null) m.remove(worst);
        }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String,Integer> e : m.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        String rawDict=sb.toString();
        userDictRawCache=rawDict;userDictCache=m;
        Prefs.sp(this).edit().putString("userDict", rawDict).apply();
        java.util.Map<String,Long> at=learnedAtMap();
        at.put(w,System.currentTimeMillis());
        StringBuilder ab=new StringBuilder();
        for(java.util.Map.Entry<String,Long> e:at.entrySet()){if(ab.length()>0)ab.append(',');ab.append(e.getKey()).append(':').append(e.getValue());}
        String rawAt2=ab.toString();
        learnedAtRawCache=rawAt2;learnedAtCache=at;
        Prefs.sp(this).edit().putString("learnedAt",rawAt2).apply();
    }
    // QWERTY rows for spatial typo scoring (Gboard/LatinIME style):
    // a slip onto a neighboring key is a cheaper error than a far one.
    static final String[] KB_ROWS = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    static boolean keysAdjacent(char a, char b) {
        if (a == b) return false;
        for (int r = 0; r < KB_ROWS.length; r++) {
            int ia = KB_ROWS[r].indexOf(a);
            if (ia < 0) continue;
            for (int dr = -1; dr <= 1; dr++) {
                int rr = r + dr;
                if (rr < 0 || rr >= KB_ROWS.length) continue;
                int ib = KB_ROWS[rr].indexOf(b);
                if (ib >= 0 && Math.abs(ib - ia) <= 1) return true;
            }
            return false;
        }
        return false;
    }
    // Weighted edit distance: adjacent-key slip 0.5, transposition 0.6,
    // insertion/deletion/far substitution 1.0.
    static double weightedDist(String a, String b) { return TypingTools.weightedDist(a,b); }
    static int editDist(String a, String b, int cap) {
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > cap) return cap + 1;
        int[] prev = new int[lb + 1], cur = new int[lb + 1];
        for (int j = 0; j <= lb; j++) prev[j] = j;
        for (int i = 1; i <= la; i++) {
            cur[0] = i; int rowMin = cur[0];
            for (int j = 1; j <= lb; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
                // transposition (teh -> the)
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1))
                    cur[j] = Math.min(cur[j], prev[j - 1]);
                rowMin = Math.min(rowMin, cur[j]);
            }
            if (rowMin > cap) return cap + 1;
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[lb];
    }

    // Shorthand spelled all the way out. "ur" picks your / you're from the
    // word before it, and the other one still shows in the top bar to tap.
    static final java.util.Map<String,String> EXPAND = new java.util.HashMap<>();
    static final java.util.Set<String> YOURE_AFTER = new java.util.HashSet<>(java.util.Arrays.asList(
        "think","know","guess","hope","sure","said","say","says","if","when","because","but","and",
        "so","that","bet","feel","glad","sorry","hoping","wonder","believe","heard","see"));
    static {
        String[][] e = {
            {"u","you"},{"i","I"},{"urs","yours"},{"ure","you're"},{"yr","your"},
            {"pls","please"},{"plz","please"},{"thx","thanks"},{"ty","thank you"},
            {"bc","because"},{"bcz","because"},{"cuz","because"},{"rn","right now"},
            {"fr","for real"},{"ngl","not going to lie"},{"idk","I don't know"},
            {"imo","in my opinion"},{"tbh","to be honest"},{"btw","by the way"},
            {"asap","as soon as possible"},{"omw","on my way"},{"brb","be right back"},
            {"ttyl","talk to you later"},{"lmk","let me know"},{"nvm","never mind"},
            {"ofc","of course"},{"prob","probably"},{"def","definitely"},{"fav","favorite"},
            {"favs","favorites"},{"thru","through"},{"tho","though"},{"dunno","don't know"},
            {"lemme","let me"},{"gimme","give me"},{"gotcha","got you"},{"wya","where are you"},
            {"hbu","how about you"},{"wyd","what are you doing"},{"smh","shaking my head"},
            {"fyi","for your information"},{"eta","estimated time of arrival"},
            {"pics","pictures"},{"pic","picture"},{"msg","message"},{"msgs","messages"},
            {"appt","appointment"},{"info","information"},{"addr","address"}
        };
        for (String[] x : e) EXPAND.put(x[0], x[1]);
    }
    // Slang that stays if you space it, but the spelled-out version is
    // offered in the top bar. v0.19.3: ALL shorthand lives here now --
    // fr/ngl/rn/u/ur/pls/thx/pics/info used to be force-expanded on
    // space, which is autocorrect rewriting how you actually talk.
    // Only i->I and ure->you're still auto-expand (see expansionFor).
    static final java.util.Map<String,String> EXPAND_ALT = new java.util.HashMap<>();
    static {
        for (java.util.Map.Entry<String,String> x : EXPAND.entrySet())
            if (!x.getKey().equals("i") && !x.getKey().equals("ure"))
                EXPAND_ALT.put(x.getKey(), x.getValue());
        EXPAND.keySet().retainAll(java.util.Arrays.asList("i","ure"));
        EXPAND_ALT.put("gonna","going to"); EXPAND_ALT.put("wanna","want to");
        EXPAND_ALT.put("gotta","have to"); EXPAND_ALT.put("kinda","kind of");
        EXPAND_ALT.put("sorta","sort of"); EXPAND_ALT.put("yeah","yes");
        EXPAND_ALT.put("yep","yes"); EXPAND_ALT.put("nah","no");
    }
    java.util.Map<String,String> personalShortcuts() {
        return TypingTools.parseShortcuts(
            Prefs.sp(this).getString("personalShortcuts", ""));
    }
    String expansionFor(String lw) {
        String mine = flag("patch_personal_shortcuts", true)
            ? personalShortcuts().get(lw) : null;
        if (mine != null) return mine; // your dictionary shortcut
        if (!flag("patch_expand", true)) return null;
        return EXPAND.get(lw); // i / ure only; slang is offer-only
    }
    String expansionAlt(String lw) {
        if (!flag("patch_expand", true)) return null;
        if (lw.equals("ur")) return YOURE_AFTER.contains(prevWord) ? "you're" : "your";
        return EXPAND_ALT.get(lw);
    }
    void saveUserDict(java.util.Map<String,Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String,Integer> e : m.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        String raw=sb.toString();
        userDictRawCache=raw;userDictCache=m;
        Prefs.sp(this).edit().putString("userDict", raw).apply();
    }
    // Explicit dictionary entry (tapped in the top bar): count 99, so it is
    // never autocorrected or expanded away again.
    void addToDictionary(String w) {
        String lw = w.toLowerCase();
        if (!TypingTools.isWordChars(lw) || incognito() || passwordField()) return;
        java.util.Map<String,Integer> m = userDict();
        m.put(lw, 99);
        saveUserDict(m);
        toast("added \u201c" + lw + "\u201d to your dictionary");
    }
    // Auto-protect a word spelled out on purpose: same star tier as an
    // explicit dictionary add, so it is never corrected/expanded away.
    void protectWord(String w){
        if(incognito()||sensitiveField())return;
        java.util.Map<String,Integer> m=userDict();
        if(m.containsKey(w)&&m.get(w)>=90)return;
        m.put(w,99);saveUserDict(m);
        TypingTools.Diag.log("auto-protected spelled-out word "+w);
        toast("keeping \u201c"+w+"\u201d exactly as typed");
    }
    void removeFromDictionary(String w) {
        java.util.Map<String,Integer> m = userDict();
        if (m.remove(w.toLowerCase()) != null) {
            saveUserDict(m);
            toast("removed \u201c" + w.toLowerCase() + "\u201d from your dictionary");
        }
    }
    // Ranked correction candidates (pure scoring in TypingTools,
    // unit-tested off-device): spatial slips + transpositions cheap,
    // first-letter mismatch penalized, frequency/common/context shape
    // the ranking, confidence = ranked score margin + absolute
    // distance. Cached per word+context so the strip and the space
    // commit share one dictionary scan.
    String rankedCacheKey = null;
    List<TypingTools.Candidate> rankedCache = null;
    void ensureContextSets() {
        String key = prevWord + "|" + dataVersion;
        if (!key.equals(ctxCacheKey)) {
            ctxCacheKey = key;
            ctxLearned = prevWord == null || prevWord.isEmpty()
                ? new java.util.HashSet<>() : new java.util.HashSet<>(learnedNext(prevWord));
            ctxNext = new java.util.HashSet<>();
            String[] next = prevWord == null ? null : NEXT_WORD.get(prevWord);
            if (next != null) ctxNext.addAll(java.util.Arrays.asList(next));
        }
    }
    List<TypingTools.Candidate> rankedFor(String w) {
        if (w == null) return new ArrayList<>();
        String lw = w.toLowerCase().replace('\u2019', '\'');
        String key = lw + "|" + prevWord + "|" + suppressWord + "|"
            + dataVersion;
        if (key.equals(rankedCacheKey) && rankedCache != null) return rankedCache;
        ensureContextSets();
        List<TypingTools.Candidate> ranked = TypingTools.rankedCorrections(
            lw, userDict(), learnedAtMap(), System.currentTimeMillis(),
            blockedWords(), ctxLearned, ctxNext,
            expansionFor(lw), suppressWord);
        rankedCacheKey = key;
        rankedCache = ranked;
        return ranked;
    }
    List<String> correctionCandidates(String w) {
        List<String> out = new ArrayList<>();
        for (TypingTools.Candidate c : rankedFor(w)) out.add(c.word);
        return out;
    }
    // Everyday words get a ranking nudge over rarer dictionary neighbors
    // (pro -> problem, not prove; win -> window, not wing).
    static final java.util.Set<String> COMMON = TypingTools.COMMON;
    static double commonBoost(String cand) { return COMMON.contains(cand) ? -0.18 : 0; }
    // Negative = fits the context (learned pair / common next word).
    String ctxCacheKey = null;
    java.util.Set<String> ctxLearned = new java.util.HashSet<>();
    java.util.Set<String> ctxNext = new java.util.HashSet<>();
    double contextPenalty(String cand) {
        if (prevWord == null || prevWord.isEmpty()) return 0;
        ensureContextSets();
        if (ctxLearned.contains(cand)) return -0.8;
        if (ctxNext.contains(cand)) return -0.5;
        return 0;
    }
    // Completions for a partial word, ranked like Gboard's strip:
    // exact prefix first, then one-slip fuzzy prefix (hle -> hello),
    // frequency + context + learned words break ties. This is what
    // makes 2-5 typed letters predict something useful.
    List<String> completionCandidates(String w) {
        List<String> out = new ArrayList<>();
        if (w == null || w.isEmpty() || !TypingTools.isWordChars(w)) return out;
        java.util.Map<String,Integer> ud = userDict();
        // Keep only the best three while scanning: no Object[] per
        // candidate, no full sort, one letter bucket only.
        String[] best = new String[3];
        double[] bestScore = {1e9, 1e9, 1e9};
        java.util.List<Integer> bucket = DICT_BY_FIRST.get(w.charAt(0));
        if (bucket != null) for (int bi = 0; bi < bucket.size(); bi++) {
            int i = bucket.get(bi);
            String cand = DICT[i];
            if (cand.equals(w) || cand.length() <= w.length()
                    && !cand.startsWith(w)) continue;
            double score;
            if (cand.startsWith(w)) {
                score = Math.log1p(i) / 20.0 + (cand.length() - w.length()) * 0.03;
            } else if (w.length() >= 3 && cand.length() >= w.length()) {
                double d = TypingTools.weightedDistCapped(w, cand, w.length(), 1.0);
                if (d <= (w.length() <= 4 ? 0.6 : 1.0)) {
                    score = 1.0 + d + Math.log1p(i) / 20.0 + (cand.length() - w.length()) * 0.03;
                } else if (TypingTools.subsequence(w,cand)) {
                    score = 2.2 + Math.log1p(i) / 20.0 + (cand.length() - w.length()) * 0.03;
                } else continue;
            } else continue;
            if (cand.contains("'")) score += 0.4;
            score += contextPenalty(cand) + commonBoost(cand);
            Integer learned = ud.get(cand);
            if (learned != null) score -= TypingTools.learnedWeight(learned, learnedAt(cand), System.currentTimeMillis());
            if (score < bestScore[2] && !cand.equals(best[0])
                    && !cand.equals(best[1]) && !cand.equals(best[2])) {
                int slot = score < bestScore[0] ? 0 : score < bestScore[1] ? 1 : 2;
                for (int s = 2; s > slot; s--) {
                    best[s] = best[s - 1]; bestScore[s] = bestScore[s - 1];
                }
                best[slot] = cand; bestScore[slot] = score;
            }
        }
        for (java.util.Map.Entry<String,Integer> e : ud.entrySet()) {
            String cand = e.getKey();
            if (cand.equals(w) || !cand.startsWith(w)
                    || cand.equals(best[0]) || cand.equals(best[1])
                    || cand.equals(best[2])
                    || suspectFix(cand,e.getValue())!=null) continue;
            double score = -0.5 - TypingTools.learnedWeight(e.getValue(), learnedAt(cand), System.currentTimeMillis())
                    + contextPenalty(cand);
            if (score < bestScore[2]) {
                int slot = score < bestScore[0] ? 0 : score < bestScore[1] ? 1 : 2;
                for (int s = 2; s > slot; s--) {
                    best[s] = best[s - 1]; bestScore[s] = bestScore[s - 1];
                }
                best[slot] = cand; bestScore[slot] = score;
            }
        }
        for (String cand : best) if (cand != null) out.add(cand);
        return out;
    }
    boolean correctionIsConfident(String w, List<String> cands) {
        if (cands.isEmpty()) return false;
        String lw = w.toLowerCase().replace('\u2019', '\'');
        boolean known = expansionFor(lw) != null || FIXES.containsKey(lw);
        int st = Math.max(0, Math.min(2, Prefs.i(this, "autocorrectStrength", 1)));
        return TypingTools.correctionConfident(lw, rankedFor(w), known, st);
    }
    String autocorrectFor(String w) {
        if (!flag("patch_autocorrect", true) || sensitiveField() || w == null) return null;
        List<String> cands = correctionCandidates(w);
        return correctionIsConfident(w, cands) ? cands.get(0) : null;
    }
    // ---- learned next-word pairs (on-device only) ----
    String bigramsRawCache = null;
    java.util.Map<String,Integer> bigramsCache = null;
    java.util.Map<String,Integer> bigramsMap() {
        String raw = Prefs.sp(this).getString("bigrams", "");
        if (bigramsCache != null && raw != null && raw.equals(bigramsRawCache))
            return bigramsCache;
        java.util.Map<String,Integer> m = new java.util.HashMap<>();
        if (raw != null && !raw.isEmpty()) for (String e : raw.split(",")) {
            int i = e.lastIndexOf(':');
            if (i > 0) try { m.put(e.substring(0, i), Integer.parseInt(e.substring(i + 1))); }
            catch (Exception ignored) {}
        }
        bigramsRawCache = raw; bigramsCache = m; return m;
    }
    void recordBigram(String prev, String next) {
        if (!flag("patch_prediction", true) || learningBlocked()) return;
        if (prev == null || next == null) return;
        prev = prev.toLowerCase(); next = next.toLowerCase();
        if (!TypingTools.isWordChars(prev) || !TypingTools.isWordChars(next)) return;
        java.util.Map<String,Integer> m = bigramsMap();
        String key = prev + ">" + next;
        m.put(key, Math.min(99, (m.containsKey(key) ? m.get(key) : 0) + 1));
        if (m.size() > 400) {
            String worst = null; int min = Integer.MAX_VALUE;
            for (java.util.Map.Entry<String,Integer> e : m.entrySet())
                if (e.getValue() < min) { min = e.getValue(); worst = e.getKey(); }
            if (worst != null) m.remove(worst);
        }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String,Integer> e : m.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        String rawB = sb.toString();
        bigramsRawCache = rawB; bigramsCache = m;
        Prefs.sp(this).edit().putString("bigrams", rawB).apply();
    }
    List<String> learnedNext(String prev) {
        List<String> out = new ArrayList<>();
        if (prev == null || prev.isEmpty()) return out;
        java.util.Map<String,Integer> m = bigramsMap();
        if (m.isEmpty()) return out;
        String prefix = prev.toLowerCase() + ">";
        // Top-3 by count, no split/sort/String[] per call.
        String[] best = new String[3]; int[] bestN = {-1, -1, -1};
        for (java.util.Map.Entry<String,Integer> e : m.entrySet()) {
            String k = e.getKey();
            if (!k.startsWith(prefix)) continue;
            String w = k.substring(prefix.length());
            int n = e.getValue();
            if (n <= bestN[2]) continue;
            int slot = n > bestN[0] ? 0 : n > bestN[1] ? 1 : 2;
            for (int i = 2; i > slot; i--) { best[i] = best[i-1]; bestN[i] = bestN[i-1]; }
            best[slot] = w; bestN[slot] = n;
        }
        for (String w : best) {
            if (w == null || suspectLearned(w)) continue;
            out.add(w); if (out.size() >= 3) break;
        }
        return out;
    }
    void recordTrigram(String a, String b, String next) {
        if (!flag("patch_prediction", true) || learningBlocked()) return;
        if (a == null || b == null || next == null || a.isEmpty() || b.isEmpty()) return;
        a=a.toLowerCase(); b=b.toLowerCase(); next=next.toLowerCase();
        if (!TypingTools.isWordChars(a)||!TypingTools.isWordChars(b)
            ||!TypingTools.isWordChars(next)) return;
        java.util.Map<String,Integer> m = new java.util.HashMap<>();
        String raw = Prefs.sp(this).getString("trigrams", "");
        if (raw != null && !raw.isEmpty()) for (String e : raw.split(",")) {
            int i = e.lastIndexOf(':');
            if (i > 0) try { m.put(e.substring(0,i), Integer.parseInt(e.substring(i+1))); }
            catch (Exception ignored) {}
        }
        String key = a + ">" + b + ">" + next;
        m.put(key, Math.min(99, (m.containsKey(key)?m.get(key):0)+1));
        if (m.size() > 400) { String worst=null; int min=Integer.MAX_VALUE;
            for (java.util.Map.Entry<String,Integer> e:m.entrySet())
                if (e.getValue()<min){min=e.getValue();worst=e.getKey();}
            if (worst!=null) m.remove(worst); }
        StringBuilder sb=new StringBuilder();
        for (java.util.Map.Entry<String,Integer> e:m.entrySet()){
            if(sb.length()>0)sb.append(',');sb.append(e.getKey()).append(':').append(e.getValue());}
        Prefs.sp(this).edit().putString("trigrams", sb.toString()).apply();
    }
    java.util.List<String> learnedTrigramNext() {
        java.util.Map<String,Integer> m = new java.util.HashMap<>();
        String raw = Prefs.sp(this).getString("trigrams", "");
        if (raw != null && !raw.isEmpty()) for (String e : raw.split(",")) {
            int i = e.lastIndexOf(':');
            if (i > 0) try { m.put(e.substring(0,i), Integer.parseInt(e.substring(i+1))); }
            catch (Exception ignored) {}
        }
        java.util.List<String> out = new ArrayList<>();
        for (String w : TypingTools.topNext(m, prevPrevWord + ">" + prevWord, 3))
            if (!suspectLearned(w)) out.add(w);
        return out;
    }
    String applyCase(String corrected, String originalTyped, boolean wasShift) {
        // Case comes from how the word was actually typed (checked by the
        // caller against the field), not from shift state at the space tap.
        if (caps) return corrected.toUpperCase();
        return corrected;
    }
    // Called when a word-ending char (space/punct) is about to commit.
    // Returns true if it handled the commit (correction + ending).
    boolean autocorrectCommit(String ending, boolean wasShift) {
        String w = currentWord;
        if (w.isEmpty() || sensitiveField()) return false;
        // Toggle: no correcting on space (punctuation still corrects).
        // Word still gets learned/predicted, just never replaced.
        boolean correctHere = TypingTools.shouldCorrectOnEnding(ending,
                flag("patch_correct_on_space", true));
        // Auto-protect: spelled out deliberately (edited inside the word,
        // or undid a fix and spaced it again) = keep exactly as typed.
        boolean spelledOut = flag("patch_auto_protect", true)
                && TypingTools.deliberateSpelling(w, wordEdits, w.equals(suppressWord))
                && !EXPAND.containsKey(w) && !w.equals("ur");
        // Email token in the field: never correct its pieces ("com"
        // must not become "come"); learn the full address on ending.
        String emailFrag = emailFragmentFromField();
        if (emailFrag.contains("@")) {
            if ((ending.equals(" ") || ending.equals(",") || ending.equals(";"))
                    && TypingTools.isEmail(emailFrag)) learnEmail(emailFrag);
            wordEdits = 0;
            return false;
        }
        // Capitalized name mid-sentence, checked in the field BEFORE
        // any correction decision (currentWord is lowercased, so the
        // old after-the-fact check could still mangle Cali -> call).
        String typedInField = "";
        try {
            InputConnection cc = ic();
            CharSequence bb = cc != null ? cc.getTextBeforeCursor(w.length(), 0) : null;
            if (bb != null && bb.length() == w.length()) typedInField = bb.toString();
        } catch (Exception ignored) {}
        boolean nameProtected = flag("patch_auto_protect", true)
                && TypingTools.isCapitalizedName(typedInField, sentenceStart,
                        DICT_SET.contains(w));
        String fixed = (correctHere && !spelledOut && !nameProtected)
                ? autocorrectFor(w) : null;
        if (spelledOut || nameProtected) protectWord(w);
        InputConnection c = ic(); if (c == null) return false;
        String prevBefore = prevWord;
        if (fixed == null) {
            final String lw2 = w, pb2 = prevBefore;
            final String pp2 = prevPrevWord;
            deferLearn(() -> { learnWord(lw2); recordBigram(pb2, lw2); recordTrigram(pp2, pb2, lw2); });
            if (w.equals(suppressWord)) suppressWord = null;
            prevPrevWord = prevBefore; prevWord = w; wordEdits=0;
            return false;
        }
        String typed = w;
        try {
            CharSequence b = c.getTextBeforeCursor(w.length(), 0);
            if (b == null || !b.toString().equalsIgnoreCase(w)) {
                // Stale currentWord: never delete unrelated text.
                TypingTools.Diag.log("autocorrect aborted stale word="+w+" field="+(b==null?"null":b));
                syncFromField(); return false;
            }
            typed = b.toString();
        } catch (Exception ignored) { return false; }
        String out = fixed;
        if (typed.length() > 1 && typed.equals(typed.toUpperCase()) && !typed.equals(typed.toLowerCase()))
            out = fixed.toUpperCase();
        else if (!typed.isEmpty() && Character.isUpperCase(typed.charAt(0)))
            out = Character.toUpperCase(fixed.charAt(0)) + fixed.substring(1);
        else out = applyCase(fixed, w, wasShift);
        c.beginBatchEdit(); try{c.deleteSurroundingText(w.length(), 0); c.commitText(out + ending, 1);}finally{c.endBatchEdit();} if(ending.equals(" ")){TypingTools.Diag.spaceCommit("autocorrect "+w+"->"+out); lastSpaceAt=System.currentTimeMillis(); lastWasCorrection=true;} TypingTools.Diag.log("correction "+w+" -> "+out+" ending=["+ending+"]");
        lastOriginal = w; lastCorrected = out; lastEnding = ending;
        String[] outParts = out.toLowerCase().split(" ");
        final String pb3 = prevBefore, op0 = outParts[0];
        final String pp3 = prevPrevWord;
        deferLearn(() -> { recordBigram(pb3, op0); recordTrigram(pp3, pb3, op0); });
        prevPrevWord = prevBefore; prevWord = outParts[outParts.length - 1];
        currentWord = ""; wordEdits=0;
        suppressWord = null;
        sentenceStart = ending.equals(".") || ending.equals("!") || ending.equals("?");
        if (flag("patch_autocap", true) && (ending.equals(".") || ending.equals("!") || ending.equals("?"))) shift = true;
        fieldVersion++;
        if (view != null) view.invalidateToolbarAndBottom();
        return true;
    }
    static final java.util.Map<String,String[]> NEXT_WORD = new java.util.HashMap<>();
    static {
        NEXT_WORD.put("thank", new String[]{"you","you so much","for"});
        NEXT_WORD.put("thanks", new String[]{"for","again","so much"});
        NEXT_WORD.put("good", new String[]{"morning","night","luck"});
        NEXT_WORD.put("how", new String[]{"are you","is","about"});
        NEXT_WORD.put("are", new String[]{"you","we","they"});
        NEXT_WORD.put("i", new String[]{"am","will","think"});
        NEXT_WORD.put("going", new String[]{"to","home","out"});
        NEXT_WORD.put("want", new String[]{"to","you","it"});
        NEXT_WORD.put("see", new String[]{"you","it","you later"});
        NEXT_WORD.put("love", new String[]{"you","it","this"});
        NEXT_WORD.put("right", new String[]{"now","here","away"});
        NEXT_WORD.put("for", new String[]{"real","you","sure"});
        NEXT_WORD.put("you", new String[]{"are","know","too"});
        NEXT_WORD.put("your", new String[]{"welcome","phone","house"});
        NEXT_WORD.put("you're", new String[]{"welcome","right","good"});
        NEXT_WORD.put("i'm", new String[]{"good","sorry","going"});
        NEXT_WORD.put("it's", new String[]{"good","fine","okay"});
        NEXT_WORD.put("that's", new String[]{"good","fine","right"});
        NEXT_WORD.put("what", new String[]{"is","are","time"});
        NEXT_WORD.put("where", new String[]{"are you","is","you at"});
        NEXT_WORD.put("when", new String[]{"are","is","you"});
        NEXT_WORD.put("why", new String[]{"not","is","are"});
        NEXT_WORD.put("can", new String[]{"you","i","we"});
        NEXT_WORD.put("could", new String[]{"you","be","i"});
        NEXT_WORD.put("will", new String[]{"be","you","i"});
        NEXT_WORD.put("would", new String[]{"you","be","love"});
        NEXT_WORD.put("do", new String[]{"you","not","it"});
        NEXT_WORD.put("did", new String[]{"you","it","not"});
        NEXT_WORD.put("have", new String[]{"you","a","to"});
        NEXT_WORD.put("has", new String[]{"been","to","it"});
        NEXT_WORD.put("was", new String[]{"good","just","not"});
        NEXT_WORD.put("were", new String[]{"you","going","there"});
        NEXT_WORD.put("is", new String[]{"it","that","good"});
        NEXT_WORD.put("it", new String[]{"is","was","will"});
        NEXT_WORD.put("this", new String[]{"is","one","week"});
        NEXT_WORD.put("that", new String[]{"is","was","sounds"});
        NEXT_WORD.put("in", new String[]{"the","a","my"});
        NEXT_WORD.put("on", new String[]{"the","my","it"});
        NEXT_WORD.put("at", new String[]{"the","home","least"});
        NEXT_WORD.put("to", new String[]{"the","be","go"});
        NEXT_WORD.put("of", new String[]{"the","my","course"});
        NEXT_WORD.put("with", new String[]{"you","me","the"});
        NEXT_WORD.put("my", new String[]{"phone","house","bad"});
        NEXT_WORD.put("me", new String[]{"know","too","out"});
        NEXT_WORD.put("we", new String[]{"can","are","should"});
        NEXT_WORD.put("they", new String[]{"are","were","have"});
        NEXT_WORD.put("he", new String[]{"is","was","said"});
        NEXT_WORD.put("she", new String[]{"is","was","said"});
        NEXT_WORD.put("not", new String[]{"sure","yet","bad"});
        NEXT_WORD.put("just", new String[]{"got","want","now"});
        NEXT_WORD.put("so", new String[]{"much","good","far"});
        NEXT_WORD.put("very", new String[]{"much","good","soon"});
        NEXT_WORD.put("more", new String[]{"than","time","of"});
        NEXT_WORD.put("all", new String[]{"good","the","day"});
        NEXT_WORD.put("get", new String[]{"home","it","there"});
        NEXT_WORD.put("got", new String[]{"it","you","home"});
        NEXT_WORD.put("come", new String[]{"on","over","home"});
        NEXT_WORD.put("let", new String[]{"me","us","it"});
        NEXT_WORD.put("sounds", new String[]{"good","great","fun"});
        NEXT_WORD.put("looks", new String[]{"good","great","like"});
        NEXT_WORD.put("feel", new String[]{"like","good","better"});
        NEXT_WORD.put("hope", new String[]{"you","it","so"});
        NEXT_WORD.put("sorry", new String[]{"about","for","i"});
        NEXT_WORD.put("please", new String[]{"let","send","help"});
        NEXT_WORD.put("hello", new String[]{"there","how","everyone"});
        NEXT_WORD.put("hey", new String[]{"there","how","you"});
        NEXT_WORD.put("okay", new String[]{"sounds","thanks","cool"});
        NEXT_WORD.put("yeah", new String[]{"i","that","sounds"});
        NEXT_WORD.put("no", new String[]{"way","problem","worries"});
        NEXT_WORD.put("yes", new String[]{"please","i","that"});
        NEXT_WORD.put("home", new String[]{"now","soon","safe"});
        NEXT_WORD.put("back", new String[]{"home","soon","to"});
        NEXT_WORD.put("out", new String[]{"of","there","now"});
        NEXT_WORD.put("up", new String[]{"to","now","with"});
        NEXT_WORD.put("down", new String[]{"to","there","for"});
        NEXT_WORD.put("over", new String[]{"there","here","to"});
        NEXT_WORD.put("about", new String[]{"it","that","you"});
        NEXT_WORD.put("after", new String[]{"that","work","school"});
        NEXT_WORD.put("before", new String[]{"that","work","you"});
        NEXT_WORD.put("because", new String[]{"i","it","you"});
        NEXT_WORD.put("but", new String[]{"i","it","still"});
        NEXT_WORD.put("and", new String[]{"then","i","you"});
        NEXT_WORD.put("or", new String[]{"not","something","whatever"});
        NEXT_WORD.put("if", new String[]{"you","it","i"});
        NEXT_WORD.put("one", new String[]{"more","of","day"});
        NEXT_WORD.put("two", new String[]{"more","of","days"});
        NEXT_WORD.put("new", new String[]{"one","phone","game"});
        NEXT_WORD.put("first", new String[]{"time","one","day"});
        NEXT_WORD.put("last", new String[]{"night","time","week"});
        NEXT_WORD.put("next", new String[]{"time","week","one"});
        NEXT_WORD.put("little", new String[]{"bit","more","one"});
        NEXT_WORD.put("big", new String[]{"deal","one","thanks"});
    }
    static final java.util.Map<String,String> EMOJI_WORDS = new java.util.HashMap<>();
    static { String[][] ew = {{"fire","🔥"},{"love","❤️"},{"heart","💜"},{"cat","🐱"},{"dog","🐶"},
        {"money","💸"},{"car","🚗"},{"drift","🏎️"},{"pizza","🍕"},{"coffee","☕"},{"sleep","😴"},
        {"happy","😊"},{"laugh","😂"},{"cool","😎"},{"star","⭐"},{"moon","🌙"},{"sun","☀️"},
        {"party","🎉"},{"game","🎮"},{"music","🎵"},{"pink","💖"},{"purple","💜"},{"sleek","◐"}};
        for (String[] e : ew) EMOJI_WORDS.put(e[0], e[1]); }
    static final String QUICK_PASTE = "\u0002paste";
    int suggCountCache = 3, suggCountVer = -1;
    int suggCount() {
        if (suggCountVer != prefVersion) {
            suggCountVer = prefVersion;
            suggCountCache = SettingsCatalog.clampSuggCount(
                Prefs.i(this, "suggCount", 3));
        }
        return suggCountCache;
    }
    List<String> suggestions() {
        // Cached with a cheap stamp. The old stamp hashed the whole
        // userDict/bigrams/savedEmails strings, read ~15 prefs, and
        // did a getTextBeforeCursor(96) IPC (email fragment) on EVERY
        // draw frame -- including every 16ms animation tick. Now:
        // word state + version counters only. Email fragment is read
        // once inside computeSuggestions, only on a cache miss.
        int stamp = currentWord.hashCode() * 31 + currentWordTyped.hashCode();
        stamp = stamp * 31 + prevWord.hashCode();
        stamp = stamp * 31 + fieldVersion;
        stamp = stamp * 31 + prefVersion;
        stamp = stamp * 31 + dataVersion;
        stamp = stamp * 31 + (sentenceStart ? 1 : 0);
        stamp = stamp * 31 + (cachedSensitive ? 1 : 0);
        stamp = stamp * 31 + (quickPasteValid() ? (int) quickPasteAt : 0);
        if (suggCache != null && stamp == suggCacheStamp) return suggCache;
        List<String> out = computeSuggestions();
        if (Prefs.b(this, "dev_typing_debug", false)) {
            boolean sens = sensitiveField();
            if (sens) {
                devTyping = "sensitive field: word state hidden, protections active";
            } else {
                StringBuilder ann = new StringBuilder();
                for (String w : out) {
                    if (ann.length() > 0) ann.append(", ");
                    String src = w.equals(QUICK_PASTE) ? "quick-paste"
                        : w.startsWith("\uFF0B") ? "typed-word"
                        : w.startsWith("\u2713 ") ? "autocorrect"
                        : currentWord.isEmpty() ? "next-word" : "completion";
                    ann.append(w.equals(QUICK_PASTE) ? "<paste chip>" : w)
                       .append(" [").append(src).append("]");
                }
                String decision = "no word being typed";
                if (!currentWord.isEmpty() && flag("patch_autocorrect", true)) {
                    java.util.List<String> cands = correctionCandidates(currentWord);
                    decision = cands.isEmpty() ? "no correction candidates"
                        : correctionIsConfident(currentWord, cands)
                            ? "confident fix: " + cands.get(0)
                            : "not confident, candidates in top bar: " + cands;
                }
                devTyping = "current='" + currentWord + "' prev='" + prevWord
                    + "' sentenceStart=" + sentenceStart
                    + "\nsuggestions: " + ann
                    + "\nautocorrect: " + decision
                    + "\nuserDictWords=" + userDict().size()
                    + " dictWords=" + DICT.length;
            }
            devClipState = "quickPaste=" + quickPasteValid()
                + (quickPasteValid()
                    ? " ageMs=" + (System.currentTimeMillis() - quickPasteAt) : "")
                + " clipCount=" + clipHistory().size()
                + " pinned=" + pinnedClips().size()
                + " inlineChips=" + devInlineChips
                + " sensitiveField=" + sens
                + " incognito=" + incognito();
        }
        suggCache = out;
        suggCacheStamp = stamp;
        return out;
    }
    List<String> computeSuggestions() {
        List<String> out = new ArrayList<>();
        if (passwordField()) { out.add("\uD83D\uDD11 autofill ready"); return out; }
        if (emailField()) {
            // Login email/username box: saved addresses first (top
            // ones even before typing), autofill hint only if none.
            if (!incognito()) {
                java.util.List<String> emails =
                        emailSuggestions(emailFragmentFromField());
                if (!emails.isEmpty())
                    return TypingTools.dedupe(emails, suggCount());
            }
            out.add("\uD83D\uDD11 autofill ready");
            return out;
        }
        if (sensitiveField()) { out.add("\uD83D\uDD11 autofill ready"); return out; }
        if (incognito()) { out.add("\uD83D\uDD76 Incognito"); return out; }
        if (flag("patch_grammar", true) && !prevWord.isEmpty() && prevWord.equals(currentWord)
                && currentWord.length() >= 2) { out.add("\u26A0 double word"); return out; }
        if (flag("patch_calculator", true)) {
            Double r = calcFromField();
            if (r != null) {
                String v = (r == Math.floor(r)) ? String.valueOf(r.longValue()) : String.valueOf(r);
                out.add("=" + v);
                return out;
            }
        }
        boolean suggOff = !Prefs.suggestions(this);
        if (!suggOff && flag("patch_per_app", true)) {
            try { EditorInfo ei = getCurrentInputEditorInfo();
                String no = Prefs.sp(this).getString("noSuggestApps", "");
                if (ei != null && ei.packageName != null && no != null
                        && ("," + no + ",").contains("," + ei.packageName + ",")) suggOff = true;
            } catch (Exception ignored) {}
        }
        // Nothing being typed: quick paste first (if you just copied
        // something), then next-word prediction. Quick paste is a
        // clipboard feature, so it shows even with suggestions off.
        if (currentWord.isEmpty()) {
            if (quickPasteValid()) out.add(QUICK_PASTE);
            if (!suggOff && flag("patch_prediction", true)) {
                if (sentenceStart) {
                    for (String w : new String[]{"I", "The", "Thanks"})
                        if (out.size() < suggCount()) out.add(w);
                } else {
                    for (String w : learnedTrigramNext())
                        if (!out.contains(w) && out.size() < suggCount()) out.add(w);
                    for (String w : learnedNext(prevWord))
                        if (!out.contains(w) && out.size() < suggCount()) out.add(w);
                    String[] next = NEXT_WORD.get(prevWord);
                    if (next != null) for (String w : next)
                        if (!out.contains(w) && out.size() < suggCount()) out.add(w);
                    for (String w : new String[]{"the", "and", "to"})
                        if (!out.contains(w) && out.size() < suggCount()) out.add(w);
                }
            }
            return TypingTools.dedupe(out,suggCount());
        }
        // Saved emails: typing a prefix or the @ offers the full
        // address in the strip; tap inserts it whole.
        String emailFrag = emailFragmentFromField();
        if (!suggOff && emailFrag.contains("@")) {
            java.util.List<String> emails = emailSuggestions(emailFrag);
            if (!emails.isEmpty()) return TypingTools.dedupe(emails, suggCount());
            return out;
        }
        if (suggOff) return out;
        if (flag("patch_emoji_predict", true)) {
            String em = EMOJI_WORDS.get(currentWord);
            if (em != null) out.add(em);
        }
        boolean nameTyped = flag("patch_auto_protect", true)
                && currentWordTyped.length() == currentWord.length()
                && TypingTools.isCapitalizedName(currentWordTyped, sentenceStart,
                        DICT_SET.contains(currentWord));
        List<String> cands = flag("patch_autocorrect", true) && !nameTyped
                ? correctionCandidates(currentWord) : new ArrayList<>();
        String fix = correctionIsConfident(currentWord, cands) && !cands.isEmpty()
                ? cands.get(0) : null;
        String alt = expansionAlt(currentWord);
        // Your typed word itself, first in the top bar like Gboard.
        // Tap it to put it in your dictionary and keep it exactly as typed.
        if (flag("patch_typed_word", true) && currentWord.length() >= 2
                && TypingTools.isWordChars(currentWord)) {
            java.util.Map<String,Integer> ud = userDict();
            boolean mine = ud.containsKey(currentWord) && ud.get(currentWord) >= 90;
            out.add(mine ? "\u201c" + currentWord + "\u201d" : "\uFF0B" + currentWord);
        }
        if (fix != null && !out.contains("\u2713 " + fix)) out.add("\u2713 " + fix);
        // Completions next: with only a few letters typed, "hel" wants
        // hello/help, not loose corrections of the fragment itself.
        // Corrections only fill leftover slots (full-word typos like
        // keybord have no completions, so they still surface).
        if (flag("patch_prediction", true)) {
            for (String w : completionCandidates(currentWord)) {
                if (out.size() >= suggCount()) break;
                if (!w.equals(fix) && !out.contains(w)) out.add(w);
            }
        }
        if (alt != null && !alt.equals(fix) && out.size() < suggCount() && !out.contains(alt)) out.add(alt);
        for (String cand : cands) {
            if (out.size() >= suggCount()) break;
            if (!cand.equals(fix) && !out.contains(cand)) out.add(cand);
        }
        // Typing an email's prefix (2+ letters) puts the saved
        // address first, normal suggestions fill the rest.
        if (!suggOff && emailFrag.length() >= 2) {
            java.util.List<String> merged = new ArrayList<>();
            merged.addAll(emailSuggestions(emailFrag));
            merged.addAll(out);
            return TypingTools.dedupe(merged, suggCount());
        }
        return TypingTools.dedupe(out,suggCount());
    }
    static final java.util.regex.Pattern CALC_TAIL =
        java.util.regex.Pattern.compile("([0-9.]+[+\\-*/][0-9.]+)$");
    static final java.util.regex.Pattern CALC_EXPR =
        java.util.regex.Pattern.compile("([0-9.]+)([+\\-*/])([0-9.]+)");
    Double calcFromField() {
        // Only touch the field when the word being typed could be an
        // expression tail; this used to IPC + Pattern.compile on
        // every keystroke, letters included.
        if (currentWord.isEmpty()) return null;
        boolean calcish = false;
        for (int i = 0; i < currentWord.length(); i++) {
            char ch = currentWord.charAt(i);
            if (ch >= '0' && ch <= '9') calcish = true;
            else if (ch != '.' && ch != '+' && ch != '-' && ch != '*'
                    && ch != '/') { calcish = false; break; }
        }
        if (!calcish) return null;
        try {
            InputConnection c = ic();
            CharSequence before = c != null ? c.getTextBeforeCursor(24, 0) : null;
            if (before == null) return null;
            java.util.regex.Matcher m = CALC_TAIL.matcher(before.toString());
            if (!m.find()) return null;
            return calcExpr(m.group(1));
        } catch (Exception e) { return null; }
    }
    void pickSuggestion(String w) {
        InputConnection c = ic(); if (c == null) return;
        if (w.equals(QUICK_PASTE)) {
            if (!quickPasteValid()) return;
            String text = quickPasteText;
            quickPasteDismissed = text;
            quickPasteText = null;
            c.commitText(text, 1);
            syncFromField();
            mode = MODE_ALPHA;
            if (view != null) view.refresh();
            return;
        }
        if (w.startsWith("=")) {
            // replace the whole expression before the cursor, not just the
            // current word fragment
            try {
                CharSequence before = c.getTextBeforeCursor(24, 0);
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("([0-9.]+[+\\-*/][0-9.]+)$")
                        .matcher(before == null ? "" : before.toString());
                if (m.find()) c.deleteSurroundingText(m.group(1).length(), 0);
                else if (currentWord.length() > 0) c.deleteSurroundingText(currentWord.length(), 0);
            } catch (Exception ignored) {}
            c.commitText(w.substring(1) + " ", 1);
            currentWord = ""; sentenceStart = false;
            if (view != null) view.invalidate();
            return;
        }
        if (TypingTools.isEmail(w)) {
            String frag = emailFragmentFromFieldIpc();
            try {
                CharSequence b = frag.isEmpty() ? null
                    : c.getTextBeforeCursor(frag.length(), 0);
                if (b != null && b.toString().equalsIgnoreCase(frag))
                    c.deleteSurroundingText(frag.length(), 0);
                else if (currentWord.length() > 0)
                    c.deleteSurroundingText(currentWord.length(), 0);
            } catch (Exception ignored) {}
            // No trailing space in a login field: it breaks the
            // address and some forms reject it outright.
            c.commitText(emailField() ? w : w + " ", 1);
            emailFragLocal = w;
            learnEmail(w);
            currentWord = ""; currentWordTyped = ""; wordEdits = 0;
            sentenceStart = false;
            if (view != null) view.invalidate();
            return;
        }
        if (w.contains("Incognito") || w.contains("double word") || w.contains("autofill")) return;
        String prevBefore = prevWord;
        if (w.startsWith("\uFF0B")) { // typed word: add to your dictionary, keep as typed
            String typed = w.substring(1);
            addToDictionary(typed);
            w = typed;
        } else if (w.startsWith("\u201c") && w.endsWith("\u201d")) {
            w = w.substring(1, w.length() - 1);
        }
        if (w.startsWith("\u2713 ")) w = w.substring(2);
        // Delete exactly the typed word as it sits in the field. If the
        // field no longer ends with it (cursor moved), resync and bail
        // instead of eating unrelated characters.
        boolean typedAllCaps = false;
        if (currentWord.length() > 0) {
            try {
                CharSequence b = c.getTextBeforeCursor(currentWord.length(), 0);
                if (b == null || !b.toString().toLowerCase().equals(currentWord)) {
                    syncFromField();
                    if (view != null) view.invalidate();
                    return;
                }
                typedAllCaps = b.length() > 1
                        && b.toString().equals(b.toString().toUpperCase())
                        && !b.toString().equals(b.toString().toLowerCase());
            } catch (Exception ignored) {}
            c.deleteSurroundingText(currentWord.length(), 0);
        }
        String out = (shift || caps) && !w.isEmpty()
                ? Character.toUpperCase(w.charAt(0)) + w.substring(1) : w;
        if (caps || (typedAllCaps && flag("patch_keep_caps", true))) out = w.toUpperCase();
        c.commitText(out + " ", 1);
        String[] pw = out.toLowerCase().split(" ");
        // Picking a completion/correction is using the word: learn
        // it, or dictionary words picked from the strip never stick.
        final String picked = pw[pw.length - 1];
        deferLearn(() -> learnWord(picked));
        recordBigram(prevBefore, pw[0]); recordTrigram(prevPrevWord, prevBefore, pw[0]);
        if (pw.length > 1) recordBigram(pw[0], pw[1]);
        prevPrevWord = pw.length > 1 ? pw[pw.length-2] : prevBefore;
        prevWord = pw[pw.length - 1];
        currentWord = ""; wordEdits=0;
        sentenceStart = false;
        if (shift && !caps) shift = false;
        if (view != null) view.invalidate();
    }
    String glideWord(String path) {
        if (path.length() < 3) return null;
        String best = null; int bestScore = -1;
        char first = path.charAt(0), last = path.charAt(path.length() - 1);
        for (String w : DICT) {
            if (w.length() < 3 || w.charAt(0) != first || w.charAt(w.length() - 1) != last) continue;
            int j = 0;
            for (int i = 0; i < path.length() && j < w.length(); i++) if (path.charAt(i) == w.charAt(j)) j++;
            if (j == w.length()) {
                int score = w.length() * 2 - Math.abs(path.length() - w.length());
                if (score > bestScore) { bestScore = score; best = w; }
            }
        }
        return best;
    }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    boolean incognitoCache=false; int incognitoVer=-1;
    boolean incognito(){
        if(incognitoVer!=prefVersion){incognitoVer=prefVersion;
            incognitoCache=Prefs.b(this,"patch_incognito",false)
                ||Prefs.b(this,"patch_always_incognito",false);}
        return incognitoCache;
    }
    final java.util.HashMap<String,Boolean> flagCache=new java.util.HashMap<>();
    final java.util.HashMap<String,Boolean> flagCacheF=new java.util.HashMap<>();
    int flagCacheVer=-1;
    boolean flag(String k,boolean d){
        // Cached per prefVersion: flag() sits in touch/move/draw
        // paths. Two maps by default value so the cache key needs no
        // string concatenation allocation per call.
        if(flagCacheVer!=prefVersion){flagCache.clear();flagCacheF.clear();flagCacheVer=prefVersion;}
        java.util.HashMap<String,Boolean> map=d?flagCache:flagCacheF;
        Boolean v=map.get(k);
        if(v==null){v=Prefs.b(this,k,d);map.put(k,v);}
        return v;
    }
    String expandSnippet(String w){
        if(!flag("patch_snippets",true))return null;
        java.text.SimpleDateFormat df=new java.text.SimpleDateFormat("MMM d, yyyy",java.util.Locale.US);
        java.text.SimpleDateFormat tf=new java.text.SimpleDateFormat("h:mm a",java.util.Locale.US);
        if(w.equals(";date"))return df.format(new java.util.Date());
        if(w.equals(";time"))return tf.format(new java.util.Date());
        if(w.equals(";sig"))return "- Cali";
        if(w.equals(";clip")){String t=primaryClipText();return t==null?"":t;}
        String raw=Prefs.sp(this).getString("snippets","");
        if(raw!=null)for(String line:raw.split("\n")){int eq=line.indexOf('=');if(eq>0&&line.substring(0,eq).trim().equals(w))return line.substring(eq+1);}
        return null;
    }
    Double calcExpr(String expr){
        try{expr=expr.replace("x","*").replace("÷","/");
            java.util.regex.Matcher m=CALC_EXPR.matcher(expr);
            if(!m.matches())return null;double a=Double.parseDouble(m.group(1)),b=Double.parseDouble(m.group(3));
            switch(m.group(2)){case "+":return a+b;case "-":return a-b;case "*":return a*b;case "/":return b==0?null:a/b;}
        }catch(Exception ignored){}return null;
    }

    void startVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast("microphone is off. turn it on in sleekboard");
            try {
                Intent i = new Intent(this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception ignored) {}
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("no voice typing on this phone");
            return;
        }
        try {
            if (recognizer != null) recognizer.destroy();
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle p) { toast("listening..."); }
                public void onBeginningOfSpeech() {}
                public void onRmsChanged(float v) {}
                public void onBufferReceived(byte[] b) {}
                public void onEndOfSpeech() {}
                public void onError(int e) { toast("voice broke (error " + e + "), check your microphone and retry"); }
                public void onResults(Bundle r) {
                    ArrayList<String> m = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (m != null && !m.isEmpty()){String t=m.get(0).trim();
                    if(flag("patch_voice_commands",true)){
                        t=t.replaceAll("(?i)\\bnew line\\b","\n").replaceAll("(?i)\\bperiod\\b",".")
                           .replaceAll("(?i)\\bcomma\\b",",").replaceAll("(?i)\\bquestion mark\\b","?")
                           .replaceAll("(?i)\\bexclamation mark\\b","!").replaceAll("(?i)\\bcolon\\b",":")
                           .replace(" .",".").replace(" ,",",").replace(" ?","?").replace(" !","!").trim();}if(flag("patch_voice_punct",true)&&!t.isEmpty()){t=Character.toUpperCase(t.charAt(0))+t.substring(1);if(!".!?".contains(t.substring(t.length()-1)))t+=".";}commit(t+" ");if(flag("patch_voice_beep",false))try{android.media.ToneGenerator tg=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,60);tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP,120);}catch(Exception ignored){}}
                    else toast("did not catch that, again?");
                }
                public void onPartialResults(Bundle r) {}
                public void onEvent(int t, Bundle p) {}
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            recognizer.startListening(i);
        } catch (Exception e) {
            toast("voice won't start: " + e.getMessage());
        }
    }
    void showPicker() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showInputMethodPicker();
    }
    int buzzVer=-1; boolean buzzVibrate=true; float buzzVol=0.5f;
    VibrationEffect buzzEffect=null; VibrationEffect buzzSpaceEffect=null;
    int mechPendingKeys=0;
    final java.util.HashMap<Integer,android.media.AudioTrack> mechTracks=new java.util.HashMap<>();
    void flushMechPoints(){
        if(mechPendingKeys<=0)return;
        try{int pts=Prefs.i(this,"mechPoints",0)+mechPendingKeys;
            int tot=Prefs.i(this,"mechKeysTotal",0)+mechPendingKeys;
            Prefs.sp(this).edit().putInt("mechPoints",pts)
                .putInt("mechKeysTotal",tot).apply();
        }catch(Throwable ignored){}
        mechPendingKeys=0;
    }
    void playMechSound(String keyId){
        try{
            int kind="space".equals(keyId)?1:"enter".equals(keyId)?2
                :"del".equals(keyId)?3:0;
            int snd=MechTools.clampSound(Prefs.i(this,"mechSound",0));
            int cacheKey=snd*4+kind;
            android.media.AudioTrack tr=mechTracks.get(cacheKey);
            if(tr==null){
                short[] pcm=MechTools.synthSound(snd,kind,22050);
                tr=new android.media.AudioTrack(
                    android.media.AudioManager.STREAM_MUSIC,22050,
                    android.media.AudioFormat.CHANNEL_OUT_MONO,
                    android.media.AudioFormat.ENCODING_PCM_16BIT,
                    pcm.length*2,android.media.AudioTrack.MODE_STATIC);
                tr.write(pcm,0,pcm.length);
                if(mechTracks.size()>24){for(android.media.AudioTrack old:mechTracks.values())try{old.release();}catch(Throwable ignored){}mechTracks.clear();}
                mechTracks.put(cacheKey,tr);
            }
            tr.stop(); tr.reloadStaticData();
            tr.setVolume(Math.max(0f,Math.min(1f,buzzVol)));
            tr.play();
        }catch(Throwable ignored){}
    }
    void buzz() {
        if(buzzVer!=prefVersion){buzzVer=prefVersion;
            buzzVibrate=Prefs.vibrate(this);
            buzzVol=Math.max(0,Math.min(100,Prefs.i(this,"soundVolume",50)))/100f;
            buzzEffect=Build.VERSION.SDK_INT>=26
                ?VibrationEffect.createOneShot(10,Math.max(1,Math.min(255,Prefs.i(this,"vibIntensity",120))))
                :null;
            buzzSpaceEffect=Build.VERSION.SDK_INT>=26
                ?VibrationEffect.createOneShot(14,Math.max(1,Math.min(255,Prefs.i(this,"vibSpaceIntensity",170))))
                :null;}
        mechPendingKeys++;
        String buzzKey=view!=null&&view.pressed!=null?view.pressed.id:"";
        if(flag("patch_sound",false)){
            if(flag("patch_mech",true))playMechSound(buzzKey);
            else try{if(cachedAudio!=null)cachedAudio.playSoundEffect(android.media.AudioManager.FX_KEYPRESS_STANDARD, buzzVol);}catch(Exception ignored){}
        }
        if (!buzzVibrate) return;
        try {
            Vibrator v = cachedVibrator;
            if (v == null) return;
            if ("space".equals(buzzKey)&&buzzSpaceEffect!=null) v.vibrate(buzzSpaceEffect);
            else if (buzzEffect != null) v.vibrate(buzzEffect);
            else v.vibrate(10);
        } catch (Exception ignored) {}
    }

    // ================= Keyboard view =================
    static class Key {
        String label, sub, id, data; float w = 1f; RectF rect = new RectF();
        String upperLabel = null; int suggIdx = -2;
        int row = -1; // row index for per-row preset styling
        // Cached label fit: measureText loop ran per key per frame.
        String fitLabel = null; float fitSize = -1, fitWidth = -1;
        String fitOut = null; float fitOutSize = -1;
        Key(String label, String id) { this.label = label; this.id = id; }
        Key(String label, String id, float w) { this.label = label; this.id = id; this.w = w; }
        Key sub(String s) { sub = s; return this; }
    }

    class KbView extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Handler handler = new Handler(Looper.getMainLooper());
        List<List<Key>> rows = new ArrayList<>();
        List<Key> toolbar = new ArrayList<>();
        List<Key> toolbar2 = new ArrayList<>();
        List<Key> sideBar = new ArrayList<>(); // Arcade Deck rail
        List<Key> toolbar3 = new ArrayList<>(); // 3-row preset strips
        boolean toolbarExpanded = false;
        boolean toolbarIdleShown = false;
        int toolbarPage = 0, emojiCat = 0;
        // ---- hub panel state (v0.15.4) ----
        int hubTab = 0, hubPage = 0;
        boolean hubClipSettings = false;
        String hubQuery = "";
        int hubSearchTarget = -1; // 0 clipboard, 1 emoji
        int snippetStage = -1; // 0 shortcut, 1 value
        String snippetShortcut = "", snippetValue = "", snippetOriginal = null;
        boolean hubEditing() { return hubSearchTarget >= 0 || snippetStage >= 0; }
        boolean hubToolbar() {
            return flag("patch_hub_toolbar", true)
                && HubTools.toolbarMode(Prefs.sp(getContext()).contains("toolbarStyle")
                    ? Prefs.i(getContext(), "toolbarStyle", 0) : null)
                    == HubTools.TOOLBAR_HUB;
        }
        boolean gboardToolbar() {
            return flag("patch_hub_toolbar", true)
                && HubTools.toolbarMode(Prefs.sp(getContext()).contains("toolbarStyle")
                    ? Prefs.i(getContext(), "toolbarStyle", 0) : null)
                    == HubTools.TOOLBAR_GBOARD;
        }
        // Glide trail in primitive arrays: no float[] alloc per MOVE.
        float[] glideX = new float[128], glideY = new float[128];
        int glideCount = 0;
        void glideAdd(float x, float y) {
            if (glideCount == glideX.length) {
                System.arraycopy(glideX, 1, glideX, 0, glideCount - 1);
                System.arraycopy(glideY, 1, glideY, 0, glideCount - 1);
                glideCount--;
            }
            glideX[glideCount] = x; glideY[glideCount] = y; glideCount++;
        }
        Key pressed = null;
        Key downKey = null;
        // Stuck-preview safety: last touch time + preview proximity +
        // a watchdog that force-clears pressed state if UP/CANCEL is
        // ever lost (system gesture, focus steal, rollover leak).
        long lastTouchAt = 0;
        boolean previewNear = true;
        Runnable pressedWatchdog;
        // Extra fingers (two-thumb typing): pointerId -> key. The primary
        // pointer keeps the full gesture logic; extra pointers commit
        // simple taps so overlapping presses are never swallowed.
        final java.util.HashMap<Integer, Key> extraPointers = new java.util.HashMap<>();
        final java.util.HashMap<Integer, Long> pointerDownAt = new java.util.HashMap<>();
        final TypingTools.CommitOrder commitOrder = new TypingTools.CommitOrder();
        boolean cursorMoved = false; float spaceAccum = 0;
        final java.util.HashMap<Integer,Key> pointerKeys=new java.util.HashMap<>();
        final java.util.ArrayList<Object[]> pendingTaps=new java.util.ArrayList<>();
        final java.util.HashMap<String,RectF> lastRectById=new java.util.HashMap<>();
        Runnable flushPending;
        int layoutSigInt = Integer.MIN_VALUE; int layoutGen = 0;
        final java.util.ArrayList<float[]> devTouches = new java.util.ArrayList<>();
        List<String> drawnSugg = null;
        // ---- key-press animation state ----
        // One entry per animating key, keyed by key id (not object), so
        // rapid two-thumb typing animates every press and a rebuild of
        // the key rows cannot orphan the release-settle animation.
        // Capped, cleaned up by the ticker, cancelled on hide/detach.
        class Anim {
            String id; String label; RectF cell = new RectF();
            long start, release; int stepColor; boolean toolbar;
        }
        final java.util.ArrayList<Anim> anims = new java.util.ArrayList<>();
        boolean animRunning = false;
        final Rect dirtyRect = new Rect();
        final Paint.FontMetrics fmReuse = new Paint.FontMetrics();
        final RectF scratch = new RectF(), scratch2 = new RectF();
        final RectF mechRect = new RectF();
        final Path scratchPath = new Path();
        android.graphics.LinearGradient gradCache = null;
        int gradA = 0, gradB = 0; float gradW = 0;
        final Matrix gradMatrix = new Matrix();
        // Config snapshot, refreshed once per draw instead of per key.
        int cfgStyle = 0, cfgColorMode = 0, cfgAnimColor = 0xFFA78BFA;
        float cfgIntensity = 1f, cfgAnimGlow = 1f;
        boolean cfgAnimOn = true, cfgAnimToolbar = true, cfgAnimRelease = true;
        int[] cfgPalette = Prefs.ANIM_PALETTES[0];
        int cfgRainbow = 0;
        // Config is refreshed only when a pref changes (cfgDirty via
        // the pref listener / window show), not re-read from
        // SharedPreferences on every draw + animation tick.
        boolean cfgDirty = true;
        int[] colCache = null; int colCacheVer = -1;
        long cfgAnimDur = 110;
        boolean cfgUpperLabels = false, cfgHideAccents = false;
        boolean cfgBorders = false, cfg3d = false, cfgPopup = true;
        boolean cfgMech = true, cfgRgb = true, cfgMatte = true;
        boolean cfgRgbSmooth = true;
        // Per-key displayed RGB for smooth fade (id -> ARGB + time).
        final java.util.HashMap<String,Integer> rgbShown =
            new java.util.HashMap<>();
        final java.util.HashMap<String,Long> rgbShownAt =
            new java.util.HashMap<>();
        int rgbSig = 0;
        boolean cfgCapsLight = true, cfgEntrance = true;
        int cfgProfile = 0, cfgRgbEffect = 0, cfgRgbColor = 0xFFA86BFF;
        int cfgRgbIntensity = 35, cfgMechAccent = 1;
        float cfgDepthScale = 1f;
        long shownAt = 0, lastPressAt = -1;
        float lastPressX = -1, lastPressY = -1;
        boolean cfgRoundedPanel = true, cfgSpaceLogo = true;
        boolean cfgDevStats = false, cfgDevSafe = false;
        boolean cfgDevOvBounds = false, cfgDevOvAnim = false;
        boolean cfgDevOvToolbar = false, cfgDevOvTouch = false;
        boolean cfgGlide = true;
        boolean cfgPartial = true, cfgMultiAnim = true;
        int cfgBorderWidth = 1, cfgSpaceMode = 0, cfgSpacePreset = 0;
        int cfgDesign = DesignTools.CLASSIC;
        boolean cfgDesignAnim = true;
        int cfgDesignSpeed = 100, cfgDesignIntensity = 100;
        boolean cfg3dPress = true;
        int cfgPressIntensity = 100;
        int cfgMakerShape = DesignTools.MAKER_DEF_SHAPE;
        int cfgMakerAnim = DesignTools.MAKER_DEF_ANIM;
        int cfgMakerFont = DesignTools.MAKER_DEF_FONT;
        int cfgMakerGap = DesignTools.MAKER_DEF_GAP;
        int cfgMakerRadius = DesignTools.MAKER_DEF_RADIUS;
        int cfgMakerGlow = DesignTools.MAKER_DEF_GLOW;
        int cfgSpaceColorMode = 0, cfgSpaceColor = 0xFFFF5CA8;
        int cfgSpaceOpacity = 100, cfgSpaceSize = 100, cfgEmojiSize = 100;
        int cfgKeyText = 94, cfgGap = 3, cfgCorner = 10, cfgGlow = 30;
        boolean cfgKeyShape = true, cfgOneHandOn = true;
        int cfgOneHand = 0, cfgKbWidth = 100, cfgLandWidth = 100;
        int cfgFloatWidth = 88, cfgSplitGap = 48, cfgSpaceWidth = 100;
        boolean cfgFloating = false, cfgSplit = false;
        // Per-frame mech colors/time, computed once in onDraw instead
        // of blendOver/luminance/currentTimeMillis per key per frame.
        long frameNow = 0;
        int frameWallL = 0, frameWallR = 0, frameWallB = 0;
        int frameShadowAlpha = 130, frameFuncFill = 0, frameMatteFill = 0;
        boolean frameLightCap = false;
        void snapshotAnimConfig(int[] col) {
            if (!cfgDirty) return;
            cfgDirty = false;
            Context c = getContext();
            cfgDesign = Prefs.designPreset(c);
            cfgDesignAnim = flag("patch_design_anim", true);
            cfgDesignSpeed = DesignTools.clampSpeed(
                Prefs.i(c, "designAnimSpeed", 100));
            cfgDesignIntensity = DesignTools.clampIntensity(
                Prefs.i(c, "designAnimIntensity", 100));
            cfg3dPress = flag("patch_3d_press", true);
            cfgPressIntensity = DesignTools.clampPressIntensity(
                Prefs.i(c, "press3dIntensity", 100));
            cfgMakerShape = DesignTools.clampMakerShape(
                Prefs.i(c, "makerShape", DesignTools.MAKER_DEF_SHAPE));
            cfgMakerAnim = DesignTools.clampMakerBg(
                Prefs.i(c, "makerAnim", DesignTools.MAKER_DEF_ANIM));
            cfgMakerFont = DesignTools.clampMakerFont(
                Prefs.i(c, "makerFont", DesignTools.MAKER_DEF_FONT));
            cfgMakerGap = Math.max(0, Math.min(12,
                Prefs.i(c, "makerGap", DesignTools.MAKER_DEF_GAP)));
            cfgMakerRadius = Math.max(0, Math.min(24,
                Prefs.i(c, "makerRadius",
                    DesignTools.MAKER_DEF_RADIUS)));
            cfgMakerGlow = Math.max(0, Math.min(100,
                Prefs.i(c, "makerGlow", DesignTools.MAKER_DEF_GLOW)));
            cfgStyle = Math.max(0, Math.min(22, Prefs.i(c, "animStyle", 0)));
            cfgAnimOn = flag("patch_key_anim", true) && cfgStyle != 12;
            cfgAnimToolbar = flag("patch_anim_toolbar", true);
            cfgAnimRelease = flag("patch_anim_release", true);
            cfgColorMode = Math.max(0, Math.min(3, Prefs.i(c, "animColorMode", 0)));
            cfgAnimColor = Prefs.i(c, "animColor", 0xFFA78BFA);
            cfgIntensity = Math.max(0, Math.min(200, Prefs.i(c, "animIntensity", 100))) / 100f;
            cfgAnimGlow = Math.max(0, Math.min(200, Prefs.i(c, "animGlow", 100))) / 100f;
            int pal = Math.max(0, Math.min(Prefs.ANIM_PALETTES.length - 1,
                    Prefs.i(c, "animPalette", 0)));
            cfgPalette = Prefs.ANIM_PALETTES[pal];
            // Snappier default press: 200% = 110ms (was 150% = 146ms).
            // An explicitly set slider value is still honored.
            cfgAnimDur = AppearanceTools.animDurationMs(Prefs.i(c, "animSpeed", 200));
            cfgUpperLabels = flag("patch_upper_labels", false);
            cfgHideAccents = flag("patch_hide_accents", false);
            cfgBorders = flag("patch_borders", false);
            cfgBorderWidth = Prefs.i(c, "borderWidth", 1);
            cfg3d = flag("patch_3d_keys", false);
            cfgMech = flag("patch_mech", true);
            cfgProfile = MechTools.clampProfile(Prefs.i(c, "mechProfile", 0));
            cfgDepthScale = Math.max(30, Math.min(200,
                Prefs.i(c, "mechDepth", 100))) / 100f;
            cfgMatte = flag("patch_mech_matte", true);
            cfgCapsLight = flag("patch_caps_light", true);
            cfgEntrance = flag("patch_mech_entrance", true);
            cfgRgb = flag("patch_rgb", true);
            cfgRgbSmooth = flag("patch_rgb_smooth_fade", true);
            cfgRgbEffect = Math.max(0, Math.min(
                MechTools.RGB_EFFECTS.length - 1, Prefs.i(c, "rgbEffect", 0)));
            int rgbIdx = Math.max(0, Math.min(MechTools.RGB_COLORS.length - 1,
                Prefs.i(c, "rgbColor", 1)));
            cfgRgbColor = MechTools.RGB_COLORS[rgbIdx];
            cfgRgbIntensity = Math.max(0, Math.min(100,
                Prefs.i(c, "rgbIntensity", 35)));
            int sig = (cfgRgb ? 1 : 0) | (cfgRgbSmooth ? 2 : 0)
                | cfgRgbEffect << 2 | cfgRgbIntensity << 6
                | cfgRgbColor;
            if (sig != rgbSig) {
                rgbSig = sig; rgbShown.clear(); rgbShownAt.clear();
            }
            cfgMechAccent = Math.max(0, Math.min(3,
                Prefs.i(c, "mechAccentKeys", 1)));
            cfgPopup = flag("patch_popup", true);
            cfgRoundedPanel = flag("patch_rounded_panel", true);
            cfgSpaceLogo = flag("patch_space_logo", true);
            cfgDevStats = Prefs.b(c, "dev_frame_stats", false);
            cfgDevSafe = Prefs.b(c, "dev_safe_mode", false);
            cfgDevOvBounds = Prefs.b(c, "dev_overlay_bounds", false);
            cfgDevOvAnim = Prefs.b(c, "dev_overlay_anim", false);
            cfgDevOvToolbar = Prefs.b(c, "dev_overlay_toolbar", false);
            cfgDevOvTouch = Prefs.b(c, "dev_overlay_touch", false);
            cfgGlide = Prefs.glide(c);
            cfgPartial = Prefs.b(c, "dev_partial_repaint", true);
            cfgMultiAnim = Prefs.b(c, "dev_multi_anim", true);
            cfgSpaceMode = Prefs.i(c, "spaceMode", 0);
            cfgSpacePreset = AppearanceTools.clampSpacePreset(Prefs.i(c, "spacePreset", 0));
            cfgSpaceColorMode = Math.max(0, Math.min(3, Prefs.i(c, "spaceColorMode", 0)));
            cfgSpaceColor = Prefs.i(c, "spaceColor", 0xFFFF5CA8);
            cfgSpaceOpacity = Prefs.i(c, "spaceOpacity", 100);
            cfgSpaceSize = Prefs.i(c, "spaceSize", 100);
            cfgEmojiSize = Prefs.i(c, "emojiSize", 100);
            cfgKeyText = Prefs.keyText(c);
            cfgGap = Prefs.gap(c);
            cfgKeyShape = flag("patch_key_shape", true);
            cfgCorner = Prefs.corner(c);
            cfgGlow = Prefs.glow(c);
            cfgOneHandOn = flag("patch_onehand", true);
            cfgOneHand = Prefs.i(c, "oneHand", 0);
            cfgFloating = flag("patch_floating", false);
            cfgFloatWidth = Prefs.i(c, "floatWidth", 88);
            cfgKbWidth = Prefs.i(c, "kbWidthPct", 100);
            cfgLandWidth = Prefs.i(c, "landWidth", 100);
            cfgSplit = flag("patch_split", false);
            cfgSplitGap = Prefs.i(c, "splitGap", 48);
            cfgSpaceWidth = Prefs.i(c, "spaceWidth", 100);
            TypingTools.Diag.enabled = Prefs.b(c, "dev_typing_debug", false)
                || cfgDevStats;
        }
        int animStyle() { return cfgStyle; }
        int animStep = 0;
        long animDuration() { return cfgAnimDur; }
        Anim animFor(Key k) {
            if (anims.isEmpty()) return null;
            for (Anim a : anims) if (a.id.equals(k.id)) return a;
            return null;
        }
        float animProgress(Anim a) {
            if (a == null || !cfgAnimOn) return 0f;
            if (a.toolbar && !cfgAnimToolbar) return 0f;
            return AppearanceTools.animProgress(a.start, a.release,
                    frameNow > 0 ? frameNow : System.currentTimeMillis(),
                    animDuration(), cfgAnimRelease);
        }
        boolean animsAlive() {
            if (!cfgAnimOn) return false;
            long now = System.currentTimeMillis(), dur = animDuration();
            for (Anim a : anims)
                if (AppearanceTools.animAlive(a.start, a.release, now, dur,
                        cfgAnimRelease, pressed != null && pressed.id.equals(a.id)))
                    return true;
            return false;
        }
        int animColor(Key k, Anim a, int[] col) {
            if (cfgStyle == 14 || cfgStyle == 16 || cfgStyle >= 19)
                return a != null && a.stepColor != 0 ? a.stepColor : col[5];
            if (cfgStyle == 15)
                return AppearanceTools.hsv(Math.floorMod(
                        (k.label == null ? 0 : k.label.hashCode()) * 47
                        + (int) (k.rect.centerX() / 3f), 360), 0.72f, 1f);
            if (cfgStyle == 9 || cfgColorMode == 2)
                return AppearanceTools.hsv((System.currentTimeMillis() / 6f
                        + k.rect.centerX() / 4f) % 360f, 0.75f, 1f);
            if (cfgColorMode == 1) return cfgAnimColor;
            if (cfgColorMode == 3)
                return a != null && a.stepColor != 0 ? a.stepColor : col[5];
            return col[5];
        }
        void startAnim(Key k) {
            if (k == null) return;
            snapshotAnimConfig(null);
            if (!cfgAnimOn) return;
            boolean isTb = toolbar.contains(k) || toolbar2.contains(k)
                || toolbar3.contains(k) || sideBar.contains(k);
            if (isTb && !cfgAnimToolbar) return;
            animStep++;
            if (!cfgMultiAnim) anims.clear();
            Anim a = animFor(k);
            if (a == null) {
                if (anims.size() >= 8) anims.remove(0);
                a = new Anim(); a.id = k.id; anims.add(a);
            }
            a.label = k.label; a.cell.set(k.rect); a.toolbar = isTb;
            lastPressAt = System.currentTimeMillis();
            lastPressX = k.rect.centerX(); lastPressY = k.rect.centerY();
            a.start = System.currentTimeMillis(); a.release = 0;
            a.stepColor = AppearanceTools.paletteStepColor(cfgPalette, animStep);
            startAnimTicker();
        }
        void releaseAnim(Key k) {
            if (k == null) return;
            Anim a = animFor(k);
            if (a != null && a.release == 0) {
                a.release = System.currentTimeMillis();
                startAnimTicker();
            }
        }
        void releaseAllAnims() {
            long now = System.currentTimeMillis();
            for (Anim a : anims) if (a.release == 0) a.release = now;
            startAnimTicker();
        }
        final Runnable animTicker = new Runnable() {
            public void run() { tickAnims(); }
        };
        final android.view.Choreographer.FrameCallback animFrame =
            new android.view.Choreographer.FrameCallback() {
                public void doFrame(long frameTimeNanos) { tickAnims(); }
            };
        void startAnimTicker() {
            if (anims.isEmpty()) return;
            // One ticker chain ever, vsync-aligned like Gboard:
            // re-posting replaces any pending frame, so a removed
            // callback can never strand animRunning true.
            android.view.Choreographer.getInstance()
                .removeFrameCallback(animFrame);
            animRunning = true;
            android.view.Choreographer.getInstance()
                .postFrameCallback(animFrame);
        }
        void tickAnims() {
            {
                    snapshotAnimConfig(null);
                    long now = System.currentTimeMillis(), dur = animDuration();
                    dirtyRect.setEmpty();
                    java.util.Iterator<Anim> it = anims.iterator();
                    while (it.hasNext()) {
                        Anim a = it.next();
                        boolean alive = cfgAnimOn && AppearanceTools.animAlive(
                                a.start, a.release, now, dur, cfgAnimRelease,
                                pressed != null && pressed.id.equals(a.id));
                        // Repaint only the animating cells (plus room for
                        // halo/sparkles), never the whole keyboard. Top
                        // pad must cover the key preview popup (58dp
                        // above the key) or its top strip ghosts after
                        // a partial repaint.
                        int pad = (int) dp(14);
                        int padTop = (cfgPopup && pressed != null
                                && pressed.id.equals(a.id))
                            ? (int) dp(66) : pad;
                        dirtyRect.union((int) a.cell.left - pad, (int) a.cell.top - padTop,
                                (int) a.cell.right + pad, (int) a.cell.bottom + pad);
                        if (!alive) it.remove();
                    }
                    if (!dirtyRect.isEmpty()) {
                        devTickerInvalidates++;
                        if (cfgPartial) invalidate(dirtyRect);
                        else invalidate();
                    }
                    if (!anims.isEmpty())
                        android.view.Choreographer.getInstance()
                            .postFrameCallback(animFrame);
                    else animRunning = false;
            }
        }
        // Release only when no other finger still holds this key id
        // (two fingers on one key must not settle the held animation).
        void releaseAnimIfUnheld(Key k) {
            if (k == null) return;
            if (pressed != null && pressed.id.equals(k.id)) return;
            for (Key held : extraPointers.values())
                if (held.id.equals(k.id)) return;
            releaseAnim(k);
        }
        // Single exit for pressed/preview/highlight state. Every
        // gesture end, hide, rotation and watchdog path goes here so
        // nothing can stay displayed after the finger is gone.
        void clearPressedState() {
            cancelTimers();
            pressed = null; downKey = null; previewNear = true;
            extraPointers.clear(); pointerKeys.clear();
            pointerDownAt.clear();
            releaseAllAnims();
            invalidate();
        }
        final Runnable pressedWatchdogRun = new Runnable() {
            public void run() {
                if (pressed == null && extraPointers.isEmpty()) return;
                // Held backspace repeat is a legit long hold.
                if (repeatDel == null
                        && System.currentTimeMillis() - lastTouchAt > 5000) {
                    clearPressedState();
                    return;
                }
                handler.postDelayed(this, 500);
            }
        };
        void armPressedWatchdog() {
            pressedWatchdog = pressedWatchdogRun;
            handler.removeCallbacks(pressedWatchdogRun);
            handler.postDelayed(pressedWatchdogRun, 500);
        }
        // ---- RGB / entrance ticker (only while visible) ----
        boolean rgbTickerOn = false;
        final Runnable rgbTicker = new Runnable() {
            public void run() {
                rgbTickerOn = false;
                if (!isShown()) return;
                boolean entrance = cfgMech && cfgEntrance && shownAt > 0
                    && System.currentTimeMillis() - shownAt < 700;
                boolean rgb = cfgMech && cfgRgb
                    && (MechTools.rgbAnimated(cfgRgbEffect)
                        || (cfgRgbSmooth && rgbFadeAlive()));
                if (!entrance && !rgb) return;
                invalidate();
                rgbTickerOn = true;
                // v0.19.3 lag: animated RGB (Wave default) used to
                // full-invalidate every 33ms forever while shown --
                // ~1000 mech draw ops 30x/sec competing with typing.
                // 66ms still reads smooth; entrance/fade stay 33.
                handler.postDelayed(this, entrance ? 33
                    : MechTools.rgbAnimated(cfgRgbEffect) ? 66 : 33);
            }
        };
        boolean rgbFadeAlive() {
            for (Integer v : rgbShown.values())
                if (v != null && AppearanceTools.alphaOf(v) > 4)
                    return true;
            return false;
        }
        void kickRgbTicker() {
            if (rgbTickerOn || !isShown()) return;
            boolean entrance = cfgMech && cfgEntrance && shownAt > 0
                && System.currentTimeMillis() - shownAt < 700;
            boolean rgb = cfgMech && cfgRgb
                && (MechTools.rgbAnimated(cfgRgbEffect)
                    || (cfgRgbSmooth && rgbFadeAlive()));
            if (!entrance && !rgb) return;
            rgbTickerOn = true;
            handler.postDelayed(rgbTicker, 33);
        }
        // ---- design preset strip/background ticker ----
        // Banner/strip/footer only: partial-invalidates the
        // suggestion strip and the footer strip, never the key
        // rows, so typing never competes with the marquee/wave/
        // grid. Stopped on hide/detach via cancelTransientState.
        boolean designTickerOn = false;
        final Runnable designTicker = new Runnable() {
            public void run() {
                designTickerOn = false;
                if (!isShown()) return;
                snapshotAnimConfig(null);
                if (!DesignTools.animRunning(cfgDesignAnim,
                        cfgDesignIntensity, cfgDesign)) return;
                invRect.set(0, 0, getWidth(),
                    (int) dp(DesignTools.toolbarDp(cfgDesign)) + 2);
                invalidate(invRect);
                invRect.set(0, getHeight()
                        - (int) dp(DesignTools.footerDp(cfgDesign))
                        - (int) effectiveBottomPadPx() - 2,
                    getWidth(), getHeight());
                invalidate(invRect);
                designTickerOn = true;
                handler.postDelayed(this, 66);
            }
        };
        void kickDesignTicker() {
            if (designTickerOn || !isShown()) return;
            snapshotAnimConfig(null);
            if (!DesignTools.animRunning(cfgDesignAnim,
                    cfgDesignIntensity, cfgDesign)) return;
            designTickerOn = true;
            handler.postDelayed(designTicker, 66);
        }
        void stopDesignTicker() {
            handler.removeCallbacks(designTicker);
            designTickerOn = false;
        }
        // ---- animated spacebar preset ticker ----
        // One slow frame cycle, partial invalidate of the spacebar
        // rect only, stopped on hide/detach (cancelTransientState).
        long spaceAnimStart = 0;
        final Runnable spaceTicker = new Runnable() {
            public void run() {
                if (!spacePresetAnimated() || !isShown()) return;
                for (List<Key> row : rows) for (Key k : row)
                    if (k.id.equals("space") && k.rect.width() > 0) {
                        dirtyRect.set((int) k.rect.left, (int) k.rect.top,
                            (int) k.rect.right, (int) k.rect.bottom);
                        invalidate(dirtyRect);
                    }
                handler.postDelayed(this, AppearanceTools
                    .spacePresetIntervalMs(spacePreset()));
            }
        };
        int spacePreset() { snapshotAnimConfig(null); return cfgSpacePreset; }
        boolean spacePresetAnimated() {
            snapshotAnimConfig(null);
            return cfgSpaceLogo && cfgSpaceMode == 5
                && flag("patch_space_anim", true);
        }
        void startSpaceTicker() {
            handler.removeCallbacks(spaceTicker);
            if (!spacePresetAnimated()) return;
            if (spaceAnimStart == 0)
                spaceAnimStart = android.os.SystemClock.uptimeMillis();
            handler.postDelayed(spaceTicker, AppearanceTools
                .spacePresetIntervalMs(spacePreset()));
        }
        void stopSpaceTicker() {
            handler.removeCallbacks(spaceTicker);
            spaceAnimStart = 0;
        }
        String spaceDisplayLabel() {
            snapshotAnimConfig(null);
            if (cfgSpaceMode != 5)
                return Prefs.spaceLabel(getContext());
            boolean animated = spacePresetAnimated();
            long elapsed = animated && spaceAnimStart > 0
                ? android.os.SystemClock.uptimeMillis() - spaceAnimStart : 0;
            return AppearanceTools.spacePresetFrame(
                spacePreset(), elapsed, animated);
        }
        void cancelTransientState() {
            stopDesignTicker();
            stopSpaceTicker();
            cancelTimers();
            pressed = null; downKey = null;
            gliding = false; glidePath = ""; glideCount = 0;
            extraPointers.clear(); pointerDownAt.clear(); pointerKeys.clear(); pendingTaps.clear();
            anims.clear(); animRunning = false; previewNear = true;
            handler.removeCallbacks(rgbTicker); rgbTickerOn = false;
            rgbShown.clear(); rgbShownAt.clear();
            android.view.Choreographer.getInstance()
                .removeFrameCallback(animFrame);
            handler.removeCallbacksAndMessages(null);
            invalidate();
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startSpaceTicker();
        }
        @Override protected void onDetachedFromWindow() {
            cancelTransientState();
            super.onDetachedFromWindow();
        }
        float easeOut(float t) { return AppearanceTools.easeOut(t); }
        float easeBounce(float t) {
            float n1 = 7.5625f, d1 = 2.75f;
            if (t < 1 / d1) return n1 * t * t;
            if (t < 2 / d1) return n1 * (t -= 1.5f / d1) * t + 0.75f;
            if (t < 2.5f / d1) return n1 * (t -= 2.25f / d1) * t + 0.9375f;
            return n1 * (t -= 2.625f / d1) * t + 0.984375f;
        }
        float downX, downY, lastX;
        // Freeform drag-resize (widget style): hub > resize enters a
        // mode with top/side/corner handles. Dragging scales the
        // keyboard live; corner drag scales height+width+text
        // together. Tap ✓ (or resize again) to leave.
        boolean resizeMode = false;
        int resizeHandle = -1; // 0 top, 1 left, 2 right, 3 corner
        float rzStartX, rzStartY;
        int rzStartH, rzStartW, rzStartText;
        float rzKbLeft, rzKbRight;
        void enterResize() {
            resizeMode = true; resizeHandle = -1; mode = MODE_ALPHA;
            clearPressedState(); build(); requestLayout(); invalidate();
            toast("drag top / sides / corner to resize — tap ✓ when done");
        }
        void exitResize() {
            resizeMode = false; resizeHandle = -1;
            refresh();
        }
        boolean resizeTouch(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            float W = getWidth(), H = getHeight();
            float grip = dp(30);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    // ✓ done button, top-right
                    if (x > W - dp(64) && y < dp(52)) { exitResize(); return true; }
                    float midX = (rzKbLeft + rzKbRight) / 2;
                    if (Math.abs(x - rzKbRight) < grip && y > H - dp(90))
                        resizeHandle = 3;
                    else if (y < grip) resizeHandle = 0;
                    else if (Math.abs(x - rzKbLeft) < grip) resizeHandle = 1;
                    else if (Math.abs(x - rzKbRight) < grip) resizeHandle = 2;
                    else resizeHandle = 0; // anywhere: height drag
                    rzStartX = x; rzStartY = y;
                    rzStartH = Prefs.i(getContext(), "height", 86);
                    rzStartW = Prefs.i(getContext(), "kbWidthPct", 100);
                    rzStartText = Prefs.i(getContext(), "keyText", 94);
                    buzz(); invalidate(); return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (resizeHandle < 0) return true;
                    int mode2 = resizeHandle == 0 ? 0
                            : resizeHandle == 3 ? 2 : 1;
                    float dx = x - rzStartX;
                    if (resizeHandle == 1) dx = -dx; // left side outward
                    int[] r = AppearanceTools.dragResize(mode2,
                            rzStartH, rzStartW, rzStartText,
                            dx, y - rzStartY, W, H);
                    Prefs.sp(getContext()).edit()
                            .putInt("height", r[0])
                            .putInt("kbWidthPct", r[1])
                            .putInt("keyText", r[2])
                            .putBoolean("patch_custom_height", true)
                            .apply();
                    requestLayout(); invalidate(); return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    resizeHandle = -1; buzz(); invalidate(); return true;
                default: return true;
            }
        }
        void drawResizeOverlay(Canvas canvas, int[] col, float kbLeft,
                               float kbRight, float W, float H) {
            rzKbLeft = kbLeft; rzKbRight = kbRight;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2.5f));
            p.setColor(col[5]); p.setAlpha(230);
            scratch.set(kbLeft + dp(3), dp(3), kbRight - dp(3), H - dp(3));
            canvas.drawRoundRect(scratch, dp(16), dp(16), p);
            p.setStyle(Paint.Style.FILL);
            // handles: top-center, mid-left, mid-right, corner
            float[][] hs = {{(kbLeft + kbRight) / 2, dp(8)},
                    {kbLeft + dp(6), H / 2}, {kbRight - dp(6), H / 2},
                    {kbRight - dp(10), H - dp(34)}};
            for (float[] hpt : hs) {
                p.setColor(col[5]); p.setAlpha(255);
                canvas.drawCircle(hpt[0], hpt[1], dp(11), p);
                p.setColor(0xFFFFFFFF);
                canvas.drawCircle(hpt[0], hpt[1], dp(4), p);
            }
            // dimension label + done
            p.setColor(col[2]); p.setAlpha(235);
            scratch.set(W / 2 - dp(96), dp(12), W / 2 + dp(96), dp(46));
            canvas.drawRoundRect(scratch, dp(17), dp(17), p);
            p.setColor(col[3]); p.setAlpha(255);
            p.setTextSize(dp(14)); p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(Prefs.i(getContext(), "kbWidthPct", 100)
                    + "% wide  •  " + Prefs.i(getContext(), "height", 86)
                    + "% tall", W / 2, dp(34), p);
            p.setColor(col[5]);
            canvas.drawCircle(W - dp(30), dp(28), dp(20), p);
            p.setColor(0xFFFFFFFF); p.setTextSize(dp(18));
            canvas.drawText("✓", W - dp(30), dp(35), p);
            p.setAlpha(255);
        }
        long downTime, lastShiftTap = 0;
        boolean longFired = false, gliding = false;
        String glidePath = "";
        int emojiPage = 0;
        Runnable repeatDel, longPress;
        boolean delHandled = false; // delete already fired on press-down
        long repeatStartAt = 0, repeatNextAt = 0, repeatLastBuzz = 0;
        double repeatCarry = 0;

        KbView(Context c) { super(c); setBackgroundColor(Prefs.colors(c)[0]); }
        float densityCache = 0;
        float dp(float v) {
            if (densityCache == 0)
                densityCache = getResources().getDisplayMetrics().density;
            return v * densityCache;
        }
        void refresh() { build(); requestLayout(); invalidate(); }
        // Nav reserve is an inset layer under the user's own bottom
        // offset / floating lift, each counted exactly once. Custom
        // position prefs are read, never rewritten, here.
        int navOverride() {
            return Math.max(0, Math.min(2,
                    Prefs.i(getContext(), "navModeOverride", 0)));
        }
        float navBottomReservePx() {
            return NavTools.bottomReservePx(NavTools.lastSnapshot,
                    navOverride(),
                    getResources().getDisplayMetrics().density);
        }
        float effectiveBottomPadPx() {
            int lift = flag("patch_floating", false)
                    ? Math.max(0, Prefs.i(getContext(), "floatLift", 24)) : 0;
            return NavTools.effectiveBottomPadPx(NavTools.lastSnapshot,
                    navOverride(),
                    getResources().getDisplayMetrics().density,
                    (int) dp(Math.max(0, Prefs.bottom(getContext()))),
                    (int) dp(lift));
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            int design = Prefs.designPreset(getContext());
            boolean numRow = (Prefs.numberRow(getContext())
                    || DesignTools.forcesNumberRow(design))
                && (mode == MODE_ALPHA || mode == MODE_HUB);
            float base = (numRow ? 300 : 262) + (mode==MODE_ALPHA&&flag("patch_second_toolbar",false)?38:0)+(mode==MODE_ALPHA&&flag("patch_full_row",false)?38:0)+(mode==MODE_EMOJI&&flag("patch_favemoji",true)?38:0)+(mode==MODE_SYM2&&flag("patch_custom_symbols",true)?38:0); if(flag("patch_accessibility",false))base*=1.12f;
            float hpct = flag("patch_custom_height",true) ? Prefs.heightPct(getContext()) : 86;
            boolean landscape = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            if (landscape && flag("patch_land_height",true)) hpct = Prefs.i(getContext(), "landHeight", 70);
            int h = (int) (dp(base * hpct / 100f)
                + dp(DesignTools.toolbarDp(design))
                + dp(DesignTools.footerDp(design))
                + (design == DesignTools.CLASSIC && toolbarExpanded && flag("patch_toolbar_menu",true) ? dp(40) : 0) + effectiveBottomPadPx());
            setMeasuredDimension(w, h);
        }

        List<Key> row(String chars, String subs) {
            List<Key> r = new ArrayList<>();
            for (int i = 0; i < chars.length(); i++) {
                String ch = String.valueOf(chars.charAt(i));
                Key k = new Key(ch, "char:" + ch);
                if (subs != null && i < subs.length()) k.sub(String.valueOf(subs.charAt(i)));
                r.add(k);
            }
            return r;
        }

        final String[] EMOJI = ("😀 😂 🤣 😊 😍 😘 😎 🤔 😴 😭 😡 🥳 😏 🙄 😬 🤯 👍 👎 👏 🙏 💪 🔥 ✨ 💯 ❤️ 💔 💖 💜 🖤 🤍 ⭐ 🌙 ☀️ 🌈 ⚡ ❄️ 🎉 🎮 🎵 🎧 🚗 🏎️ 💨 🛞 🔧 ⚙️ 🍔 🍕 🌮 🍟 🍺 ☕ 🍩 🐶 🐱 🦊 🐼 🦄 🐸 👀 💀 👻 🤖 👽 💩 🙈 🙉 🙊 😈 👑 💎 💸 📱 💻 ⌨️ 📷 🎬 🏆 🥇 ⚽ 🏀 🎲 🃏 🚀 🌎 🏠 ✈️ ⏰ 📅 ✅ ❌ ❓ ❗ 💬 💭 🔔 🔕").split(" ");

        void build() {
            layoutGen++; // new key objects need fresh bounds
            startSpaceTicker();
            rows = new ArrayList<>();
            toolbar = new ArrayList<>();
            toolbar2 = new ArrayList<>();
            sideBar = new ArrayList<>();
            toolbar3 = new ArrayList<>();
            int design = Prefs.designPreset(getContext());
            if (design != DesignTools.CLASSIC && !hubEditing()) {
                buildDesignToolbar(design);
            } else if (gboardToolbar() && !hubEditing()) {
                // Gboard-style strip (default): menu, three suggestion
                // pills, voice key, hide. Menu opens the hub panel
                // (clips, emoji, snippets, tools). Original layout
                // code, Sleek colors; no Google assets.
                // Current Gboard behavior: idle = icon toolbar
                // (emoji/clipboard/settings/voice), typing = the
                // suggestion strip replaces it. Original glyphs.
                toolbarIdleShown = currentWord.isEmpty() && mode == MODE_ALPHA
                        && flag("patch_gboard_toolbar", true);
                if (toolbarIdleShown) {
                    toolbar.add(new Key("✦", "hub"));
                    if (flag("patch_emoji", true)) toolbar.add(new Key("☺", "emoji"));
                    if (flag("patch_clip_toolbar", true)) toolbar.add(new Key("▭", "clip"));
                    toolbar.add(new Key("⚙", "settings"));
                    if (incognito()) toolbar.add(new Key("◐", "incognito"));
                    if (flag("patch_voice", true)) toolbar.add(new Key("◉", "mic"));
                    toolbar.add(new Key("⌄", "hide"));
                } else {
                    toolbar.add(new Key(mode == MODE_HUB ? "✕" : "✦", "hub"));
                    if (incognito()) toolbar.add(new Key("◐", "incognito"));
                    for (int si = 0; si < suggCount(); si++)
                        toolbar.add(new Key("", "sugg:" + si, 2.2f));
                    if (flag("patch_voice", true))
                        toolbar.add(new Key("◉", "mic"));
                    toolbar.add(new Key("⌄", "hide"));
                }
            } else if (hubToolbar() || hubEditing()) {
                // One-button hub: hub + suggestion pills +
                // hide. Quick paste rides the pills, autofill chips
                // have their own row above. No mad button row.
                Key hub = new Key(mode == MODE_HUB ? "✕" : "✦", "hub");
                if (hubEditing()) {
                    String label = snippetStage >= 0
                            ? (snippetStage == 0 ? "shortcut: " + snippetShortcut
                                                 : "text: " + snippetValue)
                            : "🔍 " + hubQuery;
                    toolbar.add(new Key(label, "none", 3.4f));
                    toolbar.add(new Key("clear", "hubclear", 1.2f));
                    toolbar.add(new Key(snippetStage == 0 ? "next" : "done",
                            "hubdone", 1.2f));
                    toolbar.add(hub);
                } else if (Prefs.i(getContext(), "hubPosition", 0) == 1) {
                    if (!flag("patch_voice_compact", false) || quickPasteValid()) {
                        for (int si = 0; si < suggCount(); si++)
                            toolbar.add(new Key("", "sugg:" + si, 2.2f));
                    }
                    if (incognito()) toolbar.add(new Key("◐", "incognito"));
                    toolbar.add(hub);
                    toolbar.add(new Key("⌄", "hide"));
                } else {
                    toolbar.add(hub);
                    if (incognito()) toolbar.add(new Key("◐", "incognito"));
                    if (!flag("patch_voice_compact", false) || quickPasteValid()) {
                        for (int si = 0; si < suggCount(); si++)
                            toolbar.add(new Key("", "sugg:" + si, 2.2f));
                    }
                    toolbar.add(new Key("⌄", "hide"));
                }
            } else {
            int tc=flag("patch_toolbar_count",true)?Math.max(3,Math.min(7,Prefs.i(getContext(),"toolbarCount",5))):5;
            // Legacy pinned toolbar: icon cluster | prediction pills |
            // ⋯ quick actions | hide. Count/order prefs preserved.
            String[][] icons={{"☺","emoji","patch_emoji"},{"▭","clip","patch_clip_toolbar"},
                    {"◉","mic","patch_voice"},{"✂","snippets","patch_snippets"},
                    {"⚙","settings","patch_backup"}};
            if (flag("patch_toolbar_order",true)) {
                int ord = Math.max(0, Math.min(2, Prefs.i(getContext(), "toolbarOrder", 0)));
                if (ord == 1) icons = new String[][]{{"▭","clip","patch_clip_toolbar"},{"☺","emoji","patch_emoji"},{"◉","mic","patch_voice"},{"✂","snippets","patch_snippets"},{"⚙","settings","patch_backup"}};
                else if (ord == 2) icons = new String[][]{{"◉","mic","patch_voice"},{"▭","clip","patch_clip_toolbar"},{"☺","emoji","patch_emoji"},{"✂","snippets","patch_snippets"},{"⚙","settings","patch_backup"}};
            }
            int slots=0;
            for(String[] icn:icons){
                if(slots>=tc-1)break;
                boolean on = icn[1].equals("clip")
                    ? (flag("patch_clip_toolbar",true) && flag("patch_clip_enhance",true))
                    : flag(icn[2],true);
                if(on){toolbar.add(new Key(icn[0],icn[1]));slots++;}
            }
            if(incognito())toolbar.add(new Key("◐", "incognito"));
            if(!flag("patch_voice_compact",false)||quickPasteValid()){for (int si = 0; si < suggCount(); si++) toolbar.add(new Key("", "sugg:" + si, 2.2f));}
            if(flag("patch_toolbar_menu",true))toolbar.add(new Key(toolbarExpanded ? "✕" : "⋯", "toolbarmenu"));
            toolbar.add(new Key("⌄", "hide"));
            if (toolbarExpanded && flag("patch_toolbar_menu",true)) {
                if (toolbarPage == 0) {
                    toolbar2.add(new Key("All", "edit:all"));
                    toolbar2.add(new Key("Copy", "edit:copy"));
                    toolbar2.add(new Key("Cut", "edit:cut"));
                    toolbar2.add(new Key("Paste", "edit:paste"));
                    toolbar2.add(new Key("▭", "clip"));
                    toolbar2.add(new Key("◀", "cursor:-1"));
                    toolbar2.add(new Key("▶", "cursor:1"));
                    toolbar2.add(new Key("⌦", "fwddel"));
                    toolbar2.add(new Key("⚙", "settings"));
                } else {
                    if (flag("patch_undo_redo",true)) { toolbar2.add(new Key("↶", "undo")); toolbar2.add(new Key("↷", "redo")); }
                    if (flag("patch_text_tools",true)) { toolbar2.add(new Key("AA", "case:upper")); toolbar2.add(new Key("aa", "case:lower")); toolbar2.add(new Key("Aa", "case:title")); }
                    if (flag("patch_numpad",true)) toolbar2.add(new Key("123", "numpad"));
                    if (flag("patch_kaomoji",true)) toolbar2.add(new Key("(^_^)", "kaomoji"));
                    if (flag("patch_per_app",true)) toolbar2.add(new Key("⊘", "appoff"));
                    toolbar2.add(new Key("◐", "incognito"));
                }
            }
            }

            if (mode == MODE_HUB) {
                buildHubRows();
            } else if (mode == MODE_ALPHA) {
                if(flag("patch_second_toolbar",false)&&flag("patch_toolbar_edit",true)){
                    List<Key> er=new ArrayList<>();er.add(new Key("All","edit:all"));er.add(new Key("Copy","edit:copy"));er.add(new Key("Cut","edit:cut"));er.add(new Key("Paste","edit:paste"));er.add(new Key("◀","cursor:-1"));er.add(new Key("▶","cursor:1"));er.add(new Key("⌦","fwddel"));rows.add(er);}
                if(flag("patch_full_row",false)){
                    List<Key> fr=new ArrayList<>();fr.add(new Key("Esc","key:esc"));fr.add(new Key("Tab","char:\t"));fr.add(new Key("Ctrl","none"));fr.add(new Key("◀","cursor:-1"));fr.add(new Key("▲","cursor:up"));fr.add(new Key("▼","cursor:down"));fr.add(new Key("▶","cursor:1"));rows.add(fr);}
                if (Prefs.numberRow(getContext())
                        || DesignTools.forcesNumberRow(
                            Prefs.designPreset(getContext())))
                    rows.add(row("1234567890", null));
                String[][] layouts = {{"qwertyuiop","asdfghjkl","zxcvbnm"},
                    {"qwertzuiop","asdfghjkl","yxcvbnm"},
                    {"azertyuiop","qsdfghjklm","wxcvbn"},
                    {"',.pyfgcrl","aoeuidhtns",";qjkxbmwvz"},
                    {"qwfpgjluy;","arstdhneio","zxcvbkm"}};
                int li = flag("patch_layouts",true) ? Math.max(0, Math.min(4, Prefs.i(getContext(), "layoutIdx", 0))) : 0;
                rows.add(row(layouts[li][0], "1234567890"));
                rows.add(row(layouts[li][1], "@#$%&-+()"));
                List<Key> r3 = new ArrayList<>();
                r3.add(new Key(caps ? "⇪" : "⇧", "shift", 1.5f));
                r3.addAll(row(layouts[li][2], null));
                r3.add(new Key("⌫", "del", 1.5f));
                rows.add(r3);
                rows.add(bottomRow("?123", "sym"));
            } else if (mode == MODE_SYM) {
                // Gboard-clean ?123: four rows, same height as letters.
                // The custom ★♥♪ arrow strip used to sit on top here as a
                // fifth squashed row; it lives in the =\< page now.
                rows.add(row("1234567890", null));
                rows.add(row("@#$%&-+()/", null));
                List<Key> r3 = new ArrayList<>();
                r3.add(new Key("=\\<", "sym2", 1.5f));
                r3.addAll(row("*\"':;!?", null));
                r3.add(new Key("⌫", "del", 1.5f));
                rows.add(r3);
                rows.add(bottomRow("ABC", "abc"));
            } else if (mode == MODE_SYM2) {
                // Tucked away clean: custom symbols get one uniform
                // 10-key row here (same key width as the number row),
                // only on the second symbols page.
                if(flag("patch_custom_symbols",true))rows.add(row("★♥♪→←↑↓●○◆",null));
                rows.add(row("~`|•√π÷×¶", null));
                rows.add(row("£¢€°^={}[]", null));
                List<Key> r3 = new ArrayList<>();
                r3.add(new Key("?123", "sym", 1.5f));
                r3.addAll(row("©®™§_\\<>", null));
                r3.add(new Key("⌫", "del", 1.5f));
                rows.add(r3);
                rows.add(bottomRow("ABC", "abc"));
            } else if (mode == MODE_EMOJI) {
                if (flag("patch_emoji_cats",true)) {
                    List<Key> cr = new ArrayList<>();
                    String[] cats = {"🕐","😀","❤️","🐶","🍕","🎮","⭐"};
                    for (int i = 0; i < cats.length; i++)
                        cr.add(new Key((emojiCat == i ? "●" : "") + cats[i], "emojicat:" + i));
                    rows.add(cr);
                }
                if(flag("patch_favemoji",true)){
                    String fav=Prefs.sp(getContext()).getString("favEmoji","🔥 😂 ❤️ 👍 💜 🖤 ✨ 💯");
                    List<Key> fr=new ArrayList<>();fr.add(new Key("★","none",0.7f));
                    for(String e:fav.split(" "))if(!e.isEmpty())fr.add(new Key(e,"char:"+e));
                    rows.add(fr);}
                String[] pool = EMOJI;
                if (flag("patch_emoji_cats",true)) {
                    String[][] catPool = {
                        Prefs.sp(getContext()).getString("recentEmoji","🔥 😂 ❤️ 👍 💜").split(" "),
                        "😀 😂 🤣 😊 😍 😘 😎 🤔 😴 😭 😡 🥳 😏 🙄 😬 🤯 🙈 🙉 🙊 😈 💀 👻 🤖 👽 👀".split(" "),
                        "❤️ 💔 💖 💜 🖤 🤍 💙 💚 💛 🧡 🩷 ✨ ⭐ 🌙 ☀️ 🌈 ⚡ ❄️ 🔥 💯".split(" "),
                        "🐶 🐱 🦊 🐼 🦄 🐸 🐵 🐷 🐮 🐔 🦉 🐢 🐙 🦋 🌸 🌵 🍀".split(" "),
                        "🍔 🍕 🌮 🍟 🍺 ☕ 🍩 🍎 🍓 🍇 🥑 🍣 🍰 🧀".split(" "),
                        "🎮 🎵 🎧 🚗 🏎️ 💨 🛞 🔧 ⚙️ 📱 💻 ⌨️ 📷 🎬 🏆 ⚽ 🏀 🎲 🚀 ✈️".split(" "),
                        "👍 👎 👏 🙏 💪 🎉 👑 💎 💸 ⏰ 📅 ✅ ❌ ❓ ❗ 💬 🔔".split(" ")};
                    pool = catPool[Math.max(0, Math.min(catPool.length - 1, emojiCat))];
                }
                int per = 32, pages = Math.max(1, (pool.length + per - 1) / per);
                if (emojiPage >= pages) emojiPage = 0;
                for (int r = 0; r < 4; r++) {
                    List<Key> kr = new ArrayList<>();
                    for (int i = 0; i < 8; i++) {
                        int idx = emojiPage * per + r * 8 + i;
                        String e = idx < pool.length ? pool[idx] : "";
                        kr.add(new Key(e, e.isEmpty() ? "none" : "char:" + e));
                    }
                    rows.add(kr);
                }
                List<Key> b = new ArrayList<>();
                b.add(new Key("ABC", "abc", 1.4f));
                b.add(new Key("◀", "emojiprev", 1f));
                b.add(new Key((emojiPage + 1) + "/" + pages, "none", 1.2f));
                b.add(new Key("▶", "emojinext", 1f));
                b.add(new Key("⌫", "del", 1.2f));
                b.add(new Key("⏎", "enter", 1.4f));
                rows.add(b);
            } else if (mode == MODE_NUMPAD) {
                rows.add(row("789", null)); rows.add(row("456", null)); rows.add(row("123", null));
                List<Key> b = new ArrayList<>();
                b.add(new Key("ABC", "abc", 1.4f)); b.add(new Key("0", "char:0", 1f));
                b.add(new Key(".", "char:.", 0.8f)); b.add(new Key("⌫", "del", 1.2f));
                b.add(new Key("⏎", "enter", 1.4f)); rows.add(b);
            } else if (mode == MODE_KAOMOJI) {
                String[][] faces = {{"(^_^)","(o_o)","(-_-)","(>_<)"},
                    {"¯\\_(ツ)_/¯","(¬_¬)","(T_T)","(^o^)"},
                    {"(◕‿◕)","(╯°□°)╯","ʕ•ᴥ•ʔ","(づ｡◕‿‿◕｡)づ"}};
                for (String[] fr : faces) {
                    List<Key> kr = new ArrayList<>();
                    for (String f : fr) kr.add(new Key(f, "face:" + f, 1f));
                    rows.add(kr);
                }
                List<Key> b = new ArrayList<>();
                b.add(new Key("ABC", "abc", 1.4f)); b.add(new Key("😀", "emoji", 1f));
                b.add(new Key("⌫", "del", 1.2f)); b.add(new Key("⏎", "enter", 1.4f)); rows.add(b);
            } else if (mode == MODE_CLIP) {
                List<Key> edit = new ArrayList<>();
                edit.add(new Key("all", "edit:all", 1.4f));
                edit.add(new Key("Copy", "edit:copy", 1f));
                edit.add(new Key("Cut", "edit:cut", 1f));
                edit.add(new Key("Paste", "edit:paste", 1f));
                rows.add(edit);
                List<String> h = new ArrayList<>();
                if(flag("patch_clip_pin",true))for(String x:pinnedClips())h.add("★ "+x);
                for(String x:clipHistory())if(!pinnedClips().contains(x))h.add(x);
                if (h.isEmpty()) {
                    List<Key> r = new ArrayList<>();
                    r.add(new Key("nothing copied yet", "none", 1f));
                    rows.add(r);
                } else {
                    for (int i = 0; i < Math.min(4, h.size()); i++) {
                        String raw = h.get(i);
                        String s = raw.replace("\n", " ");
                        String label = s.length() > 42 ? s.substring(0, 42) + "…" : s;
                        if (flag("patch_clip_labels",true)) label = (i + 1) + ". " + label;
                        List<Key> r = new ArrayList<>();
                        Key pk = new Key("📋 " + label, "paste:" + i, 1f);
                        pk.data = raw.startsWith("★ ") ? raw.substring(2) : raw;
                        r.add(pk);
                        rows.add(r);
                    }
                }
                List<Key> b = new ArrayList<>();
                b.add(new Key("ABC", "abc", 1.4f));
                b.add(new Key("clear history", "clipclear", 2f));
                b.add(new Key("⌫", "del", 1.2f));
                b.add(new Key("⏎", "enter", 1.4f));
                rows.add(b);
            }
        }

        // ---------- hub panel (v0.15.4) ----------
        // One button opens Clipboard / Emoji / Snippets / Tools /
        // Settings inside the keyboard. Same height, same position
        // prefs, same nav bottom pad as typing — opening the hub never
        // moves the keyboard.
        final String[] HUB_TABS = {"📋 clips", "😀 emoji", "✂ snips", "🛠 tools", "⚙ set"};
        Key hubKey(String label, String id, float w) {
            return new Key(label, id, w);
        }
        List<Key> hubRow(Key... keys) {
            List<Key> r = new ArrayList<>();
            for (Key k : keys) r.add(k);
            return r;
        }
        void buildHubRows() {
            hubTab = HubTools.clampHubTab(hubTab);
            List<Key> tabs = new ArrayList<>();
            for (int i = 0; i < HUB_TABS.length; i++)
                tabs.add(new Key((hubTab == i ? "● " : "") + HUB_TABS[i],
                        "hubtab:" + i));
            rows.add(tabs);
            if (hubTab == 0) hubClipboardRows();
            else if (hubTab == 1) hubEmojiRows();
            else if (hubTab == 2) hubSnippetRows();
            else if (hubTab == 3) hubToolsRows();
            else hubSettingsRows();
            rows.add(hubRow(
                    hubKey("ABC", "abc", 1.4f),
                    hubKey("⌫", "del", 1.2f),
                    hubKey("space", "space", 2.2f),
                    hubKey("⏎", "enter", 1.4f)));
        }
        void hubClipboardRows() {
            if (hubClipSettings) { hubClipSettingsRows(); return; }
            List<HubTools.Clip> all = clipEntries();
            // Pinned first, then history, both newest-first.
            List<HubTools.Clip> sorted = new ArrayList<>();
            for (HubTools.Clip c : all) if (c.pinned) sorted.add(c);
            for (HubTools.Clip c : all) if (!c.pinned) sorted.add(c);
            List<HubTools.Clip> shown = HubTools.searchClips(sorted,
                    hubSearchTarget == 0 ? "" : hubQuery);
            int per = 3;
            hubPage = HubTools.clampPage(hubPage, shown.size(), per);
            int pages = HubTools.pageCount(shown.size(), per);
            rows.add(hubRow(
                    hubKey(hubQuery.isEmpty() ? "🔍 search" : "🔍 " + hubQuery,
                            "hubsearch:0", 2.4f),
                    hubKey("⚙ keep", "hubclipsettings", 1.2f),
                    hubKey("◀", "hubprev", 0.7f),
                    hubKey((hubPage + 1) + "/" + pages, "none", 0.8f),
                    hubKey("▶", "hubnext", 0.7f)));
            if (shown.isEmpty()) {
                rows.add(hubRow(hubKey(hubQuery.isEmpty()
                        ? "nothing copied yet" : "no clips match that",
                        "none", 1f)));
                rows.add(hubRow(hubKey(
                        "copy something and it lands here. pins stay, "
                        + "sensitive clips never do", "none", 1f)));
                rows.add(hubRow(hubKey("", "none", 1f)));
                return;
            }
            long now = System.currentTimeMillis();
            for (int i = 0; i < per; i++) {
                int idx = hubPage * per + i;
                if (idx >= shown.size()) {
                    rows.add(hubRow(hubKey("", "none", 1f)));
                    continue;
                }
                HubTools.Clip c = shown.get(idx);
                String preview = c.text.replace("\n", " ").trim();
                if (preview.length() > 44) preview = preview.substring(0, 44) + "…";
                String label = (c.pinned ? "★ " : "")
                        + HubTools.clipAge(c.at, now) + "  " + preview;
                Key paste = hubKey(label, "hubpaste", 5f);
                paste.data = c.text;
                Key pin = hubKey(c.pinned ? "★" : "☆", "hubpin", 0.8f);
                pin.data = c.text;
                Key del = hubKey("🗑", "hubclipdel", 0.8f);
                del.data = c.text;
                rows.add(hubRow(paste, pin, del));
            }
        }
        void hubClipSettingsRows() {
            int ri = HubTools.retentionIndex(clipRetentionH());
            hubPage = HubTools.clampPage(hubPage, 2, 1);
            if (hubPage == 0) {
                rows.add(hubRow(
                        hubKey("keep clips for", "none", 2f),
                        hubKey("‹ " + HubTools.RETENTION_NAMES[ri] + " ›",
                                "hubretention", 2f)));
                rows.add(hubRow(
                        hubKey("history max", "none", 2f),
                        hubKey("−", "hubcliplimit:-5", 0.7f),
                        hubKey(String.valueOf(clipLimit()), "none", 0.8f),
                        hubKey("+", "hubcliplimit:5", 0.7f)));
                rows.add(hubRow(
                        hubKey("pinned max", "none", 2f),
                        hubKey("−", "hubpinlimit:-1", 0.7f),
                        hubKey(String.valueOf(clipPinnedLimit()), "none", 0.8f),
                        hubKey("+", "hubpinlimit:1", 0.7f)));
                rows.add(hubRow(
                        hubKey("auto-delete expired", "none", 2f),
                        hubKey(flag("patch_clip_retention", true) ? "● on" : "○ off",
                                "hubtoggle:patch_clip_retention", 2f)));
            } else {
                rows.add(hubRow(hubKey(
                        "🔒 sensitive clips: never stored, never previewed",
                        "none", 1f)));
                rows.add(hubRow(
                        hubKey("clipboard history", "none", 2f),
                        hubKey(flag("patch_clip_enhance", true) ? "● on" : "○ off",
                                "hubtoggle:patch_clip_enhance", 2f)));
                rows.add(hubRow(
                        hubKey("quick paste chip", "none", 2f),
                        hubKey(flag("patch_quick_paste", true) ? "● on" : "○ off",
                                "hubtoggle:patch_quick_paste", 2f)));
                rows.add(hubRow(
                        hubKey("clear history (pins stay)", "hubclipclear", 2f),
                        hubKey("back", "hubclipsettings", 1f)));
            }
            // page flip rides the tab row's right side via bottom keys:
            // reuse hubprev/hubnext through a slim row is overkill, so
            // the settings pages flip with the ◀ ▶ in the header row
            // of the list view; here a single toggle row does it.
            rows.add(hubRow(hubKey(
                    hubPage == 0 ? "more clip settings ›" : "‹ clip settings",
                    "hubclipsettingsmore", 1f)));
        }
        final String[][] HUB_EMOJI_CATS = {
            {}, // recents
            {}, // frequent
            "😀 😂 🤣 😊 😍 😘 😎 🤔 😴 😭 😡 🥳 😏 🙄 😬 🤯 🙈 🙉 🙊 😈 💀 👻 🤖 👽 👀 🥺 😳 🫠 🤤 😇".split(" "),
            "❤️ 💔 💖 💜 🖤 🤍 💙 💚 💛 🧡 🩷 ✨ ⭐ 🌙 ☀️ 🌈 ⚡ ❄️ 🔥 💯 💫 🌟 ☄️ 🪐".split(" "),
            "🐶 🐱 🦊 🐼 🦄 🐸 🐵 🐷 🐮 🐔 🦉 🐢 🐙 🦋 🌸 🌵 🍀 🌻 🌲 🍄".split(" "),
            "🍔 🍕 🌮 🍟 🍺 ☕ 🍩 🍎 🍓 🍇 🥑 🍣 🍰 🧀 🥤 🍦".split(" "),
            "🎮 🎵 🎧 🚗 🏎️ 💨 🛞 🔧 ⚙️ 📱 💻 ⌨️ 📷 🎬 🏆 ⚽ 🏀 🎲 🚀 ✈️ 🏠 💎 💸 👑".split(" "),
            "👍 👎 👏 🙏 💪 👋 ✋ 👌 ✌️ 🤞 🤟 🤘 👈 👉 👆 👇 ✊ 👊 🖐️ 🤙 🙌 ✅ ❌ ❓ ❗ 💬 🔔 🔕 ⏰ 📅".split(" "),
            "© ® ™ § ¶ † ‡ • · … — – ← → ↑ ↓ ↔ ⇒ ∞ ≠ ≤ ≥ ± × ÷ √ π ° ¢ £ € ¥".split(" "),
        };
        final String[] HUB_EMOJI_CAT_NAMES =
            {"🕐", "🔥", "😀", "❤️", "🐶", "🍕", "🎮", "👍", "§", "(^_^)"};
        final String[][] HUB_EMOJI_SEARCH = {
            {"🔥", "fire hot lit flame"}, {"😂", "laugh funny lol cry"},
            {"❤️", "love heart red"}, {"💜", "purple heart love"},
            {"💖", "pink heart sparkle love"}, {"👍", "thumbs up yes good like"},
            {"👎", "thumbs down no bad"}, {"🙏", "please pray thanks hands"},
            {"💯", "100 perfect real"}, {"✨", "sparkles shiny star"},
            {"⭐", "star"}, {"🌙", "moon night"}, {"☀️", "sun day"},
            {"🌈", "rainbow"}, {"⚡", "lightning zap electric"},
            {"🎉", "party celebrate confetti"}, {"🎮", "game gaming controller"},
            {"🎵", "music note song"}, {"🚗", "car drive"}, {"🏎️", "race car drift"},
            {"🍔", "burger food"}, {"🍕", "pizza food"}, {"🌮", "taco food"},
            {"☕", "coffee"}, {"🍺", "beer drink"}, {"🐶", "dog puppy"},
            {"🐱", "cat kitty"}, {"🦊", "fox"}, {"🐼", "panda"},
            {"💀", "skull dead"}, {"👀", "eyes look"}, {"😎", "cool sunglasses"},
            {"😴", "sleep tired"}, {"😭", "cry sad tears"}, {"😡", "angry mad"},
            {"🥳", "party face celebrate"}, {"🤔", "think hmm"},
            {"💸", "money cash fly"}, {"💎", "diamond gem"}, {"👑", "crown king queen"},
            {"📱", "phone"}, {"💻", "laptop computer"}, {"⌨️", "keyboard"},
            {"🏆", "trophy win"}, {"🚀", "rocket space"}, {"✈️", "plane fly travel"},
            {"✅", "check yes done"}, {"❌", "cross no wrong"}, {"🔔", "bell notification"},
            {"💬", "chat message talk"}, {"🖤", "black heart"}, {"🤍", "white heart"},
            {"🩷", "pink heart"}, {"🫠", "melting face"}, {"🥺", "pleading cute eyes"},
        };
        List<String> emojiRecents() {
            List<String> out = new ArrayList<>();
            String rec = Prefs.sp(getContext()).getString("recentEmoji", "");
            if (rec != null && !rec.isEmpty())
                for (String e : rec.split(" ")) if (!e.isEmpty()) out.add(e);
            if (out.isEmpty()) {
                String fav = Prefs.sp(getContext())
                        .getString("favEmoji", "🔥 😂 ❤️ 👍 💜 🖤 ✨ 💯");
                for (String e : fav.split(" ")) if (!e.isEmpty()) out.add(e);
            }
            return out;
        }
        List<String> emojiFrequent() {
            java.util.Map<String, Integer> counts = new java.util.HashMap<>();
            String raw = Prefs.sp(getContext()).getString("emojiFreq", "");
            if (raw != null && !raw.isEmpty())
                for (String e : raw.split(",")) {
                    int i = e.lastIndexOf(':');
                    if (i > 0) try {
                        counts.put(e.substring(0, i),
                                Integer.parseInt(e.substring(i + 1)));
                    } catch (Exception ignored) {}
                }
            List<String> out = new ArrayList<>(counts.keySet());
            java.util.Collections.sort(out, (a, b) ->
                    counts.get(b) - counts.get(a));
            if (out.isEmpty()) out = emojiRecents();
            return out;
        }
        void recordEmojiUse(String emoji) {
            List<String> rec = HubTools.pushRecent(emojiRecents(), emoji, 24);
            StringBuilder sb = new StringBuilder();
            for (String e : rec) { if (sb.length() > 0) sb.append(' '); sb.append(e); }
            java.util.Map<String, Integer> counts = new java.util.HashMap<>();
            String raw = Prefs.sp(getContext()).getString("emojiFreq", "");
            if (raw != null && !raw.isEmpty())
                for (String e : raw.split(",")) {
                    int i = e.lastIndexOf(':');
                    if (i > 0) try {
                        counts.put(e.substring(0, i),
                                Integer.parseInt(e.substring(i + 1)));
                    } catch (Exception ignored) {}
                }
            counts.put(emoji, Math.min(999,
                    (counts.containsKey(emoji) ? counts.get(emoji) : 0) + 1));
            if (counts.size() > 48) {
                String worst = null; int min = Integer.MAX_VALUE;
                for (java.util.Map.Entry<String, Integer> e : counts.entrySet())
                    if (e.getValue() < min) { min = e.getValue(); worst = e.getKey(); }
                if (worst != null) counts.remove(worst);
            }
            StringBuilder fb = new StringBuilder();
            for (java.util.Map.Entry<String, Integer> e : counts.entrySet()) {
                if (fb.length() > 0) fb.append(',');
                fb.append(e.getKey()).append(':').append(e.getValue());
            }
            Prefs.sp(getContext()).edit()
                    .putString("recentEmoji", sb.toString())
                    .putString("emojiFreq", fb.toString()).apply();
        }
        void hubEmojiRows() {
            List<Key> cats = new ArrayList<>();
            for (int i = 0; i < HUB_EMOJI_CAT_NAMES.length; i++)
                cats.add(new Key((emojiCat == i ? "●" : "")
                        + HUB_EMOJI_CAT_NAMES[i], "hubemojicat:" + i));
            rows.add(cats);
            List<String> pool;
            boolean kaomoji = emojiCat == HUB_EMOJI_CAT_NAMES.length - 1;
            if (!hubQuery.isEmpty()) {
                pool = HubTools.searchEmoji(HUB_EMOJI_SEARCH, hubQuery);
                kaomoji = false;
            } else if (emojiCat == 0) pool = emojiRecents();
            else if (emojiCat == 1) pool = emojiFrequent();
            else if (kaomoji) pool = java.util.Arrays.asList(
                    "(^_^)", "(o_o)", "(-_-)", "(>_<)", "¯\\_(ツ)_/¯",
                    "(¬_¬)", "(T_T)", "(^o^)", "(◕‿◕)", "(╯°□°)╯",
                    "ʕ•ᴥ•ʔ", "(づ｡◕‿‿◕｡)づ");
            else pool = java.util.Arrays.asList(HUB_EMOJI_CATS[
                    Math.max(0, Math.min(HUB_EMOJI_CATS.length - 1, emojiCat))]);
            int per = 16;
            hubPage = HubTools.clampPage(hubPage, pool.size(), per);
            int pages = HubTools.pageCount(pool.size(), per);
            int tone = Math.max(0, Math.min(5,
                    Prefs.i(getContext(), "emojiTone", 0)));
            rows.add(hubRow(
                    hubKey(hubQuery.isEmpty() ? "🔍 search" : "🔍 " + hubQuery,
                            "hubsearch:1", 2.2f),
                    hubKey(HubTools.applySkinTone("✋", tone), "hubtone", 0.8f),
                    hubKey("◀", "hubprev", 0.7f),
                    hubKey((hubPage + 1) + "/" + pages, "none", 0.8f),
                    hubKey("▶", "hubnext", 0.7f)));
            if (pool.isEmpty()) {
                rows.add(hubRow(hubKey("no emoji match that", "none", 1f)));
                rows.add(hubRow(hubKey("", "none", 1f)));
                return;
            }
            for (int r = 0; r < 2; r++) {
                List<Key> kr = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    int idx = hubPage * per + r * 8 + i;
                    if (idx < pool.size()) {
                        String e = pool.get(idx);
                        kr.add(kaomoji ? new Key(e, "face:" + e, 1f)
                                : new Key(e, "hubemoji", 1f));
                        kr.get(kr.size() - 1).data = e;
                    } else kr.add(new Key("", "none", 1f));
                }
                rows.add(kr);
            }
        }
        List<String[]> snippetList() {
            List<String[]> out = new ArrayList<>();
            out.add(new String[]{";date", "today's date", "builtin"});
            out.add(new String[]{";time", "current time", "builtin"});
            out.add(new String[]{";sig", "- Cali", "builtin"});
            out.add(new String[]{";clip", "current clipboard", "builtin"});
            String raw = Prefs.sp(getContext()).getString("snippets", "");
            if (raw != null)
                for (String line : raw.split("\n")) {
                    int eq = line.indexOf('=');
                    if (eq > 0) out.add(new String[]{
                            line.substring(0, eq).trim(),
                            line.substring(eq + 1), "custom"});
                }
            return out;
        }
        void saveSnippets(List<String[]> custom) {
            StringBuilder sb = new StringBuilder();
            for (String[] sn : custom) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(sn[0]).append('=').append(sn[1]);
            }
            Prefs.sp(getContext()).edit()
                    .putString("snippets", sb.toString()).apply();
        }
        void hubSnippetRows() {
            List<String[]> all = snippetList();
            int per = 3;
            hubPage = HubTools.clampPage(hubPage, all.size(), per);
            int pages = HubTools.pageCount(all.size(), per);
            rows.add(hubRow(
                    hubKey("+ new snippet", "hubsnipadd", 2.2f),
                    hubKey("◀", "hubprev", 0.7f),
                    hubKey((hubPage + 1) + "/" + pages, "none", 0.8f),
                    hubKey("▶", "hubnext", 0.7f)));
            for (int i = 0; i < per; i++) {
                int idx = hubPage * per + i;
                if (idx >= all.size()) {
                    rows.add(hubRow(hubKey("", "none", 1f)));
                    continue;
                }
                String[] sn = all.get(idx);
                boolean builtin = sn[2].equals("builtin");
                Key use = hubKey(sn[0] + "  →  " + sn[1], "hubsnipuse", 5f);
                use.data = sn[0];
                Key edit = hubKey(builtin ? "built-in" : "edit",
                        builtin ? "none" : "hubsnipedit", 1.1f);
                edit.data = sn[0];
                Key del = hubKey(builtin ? "" : "🗑",
                        builtin ? "none" : "hubsnipdel", 0.8f);
                del.data = sn[0];
                rows.add(hubRow(use, edit, del));
            }
        }
        void hubToolsRows() {
            String[][] tools = {
                {"🎤 voice", "mic"}, {"🖐 one-hand", "hubonehand"},
                {"🎈 floating", "hubfloating"},
                {"🌐 layout", "globe"}, {"↕ resize", "hubresize"},
                {"◐ themes", "hubthemes"},
                {"✨ animations", "hubanimations"},
                {"🕶 incognito", "incognito"},
                {"123 pad", "numpad"},
                {"select all", "edit:all"}, {"copy", "edit:copy"},
                {"cut", "edit:cut"},
                {"paste", "edit:paste"}, {"◀ cursor", "cursor:-1"},
                {"cursor ▶", "cursor:1"},
                {"↶ undo", "undo"}, {"↷ redo", "redo"},
                {"⌨ switch kb", "hubswitchkb"},
                {"⚙ sleekboard settings", "settings"},
                {"root tab", "hubroot"}, {"dev tab", "hubdev"},
            };
            int per = 12;
            hubPage = HubTools.clampPage(hubPage, tools.length, per);
            int pages = HubTools.pageCount(tools.length, per);
            for (int r = 0; r < 4; r++) {
                List<Key> kr = new ArrayList<>();
                for (int i = 0; i < 3; i++) {
                    int idx = hubPage * per + r * 3 + i;
                    if (idx < tools.length)
                        kr.add(hubKey(tools[idx][0], tools[idx][1], 1f));
                    else kr.add(hubKey("", "none", 1f));
                }
                rows.add(kr);
            }
            rows.add(hubRow(
                    hubKey("◀", "hubprev", 1f),
                    hubKey("tools " + (hubPage + 1) + "/" + pages, "none", 2f),
                    hubKey("▶", "hubnext", 1f)));
        }
        Key hubToggle(String label, String key, boolean def) {
            return hubKey(label + (flag(key, def) ? "  ●" : "  ○"),
                    "hubtoggle:" + key, 1f);
        }
        void hubSettingsRows() {
            int anim = Math.max(0, Math.min(22,
                    Prefs.i(getContext(), "animStyle", 0)));
            String[] animNames = {"Phantom Pop", "Ripple", "Glow Bloom",
                "Squish", "Lift", "Bounce", "Slide", "Fade", "Grow",
                "Rainbow Wave", "Neon Pulse", "Minimal", "Off",
                "Color Splash", "Gradient Wash", "Per-Key Hue",
                "Palette Cycle", "Underglow Bloom", "Sparkle Burst",
                "3D Press", "3D Neon Depth", "3D Jelly", "3D Prism"};
            rows.add(hubRow(
                    hubToggle("autocorrect", "patch_autocorrect", true),
                    hubToggle("prediction", "patch_prediction", true)));
            rows.add(hubRow(
                    hubToggle("suggestions", "suggestions", true),
                    hubToggle("clip history", "patch_clip_enhance", true)));
            rows.add(hubRow(
                    hubToggle("quick paste", "patch_quick_paste", true),
                    hubKey("toolbar: " + (hubToolbar() ? "one hub" : "pinned"),
                            "hubtoolbarstyle", 1f)));
            rows.add(hubRow(
                    hubKey("hub side: " + (Prefs.i(getContext(),
                            "hubPosition", 0) == 1 ? "right" : "left"),
                            "hubposition", 1f),
                    hubKey("animation: " + animNames[anim], "hubanim", 1f)));
            rows.add(hubRow(
                    hubKey("◐ theme: " + Prefs.themeName(getContext()),
                            "hubthemes", 2f),
                    hubKey("⚙ all settings", "settings", 1f)));
        }

        // Suggestion strip exactly as each concept draws it.
        // Text adapted to the real actions: suggestions in the
        // middle, emoji / clipboard / voice / settings where the
        // concept puts its icons. The hub (clips, emoji, snippets,
        // themes, settings) opens from the brand/gear key.
        void buildDesignToolbar(int design) {
            String hubLabel = mode == MODE_HUB ? "✕ SleekBoard"
                : "✦ SleekBoard";
            switch (design) {
            case DesignTools.TYPE_LAB:
                for (int si = 0; si < suggCount(); si++)
                    toolbar.add(new Key("", "sugg:" + si, 2.2f));
                if (incognito()) toolbar.add(new Key("◐", "incognito"));
                toolbar.add(new Key("☺", "emoji", 0.9f));
                toolbar.add(new Key(mode == MODE_HUB ? "✕" : "⚙",
                    "hub", 0.9f));
                break;
            case DesignTools.CRYSTAL_CAPS:
            case DesignTools.CUSTOM:
                toolbar.add(new Key(hubLabel, "hub", 2.0f));
                for (int si = 0; si < suggCount(); si++)
                    toolbar.add(new Key("", "sugg:" + si, 2.0f));
                if (incognito()) toolbar.add(new Key("◐", "incognito"));
                toolbar.add(new Key("☺", "emoji", 0.9f));
                toolbar.add(new Key("⚙", "settings", 0.9f));
                break;
            case DesignTools.ARCADE_DECK:
                toolbar.add(new Key(hubLabel, "hub", 2.0f));
                for (int si = 0; si < suggCount(); si++)
                    toolbar.add(new Key("", "sugg:" + si, 2.0f));
                if (incognito()) toolbar.add(new Key("◐", "incognito"));
                toolbar.add(new Key("◉", "mic", 0.9f));
                if (mode == MODE_ALPHA) {
                    sideBar.add(new Key("☺", "emoji"));
                    sideBar.add(new Key("▭", "clip"));
                    sideBar.add(new Key("◉", "mic"));
                    sideBar.add(new Key("⚙", "settings"));
                }
                break;
            case DesignTools.SLEEK_GLASS:
                // Suggestion pills, then the icon row.
                for (int si = 0; si < suggCount(); si++)
                    toolbar.add(new Key("", "sugg:" + si, 2.2f));
                toolbar.add(new Key("⌄", "hide", 0.9f));
                toolbar2.add(new Key("▭", "clip"));
                toolbar2.add(new Key("☺", "emoji"));
                toolbar2.add(new Key("🌐", "globe"));
                toolbar2.add(new Key("◉", "mic"));
                toolbar2.add(new Key("⚙", "settings"));
                toolbar2.add(new Key(mode == MODE_HUB ? "✕" : "✦",
                    "hub"));
                break;
            case DesignTools.NEON_OUTLINE:
                // Suggestion text, then GIF/Clipboard/Themes chips.
                for (int si = 0; si < suggCount(); si++)
                    toolbar.add(new Key("", "sugg:" + si, 2.2f));
                toolbar.add(new Key("⌄", "hide", 0.9f));
                toolbar2.add(new Key("▦ GIF", "emoji", 1.4f));
                toolbar2.add(new Key("▭ Clipboard", "clip", 2.0f));
                toolbar2.add(new Key("◐ Themes", "themes", 1.8f));
                toolbar2.add(new Key("◉", "mic", 0.9f));
                toolbar2.add(new Key("⚙", "settings", 0.9f));
                break;
            case DesignTools.MONO_MINIMAL:
                for (int si = 0; si < suggCount(); si++)
                    toolbar.add(new Key("", "sugg:" + si, 2.2f));
                toolbar.add(new Key("⤢", "hide", 0.9f));
                toolbar2.add(new Key("▭", "clip"));
                toolbar2.add(new Key("☺", "emoji"));
                toolbar2.add(new Key("◉", "mic"));
                toolbar2.add(new Key("⚙", "settings"));
                break;
            case DesignTools.STUDIO:
                // Gradient toolbar pill, then suggestion text.
                toolbar.add(new Key("▭", "clip"));
                toolbar.add(new Key("◐", "themes"));
                toolbar.add(new Key("☺", "emoji"));
                toolbar.add(new Key("(^_^)", "kaomoji"));
                toolbar.add(new Key("◉", "mic"));
                for (int si = 0; si < suggCount(); si++)
                    toolbar2.add(new Key("", "sugg:" + si, 2.2f));
                break;
            case DesignTools.CLEAN:
                // Cyan icon chips, recent row, suggestion text.
                toolbar.add(new Key("☺", "emoji"));
                toolbar.add(new Key("▭", "clip"));
                toolbar.add(new Key("GIF", "emoji"));
                toolbar.add(new Key("🌐", "globe"));
                toolbar.add(new Key("◉", "mic"));
                toolbar2.add(new Key("Recent", "none", 1.3f));
                String[] fav = Prefs.sp(getContext()).getString(
                    "favEmoji", "😀 ❤️ 👍").split(" ");
                for (int i = 0; i < Math.min(3, fav.length); i++)
                    if (!fav[i].isEmpty())
                        toolbar2.add(new Key(fav[i],
                            "char:" + fav[i], 0.9f));
                toolbar2.add(new Key("▭ Copy", "clip", 1.5f));
                toolbar2.add(new Key("Clear", "clipclear", 1.2f));
                for (int si = 0; si < suggCount(); si++)
                    toolbar3.add(new Key("", "sugg:" + si, 2.2f));
                break;
            case DesignTools.NEON_KEYS:
                // Neon icon circles, then suggestion text.
                toolbar.add(new Key("☺", "emoji"));
                toolbar.add(new Key("▭", "clip"));
                toolbar.add(new Key("Aa", "themes"));
                toolbar.add(new Key("🌐", "globe"));
                toolbar.add(new Key("◉", "mic"));
                for (int si = 0; si < suggCount(); si++)
                    toolbar2.add(new Key("", "sugg:" + si, 2.2f));
                break;
            default:
                break;
            }
            if (incognito() && design != DesignTools.TYPE_LAB
                    && design != DesignTools.CRYSTAL_CAPS
                    && design != DesignTools.CUSTOM
                    && design != DesignTools.ARCADE_DECK)
                toolbar.add(new Key("◐", "incognito", 0.8f));
        }

        List<Key> bottomRow(String leftLabel, String leftId) {
            int design = Prefs.designPreset(getContext());
            if (design != DesignTools.CLASSIC
                    && leftId.equals("sym") && mode == MODE_ALPHA) {
                // Bottom row exactly as each concept draws it.
                List<Key> b = new ArrayList<>();
                float spaceW = 4.6f * Math.max(70, Math.min(140,
                    Prefs.i(getContext(), "spaceWidth", 100))) / 100f;
                if (design == DesignTools.TYPE_LAB) {
                    b.add(new Key("?123", "sym", 1.6f));
                    b.add(new Key("space", "space", spaceW + 0.6f));
                    b.add(new Key(",", "char:,", 0.9f));
                    b.add(new Key("↔", "enter", 1.6f));
                } else if (design == DesignTools.CRYSTAL_CAPS) {
                    b.add(new Key("?123", "sym", 1.9f));
                    b.add(new Key("space", "space", spaceW));
                    b.add(new Key(".", "char:.", 0.9f));
                    b.add(new Key("➤", "enter", 1.4f));
                } else if (design == DesignTools.ARCADE_DECK) {
                    b.add(new Key("?123", "sym", 1.6f));
                    b.add(new Key(",", "char:,", 0.8f));
                    b.add(new Key("space", "space", spaceW - 0.2f));
                    b.add(new Key(".", "char:.", 0.9f));
                    b.add(new Key("➤", "enter", 1.5f));
                } else if (design == DesignTools.STUDIO
                        || design == DesignTools.CLEAN
                        || design == DesignTools.NEON_KEYS) {
                    b.add(new Key("?123", "sym", 1.6f));
                    b.add(new Key("space", "space", spaceW + 0.4f));
                    b.add(new Key(".", "char:.", 0.9f));
                    b.add(new Key("⏎", "enter", 1.5f));
                } else { // Sleek Glass / Neon Outline / Mono / My Theme
                    b.add(new Key("?123", "sym", 1.6f));
                    b.add(new Key(",", "char:,", 0.9f));
                    b.add(new Key("space", "space", spaceW));
                    b.add(new Key(".", "char:.", 0.9f));
                    b.add(new Key("⏎", "enter", 1.5f));
                }
                return b;
            }
            List<Key> b = new ArrayList<>();
            b.add(new Key(leftLabel, leftId, 1.6f));
            if (flag("patch_globe",false) && mode == MODE_ALPHA) b.add(new Key("🌐", "globe", 0.9f));
            else b.add(new Key(",", "char:,", 0.9f).sub("!"));
            if (flag("patch_emoji", true) && mode == MODE_ALPHA)
                b.add(new Key("😀", "emoji", 0.9f));
            b.add(new Key(Prefs.spaceLabel(getContext()), "space", 4.2f * Math.max(70,Math.min(140,Prefs.i(getContext(),"spaceWidth",100))) / 100f));
            b.add(new Key(".", "char:.", 0.9f).sub("?"));
            b.add(new Key("⏎", "enter", 1.6f));
            return b;
        }

        String displayLabel(Key k) {
            if (k.id.startsWith("sugg:")) {
                if (k.suggIdx == -2)
                    k.suggIdx = Integer.parseInt(k.id.substring(5));
                int i = k.suggIdx;
                List<String> s = drawnSugg != null ? drawnSugg : suggestions();
                if (i >= s.size()) return "";
                String w = s.get(i);
                if (w.equals(QUICK_PASTE)) {
                    if (!quickPasteValid()) return "";
                    String preview = quickPasteText.replace("\n", " ").trim();
                    if (preview.length() > 26) preview = preview.substring(0, 26) + "…";
                    return "📋 " + preview;
                }
                if ((shift || caps) && currentWord.isEmpty() && !w.isEmpty()
                        && Character.isLowerCase(w.charAt(0)))
                    return Character.toUpperCase(w.charAt(0)) + w.substring(1);
                return w;
            }
            if (k.id.equals("space")) {
                // Concept spacebars read "space"; a custom spacebar
                // mode/text the user set still wins.
                if (Prefs.designPreset(getContext())
                        != DesignTools.CLASSIC && cfgSpaceMode == 0
                        && cfgSpaceLogo) return "space";
                return spaceDisplayLabel();
            }
            if (mode == MODE_ALPHA && k.id.startsWith("char:") && k.label.length() == 1
                    && Character.isLetter(k.label.charAt(0))) {
                if (shift || caps || cfgUpperLabels) {
                    if (k.upperLabel == null)
                        k.upperLabel = k.label.toUpperCase();
                    return k.upperLabel;
                }
                return k.label;
            }
            return k.label;
        }

        @Override protected void onDraw(Canvas canvas) {
            long frameStart = System.nanoTime();
            super.onDraw(canvas);
            if (rows.isEmpty()) build();
            if (colCache == null || colCacheVer != prefVersion || cfgDirty) {
                colCache = Prefs.colors(getContext());
                colCacheVer = prefVersion;
            }
            int[] col = colCache;
            snapshotAnimConfig(col);
            frameNow = System.currentTimeMillis();
            {
                int wallBase = AppearanceTools.blendOver(col[1],
                    0xFF000000, 150);
                frameWallL = AppearanceTools.shade(wallBase, -.18f);
                frameWallR = AppearanceTools.shade(wallBase, -.38f);
                frameWallB = AppearanceTools.shade(wallBase, -.55f);
                frameShadowAlpha =
                    AppearanceTools.luminance(col[0]) > .5 ? 70 : 130;
                frameFuncFill = AppearanceTools.blendOver(col[1], col[0], 70);
                frameLightCap = AppearanceTools.luminance(col[1]) > .5;
                frameMatteFill = AppearanceTools.blendOver(0xFFFFFFFF,
                    col[1], frameLightCap ? 10 : 22);
            }
            kickRgbTicker();
            kickDesignTicker();
            boolean devStats = cfgDevStats;
            boolean devSafe = cfgDevSafe;
            if (devSafe) cfgAnimOn = false;
            android.graphics.Typeface tf = Prefs.typeface(getContext(), false);
            if (p.getTypeface() != tf) p.setTypeface(tf);
            canvas.drawColor(col[0]);
            float gap = dp(cfgDesign == DesignTools.CUSTOM
                ? cfgMakerGap : cfgGap);
            float corner = dp(cfgDesign == DesignTools.CUSTOM
                ? cfgMakerRadius
                : cfgKeyShape ? cfgCorner : 4);
            float glow = (cfgDesign == DesignTools.CUSTOM
                ? cfgMakerGlow : cfgGlow) / 100f;
            float W = getWidth(), H = getHeight();
            float toolbarH = dp(DesignTools.toolbarDp(cfgDesign));
            float bottomPad = effectiveBottomPadPx();
            int oh = cfgOneHandOn ? cfgOneHand : 0;
            // Landscape button bar / cutout side reserve; gesture
            // back-swipe edges never shrink the keyboard.
            float sideL = NavTools.sideReservePx(NavTools.lastSnapshot,
                    navOverride(), true);
            float sideR = NavTools.sideReservePx(NavTools.lastSnapshot,
                    navOverride(), false);
            float kbLeft = sideL + (oh == 2 ? (W - sideL - sideR) * 0.22f : 0f);
            float kbRight = W - sideR - (oh == 1 ? (W - sideL - sideR) * 0.22f : 0f);
            if (cfgFloating) {
                float fw = Math.max(60, Math.min(100, cfgFloatWidth)) / 100f;
                float usedW = (kbRight - kbLeft) * fw, midW = (kbLeft + kbRight) / 2;
                kbLeft = midW - usedW / 2; kbRight = midW + usedW / 2;
            }
            {
                float kw = Math.max(55, Math.min(100, cfgKbWidth)) / 100f;
                if (kw < 1f) {
                    float usedW = (kbRight - kbLeft) * kw, midW = (kbLeft + kbRight) / 2;
                    kbLeft = midW - usedW / 2; kbRight = midW + usedW / 2;
                }
            }
            if (W > H) {
                float lw = Math.max(60, Math.min(100, cfgLandWidth)) / 100f;
                float used = (kbRight - kbLeft) * lw, mid = (kbLeft + kbRight) / 2;
                kbLeft = mid - used / 2; kbRight = mid + used / 2;
            }
            if (cfgRoundedPanel && cfgDesign == DesignTools.CLASSIC) {
                p.setStyle(Paint.Style.FILL); p.setColor(col[1]);
                p.setAlpha(Math.min(90, AppearanceTools.alphaOf(col[1])));
                scratch.set(kbLeft + dp(2), dp(2), kbRight - dp(2), H - dp(2));
                canvas.drawRoundRect(scratch, dp(18), dp(18), p);
                p.setAlpha(255);
            }
            float kbW = kbRight - kbLeft;
            drawnSugg = suggestions();
            // Layout is cached: geometry only recomputes when size, mode,
            // row structure or a position pref actually changes. Theme /
            // animation changes never touch key bounds.
            int sig = (int) W * 31 + (int) H;
            sig = sig * 31 + mode; sig = sig * 31 + rows.size();
            sig = sig * 31 + toolbar.size(); sig = sig * 31 + toolbar2.size();
            sig = sig * 31 + toolbar3.size();
            sig = sig * 31 + Float.floatToIntBits(gap);
            sig = sig * 31 + Float.floatToIntBits(bottomPad);
            sig = sig * 31 + Float.floatToIntBits(kbLeft);
            sig = sig * 31 + Float.floatToIntBits(kbRight);
            sig = sig * 31 + cfgSpaceWidth;
            sig = sig * 31 + (cfgSplit ? 1 : 0);
            sig = sig * 31 + cfgSplitGap;
            sig = sig * 31 + layoutGen;
            sig = sig * 31 + cfgDesign;
            sig = sig * 31 + sideBar.size();
            boolean needLayout = sig != layoutSigInt;
            float footerH = dp(DesignTools.footerDp(cfgDesign));
            // Arcade Deck side rail sits beside the key rows; the
            // suggestion strip keeps the full width, as drawn.
            float keysRight = sideBar.isEmpty() ? kbRight
                : kbRight - dp(50);
            if (needLayout) {
                layoutSigInt = sig;
                int[] tbRows = DesignTools.toolbarRowsDp(cfgDesign);
                float tbY = 0;
                float tbTop = cfgDesign == DesignTools.TYPE_LAB
                    ? dp(20) : gap / 2;
                layoutRow(toolbar, kbLeft + gap, tbTop, kbRight - gap,
                        dp(tbRows[0]) - gap / 2, gap);
                tbY = dp(tbRows[0]);
                if (cfgDesign == DesignTools.CLASSIC) {
                    if (!toolbar2.isEmpty())
                        layoutRow(toolbar2, kbLeft + gap,
                            toolbarH + gap / 2, kbRight - gap,
                            toolbarH + dp(40) - gap / 2, gap);
                } else {
                    if (tbRows.length > 1 && !toolbar2.isEmpty())
                        layoutRow(toolbar2, kbLeft + gap,
                            tbY + gap / 2, kbRight - gap,
                            tbY + dp(tbRows[1]) - gap / 2, gap);
                    if (tbRows.length > 2 && !toolbar3.isEmpty())
                        layoutRow(toolbar3, kbLeft + gap,
                            tbY + dp(tbRows[1]) + gap / 2,
                            kbRight - gap,
                            toolbarH - gap / 2, gap);
                }
                float rowsTop0 = toolbarH
                    + (cfgDesign == DesignTools.CLASSIC
                        && !toolbar2.isEmpty() ? dp(40) : 0);
                float rowH0 = (H - rowsTop0 - bottomPad - footerH) / Math.max(1, rows.size());
                for (int r = 0; r < rows.size(); r++) {
                    float y = rowsTop0 + r * rowH0;
                    List<Key> row = rows.get(r);
                    for (Key k : row) k.row = r;
                    float inset = (mode == MODE_ALPHA && row.size() == 9) ? kbW * 0.045f : gap;
                    if (cfgSplit && mode == MODE_ALPHA && row.size() > 4) {
                        float mid = (kbLeft + keysRight) / 2;
                        float sg = dp(cfgSplitGap) / 2;
                        int half = row.size() / 2;
                        layoutRow(row.subList(0,half), kbLeft+inset, y+gap/2, mid-sg, y+rowH0-gap/2, gap);
                        layoutRow(row.subList(half,row.size()), mid+sg, y+gap/2, keysRight-inset, y+rowH0-gap/2, gap);
                    } else layoutRow(row, kbLeft + inset, y + gap / 2, keysRight - inset,
                            y + rowH0 - gap / 2, gap);
                }
                if (!sideBar.isEmpty()) {
                    float railTop = rowsTop0 + gap / 2;
                    float railH = (H - bottomPad - footerH - railTop)
                        / sideBar.size();
                    for (int i = 0; i < sideBar.size(); i++) {
                        Key k = sideBar.get(i);
                        k.row = i;
                        k.rect.set(keysRight + dp(5),
                            railTop + i * railH,
                            kbRight - gap,
                            railTop + (i + 1) * railH - gap);
                    }
                }
                // Keep animation cells glued to the (possibly new) bounds.
                for (Anim a : anims) {
                    Key match = findKey(a.id);
                    if (match != null) a.cell.set(match.rect);
                }
                for(Key k:toolbar)lastRectById.put(k.id,new RectF(k.rect));
                for(Key k:toolbar2)lastRectById.put(k.id,new RectF(k.rect));
                for(Key k:toolbar3)lastRectById.put(k.id,new RectF(k.rect));
                for(Key k:sideBar)lastRectById.put("side:"+k.id,new RectF(k.rect));
                for(List<Key> row:rows)for(Key k:row)lastRectById.put(k.id,new RectF(k.rect));
            }
            // Partial invalidates (press anim, spacebar preset,
            // suggestion strip) used to still iterate + draw every
            // key; the GPU clipped, the CPU did not. Skip keys
            // outside the clip bounds (pad for halo/preview bleed).
            canvas.getClipBounds(clipRect);
            if (cfgDesign != DesignTools.CLASSIC)
                drawDesignBackground(canvas, col, kbLeft, kbRight,
                    toolbarH, footerH, bottomPad, W, H);
            if (cfgDesign == DesignTools.CLASSIC) {
                p.setStyle(Paint.Style.FILL); p.setColor(col[4]); p.setAlpha(36);
                canvas.drawRect(kbLeft + gap, toolbarH - dp(1),
                        kbRight - gap, toolbarH, p);
                p.setAlpha(255);
            }
            float clipPad = dp(16);
            for (Key k : toolbar)
                if (keyInClip(k, clipPad)) drawKey(canvas, k, col, corner, glow, true);
            for (Key k : toolbar2)
                if (keyInClip(k, clipPad)) drawKey(canvas, k, col, corner, glow, true);
            for (Key k : toolbar3)
                if (keyInClip(k, clipPad)) drawKey(canvas, k, col, corner, glow, true);
            for (List<Key> row : rows)
                for (Key k : row)
                    if (keyInClip(k, clipPad)) drawKey(canvas, k, col, corner, glow, false);
            for (Key k : sideBar)
                if (keyInClip(k, clipPad)) drawKey(canvas, k, col, corner, glow, true);
            Key previewKey = pressed != null ? findKey(pressed.id) : null;
            if (cfgPopup && pressed != null && previewNear
                    && previewKey != null
                    && pressed.id.startsWith("char:") && pressed.label.length() == 1) {
                p.setStyle(Paint.Style.FILL); p.setColor(col[2]); p.setAlpha(255);
                scratch.set(previewKey.rect.centerX() - dp(26), previewKey.rect.top - dp(58),
                        previewKey.rect.centerX() + dp(26), previewKey.rect.top - dp(6));
                canvas.drawRoundRect(scratch, dp(12), dp(12), p);
                p.setColor(AppearanceTools.readableLabel(col[2], col[3]));
                p.setTextSize(dp(28)); p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(displayLabel(pressed), scratch.centerX(),
                        scratch.centerY() + dp(10), p);
            }
            if (gliding && flag("patch_glide_trail",true) && glideCount > 1) {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(3));
                p.setColor(col[5]); p.setAlpha(180);
                scratchPath.reset();
                scratchPath.moveTo(glideX[0], glideY[0]);
                for (int gi = 1; gi < glideCount; gi++)
                    scratchPath.lineTo(glideX[gi], glideY[gi]);
                canvas.drawPath(scratchPath, p);
                p.setAlpha(255); p.setStyle(Paint.Style.FILL);
            }
            if (gliding && glidePath.length() > 1) {
                p.setColor(col[5]); p.setAlpha(200);
                p.setTextSize(dp(13)); p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(glidePath, W / 2, dp(16), p);
                p.setAlpha(255);
            }
            if (resizeMode) drawResizeOverlay(canvas, col, kbLeft, kbRight, W, H);
            if (!devSafe) drawDevOverlays(canvas, col);
            if (devStats) {
                float ms = (System.nanoTime() - frameStart) / 1000000f;
                devDraws++;
                devFrameMs = devFrameMs == 0 ? ms : devFrameMs * 0.9f + ms * 0.1f;
                if (ms > devWorstMs) devWorstMs = ms;
                devActiveAnims = anims.size();
                devGeometry = "ime " + (int) W + "x" + (int) H
                        + " kbLeft=" + (int) kbLeft + " kbRight=" + (int) kbRight
                        + " toolbarH=" + (int) toolbarH + " bottomPad=" + (int) bottomPad
                        + " navReserve=" + (int) navBottomReservePx()
                        + " navMode=" + (NavTools.lastSnapshot == null ? "none"
                            : NavTools.modeName(NavTools.effectiveMode(
                                NavTools.lastSnapshot.detectedMode(),
                                navOverride())))
                        + " oneHand=" + oh
                        + " floating=" + flag("patch_floating", false)
                        + " floatWidth=" + Prefs.i(getContext(), "floatWidth", 88)
                        + " floatLift=" + Prefs.i(getContext(), "floatLift", 24)
                        + " height=" + Prefs.i(getContext(), "height", 86)
                        + " landHeight=" + Prefs.i(getContext(), "landHeight", 70)
                        + " landWidth=" + Prefs.i(getContext(), "landWidth", 100)
                        + " gap=" + Prefs.i(getContext(), "gap", 3)
                        + " corner=" + Prefs.i(getContext(), "corner", 10)
                        + " toolbarIcons=" + toolbar.size()
                        + " space=" + (findKey("space") == null ? "none"
                            : (int) findKey("space").rect.left + ","
                              + (int) findKey("space").rect.top + "-"
                              + (int) findKey("space").rect.right + ","
                              + (int) findKey("space").rect.bottom);
                StringBuilder cb = new StringBuilder();
                for (int c : col) cb.append(String.format("#%08X ", c));
                devImeColors = cb.toString().trim();
            }
        }
        final Rect clipRect = new Rect();
        boolean keyInClip(Key k, float pad) {
            RectF r = k.rect;
            if (r.width() <= 0) return true;
            return r.right + pad >= clipRect.left
                && r.left - pad <= clipRect.right
                && r.bottom + pad >= clipRect.top
                && r.top - pad <= clipRect.bottom;
        }
        // Partial invalidates: suggestion strip / one key, not the
        // whole keyboard. Full invalidate() stays for mode/shift/
        // theme/structure changes.
        final Rect invRect = new Rect();
        int toolbarInvalidateDp() {
            snapshotAnimConfig(null);
            return DesignTools.toolbarDp(cfgDesign) + 2
                + (cfgDesign == DesignTools.CLASSIC
                    && !toolbar2.isEmpty() ? 40 : 0);
        }
        void invalidateToolbar() {
            // Idle icon toolbar <-> typing suggestion strip swap.
            boolean idle = currentWord.isEmpty() && mode == MODE_ALPHA
                && gboardToolbar() && flag("patch_gboard_toolbar", true)
                && Prefs.designPreset(getContext()) == DesignTools.CLASSIC;
            if (idle != toolbarIdleShown) { build(); requestLayout(); }
            if (toolbar.isEmpty()) { invalidate(); return; }
            invRect.set(0, 0, getWidth(),
                (int) dp(toolbarInvalidateDp()));
            invalidate(invRect);
        }
        void invalidateToolbarAndBottom() {
            // toolbar + bottom row (space/enter state) only
            invRect.set(0, 0, getWidth(),
                (int) dp(toolbarInvalidateDp()));
            invalidate(invRect);
            invRect.set(0, (int) (getHeight() - dp(70)),
                getWidth(), getHeight());
            invalidate(invRect);
        }
        void invalidateKey(Key k) {
            if (k == null || k.rect.width() <= 0) { invalidate(); return; }
            int pad = (int) dp(18), padTop = (int) dp(68);
            invRect.set((int) k.rect.left - pad,
                (int) k.rect.top - padTop,
                (int) k.rect.right + pad,
                (int) k.rect.bottom + pad);
            invalidate(invRect);
        }
        Key findKey(String id) {
            for (Key k : toolbar) if (k.id.equals(id)) return k;
            for (Key k : toolbar2) if (k.id.equals(id)) return k;
            for (Key k : toolbar3) if (k.id.equals(id)) return k;
            for (Key k : sideBar) if (k.id.equals(id)) return k;
            for (List<Key> row : rows) for (Key k : row) if (k.id.equals(id)) return k;
            return null;
        }
        // Dev visual overlays. Every branch is off by default and the
        // whole method is a few pref reads when they are off.
        void drawDevOverlays(Canvas canvas, int[] col) {
            boolean bounds = cfgDevOvBounds;
            boolean animBounds = cfgDevOvAnim;
            boolean toolbarBounds = cfgDevOvToolbar;
            boolean touches = cfgDevOvTouch;
            if (!bounds && !animBounds && !toolbarBounds && !touches) return;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1));
            if (bounds) {
                p.setColor(0xFF00E5CC); p.setAlpha(160);
                for (List<Key> row : rows) for (Key k : row)
                    canvas.drawRect(k.rect, p);
            }
            if (toolbarBounds) {
                p.setColor(0xFFFFB300); p.setAlpha(200);
                for (Key k : toolbar) canvas.drawRect(k.rect, p);
                for (Key k : toolbar2) canvas.drawRect(k.rect, p);
            }
            if (animBounds) {
                p.setColor(0xFFFF5CA8); p.setAlpha(220);
                for (Anim a : anims) canvas.drawRect(a.cell, p);
            }
            if (touches) {
                p.setStyle(Paint.Style.FILL); p.setColor(0xFF00E5CC); p.setAlpha(200);
                for (float[] t : devTouches) canvas.drawCircle(t[0], t[1], dp(14), p);
            }
            p.setAlpha(255); p.setStyle(Paint.Style.FILL);
        }

        void layoutRow(List<Key> row, float left, float top, float right, float bottom, float gap) {
            float totalW = 0;
            for (Key k : row) totalW += k.w;
            float avail = (right - left) - gap * (row.size() - 1);
            float x = left;
            for (Key k : row) {
                float kw = avail * k.w / totalW;
                k.rect.set(x, top, x + kw, bottom);
                x += kw + gap;
            }
        }

        // ---- design preset background / strip / footer ----
        // Animation lives here (banner/strip/background bands the
        // ticker partial-invalidates), never in the key rows.
        android.graphics.LinearGradient designGrad = null;
        int designGradA = 0, designGradB = 0;
        float designGradW = 0;
        android.graphics.LinearGradient designGradient(int a, int b,
                float w) {
            if (designGrad == null || designGradA != a
                    || designGradB != b
                    || Math.abs(designGradW - w) > 1f) {
                designGrad = new android.graphics.LinearGradient(
                    0, 0, Math.max(1f, w), 0, new int[]{a, b}, null,
                    android.graphics.Shader.TileMode.CLAMP);
                designGradA = a; designGradB = b; designGradW = w;
            }
            return designGrad;
        }
        float designPhase() {
            return DesignTools.animRunning(cfgDesignAnim,
                    cfgDesignIntensity, cfgDesign)
                ? DesignTools.phase(frameNow, cfgDesignSpeed) : 0f;
        }
        void drawMarquee(Canvas canvas, float x0, float x1, float y,
                         int accent) {
            float phase = designPhase();
            int segs = 40;
            float segW = (x1 - x0) / segs;
            p.setStyle(Paint.Style.FILL); p.setShader(null);
            for (int i = 0; i < segs; i++) {
                float x01 = i / (float) segs;
                float glow = DesignTools.marqueeGlow(x01, phase);
                p.setColor(DesignTools.lerpColor(0xFF67E8F9, accent,
                    Math.min(1f, x01 * 1.6f)));
                p.setAlpha(DesignTools.alpha(
                    Math.round(255 * glow), cfgDesignIntensity));
                float h = dp(1.2f) + dp(2.2f) * glow;
                canvas.drawRect(x0 + i * segW, y - h / 2,
                    x0 + (i + 1) * segW + 1, y + h / 2, p);
            }
            p.setAlpha(255);
        }
        void drawWave(Canvas canvas, float x0, float x1, float y,
                      float amp) {
            float phase = designPhase();
            p.setStyle(Paint.Style.STROKE); p.setShader(null);
            for (int line = 0; line < 3; line++) {
                p.setStrokeWidth(dp(line == 0 ? 2f : 1.2f));
                scratchPath.reset();
                int steps = 36;
                for (int i = 0; i <= steps; i++) {
                    float x01 = i / (float) steps;
                    float x = x0 + (x1 - x0) * x01;
                    float yy = y + (float) Math.sin(
                        (x01 * 2.2f - phase) * Math.PI * 2
                        + line * 0.9f) * amp * (1f - line * 0.25f);
                    if (i == 0) scratchPath.moveTo(x, yy);
                    else scratchPath.lineTo(x, yy);
                }
                p.setColor(DesignTools.waveColor(
                    line * 0.33f, phase));
                p.setAlpha(DesignTools.alpha(
                    line == 0 ? 220 : 120, cfgDesignIntensity));
                canvas.drawPath(scratchPath, p);
            }
            p.setAlpha(255); p.setStyle(Paint.Style.FILL);
        }
        void drawGrid(Canvas canvas, float x0, float x1, float y0,
                      float y1, int colorA, int colorB, boolean bright) {
            float phase = designPhase();
            p.setStyle(Paint.Style.STROKE); p.setShader(null);
            p.setStrokeWidth(dp(1));
            int cols = 12;
            for (int i = 0; i <= cols; i++) {
                float x = x0 + (x1 - x0) * i / cols;
                p.setColor(i % 2 == 0 ? colorA : colorB);
                p.setAlpha(DesignTools.alpha(bright ? 130 : 42,
                    cfgDesignIntensity));
                canvas.drawLine(x, y0, x + (x - (x0 + x1) / 2) * 0.12f,
                    y1, p);
            }
            int rowsG = 5;
            for (int i = 0; i <= rowsG; i++) {
                float t = (i + phase) / rowsG;
                if (t > 1f) t -= 1f;
                float y = y0 + (y1 - y0) * t * t;
                p.setColor(i % 2 == 0 ? colorB : colorA);
                p.setAlpha(DesignTools.alpha(bright ? 150 : 42,
                    cfgDesignIntensity));
                canvas.drawLine(x0, y, x1, y, p);
            }
            p.setAlpha(255); p.setStyle(Paint.Style.FILL);
        }
        void drawAurora(Canvas canvas, float x0, float x1, float y0,
                        float y1) {
            float phase = designPhase();
            p.setStyle(Paint.Style.FILL); p.setShader(null);
            int[] cols = {0xFF7C3AED, 0xFFFF3EA5, 0xFF2563EB};
            for (int i = 0; i < 3; i++) {
                float cx = x0 + (x1 - x0)
                    * (0.22f + 0.28f * i
                        + 0.05f * (float) Math.sin(
                            (phase + i * 0.33f) * Math.PI * 2));
                scratch.set(cx - (x1 - x0) * 0.34f, y0,
                    cx + (x1 - x0) * 0.34f, y1);
                p.setColor(cols[i]);
                p.setAlpha(DesignTools.alpha(52, cfgDesignIntensity));
                canvas.drawOval(scratch, p);
            }
            p.setAlpha(255);
        }
        void drawStars(Canvas canvas, float x0, float x1, float y0,
                       float y1) {
            float phase = designPhase();
            p.setStyle(Paint.Style.FILL); p.setShader(null);
            p.setColor(0xFFFFFFFF);
            long seed = 0x5EEDL;
            for (int i = 0; i < 42; i++) {
                seed = seed * 6364136223846793005L
                    + 1442695040888963407L;
                float fx = ((seed >>> 24) % 1000) / 1000f;
                seed = seed * 6364136223846793005L
                    + 1442695040888963407L;
                float fy = ((seed >>> 24) % 1000) / 1000f;
                float tw = 0.35f + 0.65f * (float) Math.abs(
                    Math.sin((phase + fx) * Math.PI * 2));
                p.setAlpha(DesignTools.alpha(
                    Math.round(170 * tw), cfgDesignIntensity));
                canvas.drawCircle(x0 + (x1 - x0) * fx,
                    y0 + (y1 - y0) * fy, dp(1.1f), p);
            }
            p.setAlpha(255);
        }
        void microLabel(Canvas canvas, String text, float x, float y,
                        int color, Paint.Align align) {
            p.setStyle(Paint.Style.FILL); p.setShader(null);
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextSize(dp(9)); p.setTextAlign(align);
            p.setLetterSpacing(0.18f);
            p.setColor(color); p.setAlpha(255);
            canvas.drawText(text, x, y, p);
            p.setLetterSpacing(0f);
            p.setTypeface(Prefs.typeface(getContext(), false));
        }
        void drawDesignBackground(Canvas canvas, int[] col,
                float kbLeft, float kbRight, float toolbarH,
                float footerH, float bottomPad, float W, float H) {
            float footerTop = H - bottomPad - footerH;
            switch (cfgDesign) {
            case DesignTools.TYPE_LAB: {
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                p.setColor(0xFFFFFFFF); p.setAlpha(28);
                canvas.drawRect(kbLeft, 0, kbRight, dp(1), p);
                p.setAlpha(255);
                microLabel(canvas, DesignTools.TYPE_LAB_STRIP_LEFT,
                    kbLeft + dp(14), dp(15), col[4],
                    Paint.Align.LEFT);
                microLabel(canvas, DesignTools.TYPE_LAB_STRIP_RIGHT,
                    kbRight - dp(14), dp(15), col[4],
                    Paint.Align.RIGHT);
                drawMarquee(canvas, kbLeft + dp(104),
                    kbRight - dp(92), dp(12), col[5]);
                microLabel(canvas, DesignTools.TYPE_LAB_FOOTER,
                    (kbLeft + kbRight) / 2,
                    footerTop + footerH / 2 + dp(3), col[4],
                    Paint.Align.CENTER);
                break;
            }
            case DesignTools.CRYSTAL_CAPS:
                drawAurora(canvas, kbLeft, kbRight, 0, H);
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                p.setColor(0xFFFFFFFF); p.setAlpha(16);
                scratch.set(kbLeft + dp(4), dp(4), kbRight - dp(4),
                    toolbarH - dp(2));
                canvas.drawRoundRect(scratch, dp(16), dp(16), p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1));
                p.setAlpha(42);
                canvas.drawRoundRect(scratch, dp(16), dp(16), p);
                p.setAlpha(255); p.setStyle(Paint.Style.FILL);
                drawWave(canvas, kbLeft + dp(8), kbRight - dp(8),
                    footerTop + footerH / 2, dp(4.5f));
                break;
            case DesignTools.ARCADE_DECK:
                drawGrid(canvas, kbLeft, kbRight, toolbarH,
                    footerTop, 0xFF22D3EE, 0xFFFF3EA5, false);
                drawGrid(canvas, kbLeft, kbRight, footerTop,
                    H - bottomPad, 0xFF22D3EE, 0xFFFF3EA5, true);
                break;
            case DesignTools.SLEEK_GLASS:
                drawAurora(canvas, kbLeft, kbRight, -dp(30),
                    toolbarH + dp(30));
                break;
            case DesignTools.NEON_OUTLINE:
                drawWave(canvas, kbLeft + dp(10), kbRight - dp(10),
                    dp(6), dp(2.5f));
                break;
            case DesignTools.MONO_MINIMAL:
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                p.setColor(0xFFFFFFFF); p.setAlpha(24);
                canvas.drawRect(kbLeft + dp(10), dp(38),
                    kbRight - dp(10), dp(39), p);
                canvas.drawRect(kbLeft + dp(10), dp(78),
                    kbRight - dp(10), dp(79), p);
                p.setAlpha(255);
                microLabel(canvas, "• SLEEKBOARD_ACTIVE",
                    kbLeft + dp(14), toolbarH - dp(8), col[5],
                    Paint.Align.LEFT);
                break;
            case DesignTools.STUDIO: {
                drawAurora(canvas, kbLeft, kbRight, -dp(16),
                    dp(64));
                float pillW = (kbRight - kbLeft) * 0.8f;
                float pillL = (kbLeft + kbRight) / 2 - pillW / 2;
                scratch.set(pillL, dp(6), pillL + pillW, dp(48));
                p.setStyle(Paint.Style.FILL);
                p.setShader(designGradient(0xFF7C3AED, 0xFFFF7A45,
                    pillW));
                gradMatrix.setTranslate(pillL, 0);
                designGrad.setLocalMatrix(gradMatrix);
                p.setAlpha(255);
                canvas.drawRoundRect(scratch, dp(21), dp(21), p);
                p.setShader(null);
                break;
            }
            case DesignTools.CLEAN:
                drawStars(canvas, kbLeft, kbRight, 0, H - bottomPad);
                break;
            case DesignTools.NEON_KEYS:
                drawGrid(canvas, kbLeft, kbRight, toolbarH,
                    H - bottomPad, 0xFFFF7A45, 0xFF3E8BFF, false);
                break;
            case DesignTools.CUSTOM:
                switch (cfgMakerAnim) {
                case DesignTools.BG_MARQUEE:
                    drawMarquee(canvas, kbLeft + dp(14),
                        kbRight - dp(14), dp(7), col[5]);
                    break;
                case DesignTools.BG_WAVE:
                    drawWave(canvas, kbLeft + dp(8), kbRight - dp(8),
                        H - bottomPad - dp(9), dp(4.5f));
                    break;
                case DesignTools.BG_GRID:
                    drawGrid(canvas, kbLeft, kbRight, toolbarH,
                        H - bottomPad, col[5], 0xFF22D3EE, false);
                    break;
                case DesignTools.BG_AURORA:
                    drawAurora(canvas, kbLeft, kbRight, -dp(20),
                        toolbarH + dp(40));
                    break;
                case DesignTools.BG_STARS:
                    drawStars(canvas, kbLeft, kbRight, 0,
                        H - bottomPad);
                    break;
                default:
                    break;
                }
                break;
            default:
                break;
            }
        }

        // ---- design preset keycaps ----
        void drawPresetKey(Canvas canvas, Key k, int[] col,
                float corner, float glow, boolean isToolbar,
                boolean isPressed, float prog, RectF r) {
            int design = cfgDesign;
            boolean sugg = isToolbar && k.id.startsWith("sugg:");
            boolean enter = k.id.equals("enter");
            boolean space = k.id.equals("space");
            float press = Math.max(prog, isPressed ? 0.9f : 0f);
            p.setShader(null);
            if (isToolbar) {
                drawPresetToolbarKey(canvas, k, col, r, sugg,
                    isPressed);
                return;
            }
            int labelColor = col[3];
            switch (design) {
            case DesignTools.TYPE_LAB:
            case DesignTools.MONO_MINIMAL: {
                // Flat, borderless: label only, soft wash on press.
                if (design == DesignTools.MONO_MINIMAL && enter) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col[5]); p.setAlpha(255);
                    scratch2.set(r);
                    scratch2.inset(dp(4), dp(7));
                    canvas.drawRoundRect(scratch2, dp(10), dp(10), p);
                    labelColor = 0xFF101408;
                } else {
                    if (press > 0f) {
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(col[5]);
                        p.setAlpha((int) (34 * press));
                        scratch2.set(r);
                        scratch2.inset(dp(3), dp(4));
                        canvas.drawRoundRect(scratch2, dp(12),
                            dp(12), p);
                        p.setAlpha(255);
                    }
                    labelColor = enter ? col[5]
                        : space || k.id.equals("sym")
                            || k.id.startsWith("char:,")
                            ? col[4] : col[3];
                    if (k.id.equals("shift") && (shift || caps))
                        labelColor = col[5];
                }
                break;
            }
            case DesignTools.CRYSTAL_CAPS: {
                float x01 = getWidth() <= 0 ? 0
                    : k.rect.centerX() / getWidth();
                int wave = DesignTools.waveColor(x01, 0f);
                // RGB underglow bleeding around the clear cap.
                p.setStyle(Paint.Style.FILL);
                scratch2.set(r); scratch2.inset(-dp(2.5f), -dp(2.5f));
                p.setColor(wave);
                p.setAlpha(DesignTools.alpha(
                    (int) (90 + 90 * press), cfgDesignIntensity));
                canvas.drawRoundRect(scratch2, dp(12), dp(12), p);
                if (space) {
                    p.setColor(0xFFFFFFFF); p.setAlpha(255);
                    canvas.drawRoundRect(r, r.height() / 2,
                        r.height() / 2, p);
                    labelColor = 0xFF23234A;
                } else {
                    // Transparent cap: frosted fill, bright rim,
                    // visible colored switch at the base.
                    p.setColor(0xFFFFFFFF);
                    p.setAlpha((int) (38 + 60 * press));
                    canvas.drawRoundRect(r, dp(10), dp(10), p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.1f));
                    p.setAlpha(170);
                    canvas.drawRoundRect(r, dp(10), dp(10), p);
                    p.setStyle(Paint.Style.FILL);
                    int column = (int) (k.rect.centerX()
                        / Math.max(1f, k.rect.width()));
                    float swW = Math.min(dp(20), r.width() * 0.36f);
                    scratch2.set(r.centerX() - swW / 2,
                        r.bottom - dp(13), r.centerX() + swW / 2,
                        r.bottom - dp(4));
                    p.setColor(DesignTools.crystalSwitchColor(
                        column));
                    p.setAlpha(215);
                    canvas.drawRoundRect(scratch2, dp(3), dp(3), p);
                    p.setColor(0xFFFFFFFF); p.setAlpha(200);
                    canvas.drawRect(r.centerX() - dp(1.5f),
                        r.bottom - dp(16), r.centerX() + dp(1.5f),
                        r.bottom - dp(12), p);
                    p.setAlpha(255);
                    labelColor = enter ? 0xFF7DD3FC : col[3];
                }
                break;
            }
            case DesignTools.ARCADE_DECK:
            case DesignTools.NEON_KEYS: {
                int fromBottom = Math.max(0,
                    rows.size() - 1 - Math.max(0, k.row));
                int outline = design == DesignTools.ARCADE_DECK
                    ? DesignTools.arcadeRowAccent(fromBottom)
                    : fromBottom <= 0 ? 0xFFFF3EA5
                    : fromBottom == 1 ? 0xFF8B5CFF
                    : fromBottom == 2 ? 0xFF3E8BFF : 0xFFFF7A45;
                // Chunky sculpted cap: floor shadow + dark body +
                // neon outline glow.
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF000000); p.setAlpha(150);
                scratch2.set(r.left + dp(1), r.top + dp(3),
                    r.right - dp(1), r.bottom + dp(2));
                canvas.drawRoundRect(scratch2, dp(10), dp(10), p);
                if (space && design == DesignTools.ARCADE_DECK) {
                    p.setShader(designGradient(0xFFB45CFF,
                        0xFFFF7A45, r.width()));
                    gradMatrix.setTranslate(r.left, 0);
                    designGrad.setLocalMatrix(gradMatrix);
                    p.setAlpha(255);
                    canvas.drawRoundRect(r, dp(10), dp(10), p);
                    p.setShader(null);
                } else {
                    p.setColor(press > 0f ? col[2] : col[1]);
                    p.setAlpha(255);
                    canvas.drawRoundRect(r, dp(10), dp(10), p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(3.2f));
                    p.setColor(outline);
                    p.setAlpha(DesignTools.alpha(
                        (int) (70 + 90 * press),
                        cfgDesignIntensity));
                    canvas.drawRoundRect(r, dp(10), dp(10), p);
                    p.setStrokeWidth(dp(1.5f));
                    p.setAlpha(255);
                    canvas.drawRoundRect(r, dp(10), dp(10), p);
                    p.setStyle(Paint.Style.FILL);
                    labelColor = enter && design
                        == DesignTools.ARCADE_DECK
                        ? 0xFFFF8A5C : col[3];
                }
                break;
            }
            case DesignTools.SLEEK_GLASS:
            case DesignTools.STUDIO: {
                boolean gradKey = space || enter;
                if (design == DesignTools.STUDIO && space) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFFFFFF); p.setAlpha(255);
                    canvas.drawRoundRect(r, r.height() / 2,
                        r.height() / 2, p);
                    labelColor = 0xFF4B2E9E;
                } else if (gradKey) {
                    p.setStyle(Paint.Style.FILL);
                    p.setShader(designGradient(0xFFFF5CA8,
                        0xFF8B5CFF, r.width()));
                    gradMatrix.setTranslate(r.left, 0);
                    designGrad.setLocalMatrix(gradMatrix);
                    p.setAlpha(255);
                    canvas.drawRoundRect(r, dp(12), dp(12), p);
                    p.setShader(null);
                    labelColor = 0xFFFFFFFF;
                } else {
                    // Translucent glass cap, soft rim, top light.
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col[1]);
                    p.setAlpha((int) (185 + 70 * press));
                    canvas.drawRoundRect(r, dp(11), dp(11), p);
                    p.setColor(0xFFFFFFFF); p.setAlpha(26);
                    scratch2.set(r.left + dp(1), r.top + dp(1),
                        r.right - dp(1), r.top + r.height() * 0.34f);
                    canvas.drawRoundRect(scratch2, dp(11), dp(11), p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1));
                    p.setColor(0xFFC4B5F0); p.setAlpha(90);
                    canvas.drawRoundRect(r, dp(11), dp(11), p);
                    p.setStyle(Paint.Style.FILL); p.setAlpha(255);
                }
                break;
            }
            case DesignTools.NEON_OUTLINE: {
                float x01 = getWidth() <= 0 ? 0
                    : k.rect.centerX() / getWidth();
                int outline = enter ? 0xFF22D3EE
                    : DesignTools.waveColor(x01, 0.15f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(enter ? 0xFF0E3A4A
                    : press > 0f ? col[2] : col[1]);
                p.setAlpha(255);
                canvas.drawRoundRect(r, dp(10), dp(10), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2.6f));
                p.setColor(outline);
                p.setAlpha(DesignTools.alpha(
                    (int) (80 + 100 * press), cfgDesignIntensity));
                canvas.drawRoundRect(r, dp(10), dp(10), p);
                p.setStrokeWidth(dp(1.3f)); p.setAlpha(255);
                canvas.drawRoundRect(r, dp(10), dp(10), p);
                p.setStyle(Paint.Style.FILL);
                labelColor = enter ? 0xFF7DD3FC : col[3];
                break;
            }
            case DesignTools.CLEAN: {
                p.setStyle(Paint.Style.FILL);
                if (enter) {
                    p.setColor(0xFF38BDF8); p.setAlpha(255);
                    canvas.drawRoundRect(r, dp(9), dp(9), p);
                    labelColor = 0xFF082F42;
                } else {
                    p.setColor(press > 0f ? col[2] : col[1]);
                    p.setAlpha(255);
                    canvas.drawRoundRect(r, dp(9), dp(9), p);
                    labelColor = space ? col[4] : col[3];
                }
                break;
            }
            case DesignTools.CUSTOM: {
                labelColor = drawMakerKey(canvas, k, col, corner,
                    glow, press, r, enter, space);
                break;
            }
            default:
                p.setStyle(Paint.Style.FILL);
                p.setColor(col[1]); p.setAlpha(255);
                canvas.drawRoundRect(r, corner, corner, p);
                break;
            }
            p.setAlpha(255); p.setShader(null);
            drawKeyLabel(canvas, k, r, col, enter, prog, labelColor);
            if (k.id.equals("shift") && (shift || caps)
                    && design != DesignTools.TYPE_LAB
                    && design != DesignTools.MONO_MINIMAL) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(caps ? 0xFF2EE66B : col[5]);
                p.setAlpha(255);
                canvas.drawCircle(r.left + dp(9), r.top + dp(9),
                    dp(2.6f), p);
            }
            if ((k.id.equals("clip") || k.id.equals("hub"))
                    && quickPasteValid()) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFF5CA8); p.setAlpha(255);
                canvas.drawCircle(r.right - dp(7), r.top + dp(7),
                    dp(3), p);
            }
        }
        int drawMakerKey(Canvas canvas, Key k, int[] col,
                float corner, float glow, float press, RectF r,
                boolean enter, boolean space) {
            int shape = cfgMakerShape;
            if (shape == DesignTools.SHAPE_FLAT) {
                if (press > 0f) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col[5]);
                    p.setAlpha((int) (36 * press));
                    scratch2.set(r); scratch2.inset(dp(3), dp(4));
                    canvas.drawRoundRect(scratch2, corner, corner, p);
                    p.setAlpha(255);
                }
                return enter ? col[5] : col[3];
            }
            float rad = shape == DesignTools.SHAPE_PILL
                ? r.height() / 2
                : shape == DesignTools.SHAPE_SQUARE ? dp(3) : corner;
            if (shape == DesignTools.SHAPE_SCULPTED) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF000000); p.setAlpha(150);
                scratch2.set(r.left + dp(1), r.top + dp(3),
                    r.right - dp(1), r.bottom + dp(2));
                canvas.drawRoundRect(scratch2, rad, rad, p);
            }
            if (glow > 0.02f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1) + glow * dp(2.4f));
                p.setColor(col[5]);
                p.setAlpha((int) Math.min(200,
                    40 + 130 * glow + 60 * press));
                canvas.drawRoundRect(r, rad, rad, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(enter ? col[5]
                : press > 0f ? col[2] : col[1]);
            p.setAlpha(255);
            canvas.drawRoundRect(r, rad, rad, p);
            if (shape == DesignTools.SHAPE_SCULPTED) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.4f));
                p.setColor(col[5]); p.setAlpha(220);
                canvas.drawRoundRect(r, rad, rad, p);
                p.setStyle(Paint.Style.FILL);
            }
            p.setAlpha(255);
            return enter ? AppearanceTools.readableLabel(col[5],
                0xFFFFFFFF) : col[3];
        }
        void drawPresetToolbarKey(Canvas canvas, Key k, int[] col,
                RectF r, boolean sugg, boolean isPressed) {
            int design = cfgDesign;
            boolean pillDesign = design == DesignTools.CRYSTAL_CAPS
                || design == DesignTools.ARCADE_DECK
                || design == DesignTools.SLEEK_GLASS
                || design == DesignTools.CUSTOM;
            p.setShader(null);
            if (sugg) {
                boolean middle = k.id.equals("sugg:1")
                    || (suggCount() == 1 && k.id.equals("sugg:0"));
                if (pillDesign) {
                    scratch2.set(r);
                    scratch2.inset(dp(3), dp(7));
                    p.setStyle(Paint.Style.FILL);
                    if (middle && design
                            == DesignTools.CRYSTAL_CAPS) {
                        p.setColor(0xFFFFFFFF); p.setAlpha(255);
                        canvas.drawRoundRect(scratch2,
                            scratch2.height() / 2,
                            scratch2.height() / 2, p);
                        drawKeyLabel(canvas, k, r, col, false, 0f,
                            0xFF23234A);
                        return;
                    }
                    if (middle && design
                            == DesignTools.SLEEK_GLASS) {
                        p.setShader(designGradient(0xFF8B5CFF,
                            0xFF5C7CFF, scratch2.width()));
                        gradMatrix.setTranslate(scratch2.left, 0);
                        designGrad.setLocalMatrix(gradMatrix);
                        p.setAlpha(255);
                        canvas.drawRoundRect(scratch2,
                            scratch2.height() / 2,
                            scratch2.height() / 2, p);
                        p.setShader(null);
                        drawKeyLabel(canvas, k, r, col, false, 0f,
                            0xFFFFFFFF);
                        return;
                    }
                    p.setColor(0xFFFFFFFF);
                    p.setAlpha(design == DesignTools.CUSTOM
                        ? 0 : 26);
                    if (design == DesignTools.CUSTOM) {
                        p.setColor(col[1]); p.setAlpha(255);
                    }
                    canvas.drawRoundRect(scratch2,
                        scratch2.height() / 2,
                        scratch2.height() / 2, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.2f));
                    p.setColor(middle ? col[5] : 0xFFFFFFFF);
                    p.setAlpha(middle ? 255 : 70);
                    canvas.drawRoundRect(scratch2,
                        scratch2.height() / 2,
                        scratch2.height() / 2, p);
                    p.setStyle(Paint.Style.FILL); p.setAlpha(255);
                    drawKeyLabel(canvas, k, r, col, false, 0f,
                        col[3]);
                    return;
                }
                // Text suggestions with accent underline, as drawn.
                if (!k.id.equals("sugg:0")) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFFFFFF); p.setAlpha(36);
                    canvas.drawRect(r.left, r.top + dp(9),
                        r.left + dp(1), r.bottom - dp(9), p);
                    p.setAlpha(255);
                }
                int lc = middle ? col[5] : col[4];
                if (design == DesignTools.STUDIO
                        || design == DesignTools.NEON_KEYS)
                    lc = middle ? col[3] : col[4];
                drawKeyLabel(canvas, k, r, col, false, 0f, lc);
                if (middle && !displayLabel(k).isEmpty()) {
                    float w = Math.min(r.width() * 0.62f, dp(64));
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col[5]); p.setAlpha(255);
                    canvas.drawRect(r.centerX() - w / 2,
                        r.bottom - dp(6), r.centerX() + w / 2,
                        r.bottom - dp(4), p);
                }
                return;
            }
            // Non-suggestion toolbar / side-rail keys.
            boolean side = sideBar.contains(k);
            int labelColor = col[3];
            if (side) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(col[1]); p.setAlpha(255);
                canvas.drawRoundRect(r, dp(12), dp(12), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.4f));
                p.setColor(DesignTools.arcadeRowAccent(
                    Math.max(0, 3 - Math.max(0, k.row))));
                p.setAlpha(255);
                canvas.drawRoundRect(r, dp(12), dp(12), p);
                p.setStyle(Paint.Style.FILL);
            } else if (design == DesignTools.CLEAN
                    || design == DesignTools.NEON_KEYS) {
                if (k.id.equals("none")) {
                    labelColor = col[3];
                } else if (toolbar2.contains(k)
                        && design == DesignTools.CLEAN) {
                    // Recent row chips.
                    scratch2.set(r); scratch2.inset(dp(3), dp(6));
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col[1]); p.setAlpha(255);
                    canvas.drawRoundRect(scratch2, dp(9), dp(9), p);
                    labelColor = k.id.equals("clipclear")
                        ? col[5] : col[3];
                } else {
                    float rad = Math.min(r.width(), r.height())
                        / 2 - dp(4);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(design == DesignTools.CLEAN
                        ? 0xFF16405C : col[1]);
                    p.setAlpha(255);
                    canvas.drawCircle(r.centerX(), r.centerY(),
                        rad, p);
                    if (design == DesignTools.NEON_KEYS) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(1.3f));
                        p.setColor(DesignTools.waveColor(
                            getWidth() <= 0 ? 0
                                : r.centerX() / getWidth(), 0.1f));
                        canvas.drawCircle(r.centerX(), r.centerY(),
                            rad, p);
                        p.setStyle(Paint.Style.FILL);
                    }
                    labelColor = 0xFF7DD3FC;
                }
            } else if (design == DesignTools.NEON_OUTLINE
                    && toolbar2.contains(k)
                    && (k.id.equals("emoji") || k.id.equals("clip")
                        || k.id.equals("themes"))) {
                scratch2.set(r); scratch2.inset(dp(3), dp(8));
                p.setStyle(Paint.Style.FILL);
                p.setColor(col[1]); p.setAlpha(255);
                canvas.drawRoundRect(scratch2,
                    scratch2.height() / 2, scratch2.height() / 2, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.2f));
                p.setColor(k.id.equals("themes") ? 0xFFFF3EA5
                    : 0xFF22D3EE);
                canvas.drawRoundRect(scratch2,
                    scratch2.height() / 2, scratch2.height() / 2, p);
                p.setStyle(Paint.Style.FILL);
            } else if (design == DesignTools.STUDIO
                    && toolbar.contains(k)) {
                labelColor = 0xFFFFFFFF;
                if (k.id.equals("emoji")) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFFFFFF); p.setAlpha(70);
                    canvas.drawCircle(r.centerX(), r.centerY(),
                        Math.min(r.width(), r.height()) / 2
                            - dp(5), p);
                    p.setAlpha(255);
                }
            } else if (k.id.equals("hub")) {
                labelColor = design == DesignTools.TYPE_LAB
                    ? col[3] : col[5];
                if (design == DesignTools.CRYSTAL_CAPS
                        || design == DesignTools.ARCADE_DECK
                        || design == DesignTools.CUSTOM)
                    labelColor = col[3];
            } else if (k.id.equals("mic")
                    && design == DesignTools.ARCADE_DECK) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.3f));
                p.setColor(0xFFFF3EA5); p.setAlpha(220);
                canvas.drawCircle(r.centerX(), r.centerY(),
                    Math.min(r.width(), r.height()) / 2 - dp(5), p);
                p.setStyle(Paint.Style.FILL); p.setAlpha(255);
                labelColor = 0xFFFF8AC2;
            } else {
                labelColor = col[4];
                if (design == DesignTools.CRYSTAL_CAPS)
                    labelColor = col[3];
            }
            if (isPressed) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(col[5]); p.setAlpha(40);
                scratch2.set(r); scratch2.inset(dp(3), dp(5));
                canvas.drawRoundRect(scratch2, dp(12), dp(12), p);
                p.setAlpha(255);
            }
            drawKeyLabel(canvas, k, r, col, false, 0f, labelColor);
            if ((k.id.equals("clip") || k.id.equals("hub"))
                    && quickPasteValid()) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFF5CA8); p.setAlpha(255);
                canvas.drawCircle(r.right - dp(7), r.top + dp(7),
                    dp(3), p);
            }
        }

        // 3D animated key press: the cap depresses, tilts toward
        // the touch point and its shadow shifts, driven by the
        // existing press-animation progress. Transform applies to
        // the one animating key only; no allocations, hit rect
        // never moves, toggle + intensity in Themes.
        void drawKey(Canvas canvas, Key k, int[] col, float corner,
                     float glow, boolean isToolbar) {
            if (!cfg3dPress || cfgPressIntensity <= 0
                    || (isToolbar && k.id.startsWith("sugg:"))) {
                drawKeyInner(canvas, k, col, corner, glow, isToolbar);
                return;
            }
            boolean isPressed = pressed != null
                && pressed.id.equals(k.id);
            if (!isPressed && !extraPointers.isEmpty())
                for (Key held : extraPointers.values())
                    if (held.id.equals(k.id)) { isPressed = true; break; }
            float prog = animProgress(animFor(k));
            float e = Math.max(easeOut(prog), isPressed ? 0.9f : 0f);
            if (e <= 0.01f || k.rect.width() <= 0) {
                drawKeyInner(canvas, k, col, corner, glow, isToolbar);
                return;
            }
            // Shadow shifts under the sinking cap.
            p.setStyle(Paint.Style.FILL); p.setShader(null);
            p.setColor(0xFF000000);
            p.setAlpha((int) (110 * e));
            float sh = dp(DesignTools.pressShadowDp(e,
                cfgPressIntensity));
            scratch2.set(k.rect.left + dp(2),
                k.rect.bottom - dp(4) + sh,
                k.rect.right - dp(2), k.rect.bottom + sh);
            canvas.drawRoundRect(scratch2, corner, corner, p);
            p.setAlpha(255);
            float cx = k.rect.centerX(), cy = k.rect.centerY();
            float offset01 = lastPressX < 0 ? 0
                : (lastPressX - cx) / Math.max(1f, k.rect.width() / 2);
            canvas.save();
            canvas.translate(cx, cy + dp(DesignTools.pressSinkDp(e,
                cfgPressIntensity)));
            canvas.rotate(DesignTools.pressTiltDeg(offset01, e,
                cfgPressIntensity));
            canvas.scale(1f, DesignTools.pressScaleY(e,
                cfgPressIntensity));
            canvas.translate(-cx, -cy);
            drawKeyInner(canvas, k, col, corner, glow, isToolbar);
            canvas.restore();
        }
        void drawKeyInner(Canvas canvas, Key k, int[] col, float corner, float glow, boolean isToolbar) {
            if (isToolbar && k.id.startsWith("sugg:") && displayLabel(k).isEmpty()) return;
            boolean isPressed = pressed != null && pressed.id.equals(k.id);
            if (!isPressed && !extraPointers.isEmpty())
                for (Key held : extraPointers.values())
                    if (held.id.equals(k.id)) { isPressed = true; break; }
            boolean isAccentKey = k.id.equals("enter")
                    || (k.id.equals("shift") && (shift || caps));
            Anim anim = animFor(k);
            float prog = animProgress(anim);
            int style = cfgStyle;
            float intensity = cfgIntensity, animGlow = cfgAnimGlow;
            int accent = prog > 0f ? animColor(k, anim, col) : col[5];
            // Visual rect only: hit targets (k.rect) never move.
            RectF r = scratch;
            r.set(k.rect);
            float e = easeOut(prog);
            if (prog > 0f) {
                switch (style) {
                    case 0: case 13: case 16: {
                        float sc = 1f + (style == 0 ? 0.08f : 0.05f) * intensity * e;
                        r.inset(-r.width() * (sc - 1) / 2, -r.height() * (sc - 1) / 2); break; }
                    case 3:
                        r.inset(-r.width() * 0.03f * intensity * e,
                                r.height() * 0.09f * intensity * e);
                        r.offset(0, dp(1.5f) * intensity * e); break;
                    case 4: r.offset(0, -dp(4) * intensity * e); break;
                    case 5: {
                        float sc = 1f + 0.11f * intensity * easeBounce(prog);
                        r.inset(-r.width() * (sc - 1) / 2, -r.height() * (sc - 1) / 2); break; }
                    case 6: r.offset(0, -dp(3) * intensity * e); break;
                    case 8: {
                        float sc = 1f + 0.14f * intensity * e;
                        r.inset(-r.width() * (sc - 1) / 2, -r.height() * (sc - 1) / 2); break; }
                    case 17: r.offset(0, -dp(1.5f) * intensity * e); break;
                    case 19: case 20: // 3D press: cap sinks into its base
                        r.offset(0, dp(3.2f) * intensity * e);
                        r.inset(r.width() * 0.012f * e, r.height() * 0.02f * e);
                        break;
                    case 21: { // 3D jelly: squash + wobble
                        float wob = (float) Math.sin(prog * Math.PI * 3)
                                * (1f - prog) * 0.05f * intensity;
                        r.inset(-r.width() * (0.05f * e + wob),
                                r.height() * (0.10f * e - wob));
                        r.offset(0, dp(2.5f) * intensity * e); break; }
                    case 22: // 3D prism: cap lifts, colored sides show
                        r.offset(0, -dp(4.5f) * intensity * e);
                        r.inset(-r.width() * 0.02f * e, -r.height() * 0.03f * e);
                        break;
                    default: break;
                }
            }
            // ---- mechanical keycap (Brams-pattern redo, original) ----
            // Base stays put, cap sinks into it: floor shadow, side
            // walls, trapezoid top inset per profile, RGB backlight
            // bleeding around the base. Hit rect never moves.
            boolean mech = cfgMech && !isToolbar
                && cfgDesign == DesignTools.CLASSIC;
            float mechCorner = corner;
            if (mech) {
                float[] prof = MechTools.PROFILES[cfgProfile];
                mechCorner = Math.max(dp(2), Math.min(r.height() / 2f,
                    corner * prof[2]));
                float sinkProg = Math.max(prog, isPressed ? .9f : 0f);
                float depth = dp(prof[0] * cfgDepthScale);
                float sink = dp(MechTools.sinkDp(cfgProfile, sinkProg,
                    cfgDepthScale));
                // entrance: staggered rise-in on window show
                float ent = cfgEntrance && frameNow - shownAt < 700
                    ? MechTools.entranceProgress(
                    shownAt, frameNow,
                    (int) (k.rect.top / Math.max(1f, k.rect.height())),
                    (int) (k.rect.left / Math.max(1f, k.rect.width()))) : 1f;
                float entOff = (1f - AppearanceTools.easeOut(ent)) * dp(14);
                RectF base = scratch2;
                base.set(k.rect);
                base.top += entOff; base.bottom += entOff;
                // RGB backlight around the base
                if (cfgRgb && cfgRgbIntensity > 0) {
                    float vw = Math.max(1f, getWidth());
                    float vh = Math.max(1f, getHeight());
                    float dist = lastPressX < 0 ? 9f : (float) Math.hypot(
                        (base.centerX() - lastPressX) / vw,
                        (base.centerY() - lastPressY) / vh);
                    long nowMs = frameNow;
                    int rgb = MechTools.rgbColor(cfgRgbEffect, cfgRgbColor,
                        base.centerX() / vw, base.centerY() / vh,
                        nowMs,
                        lastPressAt < 0 ? -1 : nowMs - lastPressAt,
                        dist, cfgRgbIntensity);
                    // Temporal fade only where effects cut off hard
                    // (reactive/ripple/starlight/rain). Continuous
                    // effects skip the per-key HashMap churn entirely.
                    boolean fadeFx = cfgRgbEffect == 3 || cfgRgbEffect == 4
                        || cfgRgbEffect == 5 || cfgRgbEffect == 6;
                    if (cfgRgbSmooth && fadeFx) {
                        Integer prev = rgbShown.get(k.id);
                        Long at = rgbShownAt.get(k.id);
                        rgb = prev == null ? rgb : MechTools.smoothRgb(
                            prev, rgb, at == null ? 33 : nowMs - at);
                        if (rgb == 0) {
                            rgbShown.remove(k.id);
                            rgbShownAt.remove(k.id);
                        } else {
                            rgbShown.put(k.id, rgb);
                            rgbShownAt.put(k.id, nowMs);
                        }
                    }
                    if (AppearanceTools.alphaOf(rgb) > 4) {
                        p.setStyle(Paint.Style.FILL); p.setShader(null);
                        // 3 falloff layers (was 5): same melted edge,
                        // 40% fewer glow draws on every key/frame.
                        int layers = cfgRgbSmooth ? 3 : 2;
                        for (int layer = layers; layer >= 1; layer--) {
                            RectF g = mechRect; g.set(base);
                            float grow = dp((cfgRgbSmooth ? 2.2f : 2.5f)
                                * layer);
                            g.inset(-grow, -grow);
                            p.setColor(rgb);
                            float fall = cfgRgbSmooth
                                ? (float) Math.pow(
                                    1f - layer / (layers + 1f), 1.6f)
                                : 1f / (layer + 1);
                            p.setAlpha(Math.round(
                                AppearanceTools.alphaOf(rgb) * fall));
                            canvas.drawRoundRect(g, mechCorner + grow,
                                mechCorner + grow, p);
                        }
                        p.setAlpha(255);
                    }
                }
                // floor shadow (colors precomputed once per frame)
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                p.setColor(0xFF000000);
                p.setAlpha(frameShadowAlpha);
                RectF sh = mechRect;
                sh.set(base.left + dp(1), base.bottom - depth * .2f,
                    base.right - dp(1), base.bottom + dp(2.5f));
                canvas.drawRoundRect(sh, mechCorner, mechCorner, p);
                p.setAlpha(255);
                // side walls: left/right/bottom trapezoid faces
                float insetX = base.width() * prof[1];
                float insetY = base.height() * prof[1] * .8f;
                float capTop = base.top + sink + entOff * 0f;
                float capBottom = base.bottom - depth + sink;
                int wallL = frameWallL, wallR = frameWallR, wallB = frameWallB;
                // bottom face
                scratchPath.reset();
                scratchPath.moveTo(base.left + insetX, capBottom);
                scratchPath.lineTo(base.right - insetX, capBottom);
                scratchPath.lineTo(base.right, base.bottom);
                scratchPath.lineTo(base.left, base.bottom);
                scratchPath.close();
                p.setColor(wallB); canvas.drawPath(scratchPath, p);
                // left face
                scratchPath.reset();
                scratchPath.moveTo(base.left, base.top);
                scratchPath.lineTo(base.left + insetX, capTop + insetY);
                scratchPath.lineTo(base.left + insetX, capBottom);
                scratchPath.lineTo(base.left, base.bottom);
                scratchPath.close();
                p.setColor(wallL); canvas.drawPath(scratchPath, p);
                // right face
                scratchPath.reset();
                scratchPath.moveTo(base.right, base.top);
                scratchPath.lineTo(base.right - insetX, capTop + insetY);
                scratchPath.lineTo(base.right - insetX, capBottom);
                scratchPath.lineTo(base.right, base.bottom);
                scratchPath.close();
                p.setColor(wallR); canvas.drawPath(scratchPath, p);
                // cap rect (what the fill + label draw into)
                r.set(base.left + insetX, capTop + insetY * .4f,
                    base.right - insetX, capBottom);
            }
            // Underglow blooms UNDER the keycap, clipped to the key cell
            // plus a small margin so it never reads as a second key.
            if (prog > 0f && style == 17) {
                canvas.save();
                scratch2.set(k.rect);
                scratch2.inset(-dp(7), -dp(6));
                canvas.clipRect(scratch2);
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                for (int layer = 3; layer >= 1; layer--) {
                    scratch2.set(r);
                    float grow = dp(3.5f) * layer * intensity * e;
                    scratch2.inset(-grow, -grow * 0.8f);
                    p.setColor(accent);
                    p.setAlpha((int) (52 * animGlow * e / layer));
                    canvas.drawRoundRect(scratch2, corner + grow, corner + grow, p);
                }
                canvas.restore();
            }
            // Colored 3D base: extruded side walls + floor shadow
            // under the cap. Idle depth shows when patch_3d_keys is
            // on; 3D presets always extrude, deeper while pressed.
            // Flat Gboard-style keys by default: no floor shadow, no
            // gloss. Extrusion only for the 3D press presets (19-22);
            // idle 3D keycaps = a thin colored bottom edge, nothing else.
            boolean threeD = style >= 19 && !mech
                && cfgDesign == DesignTools.CLASSIC;
            if (cfg3d && !mech && !threeD && !isToolbar && prog == 0f) {
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                p.setColor(AppearanceTools.blendOver(accent, col[1], 120));
                p.setAlpha(255);
                scratch2.set(r.left + corner * 0.6f, r.bottom,
                        r.right - corner * 0.6f, r.bottom + dp(2));
                canvas.drawRoundRect(scratch2, dp(1), dp(1), p);
            }
            if (threeD && !isToolbar) {
                float depth = dp(3) + (prog > 0f
                        ? dp(style == 22 ? 6 : 4.5f) * intensity * e : 0f);
                int sideA = AppearanceTools.blendOver(accent, col[1],
                        prog > 0f ? 190 : 110);
                int sideB = AppearanceTools.shade(sideA, -0.45f);
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                // side walls: bottom + right faces of the extrusion
                scratchPath.reset();
                scratchPath.moveTo(r.left + corner, r.bottom);
                scratchPath.lineTo(r.right - corner, r.bottom);
                scratchPath.lineTo(k.rect.right - corner, k.rect.bottom + depth);
                scratchPath.lineTo(k.rect.left + corner, k.rect.bottom + depth);
                scratchPath.close();
                p.setColor(sideB); p.setAlpha(255);
                canvas.drawPath(scratchPath, p);
                scratchPath.reset();
                scratchPath.moveTo(r.right, r.top + corner);
                scratchPath.lineTo(r.right, r.bottom - corner);
                scratchPath.lineTo(k.rect.right, k.rect.bottom + depth - corner);
                scratchPath.lineTo(k.rect.right, k.rect.top + depth + corner);
                scratchPath.close();
                p.setColor(sideA);
                canvas.drawPath(scratchPath, p);
                if (style == 20 && prog > 0f) { // neon edge light
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.6f));
                    p.setColor(accent);
                    p.setAlpha((int) (220 * e));
                    scratch2.set(k.rect.left, k.rect.top + depth,
                            k.rect.right, k.rect.bottom + depth);
                    canvas.drawRoundRect(scratch2, corner, corner, p);
                    p.setStyle(Paint.Style.FILL); p.setAlpha(255);
                }
            }
            if (cfgDesign != DesignTools.CLASSIC) {
                drawPresetKey(canvas, k, col, corner, glow,
                    isToolbar, isPressed, prog, r);
                return;
            }
            // Single keycap fill. Frosted alpha from the theme is
            // preserved (it used to be stomped back to opaque here).
            // Gboard key style: letter/number/symbol keys wear the key
            // color, function keys (shift, delete, ?123, ABC, =\\<,
            // emoji, globe) sit flat and darker against the panel,
            // enter keeps the accent tint. Toolbar stays flat.
            boolean isFunctionKey = !isToolbar && (k.id.equals("shift")
                    || k.id.equals("del") || k.id.equals("sym")
                    || k.id.equals("abc") || k.id.equals("sym2")
                    || k.id.equals("emoji") || k.id.equals("globe"));
            int baseFill = isPressed ? col[2] : (isToolbar ? col[0]
                    : isFunctionKey ? frameFuncFill : col[1]);
            int fill = baseFill;
            if (mech && !isPressed) {
                boolean accentCluster =
                    cfgMechAccent == 1 && k.id.equals("enter")
                    || cfgMechAccent == 2 && (k.id.equals("enter")
                        || k.id.equals("shift") || k.id.equals("del"))
                    || cfgMechAccent == 3 && (isFunctionKey
                        || k.id.equals("enter") || k.id.equals("space"));
                if (accentCluster) {
                    fill = col[5];
                    baseFill = fill;
                } else if (!isFunctionKey) {
                    // matte cap: slight top-light baked into fill
                    fill = frameMatteFill;
                    baseFill = fill;
                }
            }
            int fillAlpha = AppearanceTools.alphaOf(baseFill);
            if (isAccentKey && !isPressed && prog == 0f) {
                fill = AppearanceTools.blendOver(col[5], col[1], 55);
                fillAlpha = 255;
            }
            if (prog > 0f) {
                if (style == 10) { // Neon Pulse
                    fill = AppearanceTools.blendOver(accent, col[1],
                            (int) (90 + 120 * e)); fillAlpha = 255;
                } else if (style == 13 || style == 15 || style == 16 || style == 18) {
                    fill = AppearanceTools.blendOver(accent, col[1],
                            (int) ((style == 18 ? 120 : 215) * e
                                    * Math.min(1f, intensity)));
                    fillAlpha = 255;
                } else if (style >= 19) {
                    fill = AppearanceTools.blendOver(accent, col[1],
                            (int) ((style == 20 ? 200 : 150) * e
                                    * Math.min(1f, intensity)));
                    fillAlpha = 255;
                } else if (style == 17) {
                    fill = AppearanceTools.blendOver(accent, col[1],
                            (int) (110 * e)); fillAlpha = 255;
                } else if (style == 7) { // Fade
                    fillAlpha = Math.min(fillAlpha, (int) (120 + 135 * e));
                }
            }
            float keyCorner = k.id.equals("space")
                    ? Math.min(r.height() / 2f, dp(20))
                    : mech ? mechCorner : corner;
            p.setStyle(Paint.Style.FILL); p.setShader(null);
            if (isToolbar && k.id.startsWith("sugg:")) {
                // Flat Gboard suggestion strip: text only, hairline
                // divider between slots, no tinted pills.
                if (!k.id.equals("sugg:0")) {
                    p.setColor(col[4]); p.setAlpha(70);
                    canvas.drawRect(r.left, r.top + dp(9),
                            r.left + dp(1), r.bottom - dp(9), p);
                    p.setAlpha(255);
                }
                drawKeyLabel(canvas, k, r, col, isAccentKey, prog, col[3]);
                return;
            }
            if (prog > 0f && style == 14) { // Gradient Wash, cached shader
                int c2 = AppearanceTools.paletteStepColor(cfgPalette,
                        (anim == null ? 0 : animStep) + 1);
                float wdt = Math.max(1f, r.width());
                if (gradCache == null || gradA != accent || gradB != c2
                        || Math.abs(gradW - wdt) > 1f) {
                    gradCache = new android.graphics.LinearGradient(
                            0, 0, wdt, r.height(),
                            new int[]{accent, c2}, null,
                            android.graphics.Shader.TileMode.CLAMP);
                    gradA = accent; gradB = c2; gradW = wdt;
                }
                gradMatrix.setTranslate(r.left - wdt * (1f - e), r.top);
                gradCache.setLocalMatrix(gradMatrix);
                p.setShader(gradCache);
                p.setAlpha((int) (230 * e));
                canvas.drawRoundRect(r, keyCorner, keyCorner, p);
                p.setShader(null); p.setAlpha(255);
                fill = AppearanceTools.blendOver(accent, col[1], 160);
            } else {
                p.setColor(fill); p.setAlpha(fillAlpha);
                canvas.drawRoundRect(r, keyCorner, keyCorner, p);
                p.setAlpha(255);
            }
            // Ripple / glow ring, clipped inside the keycap.
            if (prog > 0f && (style == 1 || style == 2)) {
                canvas.save();
                scratchPath.reset();
                scratchPath.addRoundRect(r, corner, corner, Path.Direction.CW);
                canvas.clipPath(scratchPath);
                float maxR = (float) Math.hypot(r.width(), r.height()) / 2f;
                p.setStyle(Paint.Style.FILL); p.setColor(accent);
                p.setAlpha(Math.min(255, (int) (110 * animGlow * (1f - e) + 30)));
                canvas.drawCircle(r.centerX(), r.centerY(),
                        maxR * e * (0.4f + 0.6f * intensity), p);
                p.setAlpha(255); canvas.restore(); p.setStyle(Paint.Style.FILL);
            }
            // Sparkles: bounded count, deterministic, clipped to a small
            // margin around the cell so they cannot paint over neighbors
            // as a ghost layer.
            if (prog > 0f && style == 18) {
                canvas.save();
                scratch2.set(k.rect); scratch2.inset(-dp(16), -dp(14));
                canvas.clipRect(scratch2);
                int seed = k.label == null ? 7 : k.label.hashCode();
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 10; i++) {
                    double ang = (seed % 360 + i * 36) * Math.PI / 180.0;
                    float dist = (dp(10) + dp(20) * intensity) * e
                            * (0.6f + ((seed >> i) & 3) * 0.18f);
                    float px = r.centerX() + (float) Math.cos(ang) * dist;
                    float py = r.centerY() + (float) Math.sin(ang) * dist * 0.72f;
                    p.setColor(AppearanceTools.paletteStepColor(cfgPalette, animStep + i));
                    p.setAlpha(Math.min(255, (int) (230 * (1f - prog)
                            * Math.min(1f, animGlow))));
                    canvas.drawCircle(px, py, dp(2.4f) * (1f - prog * 0.5f), p);
                }
                p.setAlpha(255); canvas.restore();
            }
            if (mech && cfgMatte) {
                // v0.19.3 lag: was save+clipPath+restore + 14 grain
                // circles per key per frame. Same look, no clip:
                // sheen/shade as inset round rects, 5 grain dots
                // kept inside the cap bounds.
                boolean lightCap = frameLightCap;
                p.setStyle(Paint.Style.FILL); p.setShader(null);
                RectF band = mechRect;
                band.set(r.left + dp(1), r.top + dp(1),
                    r.right - dp(1), r.top + r.height() * .32f);
                p.setColor(0xFFFFFFFF); p.setAlpha(lightCap ? 26 : 20);
                canvas.drawRoundRect(band, keyCorner, keyCorner, p);
                band.set(r.left + dp(1), r.bottom - r.height() * .22f,
                    r.right - dp(1), r.bottom - dp(1));
                p.setColor(0xFF000000); p.setAlpha(34);
                canvas.drawRoundRect(band, keyCorner, keyCorner, p);
                int seed = (k.label == null ? 7 : k.label.hashCode())
                    ^ (int) k.rect.left * 31 ^ (int) k.rect.top;
                p.setColor(lightCap ? 0xFF000000 : 0xFFFFFFFF);
                for (int i = 0; i < 5; i++) {
                    seed = seed * 1103515245 + 12345;
                    float gx = r.left + r.width() * (0.12f
                        + ((seed >>> 8) % 760) / 1000f);
                    seed = seed * 1103515245 + 12345;
                    float gy = r.top + r.height() * (0.12f
                        + ((seed >>> 8) % 760) / 1000f);
                    p.setAlpha(10 + ((seed >>> 20) % 14));
                    canvas.drawCircle(gx, gy, dp(.7f), p);
                }
                float dish = MechTools.PROFILES[cfgProfile][3];
                if (dish > .25f && r.width() > dp(22)) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(1.1f));
                    p.setColor(0xFF000000);
                    p.setAlpha((int) (46 * dish));
                    RectF d = mechRect; d.set(r);
                    d.inset(r.width() * .16f, r.height() * .20f);
                    canvas.drawOval(d, p);
                    p.setStyle(Paint.Style.FILL);
                }
                p.setAlpha(255);
            }
            // Glow ring only on the pressed/animating key. Idle keys used
            // to all wear a halo plus a border, which read as a double
            // outline on every key.
            boolean haloKey = isPressed || prog > 0f;
            float halo = haloKey ? Math.min(1.6f, glow + (prog > 0f
                    && (style == 0 || style == 2 || style == 9 || style == 10 || style >= 13)
                    ? animGlow * e : 0f)) : 0f;
            if (halo > 0.02f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(0.8f) + halo * dp(1.2f));
                p.setColor(accent);
                p.setAlpha((int) Math.min(255, 90 + 120 * Math.min(1f, halo)));
                canvas.drawRoundRect(r, keyCorner, keyCorner, p);
                p.setAlpha(255); p.setStyle(Paint.Style.FILL);
            } else if (!isToolbar && cfgBorders) {
                // Border tint follows theme luminance so light themes do
                // not get an invisible white-on-white edge.
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(Math.max(0,Math.min(4,cfgBorderWidth)) * 0.7f));
                p.setColor(AppearanceTools.luminance(col[1]) > 0.5
                        ? 0xFF000000 : 0xFFFFFFFF);
                p.setAlpha(28);
                canvas.drawRoundRect(r, corner, corner, p);
                p.setAlpha(255); p.setStyle(Paint.Style.FILL);
            }
            int labelColor = isAccentKey && prog == 0f ? col[5] : col[3];
            if (isToolbar && !k.id.startsWith("sugg:"))
                labelColor = k.id.equals("hub") ? col[5] : col[4];
            if (isPressed || prog > 0.25f)
                labelColor = AppearanceTools.readableLabel(fill, labelColor);
            drawKeyLabel(canvas, k, r, col, isAccentKey, prog, labelColor);
            if (mech && cfgCapsLight && k.id.equals("shift")) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(caps ? 0xFF2EE66B : shift ? col[5] : col[4]);
                p.setAlpha(caps || shift ? 255 : 90);
                canvas.drawCircle(r.left + dp(9), r.top + dp(9), dp(2.6f), p);
                p.setAlpha(255);
            }
            if ((k.id.equals("clip") || k.id.equals("hub")) && quickPasteValid()) {
                p.setStyle(Paint.Style.FILL); p.setColor(0xFFFF5CA8); p.setAlpha(255);
                canvas.drawCircle(r.right - dp(7), r.top + dp(7), dp(3), p);
            }
        }
        void drawKeyLabel(Canvas canvas, Key k, RectF r, int[] col,
                          boolean isAccentKey, float prog, int labelColor) {
            String label = displayLabel(k);
            if (label.isEmpty()) return;
            float textScale = cfgKeyText / 100f;
            float size = dp(19) * textScale;
            if (k.id.equals("hub") || k.id.equals("mic") || k.id.equals("hide")
                    || k.id.equals("toolbarmenu") || k.id.equals("incognito")
                    || k.id.equals("emoji") || k.id.equals("clip")
                    || k.id.equals("snippets") || k.id.equals("settings"))
                size = dp(16) * textScale;
            if (label.length() > 3) size = dp(13) * textScale;
            if (label.length() > 12) size = dp(12) * textScale;
            if (mode == MODE_EMOJI && k.id.startsWith("char:"))
                size = dp(19) * Math.max(70,Math.min(160,cfgEmojiSize)) / 100f;
            if (k.id.equals("space")) size = dp(12) * textScale
                    * Math.max(50, Math.min(200, cfgSpaceSize)) / 100f;
            if (prog > 0f && (cfgStyle == 0 || cfgStyle == 5 || cfgStyle == 8))
                size *= 1f + 0.10f * easeOut(prog);
            boolean presetSerif = cfgDesign == DesignTools.TYPE_LAB
                && k.id.startsWith("char:");
            boolean makerFont = cfgDesign == DesignTools.CUSTOM
                && cfgMakerFont != DesignTools.FONT_POPPINS;
            if (presetSerif
                    || (makerFont && cfgMakerFont
                        == DesignTools.FONT_SERIF))
                p.setTypeface(android.graphics.Typeface.SERIF);
            else if (makerFont && cfgMakerFont
                    == DesignTools.FONT_MONO)
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
            else if (makerFont && cfgMakerFont
                    == DesignTools.FONT_SANS)
                p.setTypeface(android.graphics.Typeface.SANS_SERIF);
            boolean spaceMono = k.id.equals("space")
                && cfgSpaceMode == 5
                && AppearanceTools.spacePresetAscii(cfgSpacePreset);
            if (spaceMono) {
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                size = Math.min(size, dp(13));
            }
            float maxW = r.width() - dp(k.id.startsWith("paste:")
                    || k.id.equals("hubpaste") || k.id.equals("hubsnipuse") ? 20 : 10);
            // Fit cache: same label+size+width reuses the fitted
            // label/size instead of a measureText shrink loop.
            if (label.equals(k.fitLabel) && maxW == k.fitWidth
                    && k.fitOut != null
                    && (size == k.fitSize || prog > 0f)) {
                label = k.fitOut;
                size = k.fitOutSize;
                p.setTextSize(size);
            } else {
                String origLabel = label;
                float origSize = size;
                p.setTextSize(size);
                while (size > dp(9) && p.measureText(label) > maxW) {
                    size -= dp(1);
                    p.setTextSize(size);
                }
                if (p.measureText(label) > maxW) {
                    while (label.length() > 1 && p.measureText(label + "…") > maxW)
                        label = label.substring(0, label.length() - 1);
                    label = label + "…";
                }
                k.fitLabel = origLabel; k.fitSize = origSize;
                k.fitWidth = maxW; k.fitOut = label; k.fitOutSize = size;
            }
            p.setTextAlign(k.id.startsWith("paste:") || k.id.equals("hubpaste")
                    || k.id.equals("hubsnipuse") ? Paint.Align.LEFT : Paint.Align.CENTER);
            if (k.id.equals("space")) {
                int scm = cfgSpaceColorMode;
                p.setColor(scm == 1 ? col[5] : scm == 2 ? 0xFFFFFFFF
                        : scm == 3 ? cfgSpaceColor
                        : cfgDesign != DesignTools.CLASSIC
                            ? labelColor : col[4]);
                p.setAlpha(Math.max(20, Math.min(255,
                        255 * Math.max(10, Math.min(100, cfgSpaceOpacity)) / 100)));
            } else {
                p.setColor(labelColor);
                p.setAlpha(prog > 0f && cfgStyle == 7
                        ? (int) (140 + 115 * easeOut(prog)) : 255);
            }
            p.getFontMetrics(fmReuse);
            Paint.FontMetrics fm = fmReuse;
            float tx = k.id.startsWith("paste:") || k.id.equals("hubpaste")
                    || k.id.equals("hubsnipuse") ? r.left + dp(12) : r.centerX();
            float ty = r.centerY() - (fm.ascent + fm.descent) / 2;
            canvas.drawText(label, tx, ty, p);
            if (spaceMono || presetSerif || makerFont)
                p.setTypeface(Prefs.typeface(getContext(), false));
            p.setAlpha(255);
            if (k.id.equals("space") && cfgSpaceLogo && cfgSpaceMode == 0
                    && cfgDesign == DesignTools.CLASSIC) {
                p.setStyle(Paint.Style.FILL); p.setColor(0xFFFF5CA8);
                canvas.drawCircle(r.centerX() + p.measureText(label) / 2 + dp(7),
                        r.centerY(), dp(2.2f), p);
            }
            if (k.sub != null && mode == MODE_ALPHA && !cfgHideAccents
                    && cfgDesign != DesignTools.TYPE_LAB
                    && cfgDesign != DesignTools.MONO_MINIMAL) {
                p.setTextSize(dp(9)); p.setColor(col[4]); p.setAlpha(255);
                p.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(k.sub, r.right - dp(4), r.top + dp(11), p);
            }
        }

        Key hit(float x, float y) {
            // No list allocation per touch/move: iterate in place.
            Key best=null; double bestScore=1e18;
            float tol=dp(flag("dev_big_hitbox",false)?10:6);
            double tol2=(double)tol*tol;
            for(int pass=0;pass<2;pass++){
                for(int src=0;src<5;src++){
                    java.util.List<Key> list = src==0?toolbar:src==1?toolbar2:src==3?sideBar:src==4?toolbar3:null;
                    int rowCount = src==2?rows.size():1;
                    for(int ri=0;ri<rowCount;ri++){
                        java.util.List<Key> row = src==2?rows.get(ri):list;
                        for(Key k:row){
                            RectF r=k.rect.width()>0?k.rect:lastRectById.get(k.id);
                            if(r==null)continue;
                            if(pass==0){
                                if(r.contains(x,y)){
                                    double dx=x-r.centerX(),dy=y-r.centerY();
                                    double d=dx*dx+dy*dy;
                                    if(d<bestScore){bestScore=d;best=k;}
                                }
                            }else{
                                float dx=x<r.left?r.left-x:(x>r.right?x-r.right:0);
                                float dy=y<r.top?r.top-y:(y>r.bottom?y-r.bottom:0);
                                double d=(double)dx*dx+(double)dy*dy;
                                if(d<=tol2&&d<bestScore){bestScore=d;best=k;}
                            }
                        }
                    }
                }
                if(best!=null)return best;
            }
            return best;
        }

        void queueTap(Key k,long downAt){
            if(k==null)return;
            // Fast path (normal typing): no queued taps and no earlier
            // finger still down -> commit now, zero allocation. The
            // queued path below only orders true rollover overlap.
            if(pendingTaps.isEmpty()){
                long earliest0=Long.MAX_VALUE;
                for(long t:pointerDownAt.values())earliest0=Math.min(earliest0,t);
                if(pointerDownAt.isEmpty()||earliest0>=downAt
                        ||System.currentTimeMillis()-earliest0>=16){
                    int m0=mode; boolean sh0=shift, cap0=caps;
                    handleTap(k);
                    if(mode!=m0||shift!=sh0||caps!=cap0)invalidate();
                    else invalidateToolbar();
                    return;
                }
            }
            pendingTaps.add(new Object[]{k,downAt});
            // Flush in down-time order; wait briefly for an earlier
            // finger still down so rollover never inverts. Was a flat
            // 45ms delay on fast two-thumb typing (felt as lag); now
            // at most ~16ms after the earlier finger went down --
            // if it has not lifted by then it is a hold/glide, not
            // the tap that should go first.
            long earliest=Long.MAX_VALUE;
            for(long t:pointerDownAt.values())earliest=Math.min(earliest,t);
            long now=System.currentTimeMillis();
            if(pointerDownAt.isEmpty()||earliest>=downAt
                    ||now-earliest>=16){flushTaps();return;}
            if(flushPending==null)flushPending=()->flushTaps();
            handler.removeCallbacks(flushPending);
            handler.postDelayed(flushPending,16-(now-earliest));
        }
        void flushTaps(){
            if(flushPending!=null)handler.removeCallbacks(flushPending);
            java.util.Collections.sort(pendingTaps,(a,b)->Long.compare((Long)a[1],(Long)b[1]));
            java.util.ArrayList<Object[]> taps=new java.util.ArrayList<>(pendingTaps);
            pendingTaps.clear();
            int m0=mode; boolean sh0=shift, cap0=caps;
            for(Object[] t:taps)handleTap((Key)t[0]);
            // Letter/space taps only change the strip (+ pressed key,
            // already animating): partial repaint. Shift/mode flips
            // relabel everything: full repaint.
            if(mode!=m0||shift!=sh0||caps!=cap0)invalidate();
            else invalidateToolbar();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (resizeMode) return resizeTouch(e);
            float x = e.getX(), y = e.getY();
            lastTouchAt = System.currentTimeMillis();
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                clearPressedState();
                return true;
            }
            snapshotAnimConfig(null);
            if (cfgDevOvTouch && !cfgDevSafe) {
                devTouches.clear();
                for (int i = 0; i < e.getPointerCount(); i++)
                    devTouches.add(new float[]{e.getX(i), e.getY(i)});
                if (e.getActionMasked() == MotionEvent.ACTION_UP
                        || e.getActionMasked() == MotionEvent.ACTION_CANCEL)
                    devTouches.clear();
            }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    // ACTION_DOWN means no finger was down: any pressed
                    // state still here is a leaked gesture. Clear it
                    // before starting fresh.
                    if (pressed != null || !extraPointers.isEmpty())
                        clearPressedState();
                    previewNear = true;
                    armPressedWatchdog();
                    pressed = hit(x, y);
                    downKey = pressed;
                    if (pressed != null) devLastKey = pressed.id;
                    startAnim(pressed);
                    downX = lastX = x; downY = y; downTime = System.currentTimeMillis();
                    longFired = false; gliding = false; cursorMoved=false; spaceAccum=0; glidePath = ""; pointerDownAt.put(e.getPointerId(0),System.currentTimeMillis()); if(pressed!=null)pointerKeys.put(e.getPointerId(0),pressed); commitOrder.down(e.getPointerId(0),System.currentTimeMillis()); if(pressed!=null&&pressed.id.equals("space"))TypingTools.Diag.spaceDown(); TypingTools.Diag.log("down key="+(pressed==null?"null":pressed.id)+" x="+(int)x+" y="+(int)y); glideCount = 0; glideAdd(x, y);
                    if (pressed != null && pressed.id.startsWith("char:") && pressed.label.length() == 1
                            && Character.isLetter(pressed.label.charAt(0))) {
                        glidePath = pressed.label.toLowerCase();
                    }
                    buzz();
                    delHandled = false;
                    if (hubEditing()) {
                        invalidateKey(pressed);
                        return true;
                    }
                    if (pressed != null && pressed.id.equals("del")
                            && !(shift || caps)) {
                        // Delete on press-down like Gboard, not on release:
                        // waiting for up made holds feel dead, then the old
                        // long-press ate a whole word before repeating.
                        deleteOne();
                        delHandled = true;
                        scheduleRepeat();
                    } else {
                        scheduleLongPress();
                    }
                    invalidateKey(pressed);
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    // Sample trail points (was one float[] alloc per
                    // move event, unbounded): keep >=6dp spacing, cap.
                    if (glideCount == 0) glideAdd(x, y);
                    else {
                        float gdx = x - glideX[glideCount - 1];
                        float gdy = y - glideY[glideCount - 1];
                        float gsp = dp(6);
                        if (gdx * gdx + gdy * gdy > gsp * gsp) glideAdd(x, y);
                    }
                    // Slide-off: tap ownership stays with the down key,
                    // but the preview hides once the finger leaves it.
                    if (pressed != null && !gliding) {
                        float m = dp(18);
                        boolean near = x >= pressed.rect.left - m
                            && x <= pressed.rect.right + m
                            && y >= pressed.rect.top - m
                            && y <= pressed.rect.bottom + m;
                        if (near != previewNear) { previewNear = near; invalidateKey(pressed); }
                    }
                    if (!hubEditing() && flag("patch_swipe_delete",true) && pressed != null && pressed.id.equals("del")
                            && downX - x > dp(48) && !longFired) {
                        longFired = true; cancelTimers(); deleteWord(); buzz();
                        pressed = null; downKey = null; releaseAllAnims();
                        invalidate(); return true;
                    }
                    // Hit-test on move only when glide typing can
                    // actually consume it; plain taps never retarget.
                    Key k = (cfgGlide && mode == MODE_ALPHA
                            && !hubEditing()) ? hit(x, y) : pressed;
                    // spacebar swipe = move cursor
                    if (!hubEditing() && pressed != null && pressed.id.equals("space")) {
                        if(flag("patch_swipe_hide",false)&&TypingTools.isHideSwipe(y-downY,dp(72))){TypingTools.Diag.spaceDropped("hide swipe");clearPressedState();requestHideSelf(0);return true;}
                        float dx = x - lastX; spaceAccum += dx;
                        if (TypingTools.isCursorSwipe(spaceAccum,dp(24))) {
                            cursorMoved=true;
                            if(flag("patch_free_cursor",true)||flag("patch_trackpad",false))moveCursor(spaceAccum > 0 ? 1 : -1);
                            spaceAccum=0; buzz();
                        }
                        lastX = x;
                        return true;
                    }
                    if(flag("patch_swipe_dismiss",true)&&pressed!=null&&toolbar.contains(pressed)&&y-downY>dp(56)){clearPressedState();requestHideSelf(0);return true;}
                    if(!hubEditing()&&flag("patch_upflick",true)&&pressed!=null&&pressed.id.startsWith("char:")&&downY-y>dp(44)&&!longFired){
                        longFired=true;commit(pressed.label.toUpperCase());buzz();
                        cancelTimers(); pressed=null; downKey=null;
                        releaseAllAnims(); invalidate(); return true;}
                    if (cfgGlide && mode == MODE_ALPHA && !hubEditing() && k != null
                            && k.id.startsWith("char:") && k.label.length() == 1
                            && Character.isLetter(k.label.charAt(0))) {
                        String ch = k.label.toLowerCase();
                        if (!glidePath.endsWith(ch)) glidePath += ch;
                        if (glidePath.length() >= 3 && Math.hypot(x - downX, y - downY) > dp(40)) {
                            if (!gliding) { gliding = true; cancelTimers(); }
                        }
                        if (gliding && k != pressed) {
                            releaseAnim(pressed); pressed = k; previewNear = true; startAnim(k);
                            invalidate();
                        }
                    } else if (!gliding && k != pressed) {
                        // Finger drift never retargets a tap. The down key
                        // owns it; this was space turning into period/comma.
                        TypingTools.Diag.log("drift ignored down="+(pressed==null?"null":pressed.id)+" over="+(k==null?"null":k.id));
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    cancelTimers();
                    Key k = downKey != null ? downKey : pressed;
                    // Rollover: primary already lifted via POINTER_UP,
                    // so this final UP is the remaining finger. Its key
                    // lives only in pointerKeys; commit it instead of
                    // dropping the tap and leaking its highlight.
                    Key lastKey = pointerKeys.get(e.getPointerId(e.getActionIndex()));
                    boolean rolloverTap = false;
                    if (k == null && lastKey != null
                            && (lastKey.id.startsWith("char:")
                                || lastKey.id.equals("space")
                                || lastKey.id.equals("enter")
                                || lastKey.id.equals("del")
                                || lastKey.id.equals("shift")
                                || lastKey.id.startsWith("sugg:"))) {
                        k = lastKey; rolloverTap = true;
                    }
                    pressed = null; previewNear = true;
                    releaseAllAnims();
                    boolean wasGlide = gliding; gliding = false;
                    if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        TypingTools.Diag.cancelled(k==null?"null":k.id);
                        if(k!=null&&k.id.equals("space"))TypingTools.Diag.spaceDropped("ACTION_CANCEL");
                        commitOrder.done(e.getPointerId(0)); downKey=null; pointerKeys.clear(); pointerDownAt.clear(); extraPointers.clear(); pendingTaps.clear(); releaseAllAnims(); invalidate(); return true;
                    }
                    if (wasGlide && hit(x,y)!=null && hit(x,y).id.equals("space")) {
                        glidePath=""; commit(" ");
                        downKey=null; extraPointers.clear(); pointerKeys.clear();
                        pointerDownAt.clear(); releaseAllAnims();
                        invalidate(); return true;
                    }
                    if (wasGlide && glidePath.length() >= 3 && !hubEditing()) {
                        String w = glideWord(glidePath);
                        if (w != null) {
                            String out = (shift || caps) ? Character.toUpperCase(w.charAt(0)) + w.substring(1) : w;
                            if (caps) out = w.toUpperCase();
                            InputConnection c = ic();
                            if (c != null) c.commitText(out + " ", 1);
                            currentWord = "";
                            if (shift && !caps) shift = false;
                            deferLearn(() -> learnWord(w));
                            recordBigram(prevWord, w);
                            prevWord = w; sentenceStart = false; toast("glide: " + w);
                        } else {
                            toast("did not catch that glide (" + glidePath + "). slower, hit the first and last letters");
                        }
                        glidePath = "";
                        downKey=null; extraPointers.clear(); pointerKeys.clear();
                        pointerDownAt.clear(); releaseAllAnims();
                        invalidate(); return true;
                    }
                    glidePath = "";
                    boolean toolbarKey = k != null && (toolbar.contains(k)
                            || toolbar2.contains(k) || k.id.startsWith("sugg:")
                            || k.id.startsWith("paste:"));
                    if (toolbarKey && Math.hypot(x-downX,y-downY)>dp(56)) k = null;
                    if(k!=null&&k.id.equals("space")&&!rolloverTap&&!TypingTools.shouldCommitTap(k.id,System.currentTimeMillis()-downTime,x-downX,y-downY,longFired,cursorMoved,gliding)){
                        TypingTools.Diag.spaceDropped("longFired="+longFired+" cursorMoved="+cursorMoved);
                        k=null;
                    }
                    downKey = null; commitOrder.done(e.getPointerId(0));
                    int modeBefore = mode, pageBefore = toolbarPage;
                    int catBefore = emojiCat, epBefore = emojiPage;
                    boolean expBefore = toolbarExpanded, capsBefore = caps;
                    boolean shiftBefore = shift;
                    long primaryDownAt=pointerDownAt.containsKey(e.getPointerId(e.getActionIndex()))
                        ?pointerDownAt.remove(e.getPointerId(e.getActionIndex())):downTime;
                    pointerKeys.remove(e.getPointerId(e.getActionIndex()));
                    if (k != null && !longFired
                            && !(k.id.equals("del") && delHandled)) queueTap(k,primaryDownAt);
                    delHandled = false;
                    // ACTION_UP = no fingers remain. Nothing pressed,
                    // previewed or highlighted may survive it.
                    extraPointers.clear(); pointerKeys.clear();
                    pointerDownAt.clear(); releaseAllAnims();
                    // Normal letter taps used to rebuild every key object,
                    // which orphaned the release animation and churned
                    // allocations. Rebuild only when structure changed.
                    boolean structureChanged = mode != modeBefore
                            || toolbarPage != pageBefore
                            || emojiCat != catBefore || emojiPage != epBefore
                            || toolbarExpanded != expBefore || caps != capsBefore
                            || (k != null && (k.id.equals("clip")
                                    || k.id.startsWith("hub")
                                    || k.id.equals("toolbarmenu")
                                    || k.id.equals("incognito")
                                    || k.id.startsWith("paste:")
                                    || k.id.equals("clipclear")));
                    if (structureChanged) build();
                    if (structureChanged || shift != shiftBefore) invalidate();
                    else { invalidateKey(k); invalidateToolbar(); }
                    return true;
                }
                case MotionEvent.ACTION_POINTER_DOWN: {
                    armPressedWatchdog();
                    int idx = e.getActionIndex();
                    Key k = hit(e.getX(idx), e.getY(idx));
                    if (k != null) {
                        extraPointers.put(e.getPointerId(idx), k); pointerKeys.put(e.getPointerId(idx),k); pointerDownAt.put(e.getPointerId(idx),System.currentTimeMillis()); commitOrder.down(e.getPointerId(idx),System.currentTimeMillis()); if(k.id.equals("space"))TypingTools.Diag.spaceDown(); TypingTools.Diag.log("pointer down key="+k.id);
                        devLastKey = k.id;
                        startAnim(k); buzz(); invalidateKey(k);
                    }
                    return true;
                }
                case MotionEvent.ACTION_POINTER_UP: {
                    int idx = e.getActionIndex();
                    int pid = e.getPointerId(idx);
                    Key k = pointerKeys.remove(pid);
                    extraPointers.remove(pid);
                    Long downAt = pointerDownAt.remove(pid);
                    if (k != null) {
                        boolean wasPrimary = (k == downKey);
                        if (!wasPrimary) releaseAnimIfUnheld(k);
                        if (wasPrimary) {
                            // Primary lifted first in rollover: commit it,
                            // clear singleton gesture state, remaining
                            // finger finishes via ACTION_UP.
                            cancelTimers();
                            if (!longFired && !cursorMoved && !gliding
                                    && !(k.id.equals("del") && delHandled))
                                queueTap(k, downAt==null?downTime:downAt);
                            else if(k.id.equals("space"))
                                TypingTools.Diag.spaceDropped("primary pointer up longFired="+longFired+" cursor="+cursorMoved+" glide="+gliding);
                            pressed=null; downKey=null; previewNear=true; longFired=false;
                            releaseAnimIfUnheld(k);
                            gliding=false; glidePath=""; delHandled=false;
                        } else if (k.id.startsWith("char:") || k.id.equals("space")
                                || k.id.equals("enter") || k.id.equals("del")
                                || k.id.equals("shift") || k.id.startsWith("sugg:")) {
                            queueTap(k, downAt==null?System.currentTimeMillis():downAt);
                        }
                        commitOrder.done(pid);
                        invalidateKey(k);
                    }
                    return true;
                }
            }
            return true;
        }

        // Held backspace: steady 33ms cadence, rate ramps smoothly from
        // ~14 chars/sec to ~60 the longer you hold (batched deletes, one
        // IPC per tick, no per-char resync or buzz). Steady cadence +
        // growing batch feels smooth; shrinking intervals feel jittery.
        // Toggle off = old steady repeat.
        void scheduleRepeat() {
            cancelRepeat();
            repeatStartAt = android.os.SystemClock.uptimeMillis();
            repeatCarry = 0;
            repeatLastBuzz = 0;
            final long initialDelay = Math.max(240,
                    Prefs.i(getContext(), "longDelay", 300));
            repeatNextAt = repeatStartAt + initialDelay;
            repeatDel = new Runnable() {
                public void run() {
                    if (pressed == null || !pressed.id.equals("del")) return;
                    long now = android.os.SystemClock.uptimeMillis();
                    long held = now - repeatStartAt - initialDelay;
                    int n;
                    if (flag("patch_fast_backspace", true)) {
                        double rate = 14 + 46 * (1 - Math.exp(-Math.max(0, held) / 1100.0));
                        repeatCarry += rate * 0.033;
                        n = (int) repeatCarry; // 0 on early ticks = ~14/sec
                        repeatCarry -= n;
                    } else {
                        n = 1;
                    }
                    if (n > 0) { deleteChars(n); fieldVersion++; }
                    if (now - repeatLastBuzz > 260) { buzz(); repeatLastBuzz = now; }
                    invalidateToolbar();
                    // postAtTime on a fixed grid: no drift, no jitter
                    repeatNextAt += flag("patch_fast_backspace", true) ? 33 : 55;
                    if (repeatNextAt < now) repeatNextAt = now + 33;
                    handler.postAtTime(this, repeatNextAt);
                }
            };
            handler.postAtTime(repeatDel, repeatNextAt);
        }
        void cancelRepeat() {
            if (repeatDel != null) {
                handler.removeCallbacks(repeatDel);
                repeatDel = null;
                syncFromField(); // one resync when the hold ends
            }
        }
        void scheduleLongPress() {
            if (hubEditing()) return;
            if (longPress != null) handler.removeCallbacks(longPress);
            final Key k = pressed;
            if (k == null) return;
            longPress = new Runnable() {
                public void run() {
                    if (pressed != k || gliding) return;
                    if (k.id.startsWith("sugg:")) {
                        int si = Integer.parseInt(k.id.substring(5));
                        List<String> sg = drawnSugg != null ? drawnSugg : suggestions();
                        if (si < sg.size() && sg.get(si).equals(QUICK_PASTE)) {
                            longFired = true;
                            quickPasteDismissed = quickPasteText;
                            quickPasteText = null;
                            toast("quick paste dismissed");
                            buzz();
                        } else if (si < sg.size()) {
                            String w = sg.get(si).replace("\uFF0B","").replace("✓ ","")
                                    .replace("\u201c","").replace("\u201d","");
                            if (TypingTools.isWordChars(w)) {
                                longFired = true;
                                java.util.Map<String,Integer> ud = userDict();
                                if (ud.containsKey(w)) removeFromDictionary(w);
                                else addToDictionary(w);
                                buzz();
                            }
                        }
                        build(); invalidate(); return;
                    }
                    if (k.id.equals("del")) { /* repeat owns the hold; swipe left = word */ }
                    else if (k.id.equals("hub")) { longFired = true; openAppTab(null); buzz(); }
                    else if (k.id.equals("mic") || (k.id.equals("space") && flag("patch_space_long_picker",false))) { longFired = true; showPicker(); }
                    else if (flag("patch_long_edit",true)&&mode==MODE_ALPHA&&"acxvz".contains(k.label.toLowerCase())&&k.id.startsWith("char:")) {
                        longFired=true;String l=k.label.toLowerCase();
                        if(l.equals("a"))editAction(android.R.id.selectAll);else if(l.equals("c"))editAction(android.R.id.copy);
                        else if(l.equals("x"))editAction(android.R.id.cut);else if(l.equals("v"))editAction(android.R.id.paste);
                        else if(l.equals("z")){InputConnection c=ic();if(c!=null)c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_Z));}
                        toast("Edit: "+l.toUpperCase());buzz();}
                    else if (mode==MODE_EMOJI&&k.id.startsWith("char:")) {
                        longFired=true;String fav=Prefs.sp(getContext()).getString("favEmoji","🔥 😂 ❤️ 👍 💜 🖤 ✨ 💯");
                        if(!fav.contains(k.label)){Prefs.sp(getContext()).edit().putString("favEmoji",(k.label+" "+fav).trim()).apply();toast("★ saved");}buzz();}
                    else if (k.id.startsWith("paste:")) {
                        longFired=true;if(k.data!=null){togglePin(k.data);toast("pin flipped");}buzz();}
                    else if (k.sub != null && mode == MODE_ALPHA && flag("patch_long_numbers",true)) { longFired = true; commit(k.sub); buzz(); }
                    else if (k.id.equals("char:,") ) { longFired = true; commit("!"); }
                    else if (k.id.equals("char:.")) { longFired = true; commit("?"); }
                    build(); invalidate();
                }
            };
            handler.postDelayed(longPress, Prefs.i(getContext(),"longDelay",300));
        }
        void cancelTimers() {
            cancelRepeat();
            if (longPress != null) handler.removeCallbacks(longPress);
        }


        // Typing while hub search / snippet editing is active edits the
        // panel, not the app behind the keyboard.
        boolean handleHubEditingTap(Key k) {
            String id = k.id;
            if (id.equals("hub")) {
                hubSearchTarget = -1; snippetStage = -1;
                mode = MODE_HUB; build(); invalidate(); return true;
            }
            if (id.equals("hubclear")) {
                if (snippetStage == 0) snippetShortcut = ";";
                else if (snippetStage == 1) snippetValue = "";
                else hubQuery = "";
                build(); invalidate(); return true;
            }
            if (id.equals("hubdone") || id.equals("enter")) {
                finishHubEditing();
                return true;
            }
            if (id.equals("del")) {
                if (snippetStage == 0 && snippetShortcut.length() > 1)
                    snippetShortcut = snippetShortcut.substring(
                            0, snippetShortcut.length() - 1);
                else if (snippetStage == 1 && !snippetValue.isEmpty())
                    snippetValue = snippetValue.substring(
                            0, snippetValue.length() - 1);
                else if (hubSearchTarget >= 0 && !hubQuery.isEmpty())
                    hubQuery = hubQuery.substring(0, hubQuery.length() - 1);
                build(); invalidate(); return true;
            }
            if (id.equals("shift")) {
                long now = System.currentTimeMillis();
                if (now - lastShiftTap < 350) { caps = !caps; shift = false; }
                else if (caps) { caps = false; shift = false; }
                else shift = !shift;
                lastShiftTap = now;
                build(); invalidate(); return true;
            }
            if (id.equals("sym")) { mode = MODE_SYM; build(); invalidate(); return true; }
            if (id.equals("sym2")) { mode = MODE_SYM2; build(); invalidate(); return true; }
            if (id.equals("abc")) { mode = MODE_ALPHA; build(); invalidate(); return true; }
            String text = null;
            if (id.startsWith("char:")) text = id.substring(5);
            else if (id.equals("space")) text = " ";
            if (text == null) return true; // swallow other keys while editing
            if (text.length() == 1 && Character.isLetter(text.charAt(0))
                    && (shift || caps))
                text = text.toUpperCase();
            if (shift && !caps) shift = false;
            if (snippetStage == 0) {
                if (!text.equals(" ") && !text.equals("="))
                    snippetShortcut += text.toLowerCase();
            } else if (snippetStage == 1) {
                snippetValue += text;
            } else {
                hubQuery += text.toLowerCase();
            }
            build(); invalidate(); return true;
        }
        void finishHubEditing() {
            if (snippetStage == 0) {
                String sc = snippetShortcut.trim();
                if (sc.length() < 2 || !sc.startsWith(";")) {
                    toast("shortcut needs to look like ;ty");
                    return;
                }
                snippetStage = 1; mode = MODE_ALPHA;
                build(); invalidate(); return;
            }
            if (snippetStage == 1) {
                String sc = snippetShortcut.trim();
                String val = snippetValue.trim();
                if (val.isEmpty()) { toast("type the snippet text first"); return; }
                List<String[]> custom = new ArrayList<>();
                for (String[] sn : snippetList())
                    if (sn[2].equals("custom") && !sn[0].equals(sc)
                            && !sn[0].equals(snippetOriginal))
                        custom.add(sn);
                custom.add(new String[]{sc, val, "custom"});
                saveSnippets(custom);
                snippetStage = -1; snippetOriginal = null; hubTab = 2; hubPage = 0;
                mode = MODE_HUB;
                toast("snippet " + sc + " saved");
                build(); invalidate(); return;
            }
            int target = hubSearchTarget;
            hubSearchTarget = -1;
            hubTab = target == 1 ? 1 : 0;
            hubPage = 0;
            mode = MODE_HUB;
            build(); invalidate();
        }

        void handleTap(Key k) {
            String id = k.id;
            if (hubEditing() && handleHubEditingTap(k)) return;
            if (id.equals("hub")) {
                if (mode == MODE_HUB) { mode = MODE_ALPHA; }
                else {
                    saveClip(); pruneClipsNow();
                    mode = MODE_HUB; toolbarExpanded = false;
                }
                build(); invalidate(); return;
            }
            if (id.startsWith("hubtab:")) {
                hubTab = HubTools.clampHubTab(
                        Integer.parseInt(id.substring(7)));
                hubPage = 0; hubClipSettings = false; hubQuery = "";
                build(); invalidate(); return;
            }
            if (id.equals("hubprev")) { hubPage = Math.max(0, hubPage - 1); build(); invalidate(); return; }
            if (id.equals("hubnext")) { hubPage++; build(); invalidate(); return; }
            if (id.equals("hubsearch:0") || id.equals("hubsearch:1")) {
                hubSearchTarget = id.endsWith(":0") ? 0 : 1;
                mode = MODE_ALPHA; build(); invalidate(); return;
            }
            if (id.equals("hubclipsettings")) {
                hubClipSettings = !hubClipSettings; hubPage = 0;
                build(); invalidate(); return;
            }
            if (id.equals("hubclipsettingsmore")) {
                hubPage = hubPage == 0 ? 1 : 0;
                build(); invalidate(); return;
            }
            if (id.equals("hubretention")) {
                int ri = (HubTools.retentionIndex(clipRetentionH()) + 1)
                        % HubTools.RETENTION_HOURS.length;
                Prefs.sp(getContext()).edit()
                        .putInt("clipRetentionH", HubTools.RETENTION_HOURS[ri])
                        .apply();
                pruneClipsNow(); // enforce immediately
                toast("clips kept for " + HubTools.RETENTION_NAMES[ri]);
                build(); invalidate(); return;
            }
            if (id.startsWith("hubcliplimit:")) {
                int v = HubTools.clampClipLimit(clipLimit()
                        + Integer.parseInt(id.substring(13)));
                Prefs.sp(getContext()).edit().putInt("clipLimit", v)
                        .putBoolean("patch_clip_long", true).apply();
                pruneClipsNow();
                build(); invalidate(); return;
            }
            if (id.startsWith("hubpinlimit:")) {
                int v = HubTools.clampPinnedLimit(clipPinnedLimit()
                        + Integer.parseInt(id.substring(12)));
                Prefs.sp(getContext()).edit()
                        .putInt("clipPinnedLimit", v).apply();
                pruneClipsNow();
                build(); invalidate(); return;
            }
            if (id.startsWith("hubtoggle:")) {
                String key = id.substring(10);
                boolean def = !key.equals("patch_incognito");
                boolean v = !flag(key, def);
                Prefs.sp(getContext()).edit().putBoolean(key, v).apply();
                if (key.startsWith("patch_clip")) pruneClipsNow();
                suggCache = null;
                build(); invalidate(); return;
            }
            if (id.equals("hubpaste")) {
                if (k.data != null) { commit(k.data); mode = MODE_ALPHA; }
                build(); invalidate(); return;
            }
            if (id.equals("hubpin")) {
                if (k.data != null) togglePin(k.data);
                build(); invalidate(); return;
            }
            if (id.equals("hubclipdel")) {
                if (k.data != null) deleteClip(k.data);
                toast("clip deleted");
                build(); invalidate(); return;
            }
            if (id.equals("hubclipclear")) {
                clearClips(); toast("history cleared, pins stay");
                build(); invalidate(); return;
            }
            if (id.startsWith("hubemojicat:")) {
                emojiCat = Integer.parseInt(id.substring(12));
                emojiPage = 0; hubPage = 0; hubQuery = "";
                build(); invalidate(); return;
            }
            if (id.equals("hubtone")) {
                int tone = (Math.max(0, Math.min(5,
                        Prefs.i(getContext(), "emojiTone", 0))) + 1) % 6;
                Prefs.sp(getContext()).edit().putInt("emojiTone", tone).apply();
                toast(tone == 0 ? "skin tone: default"
                        : "skin tone " + tone + " of 5");
                build(); invalidate(); return;
            }
            if (id.equals("hubemoji")) {
                if (k.data != null) {
                    int tone = Math.max(0, Math.min(5,
                            Prefs.i(getContext(), "emojiTone", 0)));
                    commit(HubTools.applySkinTone(k.data, tone));
                    recordEmojiUse(k.data);
                }
                invalidate(); return;
            }
            if (id.equals("hubsnipuse")) {
                String ex = k.data == null ? null : expandSnippet(k.data);
                if (ex != null && !ex.isEmpty()) commit(ex);
                else if (ex != null) toast("nothing to paste");
                mode = MODE_ALPHA; build(); invalidate(); return;
            }
            if (id.equals("hubsnipadd")) {
                snippetStage = 0; snippetShortcut = ";"; snippetValue = ""; snippetOriginal = null;
                mode = MODE_ALPHA; build(); invalidate(); return;
            }
            if (id.equals("hubsnipedit")) {
                for (String[] sn : snippetList())
                    if (sn[0].equals(k.data)) {
                        snippetShortcut = sn[0]; snippetValue = sn[1];
                        snippetOriginal = sn[0];
                    }
                snippetStage = 0; mode = MODE_ALPHA;
                build(); invalidate(); return;
            }
            if (id.equals("hubsnipdel")) {
                List<String[]> custom = new ArrayList<>();
                for (String[] sn : snippetList())
                    if (sn[2].equals("custom") && !sn[0].equals(k.data))
                        custom.add(sn);
                saveSnippets(custom);
                toast("snippet deleted");
                build(); invalidate(); return;
            }
            if (id.equals("hubonehand")) {
                int oh = (Math.max(0, Math.min(2,
                        Prefs.i(getContext(), "oneHand", 0))) + 1) % 3;
                Prefs.sp(getContext()).edit().putInt("oneHand", oh)
                        .putBoolean("patch_onehand", true).apply();
                toast(oh == 0 ? "one-hand off"
                        : oh == 1 ? "one-hand left" : "one-hand right");
                build(); invalidate(); return;
            }
            if (id.equals("hubfloating")) {
                boolean v = !flag("patch_floating", false);
                Prefs.sp(getContext()).edit()
                        .putBoolean("patch_floating", v).apply();
                toast(v ? "floating on" : "floating off");
                build(); invalidate(); return;
            }
            if (id.equals("hubresize")) { enterResize(); return; }
            if (id.equals("hubthemes") || id.equals("themes")) { openAppTab("Themes"); return; }
            if (id.equals("hubanimations")) { openAppTab("Settings"); return; }
            if (id.equals("hubroot")) {
                if (Prefs.b(getContext(), "showRootTab", true)) openAppTab("Root");
                else toast("root tab is hidden in sleekboard settings");
                return;
            }
            if (id.equals("hubdev")) {
                if (Prefs.b(getContext(), "showDevTab", true)) openAppTab("Dev");
                else toast("dev tab is hidden in sleekboard settings");
                return;
            }
            if (id.equals("hubswitchkb")) { showPicker(); return; }
            if (id.equals("hubtoolbarstyle")) {
                int next = hubToolbar() ? HubTools.TOOLBAR_LEGACY
                        : HubTools.TOOLBAR_HUB;
                Prefs.sp(getContext()).edit().putInt("toolbarStyle", next)
                        .putBoolean("patch_hub_toolbar", true).apply();
                toast(next == HubTools.TOOLBAR_HUB
                        ? "one hub button toolbar" : "pinned toolbar buttons");
                mode = MODE_ALPHA; build(); invalidate(); return;
            }
            if (id.equals("hubposition")) {
                int next = Prefs.i(getContext(), "hubPosition", 0) == 1 ? 0 : 1;
                Prefs.sp(getContext()).edit()
                        .putInt("hubPosition", next).apply();
                build(); invalidate(); return;
            }
            if (id.equals("hubanim")) {
                int next = (Math.max(0, Math.min(22,
                        Prefs.i(getContext(), "animStyle", 0))) + 1) % 23;
                Prefs.sp(getContext()).edit().putInt("animStyle", next)
                        .putBoolean("patch_key_anim", next != 12).apply();
                build(); invalidate(); return;
            }
            if (id.startsWith("char:")) {
                String ch = id.substring(5);
                if (mode == MODE_EMOJI && ch.length() > 1) {
                    recordEmojiUse(ch);
                    ch = HubTools.applySkinTone(ch, Math.max(0, Math.min(5,
                            Prefs.i(getContext(), "emojiTone", 0))));
                }
                boolean wasShift = shift;
                if (ch.length() == 1 && Character.isLetter(ch.charAt(0)) && (shift || caps)) ch = ch.toUpperCase();
                commit(ch);
                if (wasShift && !caps && ch.length() == 1
                        && Character.isLetter(ch.charAt(0))) shift = false;
            } else if (id.equals("shift")) {
                long now = System.currentTimeMillis();
                if (now - lastShiftTap < 350) { caps = !caps; shift = false; }
                else if (caps) { caps = false; shift = false; }
                else shift = !shift;
                lastShiftTap = now;
            } else if (id.equals("del")) {
                if((shift||caps)&&flag("patch_fwd_del",true)){InputConnection c=ic();if(c!=null)c.deleteSurroundingText(0,1);shift=false;}
                else deleteOne();
            } else if (id.equals("fwddel")) { InputConnection c=ic();if(c!=null)c.deleteSurroundingText(0,1);
            } else if (id.equals("incognito")) { boolean v=!Prefs.b(getContext(),"patch_incognito",false);Prefs.sp(getContext()).edit().putBoolean("patch_incognito",v).apply();toast(v?"incognito on, shh":"incognito off");
            } else if (id.equals("snippets")) {
                hubTab = 2; hubPage = 0; mode = MODE_HUB;
                build(); invalidate();
            } else if (id.equals("settings")) { try{Intent i=new Intent(getContext(),MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}catch(Exception ignored){}
            } else if (id.startsWith("cursor:")) { String d=id.substring(7);if(d.equals("-1"))moveCursor(-1);else if(d.equals("1"))moveCursor(1);else{InputConnection c=ic();int code=d.equals("up")?KeyEvent.KEYCODE_DPAD_UP:KeyEvent.KEYCODE_DPAD_DOWN;if(c!=null){c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));}}
            } else if (id.equals("key:esc")) { InputConnection c=ic();if(c!=null){c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ESCAPE));c.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ESCAPE));}
            } else if (id.equals("space")) {
                commit(" ");
            } else if (id.equals("enter")) {
                enter();
            } else if (id.equals("sym")) mode = MODE_SYM;
            else if (id.equals("sym2")) mode = MODE_SYM2;
            else if (id.equals("abc")) mode = MODE_ALPHA;
            else if (id.equals("emoji")) {
                if (hubToolbar()) { hubTab = 1; hubPage = 0; mode = MODE_HUB; }
                else mode = (mode == MODE_EMOJI ? MODE_ALPHA : MODE_EMOJI);
                build(); invalidate();
            }
            else if (id.equals("clip")) {
                saveClip(); pruneClipsNow(); toolbarExpanded = false;
                if (hubToolbar()) { hubTab = 0; hubPage = 0; mode = MODE_HUB; }
                else mode = (mode == MODE_CLIP ? MODE_ALPHA : MODE_CLIP);
                if (view != null) view.refresh();
            }
            else if (id.equals("toolbarmenu")) {
                if (!toolbarExpanded) { toolbarExpanded = true; toolbarPage = 0; }
                else if (toolbarPage == 0) toolbarPage = 1;
                else { toolbarExpanded = false; toolbarPage = 0; }
                if (view != null) view.refresh();
            }
            else if (id.equals("numpad")) { mode = MODE_NUMPAD; toolbarExpanded = false; if (view != null) view.refresh(); }
            else if (id.equals("kaomoji")) { mode = MODE_KAOMOJI; toolbarExpanded = false; if (view != null) view.refresh(); }
            else if (id.startsWith("face:")) { commit(id.substring(5) + " "); }
            else if (id.startsWith("emojicat:")) { emojiCat = Integer.parseInt(id.substring(9)); emojiPage = 0; }
            else if (id.equals("globe")) {
                int li = (Math.max(0, Math.min(4, Prefs.i(getContext(), "layoutIdx", 0))) + 1) % 5;
                Prefs.sp(getContext()).edit().putInt("layoutIdx", li).apply();
                toast(new String[]{"QWERTY","QWERTZ","AZERTY","Dvorak","Colemak"}[li] + " layout");
            }
            else if (id.equals("undo") || id.equals("redo")) {
                InputConnection c = ic();
                if (c != null) {
                    int code = id.equals("undo") ? KeyEvent.KEYCODE_Z : KeyEvent.KEYCODE_Y;
                    c.sendKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0, KeyEvent.META_CTRL_ON));
                    c.sendKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_UP, code, 0, KeyEvent.META_CTRL_ON));
                }
            }
            else if (id.startsWith("case:")) {
                InputConnection c = ic();
                if (c != null) {
                    CharSequence sel = c.getSelectedText(0);
                    String src = sel != null && sel.length() > 0 ? sel.toString() : null;
                    int del = 0;
                    if (src == null && !currentWord.isEmpty()) {
                        CharSequence b = c.getTextBeforeCursor(currentWord.length(), 0);
                        if (b != null) { src = b.toString(); del = src.length(); }
                    }
                    if (src != null && !src.isEmpty()) {
                        String out;
                        if (id.equals("case:upper")) out = src.toUpperCase();
                        else if (id.equals("case:lower")) out = src.toLowerCase();
                        else out = Character.toUpperCase(src.charAt(0)) + src.substring(1).toLowerCase();
                        if (del > 0) c.deleteSurroundingText(del, 0);
                        c.commitText(out, 1);
                        currentWord = out.toLowerCase();
                    } else toast("select text or type a word first");
                }
            }
            else if (id.equals("appoff")) {
                try { EditorInfo ei = getCurrentInputEditorInfo();
                    if (ei != null && ei.packageName != null) {
                        String no = Prefs.sp(getContext()).getString("noSuggestApps", "");
                        java.util.List<String> apps = new ArrayList<>();
                        if (no != null && !no.isEmpty()) for (String a : no.split(",")) apps.add(a);
                        if (apps.contains(ei.packageName)) { apps.remove(ei.packageName); toast("suggestions back on in this app"); }
                        else { apps.add(ei.packageName); toast("suggestions off in this app"); }
                        StringBuilder sb = new StringBuilder();
                        for (String a : apps) { if (sb.length() > 0) sb.append(','); sb.append(a); }
                        Prefs.sp(getContext()).edit().putString("noSuggestApps", sb.toString()).apply();
                    }
                } catch (Exception ignored) {}
            }
            else if (id.equals("mic")) startVoice();
            else if (id.equals("hide")) requestHideSelf(0);
            else if (id.equals("emojinext")) emojiPage++;
            else if (id.equals("emojiprev")) emojiPage = Math.max(0, emojiPage - 1);
            else if (id.equals("clipclear")) { clearClips(); toast("history cleared, pins stay"); }
            else if (id.startsWith("paste:")) {
                if (k.data != null) { commit(k.data); mode = MODE_ALPHA; }
            } else if (id.startsWith("edit:")) {
                String a = id.substring(5);
                if (a.equals("all")) editAction(android.R.id.selectAll);
                else if (a.equals("copy")) { editAction(android.R.id.copy); toast("copied"); }
                else if (a.equals("cut")) { editAction(android.R.id.cut); toast("cut"); }
                else if (a.equals("paste")) editAction(android.R.id.paste);
            } else if (id.startsWith("sugg:")) {
                int i = Integer.parseInt(id.substring(5));
                List<String> s = drawnSugg != null ? drawnSugg : suggestions();
                if (i < s.size()) pickSuggestion(s.get(i));
            }
        }
    }
}
