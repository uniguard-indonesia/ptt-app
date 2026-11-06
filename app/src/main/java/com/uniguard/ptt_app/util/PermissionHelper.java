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

    /** Background ("all the time") location is a separate permission from Android 10; before that it is implied. */
    public static boolean hasBackgroundLocation(@NonNull Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || has(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION);
    }

    public interface Callback {
        /** @param locationGranted whether a location permission is now held */
        void onResult(boolean locationGranted);
    }

    /**
     * Asks for location, notifications and background location, each behind its own explanation
     * dialog whose button opens the system request straight away:
     * <ol>
     *   <li>Location (fine and coarse together).</li>
     *   <li>Notifications (Android 13+): the ongoing "sharing" notice and the signed-out notice.</li>
     *   <li>"Allow all the time". From Android 11 the system sends the user to the app's settings
     *       page for that, from Android 10 it shows a dialog with the "all the time" option.</li>
     * </ol>
     * Offers the app settings when the user has permanently refused location. The notification and
     * background steps are offered once per app start, so they remind without nagging on every screen.
     * <p>Create it in {@code onCreate}: the launchers must be registered before the activity starts.
     */
    public static final class LocationRequester {
        /** Only nag about the settings screen once per process, not on every screen. */
        private static boolean settingsPromptShown;
        private static boolean notificationPromptShown;
        private static boolean backgroundPromptShown;

        private final ComponentActivity activity;
        private final ActivityResultLauncher<String[]> locationLauncher;
        private final ActivityResultLauncher<String> notificationLauncher;
        private final ActivityResultLauncher<String> backgroundLauncher;
        private Callback callback;

        public LocationRequester(@NonNull ComponentActivity activity) {
            this.activity = activity;
            this.locationLauncher = activity.registerForActivityResult(
                    new ActivityResultContracts.RequestMultiplePermissions(), result -> onLocationResult());
            this.notificationLauncher = activity.registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(), granted -> askBackgroundLocation());
            this.backgroundLauncher = activity.registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(), granted -> finish());
        }

        public void request(@NonNull Callback callback) {
            this.callback = callback;
            if (hasLocation(activity)) {
                askNotifications();
                return;
            }
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.permission_location_title)
                    .setMessage(R.string.permission_location_rationale)
                    .setPositiveButton(R.string.permission_continue, (d, w) -> locationLauncher.launch(
                            new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION}))
                    .setNegativeButton(android.R.string.cancel, (d, w) -> finish())
                    .setCancelable(false)
                    .show();
        }

        private void onLocationResult() {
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
            if (granted) {
                askNotifications();
            } else {
                finish();
            }
        }

        /** Second step: the notification permission (a runtime permission from Android 13). */
        private void askNotifications() {
            if (hasNotifications(activity) || notificationPromptShown) {
                askBackgroundLocation();
                return;
            }
            notificationPromptShown = true;
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.permission_notifications_title)
                    .setMessage(R.string.permission_notifications_message)
                    .setPositiveButton(R.string.permission_continue,
                            (d, w) -> notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS))
                    .setNegativeButton(R.string.permission_not_now, (d, w) -> askBackgroundLocation())
                    .setCancelable(false)
                    .show();
        }

        /** Third step: "Allow all the time", needed to keep sharing while the app is not open. */
        private void askBackgroundLocation() {
            if (!hasLocation(activity) || hasBackgroundLocation(activity) || backgroundPromptShown) {
                finish();
                return;
            }
            backgroundPromptShown = true;
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.permission_location_title)
                    .setMessage(R.string.permission_background_message)
                    .setPositiveButton(R.string.permission_continue,
                            (d, w) -> backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                    .setNegativeButton(R.string.permission_not_now, (d, w) -> finish())
                    .setCancelable(false)
                    .show();
        }

        private void finish() {
            if (callback != null) {
                callback.onResult(hasLocation(activity));
            }
        }
    }
}
