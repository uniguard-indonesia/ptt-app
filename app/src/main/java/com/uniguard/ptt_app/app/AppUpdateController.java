package com.uniguard.ptt_app.app;

import android.app.Activity;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;

import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.appupdate.AppUpdateOptions;
import com.google.android.play.core.install.InstallStateUpdatedListener;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.InstallStatus;
import com.google.android.play.core.install.model.UpdateAvailability;

import com.uniguard.ptt_app.R;

/**
 * Google Play flexible in-app updates. Create it in {@code onCreate} (the result launcher must be
 * registered before the activity starts), call {@link #check()}, and forward {@link #onResume()}
 * and {@link #onPause()}. Used by the login and main screens.
 */
public class AppUpdateController {
    private static final String TAG = "AppUpdateController";

    private final ComponentActivity activity;
    private final ActivityResultLauncher<IntentSenderRequest> updateLauncher;
    private AppUpdateManager manager;

    private final InstallStateUpdatedListener listener;

    public AppUpdateController(@NonNull ComponentActivity activity) {
        this.activity = activity;
        this.updateLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                    if (result.getResultCode() != Activity.RESULT_OK) {
                        Log.w(TAG, "Update canceled or failed with result code: " + result.getResultCode());
                    }
                });
        this.listener = state -> {
            if (state.installStatus() == InstallStatus.DOWNLOADED) {
                Toast.makeText(activity, R.string.update_downloaded, Toast.LENGTH_LONG).show();
                manager.completeUpdate();
            }
        };
    }

    /** Checks Play for an update and starts the flexible flow if there is one. */
    public void check() {
        manager = AppUpdateManagerFactory.create(activity);
        manager.getAppUpdateInfo()
                .addOnSuccessListener(info -> {
                    if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                            && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                        try {
                            manager.startUpdateFlowForResult(info, updateLauncher,
                                    AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE));
                            Log.d(TAG, "App update available, starting flexible update");
                        } catch (Exception e) {
                            Log.e(TAG, "Failed to start update flow", e);
                        }
                    }
                })
                .addOnFailureListener(e -> Log.e(TAG, "Failed to check app update", e));
    }

    public void onResume() {
        if (manager != null) manager.registerListener(listener);
    }

    public void onPause() {
        if (manager != null) manager.unregisterListener(listener);
    }
}
