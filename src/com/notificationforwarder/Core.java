package com.notificationforwarder;

import java.util.ArrayList;
import java.util.List;

/** Pure logic with no Android dependencies, so it can be tested on a desktop JVM. */
public final class Core {
    /** Telegram rejects messages longer than this. */
    public static final int TELEGRAM_LIMIT = 4096;

    private Core() {}

    /** Splits text into parts of at most {@code limit} chars, preferring line breaks. */
    public static List<String> split(String text, int limit) {
        List<String> parts = new ArrayList<>();
        while (text.length() > limit) {
            int cut = text.lastIndexOf('\n', limit);
            if (cut < limit / 2) {
                cut = limit;
                // Never cut a surrogate pair (emoji) in half.
                if (Character.isHighSurrogate(text.charAt(cut - 1))) cut--;
            }
            parts.add(text.substring(0, cut));
            text = text.substring(text.charAt(cut) == '\n' ? cut + 1 : cut);
        }
        if (!text.isEmpty()) parts.add(text);
        return parts;
    }

    private static String normalize(String s) {
        String n = s.replaceAll("[\\s\\u200e\\u200f\\u2068\\u2069]+", " ").trim();
        while (n.endsWith("\u2026") || n.endsWith(".")) n = n.substring(0, n.length() - 1).trim();
        return n;
    }

    /** True if an SMS app's notification text is showing this SMS (maybe truncated or prefixed). */
    public static boolean sameSms(String notificationText, String smsBody) {
        String a = normalize(notificationText);
        String b = normalize(smsBody);
        if (a.isEmpty() || b.isEmpty()) return false;
        if (a.equals(b)) return true;
        if (a.length() >= 20 && b.contains(a)) return true;
        return b.length() >= 8 && a.contains(b);
    }

    /** Delay before the next attempt after {@code attempts} failures. */
    public static long backoffMs(int attempts) {
        long[] steps = {15_000, 30_000, 60_000, 120_000, 300_000, 900_000};
        return steps[Math.max(0, Math.min(attempts - 1, steps.length - 1))];
    }
}
