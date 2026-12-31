package com.sleekkeyboard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Starts the per-app watcher after boot only when Cali explicitly
 * enabled Root extras, the watcher, and start-on-boot. It never checks
 * root and never runs su.
 */
public class RootBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (!Prefs.b(context, "rootEnabled", false)) return;
        if (!Prefs.b(context, "rootWatcher", false)) return;
        if (!Prefs.b(context, "rootBoot", false)) return;
        try {
            RootWatcherService.start(context);
        } catch (Throwable e) {
            Prefs.sp(context).edit()
                    .putString("rootWatcherStatus",
                            "start on boot failed: " + RootTools.plainError(e))
                    .apply();
        }
    }
}
