package com.uniguard.ptt_app.util;

import com.uniguard.ptt_app.location.LocationProvider;
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;

import androidx.core.app.ActivityCompat;

public class LocationUtils {
    /**
     * Whether connecting must be refused: the last GPS fix comes from a mock provider, or the
     * location permission is missing so that it cannot be verified. False when there is no fix yet.
     */
    public static boolean isMockedOrUnverifiable(Context context, LocationManager locationManager) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            Location location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            return location != null && isMockLocation(location);
        }
        return true;
    }

    public static boolean isMockLocation(Location location) {
        return LocationProvider.isMock(location);
    }
}
