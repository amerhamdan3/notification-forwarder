package com.notificationforwarder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.telephony.SmsMessage;

public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) return;

        Bundle bundle = intent.getExtras();
        if (bundle == null) return;

        Object[] pdus = (Object[]) bundle.get("pdus");
        if (pdus == null) return;

        String format = bundle.getString("format");

        StringBuilder body = new StringBuilder();
        String sender = "";

        for (Object pdu : pdus) {
            SmsMessage sms = SmsMessage.createFromPdu((byte[]) pdu, format);
            if (sms == null) continue;
            sender = sms.getDisplayOriginatingAddress();
            body.append(sms.getDisplayMessageBody());
        }

        int slot = Sims.slotFromSmsIntent(context, intent);
        // Stored before returning, so the message survives the process being killed.
        Outbox.rememberSms(context, body.toString());
        Outbox.add(context, slot, Sims.label(context, slot) + "\n\uD83D\uDCE9 New SMS\n"
                + "From: " + sender + "\n\n" + body);
        Receivers.finishAfterDrain(context, goAsync());
    }
}
