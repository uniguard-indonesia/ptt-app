package com.uniguard.ptt_app.util;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniguard.ptt_app.R;

/**
 * Asks the user to exempt the app from battery optimization, which otherwise delays or kills the
 * background location reporting and the voice connection on many phones.
 */
public final class BatteryOptimization {
    private static final String PREF_ASK_COUNT = "prefBatteryOptimizationAsked";
    /** The user is asked at most this many times (one per app start), so it never turns into nagging. */
    private static final int MAX_ASKS = 3;

    private BatteryOptimization() {
    }

    public static boolean isIgnoring(@NonNull Context context) {
        PowerManager pm = context.getSystemService(PowerManager.class);
        return pm == null || pm.isIgnoringBatteryOptimizations(context.getPackageName());
    }

    /** Explains why and opens the system request, unless already exempt or asked too often. */
    public static void askIfNeeded(@NonNull AppCompatActivity activity) {
        if (isIgnoring(activity) || activity.isFinishing()) {
            return;
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        int asked = prefs.getInt(PREF_ASK_COUNT, 0);
        if (asked >= MAX_ASKS) {
            return;
        }
        prefs.edit().putInt(PREF_ASK_COUNT, asked + 1).apply();

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.battery_optimization_title)
                .setMessage(R.string.battery_optimization_message)
                .setPositiveButton(R.string.battery_optimization_allow, (d, w) -> request(activity))
                .setNegativeButton(R.string.battery_optimization_later, null)
                .show();
    }

    @SuppressLint("BatteryLife") // Reporting the position in the background is the app's core function.
    private static void request(@NonNull Context context) {
        try {
            context.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + context.getPackageName())));
        } catch (ActivityNotFoundException e) {
            // Some phones lack the direct request: fall back to the list of optimized apps.
            try {
                context.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (ActivityNotFoundException ignored) {
                // Nothing to open on this device.
            }
        }
    }
}
