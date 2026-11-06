package com.uniguard.ptt_app.session;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.preference.PreferenceManager;

import java.util.concurrent.atomic.AtomicBoolean;

import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.db.DatabaseCertificate;
import com.uniguard.ptt_app.db.MumlaSQLiteDatabase;
import com.uniguard.ptt_app.login.LoginActivity;
import com.uniguard.ptt_app.service.MumlaService;
import com.uniguard.ptt_app.location.TrackingController;

/**
 * The one place that knows how to end a session: used by an explicit logout and when the
 * server rejects the token (HTTP 401). A logout wipes the cached servers and certificates; an
 * expired session keeps them and tells the user with a notification.
 */
public final class SessionManager {
    private static final AtomicBoolean EXPIRING = new AtomicBoolean(false);
    private static final String EXPIRED_CHANNEL_ID = "session_expired";
    private static final int EXPIRED_NOTIFICATION_ID = 3;

    private SessionManager() {
    }

    /** Wipes credentials, cached servers and certificates, and stops the background services. */
    public static void clearSession(@NonNull Context context) {
        clearSession(context, true);
    }

    /**
     * Ends the session and stops the background services.
     *
     * @param wipeData whether to also delete the cached servers and certificates. An expired
     *                 session keeps them, so signing in again is quick and voice works right away.
     */
    private static void clearSession(@NonNull Context context, boolean wipeData) {
        Context app = context.getApplicationContext();

        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(app);
        preferences.edit()
                .putBoolean(Constants.PREF_IS_LOGIN, false)
                .remove(Constants.PREF_TOKEN)
                .remove(Constants.PREF_REFRESH_TOKEN)
                .apply();

        if (wipeData) {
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
        }

        app.stopService(new Intent(app, MumlaService.class));
        TrackingController.stop(app);
    }

    /** Opens the login screen on a clean back stack. */
    public static void showLogin(@NonNull Context context) {
        context.startActivity(loginIntent(context));
    }

    private static Intent loginIntent(Context context) {
        Intent intent = new Intent(context, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return intent;
    }

    /**
     * Tells the user the session ended and location sharing stopped. A background app cannot
     * always open the login screen by itself, so this notification is the reliable way to reach
     * the user. It stays until they tap it or the login screen opens ({@link #cancelExpiredNotice}).
     */
    private static void showExpiredNotice(@NonNull Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(new NotificationChannel(EXPIRED_CHANNEL_ID,
                    context.getString(R.string.session_expired_channel), NotificationManager.IMPORTANCE_HIGH));
        }
        PendingIntent open = PendingIntent.getActivity(context, 0, loginIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new NotificationCompat.Builder(context, EXPIRED_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_launcher)
                .setContentTitle(context.getString(R.string.session_expired_title))
                .setContentText(context.getString(R.string.session_expired_text))
                .setStyle(new NotificationCompat.BigTextStyle()
                        .bigText(context.getString(R.string.session_expired_text)))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setOngoing(true) // cannot be swiped away by accident
                .build();
        try {
            manager.notify(EXPIRED_NOTIFICATION_ID, notification);
        } catch (SecurityException e) {
            // Notifications are not allowed; nothing else we can do.
        }
    }

    /** Removes the session-expired notice; called when the login screen is shown. */
    public static void cancelExpiredNotice(@NonNull Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(EXPIRED_NOTIFICATION_ID);
        }
    }

    /**
     * Called (from any thread) when an authenticated request got a 401. Ends the session once,
     * even if several requests fail at the same time.
     */
    public static void onUnauthorized(@NonNull Context context) {
        Context app = context.getApplicationContext();
        // A late 401 (e.g. a request that was still in flight when the user logged out) must not
        // announce an expired session: there is no session left.
        if (!PreferenceManager.getDefaultSharedPreferences(app).getBoolean(Constants.PREF_IS_LOGIN, false)) {
            return;
        }
        if (!EXPIRING.compareAndSet(false, true)) {
            return;
        }
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                clearSession(app, false);
                showExpiredNotice(app);
                try {
                    showLogin(app); // works while the app is in front; may be blocked in the background
                } catch (RuntimeException e) {
                    // The notification above covers it.
                }
            } finally {
                EXPIRING.set(false);
            }
        });
    }
}
