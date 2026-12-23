package com.notificationforwarder;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.DateFormat;
import java.util.Date;

/** Talks to the Telegram Bot API. Messages are plain text, so nothing needs escaping. */
public final class TelegramSender {
    private static final String KEY_LAST_OK = "last_ok";
    private static final String KEY_LAST_ERROR = "last_error";

    public static final class Result {
        public final boolean ok;
        /** No answer from Telegram at all (no network, timeout). */
        public final boolean offline;
        public final long retryAfterMs;
        public final String error;

        private Result(boolean ok, boolean offline, long retryAfterMs, String error) {
            this.ok = ok;
            this.offline = offline;
            this.retryAfterMs = retryAfterMs;
            this.error = error;
        }
    }

    private TelegramSender() {}

    /** Blocking. The error text never contains the token. */
    public static Result post(String token, String chatId, String text) {
        HttpURLConnection conn = null;
        try {
            String params = "chat_id=" + URLEncoder.encode(chatId, "UTF-8")
                    + "&text=" + URLEncoder.encode(text, "UTF-8");
            conn = (HttpURLConnection) new URL(
                    "https://api.telegram.org/bot" + token + "/sendMessage").openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(params.getBytes("UTF-8"));
            }
            int code = conn.getResponseCode();
            String body = read(code < 400 ? conn.getInputStream() : conn.getErrorStream());
            JSONObject json = body.startsWith("{") ? new JSONObject(body) : new JSONObject();
            if (code == 200 && json.optBoolean("ok")) return new Result(true, false, 0, "");
            JSONObject p = json.optJSONObject("parameters");
            long retryAfter = p == null ? 0 : p.optLong("retry_after") * 1000;
            return new Result(false, false, retryAfter,
                    "Telegram " + code + ": " + json.optString("description", "no description"));
        } catch (Exception e) {
            // Exception messages can include the request URL, so report only the type.
            return new Result(false, true, 0, "Network error (" + e.getClass().getSimpleName() + ")");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = stream.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    static void record(Context c, Result r) {
        String now = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date());
        Config.put(c, r.ok ? KEY_LAST_OK : KEY_LAST_ERROR, r.ok ? now : now + " \u2014 " + r.error);
        if (r.ok) Config.put(c, KEY_LAST_ERROR, "");
    }

    static String lastOk(Context c) { return Config.get(c, KEY_LAST_OK); }

    static String lastError(Context c) { return Config.get(c, KEY_LAST_ERROR); }

    /**
     * Sends a test message to every configured chat, bypassing the queue so the
     * real outcome can be shown. Blocking.
     */
    public static String test(Context c) {
        StringBuilder report = new StringBuilder();
        for (int slot = Config.ROUTE_UNKNOWN; slot < Config.SLOTS; slot++) {
            if (slot >= 0 && Config.get(c, Config.slotChatKey(slot)).isEmpty()) continue;
            String name = slot < 0 ? "Default chat" : Sims.label(c, slot);
            String token = Config.tokenFor(c, slot);
            String chat = Config.chatFor(c, slot);
            if (token.isEmpty() || chat.isEmpty()) {
                report.append(name).append(": not set\n");
                continue;
            }
            Result r = post(token, chat,
                    "\u2705 Notification Forwarder is working\nTest for: " + name);
            record(c, r);
            report.append(name).append(": ").append(r.ok ? "sent" : r.error).append('\n');
        }
        return report.toString().trim();
    }
}
