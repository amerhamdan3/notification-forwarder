package com.notificationforwarder;

import android.content.BroadcastReceiver;
import android.content.Context;

final class Receivers {
    private Receivers() {}

    /** Keeps the process alive while the queue is sent, then releases the broadcast. */
    static void finishAfterDrain(Context context, final BroadcastReceiver.PendingResult pending) {
        final Context c = context.getApplicationContext();
        Outbox.IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    long next = Outbox.drain(c, Outbox.RECEIVER_BUDGET_MS);
                    if (next >= 0) Outbox.schedule(c, next);
                } finally {
                    pending.finish();
                }
            }
        });
    }
}
