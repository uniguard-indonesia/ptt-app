package com.uniguard.ptt_app.service.location;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableKt;
import androidx.preference.PreferenceManager;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.app.MumlaActivity;
import com.uniguard.ptt_app.location.LocationTracker;

/**
 * Foreground shell around {@link LocationTracker}: owns the notification and the lifecycle
 * (stopped on logout via {@link com.uniguard.ptt_app.location.TrackingController} or the Stop action).
 */
public class LocationService extends Service {
    private static final String TAG = "LocationService";
    public static final String ACTION_STOP_SERVICE = "com.uniguard.ptt_app.action.STOP_LOCATION_SERVICE";

    private static final String CHANNEL_ID = "LocationServiceChannel";
    private static final int NOTIFICATION_ID = 1001;
    private static final int MOCK_LOCATION_NOTIFICATION_ID = 1002;

    private LocationTracker tracker;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        tracker = new LocationTracker(this, this::notifyMockLocation);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP_SERVICE.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(this);
        if (!preferences.getBoolean(Constants.PREF_IS_LOGIN, false)) {
            Log.d(TAG, "User is not logged in. Stopping the service.");
            stopSelf();
            return START_NOT_STICKY;
        }

        startForegroundWithNotification();
        tracker.start(); // no-op if already running
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        tracker.stop();
        super.onDestroy();
    }

    private void startForegroundWithNotification() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.location_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;

        Intent stopIntent = new Intent(this, LocationService.class).setAction(ACTION_STOP_SERVICE);
        PendingIntent stop = PendingIntent.getService(this, 0, stopIntent, flags);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MumlaActivity.class), flags);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.location_tracking_text))
                // The status bar needs a single-colour silhouette, so it gets the launcher's
                // monochrome layer cropped to fill the icon area; the full-colour icon is the large icon.
                .setSmallIcon(R.drawable.ic_stat_launcher)
                .setLargeIcon(launcherIcon())
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setOngoing(true)
                .setContentIntent(open)
                .addAction(R.drawable.ic_logout, getString(R.string.location_stop), stop)
                .build();
    }

    /** The app launcher icon as a bitmap (it is an adaptive icon, so it cannot be decoded directly). */
    @Nullable
    private Bitmap launcherIcon() {
        Drawable drawable = ContextCompat.getDrawable(this, R.mipmap.ic_launcher);
        if (drawable == null) {
            return null;
        }
        int size = getResources().getDimensionPixelSize(android.R.dimen.notification_large_icon_width);
        return DrawableKt.toBitmap(drawable, size, size, null);
    }

    private void notifyMockLocation() {
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_mumla)
                .setContentTitle(getString(R.string.mock_location_title))
                .setContentText(getString(R.string.mock_location_text))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build();
        getSystemService(NotificationManager.class).notify(MOCK_LOCATION_NOTIFICATION_ID, notification);
    }
}
