package com.uniguard.ptt_app.app;

import android.app.Activity;
import android.util.Log;
import android.widget.Toast;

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
 * Google Play flexible in-app updates. The host activity forwards {@link #onResume()},
 * {@link #onPause()} and {@link #onActivityResult(int, int)}.
 */
class AppUpdateController {
    private static final String TAG = "AppUpdateController";
    private static final int UPDATE_REQUEST_CODE = 999;

    private final Activity activity;
    private AppUpdateManager manager;

    private final InstallStateUpdatedListener listener;

    AppUpdateController(@NonNull Activity activity) {
        this.activity = activity;
        this.listener = state -> {
            if (state.installStatus() == InstallStatus.DOWNLOADED) {
                Toast.makeText(activity, R.string.update_downloaded, Toast.LENGTH_LONG).show();
                manager.completeUpdate();
            }
        };
    }

    /** Checks Play for an update and starts the flexible flow if there is one. */
    void check() {
        manager = AppUpdateManagerFactory.create(activity);
        manager.getAppUpdateInfo()
                .addOnSuccessListener(info -> {
                    if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                            && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                        try {
                            manager.startUpdateFlowForResult(info, activity,
                                    AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE), UPDATE_REQUEST_CODE);
                            Log.d(TAG, "App update available, starting flexible update");
                        } catch (Exception e) {
                            Log.e(TAG, "Failed to start update flow", e);
                        }
                    }
                })
                .addOnFailureListener(e -> Log.e(TAG, "Failed to check app update", e));
    }

    void onResume() {
        if (manager != null) manager.registerListener(listener);
    }

    void onPause() {
        if (manager != null) manager.unregisterListener(listener);
    }

    void onActivityResult(int requestCode, int resultCode) {
        if (requestCode == UPDATE_REQUEST_CODE && resultCode != Activity.RESULT_OK) {
            Log.w(TAG, "Update canceled or failed with result code: " + resultCode);
        }
    }
}
