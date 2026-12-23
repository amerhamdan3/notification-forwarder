package com.notificationforwarder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.IBinder;

public class ForwarderService extends Service {
    private static final String CHANNEL_ID = "sms_forwarder_channel";

    /** Sends the queue as soon as the network comes back. */
    private final ConnectivityManager.NetworkCallback network =
            new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) {
                    Outbox.flush(ForwarderService.this);
                }
            };

    static void start(Context c) {
        try {
            c.startForegroundService(new Intent(c, ForwarderService.class));
        } catch (Exception e) { // background start refused; receivers still work
            e.printStackTrace();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Notification Forwarder", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Keeps forwarding active");
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(network);
    }

    @Override
    public void onDestroy() {
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(network);
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Notification Forwarder Active")
                .setContentText("Forwarding SMS and calls to Telegram")
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setOngoing(true)
                .build();

        startForeground(1, notification);
        CallLogScanner.scanAsync(this);
        Outbox.flush(this);
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
