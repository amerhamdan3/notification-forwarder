package com.notificationforwarder;

import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.telecom.TelecomManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Forwards notifications, but only from apps the user has explicitly allowed. */
public class NotificationListener extends NotificationListenerService {

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        ForwarderService.start(this);
    }

    private static final LinkedHashMap<String, Long> recent = new LinkedHashMap<String, Long>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > 50;
        }
    };
    private static final long DEDUP_WINDOW_MS = 30000;

    /** Never forwarded: ourselves, system noise, Telegram (loops) and phone apps (calls). */
    private static final Set<String> NEVER = new HashSet<>(Arrays.asList(
            "com.notificationforwarder", "android", "com.android.systemui",
            "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
            "com.android.server.telecom", "com.android.phone", "com.android.incallui",
            "com.android.dialer", "com.google.android.dialer", "com.android.contacts"));

    /** SMS apps besides the default one, whose notifications may repeat an SMS. */
    private static final Set<String> SMS_APPS = new HashSet<>(Arrays.asList(
            "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging",
            "com.samsung.android.messaging", "com.simplemobiletools.smsmessenger",
            "org.fossify.messages"));

    static boolean isBlocked(Context c, String pkg) {
        if (NEVER.contains(pkg)) return true;
        TelecomManager telecom = c.getSystemService(TelecomManager.class);
        return telecom != null && pkg.equals(telecom.getDefaultDialerPackage());
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            String pkg = sbn.getPackageName();
            if (!Config.allowedApps(this).contains(pkg) || isBlocked(this, pkg)) return;

            Notification notification = sbn.getNotification();
            if ((notification.flags & (Notification.FLAG_ONGOING_EVENT
                    | Notification.FLAG_GROUP_SUMMARY)) != 0) return;
            if (notification.extras == null) return;

            CharSequence titleCs = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence textCs = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
            String title = titleCs != null ? titleCs.toString() : "";
            String text = textCs != null ? textCs.toString() : "";
            if (title.isEmpty() && text.isEmpty()) return;

            String key = pkg + "|" + title + "|" + text;
            long now = System.currentTimeMillis();
            synchronized (recent) {
                Long last = recent.get(key);
                if (last != null && now - last < DEDUP_WINDOW_MS) return;
                recent.put(key, now);
            }

            String message = "\uD83D\uDD14 " + appName(pkg) + "\n"
                    + (title.isEmpty() ? "" : title + "\n") + text;
            if (SMS_APPS.contains(pkg)
                    || pkg.equals(Telephony.Sms.getDefaultSmsPackage(this))) {
                // Held briefly: the SMS itself may arrive through SmsReceiver, which wins.
                Outbox.addSmsAppNotification(this, message, text);
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() {
                        Outbox.flush(getApplicationContext());
                    }
                }, 21_000);
            } else {
                Outbox.add(this, Config.ROUTE_GENERAL, message);
            }
            Outbox.flush(this);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String appName(String pkg) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }
}
