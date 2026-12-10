// Copyright (C) Dittobuffer Contributors
// Copyright (C) chucny
// Copyright (C) gekkedavi
//
// This file is part of Dittobuffer. It is distributed under the GNU General
// Public License v3.0 (see LICENSE). The copyright notices in this file must
// be preserved in all copies, forks, and derivative works. Removing or
// altering these notices violates the license and copyright law.

package org.dittobuffer.mobile;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

/**
 * Foreground host for the multi-GiB payload import.
 *
 * A plain activity thread would be killed once the operator switches apps; the
 * foreground notification plus a partial wake lock keeps the stream running
 * with the screen off. The notification carries the same percentage Home shows.
 */
public final class ImportService extends Service {
    public static final String ACTION_IMPORT = "org.dittobuffer.mobile.IMPORT_PAYLOAD";
    public static final String EXTRA_URI = "payload_uri";
    private static final String CHANNEL = "imports";
    private static final int NOTIFICATION_ID = 42;
    private static final long WAKE_MILLIS = 60L * 60L * 1000L;

    private volatile Thread worker;

    public static void start(Context context, Uri uri) {
        Intent intent = new Intent(context, ImportService.class)
                .setAction(ACTION_IMPORT)
                .putExtra(EXTRA_URI, uri.toString());
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        startForeground(NOTIFICATION_ID, notification("Importing payload…", -1, -1));
        if (intent == null || !ACTION_IMPORT.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String raw = intent.getStringExtra(EXTRA_URI);
        if (raw == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (worker != null && worker.isAlive()) return START_NOT_STICKY;

        final Uri uri = Uri.parse(raw);
        PowerManager power = getSystemService(PowerManager.class);
        final PowerManager.WakeLock lock = power.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "dittobuffer:payload-import");
        worker = new Thread(() -> {
            lock.acquire(WAKE_MILLIS);
            try {
                PayloadImport.run(getApplicationContext(), uri, text -> notifyState(text));
                notifyState("Payload imported — open Home and press Start");
            } catch (Throwable failure) {
                PayloadImport.fail(failure);
                notifyState("Payload import failed — see Home for details");
            } finally {
                if (lock.isHeld()) lock.release();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }, "dittobuffer-payload-import");
        worker.start();
        return START_NOT_STICKY;
    }

    private void notifyState(String text) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.notify(NOTIFICATION_ID, notification(text,
                PayloadImport.readBytes(), PayloadImport.totalBytes()));
    }

    private Notification notification(String text, long read, long total) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class)
                        .putExtra(MainActivity.EXTRA_TAB, R.id.nav_home)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Dittobuffer payload")
                .setContentText(text)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(open);
        if (total > 0) {
            int percent = (int) Math.min(100, Math.max(0, read * 100 / total));
            builder.setProgress(100, percent, false);
        } else {
            builder.setProgress(0, 0, true);
        }
        return builder.build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Imports",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Progress of the payload and client imports");
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
