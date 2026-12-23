package com.notificationforwarder;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CallLog.Calls;

/** Reports missed and rejected calls that appeared in the call log since the last scan. */
final class CallLogScanner {
    private static final String KEY_LAST_ID = "last_call_id";

    private CallLogScanner() {}

    static void scanAsync(Context context) {
        final Context c = context.getApplicationContext();
        Outbox.IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    scan(c);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    private static synchronized void scan(Context c) {
        if (c.checkSelfPermission(Manifest.permission.READ_CALL_LOG)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        long last = Config.prefs(c).getLong(KEY_LAST_ID, -1);
        if (last < 0) { // first run: start from now, never send old history
            long newest = 0;
            try (Cursor cur = c.getContentResolver().query(Calls.CONTENT_URI,
                    new String[]{Calls._ID}, null, null, Calls._ID + " DESC")) {
                if (cur == null) return;
                if (cur.moveToFirst()) newest = cur.getLong(0);
            }
            // A call that ended in the last minute is the one that triggered this scan.
            try (Cursor cur = c.getContentResolver().query(Calls.CONTENT_URI,
                    new String[]{Calls._ID}, Calls.DATE + " > ?",
                    new String[]{String.valueOf(System.currentTimeMillis() - 60_000)},
                    Calls._ID + " ASC")) {
                if (cur != null && cur.moveToFirst()) newest = cur.getLong(0) - 1;
            }
            last = newest;
            Config.prefs(c).edit().putLong(KEY_LAST_ID, last).apply();
        }

        String[] columns = {Calls._ID, Calls.NUMBER, Calls.TYPE, Calls.DATE,
                Calls.NUMBER_PRESENTATION, Calls.PHONE_ACCOUNT_COMPONENT_NAME,
                Calls.PHONE_ACCOUNT_ID};
        try (Cursor cur = c.getContentResolver().query(Calls.CONTENT_URI, columns,
                Calls._ID + " > ? AND " + Calls.DATE + " > ?",
                new String[]{String.valueOf(last),
                        String.valueOf(System.currentTimeMillis() - 24 * 60 * 60_000)},
                Calls._ID + " ASC")) {
            if (cur == null) return;
            while (cur.moveToNext()) {
                last = cur.getLong(0);
                int type = cur.getInt(2);
                String component = cur.getString(5);
                String account = cur.getString(6);
                // Calls from apps such as WhatsApp are also logged; they are not SIM calls.
                boolean appCall = (component != null && component.contains("SelfManaged"))
                        || (account != null && account.contains("@"));
                if (!appCall && (type == Calls.MISSED_TYPE || type == Calls.REJECTED_TYPE)) {
                    String number = cur.getString(1);
                    if (cur.getInt(4) != Calls.PRESENTATION_ALLOWED
                            || number == null || number.isEmpty()) {
                        number = "Hidden number";
                    }
                    int slot = Sims.slotForCallAccount(c, component, account);
                    Outbox.add(c, slot, Sims.label(c, slot) + "\n"
                            + (type == Calls.MISSED_TYPE
                            ? "\u260E\uFE0F Missed call" : "\uD83D\uDEAB Rejected call")
                            + "\nFrom: " + number);
                }
                Config.prefs(c).edit().putLong(KEY_LAST_ID, last).apply();
            }
        }
    }

}
