package com.notificationforwarder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    private static final String KEY_LAST_BOOT_NOTICE = "last_boot_notice";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        boolean booted = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action);
        if (!booted && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;

        ForwarderService.start(context);
        long now = System.currentTimeMillis();
        long last = Config.prefs(context).getLong(KEY_LAST_BOOT_NOTICE, 0);
        // Both boot actions can fire; only announce once.
        if (booted && Config.isConfigured(context) && Math.abs(now - last) > 2 * 60_000) {
            Config.prefs(context).edit().putLong(KEY_LAST_BOOT_NOTICE, now).apply();
            Outbox.add(context, Config.ROUTE_GENERAL,
                    "\uD83D\uDD04 Phone rebooted \u2014 Notification Forwarder restarted");
        }
        Receivers.finishAfterDrain(context, goAsync());
    }
}
