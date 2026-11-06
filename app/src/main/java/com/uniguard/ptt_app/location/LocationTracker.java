package com.uniguard.ptt_app.location;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.data.models.request.PositionRequest;
import com.uniguard.ptt_app.data.models.response.PositionResponse;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.repository.PositionRepository;
import com.uniguard.ptt_app.util.PreferenceLocationHelper;

/**
 * Reports the device position to the backend: once on start, then on every tick. A tick takes a
 * single fix and drops it if the device is not logged in or the fix is mocked. See
 * {@link PositionGate} for when a fix is sent. Ticks come every {@link #IDLE_INTERVAL_MS} and
 * every {@link #MOVING_INTERVAL_MS} after the device moved.
 * <p>A position counts as reported only once the server accepted it, so a failed send is retried.
 */
public class LocationTracker {
    private static final String TAG = "LocationTracker";
    /** How often a fix is taken while the device stands still. */
    static final long IDLE_INTERVAL_MS = 5 * 60 * 1000L;
    /** How soon the next fix is taken after the device moved, or after a failed send. */
    static final long MOVING_INTERVAL_MS = PositionGate.MIN_MOVING_INTERVAL_MS;

    public interface Listener {
        void onMockLocationDetected();
    }

    private final Context context;
    private final SharedPreferences preferences;
    private final LocationProvider provider;
    private final PositionRepository repository = new PositionRepository();
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private LocationProvider.Request pending;
    private boolean running;
    /** When the server last accepted a position (elapsed realtime); 0: none since the tracker started. */
    private long lastSentAt;
    private boolean sending;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            requestFix();
            handler.postDelayed(this, IDLE_INTERVAL_MS);
        }
    };

    public LocationTracker(@NonNull Context context, @NonNull Listener listener) {
        this.context = context.getApplicationContext();
        this.preferences = PreferenceManager.getDefaultSharedPreferences(this.context);
        this.provider = new LocationProvider(this.context);
        this.listener = listener;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        lastSentAt = 0;
        handler.post(tick);
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(tick);
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
    }

    private void requestFix() {
        if (!provider.hasPermission()) {
            return;
        }
        if (pending != null) {
            pending.cancel();
        }
        pending = provider.getCurrent(new LocationProvider.Callback() {
            @Override
            public void onLocation(Location location) {
                if (location != null) {
                    handleLocation(location);
                }
            }

            @Override
            public void onFailure(@NonNull Exception e) {
                Log.e(TAG, "Failed to get location: " + e.getMessage());
            }
        });
    }

    private void handleLocation(@NonNull Location location) {
        if (!preferences.getBoolean(Constants.PREF_IS_LOGIN, false)) {
            return;
        }
        if (LocationProvider.isMock(location)) {
            listener.onMockLocationDetected();
            return;
        }

        Location last = PreferenceLocationHelper.getLocationOrNull(context);
        if (sending) {
            return; // the previous report is still on its way
        }
        long now = SystemClock.elapsedRealtime();
        Double lastLat = last == null ? null : last.getLatitude();
        Double lastLon = last == null ? null : last.getLongitude();
        boolean moved = PositionGate.hasMoved(lastLat, lastLon, location.getLatitude(), location.getLongitude());
        if (moved) {
            scheduleNextTick(MOVING_INTERVAL_MS); // keep following a moving device closely
        }
        boolean send = PositionGate.shouldSend(lastLat, lastLon,
                location.getLatitude(), location.getLongitude(),
                lastSentAt == 0 ? Long.MAX_VALUE : now - lastSentAt);
        if (!send) {
            return;
        }

        sending = true;
        repository.updatePosition(
                new PositionRequest(String.valueOf(location.getLatitude()), String.valueOf(location.getLongitude())),
                new ApiCallback<PositionResponse>() {
                    @Override
                    public void onSuccess(@NonNull PositionResponse response) {
                        sending = false;
                        lastSentAt = SystemClock.elapsedRealtime();
                        PreferenceLocationHelper.saveLocation(context, location.getLatitude(), location.getLongitude());
                        Log.d(TAG, "Position sent: " + response.getMessage());
                    }

                    @Override
                    public void onError(@NonNull ApiError error) {
                        sending = false;
                        scheduleNextTick(MOVING_INTERVAL_MS); // try again soon, nothing was saved
                        Log.e(TAG, "Failed to send position: " + error.getMessage());
                    }
                });
    }

    /** Replaces the pending tick with one after {@code delayMs}; no-op once stopped. */
    private void scheduleNextTick(long delayMs) {
        if (!running) {
            return;
        }
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, delayMs);
    }
}
