package com.notificationforwarder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Configuration over adb. The manifest requires the DUMP permission, which the
 * adb shell holds and ordinary apps cannot get. Secrets are never echoed back.
 *
 * <pre>
 * adb shell am broadcast -f 32 -n com.notificationforwarder/.ConfigReceiver \
 *     --es bot_token T --es chat_id C --es sim0_chat A --es sim1_chat B --ez test true
 * </pre>
 */
public class ConfigReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, final Intent intent) {
        final Context c = context.getApplicationContext();
        String[] keys = {Config.KEY_BOT_TOKEN, Config.KEY_CHAT_ID,
                Config.slotChatKey(0), Config.slotChatKey(1),
                Config.slotLabelKey(0), Config.slotLabelKey(1),
                Config.slotTokenKey(0), Config.slotTokenKey(1)};
        for (String key : keys) {
            String value = intent.getStringExtra(key);
            if (value != null) Config.put(c, key, value);
        }
        final PendingResult pending = goAsync();
        final boolean test = intent.getBooleanExtra("test", false);
        Outbox.IO.execute(new Runnable() {
            @Override public void run() {
                String report = "configured=" + Config.isConfigured(c);
                if (test) report += "\n" + TelegramSender.test(c);
                pending.setResultData(report);
                pending.finish();
                Outbox.flush(c);
            }
        });
    }
}
