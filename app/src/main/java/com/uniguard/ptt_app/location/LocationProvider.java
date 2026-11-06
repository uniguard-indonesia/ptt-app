package com.uniguard.ptt_app.location;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;
import androidx.core.os.CancellationSignal;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

/**
 * The one wrapper used for one-shot fixes. It uses Google's fused provider and falls back to the
 * platform {@link LocationManager} (GPS, then network) on devices without Google Play services,
 * which some rugged and PTT handsets ship without.
 */
public class LocationProvider {

    public interface Callback {
        /** @param location the fix, or null if none is available right now */
        void onLocation(@Nullable Location location);

        void onFailure(@NonNull Exception e);
    }

    /** Handle to cancel a pending request (e.g. when the screen goes away). */
    public static final class Request {
        private final CancellationTokenSource source = new CancellationTokenSource();
        private final CancellationSignal platformSignal = new CancellationSignal();

        public void cancel() {
            source.cancel();
            platformSignal.cancel();
        }
    }

    private final Context context;
    @Nullable
    private FusedLocationProviderClient client;

    public LocationProvider(@NonNull Context context) {
        this.context = context.getApplicationContext();
    }

    /** Whether Google Play services (needed for fused location and Google Maps) is usable here. */
    public static boolean isGoogleServicesAvailable(@NonNull Context context) {
        return GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
                == ConnectionResult.SUCCESS;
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
        if (!isGoogleServicesAvailable(context)) {
            requestFromPlatform(request, callback);
            return request;
        }
        if (client == null) {
            client = LocationServices.getFusedLocationProviderClient(context);
        }
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, request.source.getToken())
                .addOnSuccessListener(callback::onLocation)
                .addOnFailureListener(e -> {
                    if (request.source.getToken().isCancellationRequested()) {
                        return;
                    }
                    requestFromPlatform(request, callback); // fused failed: try the platform providers
                });
        return request;
    }

    /** GPS first; if it gives nothing, the network provider. */
    @SuppressWarnings("MissingPermission") // checked by hasPermission()
    private void requestFromPlatform(@NonNull Request request, @NonNull Callback callback) {
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) {
            callback.onFailure(new IllegalStateException("No location service"));
            return;
        }
        String first = firstEnabledProvider(manager, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER);
        if (first == null) {
            callback.onFailure(new IllegalStateException("No location provider is enabled"));
            return;
        }
        LocationManagerCompat.getCurrentLocation(manager, first, request.platformSignal,
                ContextCompat.getMainExecutor(context), location -> {
                    if (location != null || !LocationManager.GPS_PROVIDER.equals(first)
                            || !isEnabled(manager, LocationManager.NETWORK_PROVIDER)) {
                        callback.onLocation(location);
                        return;
                    }
                    LocationManagerCompat.getCurrentLocation(manager, LocationManager.NETWORK_PROVIDER,
                            request.platformSignal, ContextCompat.getMainExecutor(context), callback::onLocation);
                });
    }

    @Nullable
    private static String firstEnabledProvider(LocationManager manager, String... providers) {
        for (String provider : providers) {
            if (isEnabled(manager, provider)) return provider;
        }
        return null;
    }

    private static boolean isEnabled(LocationManager manager, String provider) {
        try {
            return manager.isProviderEnabled(provider);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
