package com.notificationforwarder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.Manifest;

import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

public class MainActivity extends Activity {
    private static final int PERMISSION_REQUEST = 100;

    // Palette
    private static final int BG          = 0xFF0F0F1E;
    private static final int CARD        = 0xFF1C1C33;
    private static final int CARD_INPUT  = 0xFF262645;
    private static final int ACCENT      = 0xFF6C5CE7;
    private static final int ACCENT_DK   = 0xFF4B3FC4;
    private static final int TG_BLUE     = 0xFF2AABEE;
    private static final int TG_BLUE_DK  = 0xFF1E86BC;
    private static final int TEXT        = 0xFFF5F5FA;
    private static final int TEXT_MUTED  = 0xFF9A9AB5;
    private static final int OK_GREEN    = 0xFF2ECC71;
    private static final int WARN_RED    = 0xFFFF6B6B;

    private TextView statusText;
    private EditText tokenInput;
    private EditText chatIdInput;
    private final EditText[] simChat = new EditText[Config.SLOTS];
    private final EditText[] simLabel = new EditText[Config.SLOTS];
    private final EditText[] simToken = new EditText[Config.SLOTS];
    private final TextView[] simHeading = new TextView[Config.SLOTS];
    private Button appsButton;
    private float density;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(36), dp(20), dp(36));

        // ---------------- Header ----------------
        TextView title = new TextView(this);
        title.setText("Notification Forwarder");
        title.setTextSize(26);
        title.setTextColor(TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Forward SMS and calls to your Telegram, one chat per SIM");
        subtitle.setTextSize(14);
        subtitle.setTextColor(TEXT_MUTED);
        subtitle.setPadding(0, dp(6), 0, 0);
        root.addView(subtitle);

        root.addView(gap(24));

        // ================= STEP 1: Create bot =================
        LinearLayout step1 = card();
        step1.addView(stepHeading(1, "Create your Telegram bot"));
        step1.addView(helpText(
                "Tap the button below to open @BotFather in Telegram. "
                + "Send it /newbot, pick any name, and it will reply with a "
                + "token that looks like 123456789:ABC…\n\nCopy that token and "
                + "paste it here."));
        step1.addView(gap(12));
        Button botFatherBtn = telegramButton("Open BotFather");
        botFatherBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openTelegram("BotFather"); }
        });
        step1.addView(botFatherBtn);

        step1.addView(fieldLabel("Paste your bot token"));
        tokenInput = input("123456789:ABC...");
        step1.addView(tokenInput);
        root.addView(step1);

        root.addView(gap(16));

        // ================= STEP 2: Chats =================
        LinearLayout step2 = card();
        step2.addView(stepHeading(2, "Choose where messages go"));
        step2.addView(helpText(
                "Tap below to open @userinfobot in Telegram. Press START and it "
                + "replies with your numeric ID. For a group, add your bot to the group; "
                + "group IDs start with a minus sign. For a private chat, send your bot a "
                + "message first, or it cannot write to you."));
        step2.addView(gap(12));
        Button chatIdBtn = telegramButton("Get my Chat ID");
        chatIdBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openTelegram("userinfobot"); }
        });
        step2.addView(chatIdBtn);

        step2.addView(fieldLabel("Default Chat ID (unknown SIM and app notifications)"));
        chatIdInput = input("123456789");
        step2.addView(chatIdInput);

        for (int slot = 0; slot < Config.SLOTS; slot++) {
            simHeading[slot] = cardHeading("");
            simHeading[slot].setPadding(0, dp(22), 0, 0);
            step2.addView(simHeading[slot]);
            step2.addView(fieldLabel("Chat ID for this SIM (empty = default chat)"));
            simChat[slot] = input("-1001234567890");
            step2.addView(simChat[slot]);
            step2.addView(fieldLabel("Label shown in messages (empty = carrier name)"));
            simLabel[slot] = input(slot == 0 ? "Vodafone" : "Turkcell");
            step2.addView(simLabel[slot]);
            step2.addView(fieldLabel("Separate bot token (optional)"));
            simToken[slot] = input("empty = main bot");
            step2.addView(simToken[slot]);
        }
        root.addView(step2);

        tokenInput.setText(Config.get(this, Config.KEY_BOT_TOKEN));
        chatIdInput.setText(Config.get(this, Config.KEY_CHAT_ID));
        for (int slot = 0; slot < Config.SLOTS; slot++) {
            simChat[slot].setText(Config.get(this, Config.slotChatKey(slot)));
            simLabel[slot].setText(Config.get(this, Config.slotLabelKey(slot)));
            simToken[slot].setText(Config.get(this, Config.slotTokenKey(slot)));
        }

        root.addView(gap(16));

        // ================= STEP 3: Save =================
        LinearLayout step3 = card();
        step3.addView(stepHeading(3, "Save your settings"));
        step3.addView(gap(10));
        Button saveBtn = primaryButton("\uD83D\uDCBE  Save Settings");
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onSave(); }
        });
        step3.addView(saveBtn);
        root.addView(step3);

        root.addView(gap(16));

        // ================= STEP 4: Permissions =================
        LinearLayout step4 = card();
        step4.addView(stepHeading(4, "Allow access on your phone"));
        step4.addView(helpText(
                "SMS and call access are required. SIM detection uses the phone permission."));
        step4.addView(gap(12));
        step4.addView(action("Grant SMS & Call Permissions", new View.OnClickListener() {
            @Override public void onClick(View v) {
                requestPermissions(new String[]{
                        Manifest.permission.RECEIVE_SMS,
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_CALL_LOG,
                        Manifest.permission.POST_NOTIFICATIONS
                }, PERMISSION_REQUEST);
            }
        }));

        step4.addView(helpText(
                "\nApp notifications (optional, off by default): enable access, then choose "
                + "which apps to forward. Nothing is forwarded from apps you do not choose."));
        step4.addView(gap(10));
        step4.addView(action("Enable Notification Access", new View.OnClickListener() {
            @Override public void onClick(View v) {
                open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        }));
        step4.addView(gap(10));
        appsButton = action("", new View.OnClickListener() {
            @Override public void onClick(View v) { chooseApps(); }
        });
        step4.addView(appsButton);
        root.addView(step4);

        root.addView(gap(16));

        root.addView(keepAliveCard());

        root.addView(gap(16));

        // ================= STEP 5: Start & test =================
        LinearLayout step5 = card();
        step5.addView(stepHeading(6, "Start forwarding"));
        step5.addView(gap(10));
        Button startBtn = secondaryButton("Start Forwarder Service");
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ForwarderService.start(MainActivity.this);
                updateStatus();
            }
        });
        step5.addView(startBtn);

        step5.addView(gap(10));
        Button testBtn = primaryButton("✈  Send Test Message");
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onTest(); }
        });
        step5.addView(testBtn);
        root.addView(step5);

        root.addView(gap(16));

        // ================= Status =================
        LinearLayout statusCard = card();
        statusCard.addView(cardHeading("📊  Status"));
        statusText = new TextView(this);
        statusText.setTextSize(15);
        statusText.setTextColor(TEXT);
        statusText.setLineSpacing(dp(6), 1f);
        statusText.setPadding(0, dp(8), 0, 0);
        statusCard.addView(statusText);
        root.addView(statusCard);

        scroll.addView(root);
        setContentView(scroll);

        if (Config.isConfigured(this)) {
            ForwarderService.start(this);
        }
    }

    // ---------------- Actions ----------------

    /** Opens a Telegram username in the Telegram app, falling back to the browser. */
    private void openTelegram(String username) {
        try {
            Intent app = new Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=" + username));
            startActivity(app);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://t.me/" + username)));
            } catch (Exception ex) {
                toast("Couldn't open Telegram. Install it, then try again.");
            }
        }
    }

    private void onSave() {
        Config.put(this, Config.KEY_BOT_TOKEN, text(tokenInput));
        Config.put(this, Config.KEY_CHAT_ID, text(chatIdInput));
        for (int slot = 0; slot < Config.SLOTS; slot++) {
            Config.put(this, Config.slotChatKey(slot), text(simChat[slot]));
            Config.put(this, Config.slotLabelKey(slot), text(simLabel[slot]));
            Config.put(this, Config.slotTokenKey(slot), text(simToken[slot]));
        }
        toast(Config.isConfigured(this)
                ? "Settings saved \u2713" : "Saved, but a bot token and a chat ID are still needed");
        Outbox.flush(this);
        updateStatus();
    }

    private static String text(EditText e) {
        return e.getText().toString().trim();
    }

    private void onTest() {
        if (!Config.isConfigured(this)) {
            toast("Save your Telegram settings first");
            return;
        }
        toast("Sending test\u2026");
        Outbox.IO.execute(new Runnable() {
            @Override public void run() {
                final String report = TelegramSender.test(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing()) return;
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Test result")
                                .setMessage(report)
                                .setPositiveButton("OK", null)
                                .show();
                        updateStatus();
                    }
                });
            }
        });
    }

    /** Multi-choice list of launchable apps whose notifications may be forwarded. */
    private void chooseApps() {
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        final TreeMap<String, String> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
            String pkg = info.activityInfo.packageName;
            if (NotificationListener.isBlocked(this, pkg)) continue;
            byName.put(info.loadLabel(pm) + " (" + pkg + ")", pkg);
        }
        final String[] names = byName.keySet().toArray(new String[0]);
        final Set<String> chosen = Config.allowedApps(this);
        boolean[] checked = new boolean[names.length];
        for (int i = 0; i < names.length; i++) checked[i] = chosen.contains(byName.get(names[i]));
        new AlertDialog.Builder(this)
                .setTitle("Forward notifications from")
                .setMultiChoiceItems(names, checked,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which, boolean on) {
                                if (on) chosen.add(byName.get(names[which]));
                                else chosen.remove(byName.get(names[which]));
                            }
                        })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Config.setAllowedApps(MainActivity.this, chosen);
                        updateStatus();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Steps without which MIUI and Android 13 stop or starve the app. */
    private LinearLayout keepAliveCard() {
        LinearLayout c = card();
        c.addView(stepHeading(5, "Keep it running"));
        c.addView(helpText(
                "Battery: allow the app to run unrestricted. On Xiaomi also set "
                + "Battery saver to \"No restrictions\"."));
        c.addView(gap(10));
        c.addView(action("Ignore battery optimisation", new View.OnClickListener() {
            @Override public void onClick(View v) {
                open(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            }
        }));

        String maker = Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        if (maker.equals("xiaomi") || maker.equals("redmi") || maker.equals("poco")) {
            c.addView(gap(10));
            c.addView(action("Xiaomi battery saver", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    open(new Intent()
                            .setClassName("com.miui.powerkeeper",
                                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                            .putExtra("package_name", getPackageName())
                            .putExtra("package_label", getString(R.string.app_name)));
                }
            }));
            c.addView(helpText("\nAutostart: turn it on for this app, or nothing works after "
                    + "a reboot or once the app is swiped away."));
            c.addView(gap(10));
            c.addView(action("Xiaomi Autostart", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    open(new Intent().setClassName("com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"));
                }
            }));
            c.addView(helpText("\nOTP codes: in Other permissions, allow \"Service SMS\" "
                    + "(or \"Notification SMS\"). Without it bank and login codes may never "
                    + "reach the app."));
            c.addView(gap(10));
            c.addView(action("Xiaomi Other permissions", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    open(new Intent("miui.intent.action.APP_PERM_EDITOR")
                            .setClassName("com.miui.securitycenter",
                                    "com.miui.permcenter.permissions.PermissionsEditorActivity")
                            .putExtra("extra_pkgname", getPackageName()));
                }
            }));
        }

        c.addView(helpText("\nAndroid 13 \"Restricted setting\": if SMS or notification access is "
                + "greyed out (app installed from a file), open App info, tap the \u22ee menu, "
                + "choose \"Allow restricted settings\", then try again."));
        c.addView(gap(10));
        c.addView(action("Open App info", new View.OnClickListener() {
            @Override public void onClick(View v) { open(appInfo()); }
        }));
        return c;
    }

    private Intent appInfo() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
    }

    /** Vendor screens differ between versions, so fall back to App info. */
    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(appInfo());
            } catch (Exception ignored) {
                toast("Could not open that settings screen");
            }
        }
    }

    private Button action(String label, View.OnClickListener listener) {
        Button b = secondaryButton(label);
        b.setOnClickListener(listener);
        return b;
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }

    private void updateStatus() {
        for (int slot = 0; slot < Config.SLOTS; slot++) {
            String carrier = Sims.carrier(this, slot);
            simHeading[slot].setText("SIM " + (slot + 1)
                    + (carrier.isEmpty() ? "" : " \u2014 " + carrier));
        }
        int apps = Config.allowedApps(this).size();
        appsButton.setText("Choose apps to forward (" + (apps == 0 ? "off" : apps) + ")");
        boolean battery = getSystemService(PowerManager.class)
                .isIgnoringBatteryOptimizations(getPackageName());
        String lastOk = TelegramSender.lastOk(this);
        String error = TelegramSender.lastError(this);
        statusText.setText(TextUtils.concat(
                statusRow("Telegram configured", Config.isConfigured(this)),
                statusRow("SMS permission", granted(Manifest.permission.RECEIVE_SMS)),
                statusRow("Phone permission (SIM detection)",
                        granted(Manifest.permission.READ_PHONE_STATE)),
                statusRow("Call log permission", granted(Manifest.permission.READ_CALL_LOG)),
                statusRow("Battery unrestricted", battery),
                apps == 0 ? "App notifications: off\n"
                        : statusRow("Notification access", isNotificationListenerEnabled()),
                "Waiting to send: " + Outbox.size(this),
                lastOk.isEmpty() ? "" : "\nLast sent: " + lastOk,
                error.isEmpty() ? "" : "\nLast problem: " + error
        ));
    }

    private boolean granted(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private CharSequence statusRow(String label, boolean ok) {
        android.text.SpannableString s =
                new android.text.SpannableString("● " + label + "\n");
        s.setSpan(new android.text.style.ForegroundColorSpan(ok ? OK_GREEN : WARN_RED),
                0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    private boolean isNotificationListenerEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(),
                "enabled_notification_listeners");
        if (!TextUtils.isEmpty(flat)) {
            for (String name : flat.split(":")) {
                ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null && cn.getPackageName().equals(getPackageName())) return true;
            }
        }
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        CallLogScanner.scanAsync(this);
        updateStatus();
    }

    // ---------------- UI builders ----------------

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(18));
        c.setBackground(bg);
        return c;
    }

    private TextView cardHeading(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(17);
        t.setTextColor(TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, dp(4));
        return t;
    }

    /** A heading with a circular numbered badge, e.g. "① Create your bot". */
    private LinearLayout stepHeading(int number, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView badge = new TextView(this);
        badge.setText(String.valueOf(number));
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(15);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(android.view.Gravity.CENTER);
        int size = dp(28);
        badge.setWidth(size);
        badge.setHeight(size);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(ACCENT);
        badge.setBackground(circle);
        row.addView(badge);

        TextView t = new TextView(this);
        t.setText("  " + text);
        t.setTextSize(17);
        t.setTextColor(TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(8), 0, 0, 0);
        row.addView(t);
        return row;
    }

    private TextView helpText(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(TEXT_MUTED);
        t.setLineSpacing(dp(4), 1f);
        t.setPadding(0, dp(10), 0, 0);
        return t;
    }

    private TextView fieldLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(TEXT_MUTED);
        t.setPadding(0, dp(14), 0, dp(6));
        return t;
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFF6A6A85);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_INPUT);
        bg.setCornerRadius(dp(12));
        e.setBackground(bg);
        e.setLayoutParams(matchWidth());
        return e;
    }

    private Button primaryButton(String text) {
        return styledButton(text, ACCENT, ACCENT_DK, Color.WHITE);
    }

    private Button secondaryButton(String text) {
        return styledButton(text, CARD_INPUT, 0xFF33335A, TEXT);
    }

    private Button telegramButton(String text) {
        return styledButton("✈  " + text, TG_BLUE, TG_BLUE_DK, Color.WHITE);
    }

    private Button styledButton(String text, int fill, int pressed, int textColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(textColor);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setStateListAnimator(null);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(fill);
        normal.setCornerRadius(dp(14));
        GradientDrawable down = new GradientDrawable();
        down.setColor(pressed);
        down.setCornerRadius(dp(14));

        android.graphics.drawable.StateListDrawable sld =
                new android.graphics.drawable.StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, down);
        sld.addState(new int[]{}, normal);
        b.setBackground(sld);

        LinearLayout.LayoutParams lp = matchWidth();
        lp.height = dp(52);
        b.setLayoutParams(lp);
        return b;
    }

    private View gap(int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return v;
    }

    private LinearLayout.LayoutParams matchWidth() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }
}
