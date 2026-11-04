package com.uniguard.ptt_app.location;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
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
 * Reports the device position to the backend: once on start, then every {@link #INTERVAL_MS}.
 * Each tick takes a single fix, drops it if the device is not logged in or the fix is mocked,
 * and only sends it if it moved more than {@link PositionGate#MIN_DISTANCE_METERS}.
 */
public class LocationTracker {
    private static final String TAG = "LocationTracker";
    static final long INTERVAL_MS = 5 * 60 * 1000L;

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

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            requestFix();
            handler.postDelayed(this, INTERVAL_MS);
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
        boolean send = PositionGate.shouldSend(
                last == null ? null : last.getLatitude(),
                last == null ? null : last.getLongitude(),
                location.getLatitude(), location.getLongitude());
        if (!send) {
            return;
        }

        PreferenceLocationHelper.saveLocation(context, location.getLatitude(), location.getLongitude());
        repository.updatePosition(
                new PositionRequest(String.valueOf(location.getLatitude()), String.valueOf(location.getLongitude())),
                new ApiCallback<PositionResponse>() {
                    @Override
                    public void onSuccess(@NonNull PositionResponse response) {
                        Log.d(TAG, "Position sent: " + response.getMessage());
                    }

                    @Override
                    public void onError(@NonNull ApiError error) {
                        Log.e(TAG, "Failed to send position: " + error.getMessage());
                    }
                });
    }
}
