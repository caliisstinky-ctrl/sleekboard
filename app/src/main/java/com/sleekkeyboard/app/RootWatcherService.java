package com.sleekkeyboard.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional per-app keyboard watcher.
 *
 * Safety shape: off by default, started only from the Root tab (or at
 * boot only if User explicitly enabled both watcher + start-on-boot),
 * foreground detection uses Usage Access (never su polling), and root is
 * invoked only when the foreground app actually changes to one whose
 * rule/fallback keyboard differs from the current keyboard.
 */
public class RootWatcherService extends Service {
    public static final String ACTION_STOP = "com.sleekkeyboard.app.ROOT_WATCHER_STOP";
    private static final int NOTIFICATION_ID = 1501;
    private static final String CHANNEL_ID = "sleekboard_root_watcher";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final RootTools.ForegroundDebouncer debouncer = new RootTools.ForegroundDebouncer(700);
    private boolean running = false;
    private volatile boolean switching = false;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try {
                if (!Prefs.b(RootWatcherService.this, "rootEnabled", false)
                        || !Prefs.b(RootWatcherService.this, "rootWatcher", false)) {
                    stopSelf();
                    return;
                }
                String foreground = foregroundPackage();
                String stable = debouncer.accept(foreground, System.currentTimeMillis());
                if (stable != null) maybeSwitch(stable);
            } catch (Throwable e) {
                setStatus("watcher hit a problem: " + RootTools.plainError(e));
            }
            handler.postDelayed(this, 1500);
        }
    };

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Prefs.sp(this).edit().putBoolean("rootWatcher", false).apply();
            setStatus("watcher stopped from its notification");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Prefs.b(this, "rootEnabled", false) || !Prefs.b(this, "rootWatcher", false)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            startForegroundWithNotification();
        } catch (Throwable e) {
            setStatus("watcher could not start: " + RootTools.plainError(e));
            Prefs.sp(this).edit().putBoolean("rootWatcher", false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running) {
            running = true;
            debouncer.reset();
            setStatus("watcher on — waiting for an app change");
            handler.post(tick);
        }
        // Not sticky: if Android kills it, it stays dead until User
        // turns it back on (or the explicit start-on-boot option fires).
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacks(tick);
        executor.shutdownNow();
        super.onDestroy();
    }

    private void startForegroundWithNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "SleekBoard root watcher", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Per-app keyboard switching you turned on in the Root tab");
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, RootWatcherService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_sleekboard)
                .setColor(0xFFA86BFF)
                .setContentTitle("SleekBoard per-app keyboards")
                .setContentText("Watching for app changes. Root only runs when a rule needs a switch.")
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPi)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private String foregroundPackage() {
        UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        if (usm == null) return "";
        long now = System.currentTimeMillis();
        UsageEvents events = usm.queryEvents(now - 120000, now);
        if (events == null) return "";
        UsageEvents.Event event = new UsageEvents.Event();
        String latest = "";
        long latestTime = 0;
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            int type = event.getEventType();
            boolean foreground = type == UsageEvents.Event.MOVE_TO_FOREGROUND
                    || (Build.VERSION.SDK_INT >= 29 && type == UsageEvents.Event.ACTIVITY_RESUMED);
            if (foreground && event.getTimeStamp() >= latestTime) {
                latestTime = event.getTimeStamp();
                latest = event.getPackageName() == null ? "" : event.getPackageName();
            }
        }
        return latest;
    }

    private void maybeSwitch(final String appPackage) {
        if (switching) return;
        if (appPackage.equals(getPackageName()) || appPackage.equals("com.android.systemui")) return;
        List<RootTools.Rule> rules = RootTools.parseRules(
                Prefs.sp(this).getString("rootRules", ""));
        String fallback = Prefs.sp(this).getString("rootFallbackIme", "");
        final String target = RootTools.ruleTarget(rules, appPackage, fallback);
        if (target.isEmpty()) {
            setStatus("no rule for " + appPackage + " — leaving keyboard alone");
            return;
        }
        String current = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        if (target.equals(current)) {
            setStatus(appPackage + " already has the right keyboard");
            return;
        }
        if (!isKnownIme(target)) {
            setStatus("rule for " + appPackage + " points at a keyboard that is not installed anymore");
            return;
        }
        switching = true;
        executor.execute(() -> {
            RootTools.Result result;
            try {
                result = RootTools.runRoot(RootTools.cmdImeSet(target), 20);
            } catch (Throwable e) {
                setStatus("could not switch for " + appPackage + ": " + RootTools.plainError(e));
                switching = false;
                return;
            }
            switching = false;
            if (result.ok) {
                setStatus("switched keyboard for " + appPackage);
                logLast("per-app switch", "switched for " + appPackage);
            } else {
                setStatus("switch for " + appPackage + " failed: " + result.error);
                logLast("per-app switch", "failed for " + appPackage + ": " + result.error);
            }
        });
    }

    private boolean isKnownIme(String component) {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm == null) return false;
            for (InputMethodInfo info : imm.getInputMethodList()) {
                if (component.equals(info.getId())) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private void setStatus(String status) {
        Prefs.sp(this).edit().putString("rootWatcherStatus", status).apply();
    }

    private void logLast(String action, String result) {
        Prefs.sp(this).edit()
                .putString("rootLastAction", action)
                .putString("rootLastResult", result)
                .putLong("rootLastAt", System.currentTimeMillis())
                .apply();
    }

    public static void start(Context context) {
        Intent intent = new Intent(context, RootWatcherService.class);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, RootWatcherService.class));
    }
}
