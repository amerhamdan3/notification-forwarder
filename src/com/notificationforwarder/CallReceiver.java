package com.notificationforwarder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.telephony.TelephonyManager;

/**
 * Sends a live "incoming call" alert while ringing, and reads the call log once
 * the phone is idle to report missed and rejected calls with number and SIM.
 */
public class CallReceiver extends BroadcastReceiver {
    /** One ringing call. */
    private static final class Ring {
        boolean alerted;
    }

    private static Ring current;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        if (state == null) return;

        final Context c = context.getApplicationContext();
        final Handler handler = new Handler(Looper.getMainLooper());

        if (state.equals(TelephonyManager.EXTRA_STATE_RINGING)) {
            // Android delivers RINGING twice: without the number, then with it. This
            // broadcast must not be held open, or the second one waits behind it.
            @SuppressWarnings("deprecation")
            String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
            final int fromIntent = Sims.slotFromSmsIntent(c, intent);
            if (current == null) {
                current = new Ring();
                final Ring ring = current;
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (ring.alerted) return; // the number never came: hidden caller
                        ring.alerted = true;
                        alert(c, fromIntent, "Hidden or unknown number");
                        Outbox.flush(c);
                    }
                }, 3000);
            }
            if (number != null && !number.isEmpty() && !current.alerted) {
                current.alerted = true;
                alert(c, fromIntent, number);
                Receivers.finishAfterDrain(c, goAsync());
            }
            return;
        }

        current = null;
        boolean idle = state.equals(TelephonyManager.EXTRA_STATE_IDLE);
        final PendingResult pending = idle ? goAsync() : null;
        if (!idle) return;
        // The system writes the call log shortly after the call ends; look twice.
        handler.postDelayed(new Runnable() {
            @Override public void run() { CallLogScanner.scanAsync(c); }
        }, 2000);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                CallLogScanner.scanAsync(c);
                Receivers.finishAfterDrain(c, pending);
            }
        }, 6000);
    }

    private static void alert(Context c, int fromIntent, String from) {
        int slot = Sims.ringingSlot(c);
        if (slot < 0) slot = fromIntent;
        Outbox.add(c, slot, Sims.label(c, slot) + "\n\uD83D\uDCDE Incoming call\nFrom: " + from);
    }
}
