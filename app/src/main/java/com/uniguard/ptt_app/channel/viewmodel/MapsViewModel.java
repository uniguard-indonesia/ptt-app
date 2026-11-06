package com.uniguard.ptt_app.channel.viewmodel;

import android.app.Application;
import android.content.SharedPreferences;
import android.location.Location;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.preference.PreferenceManager;

import com.google.android.gms.maps.GoogleMap;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.User;
import com.uniguard.ptt_app.data.models.request.PositionRequest;
import com.uniguard.ptt_app.data.models.response.DefaultResponse;
import com.uniguard.ptt_app.data.models.response.PositionResponse;
import com.uniguard.ptt_app.location.LocationProvider;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.repository.PositionRepository;
import com.uniguard.ptt_app.util.Event;
import com.uniguard.ptt_app.util.PreferenceLocationHelper;

/** State of the maps tab: other users' positions, own location, loading and the map type. */
public class MapsViewModel extends AndroidViewModel {
    private final PositionRepository repository = new PositionRepository();
    private final LocationProvider locationProvider;
    private final SharedPreferences preferences;

    private final MutableLiveData<List<User>> users = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Location> myLocation = new MutableLiveData<>();
    private final MutableLiveData<Integer> mapType = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();

    private final MutableLiveData<Integer> selectedUserId = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> focusUser = new MutableLiveData<>();

    @Nullable
    private LocationProvider.Request pendingFix;

    public MapsViewModel(@NonNull Application application) {
        super(application);
        locationProvider = new LocationProvider(application);
        preferences = PreferenceManager.getDefaultSharedPreferences(application);
        int saved = preferences.getInt(Constants.MAP_TYPE_PREF, GoogleMap.MAP_TYPE_NORMAL);
        mapType.setValue(saved == GoogleMap.MAP_TYPE_HYBRID ? GoogleMap.MAP_TYPE_HYBRID : GoogleMap.MAP_TYPE_NORMAL);
        myLocation.setValue(PreferenceLocationHelper.getLocationOrNull(application));
    }

    @NonNull public LiveData<List<User>> getUsers() { return users; }
    @NonNull public LiveData<Boolean> isLoading() { return loading; }
    /** Own last known location, or null if unknown. */
    @NonNull public LiveData<Location> getMyLocation() { return myLocation; }
    @NonNull public LiveData<Integer> getMapType() { return mapType; }
    @NonNull public LiveData<Event<String>> getMessage() { return message; }

    /** The user highlighted on the map, or null. */
    @NonNull public LiveData<Integer> getSelectedUserId() { return selectedUserId; }

    /** Fired when the map should move to a user (e.g. picked from the user list). */
    @NonNull public LiveData<Event<Integer>> getFocusUser() { return focusUser; }

    /** The backend user with this e-mail (the Mumble username is the e-mail), or null if not loaded. */
    @Nullable
    public User findUserByEmail(@Nullable String email) {
        List<User> list = users.getValue();
        if (email == null || list == null) return null;
        for (User user : list) {
            if (email.equalsIgnoreCase(user.getEmail())) return user;
        }
        return null;
    }

    /** Highlights a user and asks the map to focus on them. */
    public void selectUser(int userId) {
        selectedUserId.setValue(userId);
        focusUser.setValue(new Event<>(userId));
    }

    public void clearSelection() {
        if (selectedUserId.getValue() != null) {
            selectedUserId.setValue(null);
        }
    }

    private void say(int resId) {
        message.setValue(new Event<>(getApplication().getString(resId)));
    }

    public void toggleMapType() {
        Integer current = mapType.getValue();
        int next = current != null && current == GoogleMap.MAP_TYPE_HYBRID
                ? GoogleMap.MAP_TYPE_NORMAL : GoogleMap.MAP_TYPE_HYBRID;
        preferences.edit().putInt(Constants.MAP_TYPE_PREF, next).apply();
        mapType.setValue(next);
    }

    /** Reloads the other users' positions. */
    public void loadPositions() {
        repository.getPositions(new ApiCallback<DefaultResponse<List<User>>>() {
            @Override
            public void onSuccess(@NonNull DefaultResponse<List<User>> response) {
                List<User> data = response.getData();
                users.setValue(data != null ? data : new ArrayList<>());
                loading.setValue(false);
            }

            @Override
            public void onError(@NonNull ApiError error) {
                loading.setValue(false);
            }
        });
    }

    /** Reloads everyone's position from the server, without sending anything. */
    public void reloadPositions() {
        if (Boolean.TRUE.equals(loading.getValue())) {
            return;
        }
        loading.setValue(true);
        loadPositions();
    }

    /** Takes a fresh fix, reports it (bypassing the distance gate) and reloads the positions. */
    public void uploadLocation() {
        if (Boolean.TRUE.equals(loading.getValue())) {
            return;
        }
        if (!locationProvider.hasPermission()) {
            say(R.string.location_permission_required);
            loadPositions();
            return;
        }
        loading.setValue(true);
        if (pendingFix != null) {
            pendingFix.cancel();
        }
        pendingFix = locationProvider.getCurrent(new LocationProvider.Callback() {
            @Override
            public void onLocation(@Nullable Location location) {
                if (location == null) {
                    reportStoredLocation();
                } else if (LocationProvider.isMock(location)) {
                    say(R.string.maps_mock_location);
                    loading.setValue(false);
                } else {
                    PreferenceLocationHelper.saveLocation(getApplication(), location.getLatitude(), location.getLongitude());
                    myLocation.setValue(location);
                    send(location.getLatitude(), location.getLongitude());
                }
            }

            @Override
            public void onFailure(@NonNull Exception e) {
                reportStoredLocation();
            }
        });
    }

    /** The fresh fix is unavailable: report the last stored location, if there is one. */
    private void reportStoredLocation() {
        Location stored = PreferenceLocationHelper.getLocationOrNull(getApplication());
        if (stored != null) {
            send(stored.getLatitude(), stored.getLongitude());
        } else {
            say(R.string.maps_location_unavailable);
            loadPositions();
        }
    }

    private void send(double latitude, double longitude) {
        repository.updatePosition(
                new PositionRequest(String.valueOf(latitude), String.valueOf(longitude)),
                new ApiCallback<PositionResponse>() {
                    @Override
                    public void onSuccess(@NonNull PositionResponse response) {
                        if (response.getMessage() != null) {
                            message.setValue(new Event<>(response.getMessage()));
                        }
                        loadPositions();
                    }

                    @Override
                    public void onError(@NonNull ApiError error) {
                        loading.setValue(false);
                        if (!error.isUnauthorized()) { // 401 is handled globally (back to login)
                            message.setValue(new Event<>(getApplication().getString(
                                    R.string.maps_position_send_failed, error.getMessage())));
                        }
                    }
                });
    }

    @Override
    protected void onCleared() {
        if (pendingFix != null) {
            pendingFix.cancel();
        }
    }
}
