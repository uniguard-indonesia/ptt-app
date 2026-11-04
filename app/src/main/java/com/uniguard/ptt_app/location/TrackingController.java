package com.uniguard.ptt_app.location;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.uniguard.ptt_app.service.location.LocationService;

/** Single entry point to start and stop background position reporting. */
public final class TrackingController {
    private static final String TAG = "TrackingController";

    private TrackingController() {
    }

    /** @return false if the OS refused to start the service (e.g. missing permission) */
    public static boolean start(@NonNull Context context) {
        try {
            ContextCompat.startForegroundService(context, new Intent(context, LocationService.class));
            return true;
        } catch (SecurityException e) {
            Log.e(TAG, "Failed to start location service", e);
            return false;
        }
    }

    public static void stop(@NonNull Context context) {
        context.stopService(new Intent(context, LocationService.class));
    }
}
