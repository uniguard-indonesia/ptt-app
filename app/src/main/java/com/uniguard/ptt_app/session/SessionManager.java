package com.uniguard.ptt_app.session;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import java.util.concurrent.atomic.AtomicBoolean;

import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.db.DatabaseCertificate;
import com.uniguard.ptt_app.db.MumlaSQLiteDatabase;
import com.uniguard.ptt_app.login.LoginActivity;
import com.uniguard.ptt_app.service.MumlaService;
import com.uniguard.ptt_app.service.location.LocationService;

/**
 * The one place that knows how to end a session: used by an explicit logout and when the
 * server rejects the token (HTTP 401).
 */
public final class SessionManager {
    private static final AtomicBoolean EXPIRING = new AtomicBoolean(false);

    private SessionManager() {
    }

    /** Wipes credentials, cached servers and certificates, and stops the background services. */
    public static void clearSession(@NonNull Context context) {
        Context app = context.getApplicationContext();

        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(app);
        preferences.edit()
                .putBoolean(Constants.PREF_IS_LOGIN, false)
                .remove(Constants.PREF_TOKEN)
                .remove(Constants.PREF_REFRESH_TOKEN)
                .apply();

        MumlaSQLiteDatabase db = new MumlaSQLiteDatabase(app);
        try {
            for (Server server : db.getServers()) {
                db.removeServer(server);
            }
            for (DatabaseCertificate certificate : db.getCertificates()) {
                db.removeCertificate(certificate.getId());
            }
        } finally {
            db.close();
        }

        app.stopService(new Intent(app, MumlaService.class));
        app.stopService(new Intent(app, LocationService.class));
    }

    /** Opens the login screen on a clean back stack. */
    public static void showLogin(@NonNull Context context) {
        Intent intent = new Intent(context, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
    }

    /**
     * Called (from any thread) when an authenticated request got a 401. Ends the session once,
     * even if several requests fail at the same time.
     */
    public static void onUnauthorized(@NonNull Context context) {
        if (!EXPIRING.compareAndSet(false, true)) {
            return;
        }
        Context app = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                clearSession(app);
                showLogin(app);
            } finally {
                EXPIRING.set(false);
            }
        });
    }
}
