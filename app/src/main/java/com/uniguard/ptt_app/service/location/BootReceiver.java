package com.uniguard.ptt_app.service.location;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.location.TrackingController;

/**
 * Resumes location reporting after the device restarts or the app is updated, so a worker is
 * tracked again without having to open the app.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        if (preferences.getBoolean(Constants.PREF_IS_LOGIN, false)) {
            TrackingController.start(context);
        }
    }
}
