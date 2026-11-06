package com.uniguard.ptt_app.location;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.uniguard.ptt_app.service.location.LocationService;
import com.uniguard.ptt_app.util.PermissionHelper;

/** Single entry point to start and stop background position reporting. */
public final class TrackingController {
    private static final String TAG = "TrackingController";

    private TrackingController() {
    }

    /** @return false if the OS refused to start the service (e.g. missing permission) */
    public static boolean start(@NonNull Context context) {
        // A foreground service of type location is refused (and crashes) without a location permission.
        if (!PermissionHelper.hasLocation(context)) {
            Log.w(TAG, "Not starting the location service: no location permission");
            return false;
        }
        try {
            ContextCompat.startForegroundService(context, new Intent(context, LocationService.class));
            return true;
        } catch (SecurityException | IllegalStateException e) {
            // SecurityException: permission missing. IllegalStateException: Android 12+ refused a
            // foreground start from the background.
            Log.e(TAG, "Failed to start location service", e);
            return false;
        }
    }

    public static void stop(@NonNull Context context) {
        context.stopService(new Intent(context, LocationService.class));
    }
}
