package com.uniguard.ptt_app.service.location;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.preference.PreferenceManager;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.location.LocationTracker;
import com.uniguard.ptt_app.service.ForegroundNotification;

/**
 * Foreground shell around {@link LocationTracker}: owns the notification and the lifecycle
 * (stopped on logout via {@link com.uniguard.ptt_app.location.TrackingController} or the Stop action).
 */
public class LocationService extends Service {
    private static final String TAG = "LocationService";
    public static final String ACTION_STOP_SERVICE = "com.uniguard.ptt_app.action.STOP_LOCATION_SERVICE";

    private static final String CHANNEL_ID = "LocationServiceChannel";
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

        if (!startForegroundWithNotification()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        tracker.start(); // no-op if already running
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        tracker.stop();
        // Leave the shared notification to the voice connection if it is still running.
        ForegroundNotification shared = ForegroundNotification.get(this);
        shared.clearTracking();
        if (shared.isConnected()) {
            stopForeground(STOP_FOREGROUND_DETACH);
            shared.reassertConnection();
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE);
        }
        super.onDestroy();
    }

    /** @return false if Android refused, e.g. because the location permission is missing */
    private boolean startForegroundWithNotification() {
        ForegroundNotification shared = ForegroundNotification.get(this);
        shared.setTracking(this::startForegroundWithNotification);
        Notification notification = shared.build();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(ForegroundNotification.NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(ForegroundNotification.NOTIFICATION_ID, notification);
            }
            return true;
        } catch (SecurityException | IllegalStateException e) {
            Log.e(TAG, "Could not start in the foreground", e);
            shared.clearTracking();
            return false;
        }
    }

    /** Channel of the mock-location warning; the ongoing notification has its own, see {@link ForegroundNotification}. */
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.location_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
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
