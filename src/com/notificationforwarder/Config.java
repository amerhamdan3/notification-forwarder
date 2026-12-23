package com.notificationforwarder;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** All user settings. Stored in app-private preferences, excluded from backups. */
public final class Config {
    private static final String PREFS_NAME = "sms_forwarder_prefs";

    public static final int SLOTS = 2;

    /** Route for messages whose SIM could not be determined. */
    public static final int ROUTE_UNKNOWN = -1;
    /** Route for app notifications and app status messages, which belong to no SIM. */
    public static final int ROUTE_GENERAL = -2;

    public static final String KEY_BOT_TOKEN = "bot_token";
    /** Default chat (name kept from v1.x so existing settings carry over). */
    public static final String KEY_CHAT_ID = "chat_id";
    private static final String KEY_APPS = "allowed_apps";

    private Config() {}

    public static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String get(Context c, String key) {
        return prefs(c).getString(key, "");
    }

    public static void put(Context c, String key, String value) {
        prefs(c).edit().putString(key, value.trim()).apply();
    }

    public static String slotChatKey(int slot) { return "sim" + slot + "_chat"; }
    public static String slotLabelKey(int slot) { return "sim" + slot + "_label"; }
    public static String slotTokenKey(int slot) { return "sim" + slot + "_token"; }

    /** Chat for a route: the SIM's own chat, else the default chat. */
    public static String chatFor(Context c, int route) {
        if (route >= 0 && route < SLOTS) {
            String chat = get(c, slotChatKey(route));
            if (!chat.isEmpty()) return chat;
        }
        return get(c, KEY_CHAT_ID);
    }

    /** Bot token for a route: the SIM's optional own token, else the main token. */
    public static String tokenFor(Context c, int route) {
        if (route >= 0 && route < SLOTS) {
            String token = get(c, slotTokenKey(route));
            if (!token.isEmpty()) return token;
        }
        return get(c, KEY_BOT_TOKEN);
    }

    public static boolean isConfigured(Context c) {
        if (get(c, KEY_BOT_TOKEN).isEmpty()) return false;
        if (!get(c, KEY_CHAT_ID).isEmpty()) return true;
        for (int i = 0; i < SLOTS; i++) {
            if (!get(c, slotChatKey(i)).isEmpty()) return true;
        }
        return false;
    }

    /** Apps whose notifications are forwarded. Empty (the default) means none. */
    public static Set<String> allowedApps(Context c) {
        return new HashSet<>(prefs(c).getStringSet(KEY_APPS, new HashSet<String>()));
    }

    public static void setAllowedApps(Context c, Set<String> apps) {
        prefs(c).edit().putStringSet(KEY_APPS, new HashSet<>(apps)).apply();
    }
}
