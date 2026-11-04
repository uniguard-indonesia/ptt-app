package com.uniguard.ptt_app.app.viewmodel;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.uniguard.ptt_app.data.models.response.LogoutResponse;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.repository.UserRepository;
import com.uniguard.ptt_app.util.Event;

/**
 * Tells the backend the user is signing out. Local clean-up must happen whatever the outcome
 * (a failed call must not trap the user in a session), so both results end in {@link #getFinished()}.
 */
public class LogoutViewModel extends ViewModel {
    private final UserRepository userRepository = new UserRepository();
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Boolean>> finished = new MutableLiveData<>();

    @NonNull public LiveData<Boolean> isLoading() { return loading; }

    /** Fired once the call ended; the value says whether the server confirmed the logout. */
    @NonNull public LiveData<Event<Boolean>> getFinished() { return finished; }

    public void logout() {
        if (Boolean.TRUE.equals(loading.getValue())) {
            return;
        }
        loading.setValue(true);
        userRepository.logout(new ApiCallback<LogoutResponse>() {
            @Override
            public void onSuccess(@NonNull LogoutResponse result) {
                loading.setValue(false);
                finished.setValue(new Event<>(true));
            }

            @Override
            public void onError(@NonNull ApiError error) {
                loading.setValue(false);
                finished.setValue(new Event<>(false));
            }
        });
    }
}
