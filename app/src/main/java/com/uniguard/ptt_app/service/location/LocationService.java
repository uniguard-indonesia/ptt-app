package com.uniguard.ptt_app.service.location;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import androidx.preference.PreferenceManager;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import com.uniguard.ptt_app.app.MumlaActivity;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.request.PositionRequest;
import com.uniguard.ptt_app.data.models.response.PositionResponse;
import com.uniguard.ptt_app.repository.PositionRepository;
import com.uniguard.ptt_app.util.LocationUtils;
import com.uniguard.ptt_app.util.PreferenceLocationHelper;

public class LocationService extends Service {
    private static final String TAG = "LocationService";
    private static final String CHANNEL_ID = "LocationServiceChannel";
    private static final int NOTIFICATION_ID = 1001;
    private static final long TIMER_INTERVAL = 15 * 60 * 1000; // 1 minute
    private static final long WAKELOCK_TIMEOUT = 24 * 60 * 60 * 1000L; // 24 hours safety timeout

    private FusedLocationProviderClient fusedLocationClient;
    private SharedPreferences preferences;
    private SharedPreferences.OnSharedPreferenceChangeListener preferenceChangeListener;
    private LocationCallback locationCallback;
    private PowerManager.WakeLock wakeLock;
    private PositionRepository positionRepository;
    private boolean isLocationUpdatesStarted = false;

    @Override
    public void onCreate() {
        Log.d(TAG, "Service Created");

        super.onCreate();
        preferences = PreferenceManager.getDefaultSharedPreferences(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        positionRepository = new PositionRepository();
        createNotificationChannel();
        initLocationCallback();
        startForegroundServiceWithNotification();
        startLocationRequest();

        //  Initialize WakeLock
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PTT::MyWakelockTag");
        wakeLock.acquire(WAKELOCK_TIMEOUT); // Acquire with a safety timeout to save battery if service hangs

        Log.d(TAG, "WakeLock acquired");

        // Initialize SharedPreferences listener
        initPreferenceChangeListener();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "Start Command Location Service");
        if (intent != null && "ACTION_STOP_SERVICE".equals(intent.getAction())) {
            Log.d(TAG, "Stop Service action triggered.");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (this.preferences.getBoolean(Constants.PREF_IS_LOGIN, false)) {
            Log.d(TAG, "Service Started");
            startForegroundServiceWithNotification();
            startLocationRequest();
            return START_STICKY;
        }
        Log.d(TAG, "User is not logged in. Stopping the service.");
        stopSelf();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "Service Destroyed");

        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
            isLocationUpdatesStarted = false;
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        // Unregister SharedPreferences listener
        if (preferences != null && preferenceChangeListener != null) {
            preferences.unregisterOnSharedPreferenceChangeListener(preferenceChangeListener);
        }
    }

    private void startForegroundServiceWithNotification() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void initLocationCallback() {
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult locationResult) {
                if(locationResult == null){
                    return;
                }

                Location location = locationResult.getLastLocation();
                Log.d(LocationService.class.getName(), "lat: " + location.getLatitude() + " lon: " + location.getLongitude());

                handleLocation(location);
            }
        };
    }

    private void startLocationRequest() {
        if (isLocationUpdatesStarted) {
            return;
        }
        LocationRequest locationRequest = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, TIMER_INTERVAL)
                .setMinUpdateIntervalMillis(TIMER_INTERVAL)
                .build();

        if (ActivityCompat.checkSelfPermission(getApplicationContext(), android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(getApplicationContext(), android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper());
        isLocationUpdatesStarted = true;
    }

    private void handleLocation(Location location) {
        boolean isLogin = preferences.getBoolean(Constants.PREF_IS_LOGIN, false);
        if (isLogin) {
            if (location != null) {
                if(LocationUtils.isMockLocation(location)){
                    Log.d(TAG, "handleLocation: Mock Location detected!");
                    sendNotification();
                }else{
                    double latitude = location.getLatitude();
                    double longitude = location.getLongitude();

                    Location lastLocation = PreferenceLocationHelper.getLocation(getApplicationContext());
                    double lastLatitude = lastLocation.getLatitude();
                    double lastLongitude = lastLocation.getLongitude();

                    // Calculate the distance between the current location and the last stored location
                    float[] results = new float[1];
                    Location.distanceBetween(lastLatitude, lastLongitude, latitude, longitude, results);
                    float distanceInMeters = results[0];

                    // Check distance and decide whether to hit the API
                    if (distanceInMeters > 50) {
                        PreferenceLocationHelper.saveLocation(getApplicationContext(), latitude, longitude);
                        Log.d(TAG, "handleLocation: Distance more than 50 meters.");

                        PositionRequest request = new PositionRequest(String.valueOf(latitude), String.valueOf(longitude));
                        updatePositionApiCall(request);
                    } else {
                        // Do not hit the API
                        Log.d(TAG, "handleLocation: Distance less than 50 meters.");
                    }
                }
            } else {
                Log.d(TAG, "handleLocation: Location is null.");
            }
        } else {
            Log.d(TAG, "handleLocation: User is not logged in.");
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID,
                    "Location Service Channel",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(serviceChannel);
        }
    }

    private Notification buildNotification() {
        Intent stopIntent = new Intent(this, LocationService.class);
        stopIntent.setAction("ACTION_STOP_SERVICE");

        int pendingIntentFlags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
        pendingIntentFlags |= android.app.PendingIntent.FLAG_IMMUTABLE;

        PendingIntent stopPendingIntent =PendingIntent.getService(this, 0, stopIntent, pendingIntentFlags);

        Intent openIntent = new Intent(this, MumlaActivity.class);
        PendingIntent openPendingIntent = PendingIntent.getActivity(this, 0, openIntent, pendingIntentFlags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Tracking location in the background")
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setOngoing(true)
                .setContentIntent(openPendingIntent)
                .addAction(R.drawable.ic_action_logout, "Stop", stopPendingIntent);
        return builder.build();
    }

    private void initPreferenceChangeListener() {
        preferenceChangeListener = (sharedPreferences, key) -> {
            if (Constants.PREF_IS_LOGIN.equals(key)) {
                boolean isLogin = sharedPreferences.getBoolean(Constants.PREF_IS_LOGIN, false);
                if (!isLogin) {
                    Log.d(TAG, "User logged out. Stopping the service.");
                    stopSelf();
                }
            }
        };
        preferences.registerOnSharedPreferenceChangeListener(preferenceChangeListener);
    }

    private void updatePositionApiCall(PositionRequest request) {
        String token = preferences.getString(Constants.PREF_TOKEN, null);
        positionRepository.updatePosition(token, request, new PositionRepository.UpdatePositionCallback() {
            @Override
            public void onSuccess(PositionResponse response) {
                Log.d("updatePositionApiCall", "message: " + response.getMessage());
            }

            @Override
            public void onError(Throwable t) {
                Log.e("updatePositionApiCall", "onError: " + t.getMessage());
            }
        });
    }

    private void sendNotification() {
        NotificationManager notificationManager = (NotificationManager) getApplicationContext()
                .getSystemService(Context.NOTIFICATION_SERVICE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(getApplicationContext(), CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_mumla)
                .setContentTitle("LocationWorker Notification")
                .setContentText("Mock Location detected! Using last valid location.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT);

        notificationManager.notify(1, builder.build());
    }
}
