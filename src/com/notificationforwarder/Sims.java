package com.notificationforwarder;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telecom.PhoneAccountHandle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import java.util.Collections;
import java.util.List;

/**
 * Maps Android subscription ids (which change when a SIM is replaced) to
 * physical slots (which the user's settings are keyed by).
 */
public final class Sims {
    private Sims() {}

    private static List<SubscriptionInfo> active(Context c) {
        if (c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            return Collections.emptyList();
        }
        try {
            List<SubscriptionInfo> list =
                    c.getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
            if (list != null) return list;
        } catch (Exception ignored) {
        }
        return Collections.emptyList();
    }

    public static int slotForSubId(Context c, int subId) {
        for (SubscriptionInfo info : active(c)) {
            if (info.getSubscriptionId() == subId) return info.getSimSlotIndex();
        }
        return Config.ROUTE_UNKNOWN;
    }

    /** Carrier name of the SIM in a slot, or "" if empty or not readable. */
    public static String carrier(Context c, int slot) {
        for (SubscriptionInfo info : active(c)) {
            if (info.getSimSlotIndex() == slot && info.getDisplayName() != null) {
                return info.getDisplayName().toString();
            }
        }
        return "";
    }

    /** The line shown at the top of a message, e.g. "📶 Vodafone". */
    public static String label(Context c, int slot) {
        if (slot < 0 || slot >= Config.SLOTS) return "\uD83D\uDCF6 Unknown SIM";
        String name = Config.get(c, Config.slotLabelKey(slot));
        if (name.isEmpty()) name = carrier(c, slot);
        if (name.isEmpty()) name = "SIM " + (slot + 1);
        return "\uD83D\uDCF6 " + name;
    }

    public static int slotFromSmsIntent(Context c, Intent intent) {
        int subId = intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX",
                intent.getIntExtra("subscription", -1));
        int slot = subId >= 0 ? slotForSubId(c, subId) : Config.ROUTE_UNKNOWN;
        if (slot < 0) {
            slot = intent.getIntExtra("android.telephony.extra.SLOT_INDEX",
                    intent.getIntExtra("slot", Config.ROUTE_UNKNOWN));
        }
        return slot;
    }

    /** Resolves the SIM from a call log row's phone account. */
    public static int slotForCallAccount(Context c, String component, String accountId) {
        if (accountId == null || accountId.isEmpty()) return Config.ROUTE_UNKNOWN;
        if (Build.VERSION.SDK_INT >= 30 && component != null) {
            try {
                ComponentName name = ComponentName.unflattenFromString(component);
                if (name != null) {
                    int subId = c.getSystemService(TelephonyManager.class)
                            .getSubscriptionId(new PhoneAccountHandle(name, accountId));
                    int slot = slotForSubId(c, subId);
                    if (slot >= 0) return slot;
                }
            } catch (Exception ignored) {
            }
        }
        // Many devices store either the subscription id or the ICCID here.
        for (SubscriptionInfo info : active(c)) {
            String iccId = info.getIccId();
            if (accountId.equals(String.valueOf(info.getSubscriptionId()))
                    || (iccId != null && !iccId.isEmpty() && accountId.startsWith(iccId))) {
                return info.getSimSlotIndex();
            }
        }
        return Config.ROUTE_UNKNOWN;
    }

    /** The slot that is ringing right now (Android 12+), else unknown. */
    public static int ringingSlot(Context c) {
        int found = Config.ROUTE_UNKNOWN;
        if (Build.VERSION.SDK_INT < 31) return found;
        for (SubscriptionInfo info : active(c)) {
            try {
                TelephonyManager tm = c.getSystemService(TelephonyManager.class)
                        .createForSubscriptionId(info.getSubscriptionId());
                if (tm.getCallStateForSubscription() == TelephonyManager.CALL_STATE_RINGING) {
                    if (found >= 0) return Config.ROUTE_UNKNOWN; // ambiguous
                    found = info.getSimSlotIndex();
                }
            } catch (Exception ignored) {
            }
        }
        return found;
    }
}
