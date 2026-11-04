package com.uniguard.ptt_app.util;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.ptt_app.R;

/** Checks and requests the permissions the location-sharing feature needs, in one place. */
public final class PermissionHelper {
    private PermissionHelper() {
    }

    /** Fine or coarse location is enough to share a position. */
    public static boolean hasLocation(@NonNull Context context) {
        return has(context, Manifest.permission.ACCESS_FINE_LOCATION)
                || has(context, Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    /** Notifications need a runtime permission from Android 13. */
    public static boolean hasNotifications(@NonNull Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || has(context, Manifest.permission.POST_NOTIFICATIONS);
    }

    private static boolean has(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    public interface Callback {
        /** @param locationGranted whether a location permission is now held */
        void onResult(boolean locationGranted);
    }

    /**
     * Asks for location (fine and coarse together) and notifications. Explains why first when
     * Android says it should, and offers the app settings when the user has permanently said no.
     * <p>Create it in {@code onCreate}: the launcher must be registered before the activity starts.
     */
    public static final class LocationRequester {
        /** Only nag about the settings screen once per process, not on every screen. */
        private static boolean settingsPromptShown;

        private final ComponentActivity activity;
        private final ActivityResultLauncher<String[]> launcher;
        private Callback callback;

        public LocationRequester(@NonNull ComponentActivity activity) {
            this.activity = activity;
            this.launcher = activity.registerForActivityResult(
                    new ActivityResultContracts.RequestMultiplePermissions(), result -> onResult());
        }

        public void request(@NonNull Callback callback) {
            this.callback = callback;
            if (hasLocation(activity) && hasNotifications(activity)) {
                callback.onResult(true);
                return;
            }
            if (!hasLocation(activity) && ActivityCompat.shouldShowRequestPermissionRationale(
                    activity, Manifest.permission.ACCESS_FINE_LOCATION)) {
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.permission_location_title)
                        .setMessage(R.string.permission_location_rationale)
                        .setPositiveButton(android.R.string.ok, (d, w) -> launch())
                        .setNegativeButton(android.R.string.cancel, (d, w) -> callback.onResult(false))
                        .setCancelable(false)
                        .show();
            } else {
                launch();
            }
        }

        private void launch() {
            List<String> missing = new ArrayList<>();
            if (!hasLocation(activity)) {
                missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
                missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            }
            if (!hasNotifications(activity)) {
                missing.add(Manifest.permission.POST_NOTIFICATIONS);
            }
            if (missing.isEmpty()) {
                onResult();
            } else {
                launcher.launch(missing.toArray(new String[0]));
            }
        }

        private void onResult() {
            boolean granted = hasLocation(activity);
            boolean permanentlyDenied = !granted && !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity, Manifest.permission.ACCESS_FINE_LOCATION);
            if (permanentlyDenied && !settingsPromptShown) {
                settingsPromptShown = true;
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.permission_location_title)
                        .setMessage(R.string.permission_location_settings)
                        .setPositiveButton(R.string.permission_open_settings, (d, w) -> activity.startActivity(
                                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", activity.getPackageName(), null))))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
            if (callback != null) {
                callback.onResult(granted);
            }
        }
    }
}
