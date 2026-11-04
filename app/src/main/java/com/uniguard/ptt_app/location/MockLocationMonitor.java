package com.uniguard.ptt_app.location;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Watches the GPS provider and reports whether the latest fix comes from a mock provider
 * (fake GPS). Call {@link #stop()} when the screen goes away: it keeps the GPS on otherwise.
 */
public class MockLocationMonitor implements LocationListener {
    private static final String TAG = "MockLocationMonitor";

    private final Context context;
    private final LocationManager locationManager;
    private final MutableLiveData<Boolean> mocked = new MutableLiveData<>(false);
    private boolean started;

    public MockLocationMonitor(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.locationManager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
    }

    /** True while the last GPS fix is mocked. */
    @NonNull
    public LiveData<Boolean> isMocked() {
        return mocked;
    }

    /** Starts listening if the location permission is held; does nothing otherwise. */
    @SuppressWarnings("MissingPermission") // checked via LocationProvider
    public void start() {
        if (started || locationManager == null || !new LocationProvider(context).hasPermission()) {
            return;
        }
        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, this);
            started = true;
        } catch (IllegalArgumentException | SecurityException e) {
            Log.w(TAG, "Cannot watch the GPS provider: " + e.getMessage());
        }
    }

    public void stop() {
        if (started && locationManager != null) {
            locationManager.removeUpdates(this);
        }
        started = false;
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        boolean isMock = LocationProvider.isMock(location);
        if (!Boolean.valueOf(isMock).equals(mocked.getValue())) {
            mocked.setValue(isMock);
        }
    }

    // Required on API < 30, where these are not default methods.
    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    @Override
    public void onProviderEnabled(@NonNull String provider) {
    }

    @Override
    public void onProviderDisabled(@NonNull String provider) {
    }
}
