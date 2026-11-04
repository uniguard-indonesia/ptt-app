package com.uniguard.ptt_app.location;

import android.os.Build;
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

/** The one wrapper around Fused location used for one-shot fixes. */
public class LocationProvider {

    public interface Callback {
        /** @param location the fix, or null if none is available right now */
        void onLocation(@Nullable Location location);

        void onFailure(@NonNull Exception e);
    }

    /** Handle to cancel a pending request (e.g. when the screen goes away). */
    public static final class Request {
        private final CancellationTokenSource source = new CancellationTokenSource();

        public void cancel() {
            source.cancel();
        }
    }

    private final Context context;
    private final FusedLocationProviderClient client;

    public LocationProvider(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.client = LocationServices.getFusedLocationProviderClient(this.context);
    }

    public boolean hasPermission() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isMock(@Nullable Location location) {
        if (location == null) return false;
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? location.isMock()
                : location.isFromMockProvider();
    }

    /** Requests one high-accuracy fix. Returns null (and calls onFailure) without permission. */
    @Nullable
    @SuppressWarnings("MissingPermission") // checked by hasPermission()
    public Request getCurrent(@NonNull Callback callback) {
        if (!hasPermission()) {
            callback.onFailure(new SecurityException("Location permission not granted"));
            return null;
        }
        Request request = new Request();
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, request.source.getToken())
                .addOnSuccessListener(callback::onLocation)
                .addOnFailureListener(callback::onFailure);
        return request;
    }
}
