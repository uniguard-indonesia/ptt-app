package com.uniguard.ptt_app.service;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableKt;

import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.app.MumlaActivity;
import com.uniguard.ptt_app.service.location.LocationService;

import java.util.Collections;
import java.util.List;

/**
 * The one ongoing notification of the app. {@link MumlaService} (voice connection) and
 * {@link LocationService} (location sharing) are both foreground services and each must show a
 * notification; they show this same one (same id), built here from the state of both.
 *
 * <p>When a service stops while the other still runs it detaches from the notification instead of
 * removing it, then asks the other one to attach again with the updated content.
 */
public final class ForegroundNotification {
    public static final int NOTIFICATION_ID = 1;
    private static final String CHANNEL_ID = "ptt_status";

    // Holds the application context only, which lives as long as the process anyway.
    @SuppressLint("StaticFieldLeak")
    private static ForegroundNotification instance;

    public static synchronized ForegroundNotification get(@NonNull Context context) {
        if (instance == null) {
            instance = new ForegroundNotification(context.getApplicationContext());
        }
        return instance;
    }

    private final Context context;

    // Voice connection state (connectionText == null: not connected).
    private String connectionText;
    private List<NotificationCompat.Action> connectionActions = Collections.emptyList();
    private PendingIntent connectionIntent;
    private Runnable connectionReassert;

    // Location sharing state.
    private boolean tracking;
    private Runnable trackingReassert;

    private ForegroundNotification(Context context) {
        this.context = context;
    }

    public synchronized void setConnection(@NonNull String text,
                                           @NonNull List<NotificationCompat.Action> actions,
                                           @NonNull PendingIntent contentIntent,
                                           @NonNull Runnable reassert) {
        connectionText = text;
        connectionActions = actions;
        connectionIntent = contentIntent;
        connectionReassert = reassert;
    }

    public synchronized void clearConnection() {
        connectionText = null;
        connectionActions = Collections.emptyList();
        connectionIntent = null;
        connectionReassert = null;
    }

    public synchronized void setTracking(@NonNull Runnable reassert) {
        tracking = true;
        trackingReassert = reassert;
    }

    public synchronized void clearTracking() {
        tracking = false;
        trackingReassert = null;
    }

    public synchronized boolean isConnected() {
        return connectionText != null;
    }

    public synchronized boolean isTracking() {
        return tracking;
    }

    /** Asks the voice connection to attach to the notification again (the location service left). */
    public void reassertConnection() {
        Runnable reassert;
        synchronized (this) {
            reassert = connectionReassert;
        }
        if (reassert != null) reassert.run();
    }

    /** Asks the location service to attach to the notification again (the voice connection left). */
    public void reassertTracking() {
        Runnable reassert;
        synchronized (this) {
            reassert = trackingReassert;
        }
        if (reassert != null) reassert.run();
    }

    /** Builds the notification for the current state of both services. */
    @NonNull
    public synchronized Notification build() {
        ensureChannel();
        String text;
        if (connectionText != null && tracking) {
            text = context.getString(R.string.notification_connected_and_sharing, connectionText);
        } else if (connectionText != null) {
            text = connectionText;
        } else {
            text = context.getString(R.string.location_tracking_text);
        }

        PendingIntent contentIntent = connectionIntent;
        if (contentIntent == null) {
            contentIntent = PendingIntent.getActivity(context, 0, new Intent(context, MumlaActivity.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(text)
                // The status bar needs a single-colour silhouette, so it gets the launcher's
                // monochrome layer cropped to fill the icon area; the full-colour icon is the large icon.
                .setSmallIcon(R.drawable.ic_stat_launcher)
                .setLargeIcon(launcherIcon())
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(connectionText != null
                        ? NotificationCompat.CATEGORY_CALL : NotificationCompat.CATEGORY_SERVICE)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setContentIntent(contentIntent);

        // Android shows three actions at most: the voice controls win, the location Stop button
        // is only shown when there are none.
        if (!connectionActions.isEmpty()) {
            for (NotificationCompat.Action action : connectionActions) {
                builder.addAction(action);
            }
        } else if (tracking) {
            Intent stopIntent = new Intent(context, LocationService.class)
                    .setAction(LocationService.ACTION_STOP_SERVICE);
            builder.addAction(R.drawable.ic_logout, context.getString(R.string.location_stop),
                    PendingIntent.getService(context, 0, stopIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        return builder.build();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.notification_channel_status),
                    NotificationManager.IMPORTANCE_LOW);
            context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    /** The app launcher icon as a bitmap (it is an adaptive icon, so it cannot be decoded directly). */
    @Nullable
    private Bitmap launcherIcon() {
        Drawable drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher);
        if (drawable == null) {
            return null;
        }
        int size = context.getResources().getDimensionPixelSize(android.R.dimen.notification_large_icon_width);
        return DrawableKt.toBitmap(drawable, size, size, null);
    }
}
