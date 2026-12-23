package com.notificationforwarder;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Persistent queue of messages waiting to reach Telegram. A message is removed
 * only after Telegram accepts it; failures are retried by {@link RetryJob} and
 * whenever the network comes back.
 */
public final class Outbox extends SQLiteOpenHelper {
    /** A normal message. */
    private static final int KIND_PLAIN = 0;
    /** A notification from the SMS app: dropped if the SMS itself was forwarded. */
    private static final int KIND_SMS_APP = 1;

    private static final long SMS_APP_HOLD_MS = 20_000;
    /** SMS apps re-post old notifications, so SMS are remembered well past arrival. */
    private static final long SMS_MATCH_WINDOW_MS = 24 * 60 * 60_000L;
    private static final long MAX_AGE_MS = 7L * 24 * 60 * 60_000;
    private static final int MAX_ROWS = 1000;
    private static final int JOB_ID = 1001;
    static final long BACKGROUND_BUDGET_MS = 60_000;
    /** Short, so a broadcast is released before Android considers the app stuck. */
    static final long RECEIVER_BUDGET_MS = 5_000;

    public static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private static Outbox instance;

    private Outbox(Context c) {
        super(c, "outbox.db", null, 1);
    }

    private static synchronized SQLiteDatabase db(Context c) {
        if (instance == null) instance = new Outbox(c.getApplicationContext());
        return instance.getWritableDatabase();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE outbox (id INTEGER PRIMARY KEY AUTOINCREMENT, route INTEGER, "
                + "kind INTEGER, text TEXT, match_text TEXT, created INTEGER, hold_until INTEGER, "
                + "attempts INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE recent_sms (body TEXT, at INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
    }

    /** Queues a message. Cheap enough to call from a receiver's main thread. */
    public static void add(Context c, int route, String text) {
        insert(c, route, KIND_PLAIN, text, null, 0);
    }

    public static void addSmsAppNotification(Context c, String text, String body) {
        insert(c, Config.ROUTE_GENERAL, KIND_SMS_APP, text, body, SMS_APP_HOLD_MS);
    }

    private static void insert(Context c, int route, int kind, String text, String match, long hold) {
        long now = System.currentTimeMillis();
        SQLiteDatabase db = db(c);
        for (String part : Core.split(text, Core.TELEGRAM_LIMIT)) {
            ContentValues v = new ContentValues();
            v.put("route", route);
            v.put("kind", kind);
            v.put("text", part);
            v.put("match_text", match);
            v.put("created", now);
            v.put("hold_until", now + hold);
            db.insert("outbox", null, v);
        }
        db.execSQL("DELETE FROM outbox WHERE created < ? OR id <= "
                + "(SELECT MAX(id) FROM outbox) - " + MAX_ROWS, new Object[]{now - MAX_AGE_MS});
        schedule(c, Math.max(hold, 15_000));
    }

    /** Remembers an SMS handled by SmsReceiver so the SMS app's notification is ignored. */
    public static void rememberSms(Context c, String body) {
        long now = System.currentTimeMillis();
        SQLiteDatabase db = db(c);
        db.delete("recent_sms", "at < ?", new String[]{String.valueOf(now - SMS_MATCH_WINDOW_MS)});
        ContentValues v = new ContentValues();
        v.put("body", body);
        v.put("at", now);
        db.insert("recent_sms", null, v);
    }

    private static boolean wasForwardedAsSms(SQLiteDatabase db, String text, long created) {
        try (Cursor cur = db.rawQuery("SELECT body FROM recent_sms WHERE at BETWEEN ? AND ?",
                new String[]{String.valueOf(created - SMS_MATCH_WINDOW_MS),
                        String.valueOf(created + SMS_MATCH_WINDOW_MS)})) {
            while (cur.moveToNext()) {
                if (Core.sameSms(text, cur.getString(0))) return true;
            }
        }
        return false;
    }

    public static int size(Context c) {
        try (Cursor cur = db(c).rawQuery("SELECT COUNT(*) FROM outbox", null)) {
            return cur.moveToFirst() ? cur.getInt(0) : 0;
        }
    }

    /** Sends what is due, in the background. */
    public static void flush(Context context) {
        final Context c = context.getApplicationContext();
        IO.execute(new Runnable() {
            @Override public void run() {
                long next = drain(c, BACKGROUND_BUDGET_MS);
                if (next >= 0) schedule(c, next);
            }
        });
    }

    /**
     * Sends every due message in order. Blocking; never call on the main thread.
     *
     * @param budgetMs stop starting new sends after this long.
     * @return delay in ms until the next attempt is worthwhile, or -1 if the queue is empty.
     */
    public static synchronized long drain(Context c, long budgetMs) {
        SQLiteDatabase db = db(c);
        Set<String> failedChats = new HashSet<>();
        long retry = -1;
        long started = System.currentTimeMillis();
        // Ids first, then one row at a time: rows are deleted as we go.
        List<String> ids = new ArrayList<>();
        try (Cursor cur = db.rawQuery("SELECT id FROM outbox ORDER BY id", null)) {
            while (cur.moveToNext()) ids.add(cur.getString(0));
        }
        for (String id : ids) {
            String[] where = {id};
            try (Cursor cur = db.rawQuery("SELECT id, route, kind, text, match_text, created, "
                    + "hold_until, attempts FROM outbox WHERE id=?", where)) {
                if (!cur.moveToNext()) continue;
                int route = cur.getInt(1);
                long wait = cur.getLong(6) - System.currentTimeMillis();
                if (wait > 0) {
                    retry = sooner(retry, wait);
                    continue;
                }
                if (cur.getInt(2) == KIND_SMS_APP
                        && wasForwardedAsSms(db, cur.getString(4), cur.getLong(5))) {
                    db.delete("outbox", "id=?", where);
                    continue;
                }
                String token = Config.tokenFor(c, route);
                String chat = Config.chatFor(c, route);
                if (token.isEmpty() || chat.isEmpty()) { // waits for the user to configure
                    retry = sooner(retry, 15 * 60_000);
                    continue;
                }
                if (failedChats.contains(token + chat)) continue; // keep per-chat order
                if (System.currentTimeMillis() - started > budgetMs) return 15_000;

                TelegramSender.Result result = TelegramSender.post(token, chat, cur.getString(3));
                TelegramSender.record(c, result);
                if (result.ok) {
                    db.delete("outbox", "id=?", where);
                    continue;
                }
                int attempts = cur.getInt(7) + 1;
                long delay = result.retryAfterMs > 0 ? result.retryAfterMs : Core.backoffMs(attempts);
                ContentValues v = new ContentValues();
                v.put("attempts", attempts);
                if (result.retryAfterMs > 0) v.put("hold_until", System.currentTimeMillis() + delay);
                db.update("outbox", v, "id=?", where);
                retry = sooner(retry, delay);
                if (result.offline) break;
                failedChats.add(token + chat);
            }
        }
        return retry;
    }

    private static long sooner(long a, long b) {
        return a < 0 ? b : Math.min(a, b);
    }

    /** Asks Android to run {@link RetryJob} after a delay, once there is a network. */
    public static void schedule(Context c, long delayMs) {
        try {
            JobScheduler scheduler = c.getSystemService(JobScheduler.class);
            scheduler.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, RetryJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(delayMs)
                    .setPersisted(true)
                    .build());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
