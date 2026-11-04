package com.uniguard.ptt_app.login.viewmodel;

import android.app.Application;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.preference.PreferenceManager;

import java.util.List;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.data.models.request.LoginRequest;
import com.uniguard.ptt_app.data.models.response.DefaultResponse;
import com.uniguard.ptt_app.data.models.response.LoginResponse;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.repository.CertificateRepository;
import com.uniguard.ptt_app.repository.ServerRepository;
import com.uniguard.ptt_app.repository.UserRepository;
import com.uniguard.ptt_app.servers.ServerSyncer;
import com.uniguard.ptt_app.util.AppExecutors;

/**
 * Runs the login sequence: sign in, download the certificate, sync the server list.
 * A failure in the last two steps does not block login (the user can retry from the server
 * list), but it is reported so the screen can tell them.
 */
public class LoginViewModel extends AndroidViewModel {

    public enum Status { IDLE, LOADING, ERROR, SUCCESS }

    public static final class State {
        public final Status status;
        /** Server message for {@link Status#ERROR}. */
        public final String errorMessage;
        public final boolean certificateFailed;
        public final boolean serversFailed;

        private State(Status status, String errorMessage, boolean certificateFailed, boolean serversFailed) {
            this.status = status;
            this.errorMessage = errorMessage;
            this.certificateFailed = certificateFailed;
            this.serversFailed = serversFailed;
        }

        static State idle() { return new State(Status.IDLE, null, false, false); }
        static State loading() { return new State(Status.LOADING, null, false, false); }
        static State error(String message) { return new State(Status.ERROR, message, false, false); }
        static State success(boolean certificateFailed, boolean serversFailed) {
            return new State(Status.SUCCESS, null, certificateFailed, serversFailed);
        }
    }

    private final MutableLiveData<State> state = new MutableLiveData<>(State.idle());
    private final UserRepository userRepository = new UserRepository();
    private final ServerRepository serverRepository = new ServerRepository();
    private final CertificateRepository certificateRepository;
    private final SharedPreferences preferences;

    private boolean certificateFailed;

    public LoginViewModel(@NonNull Application application) {
        super(application);
        certificateRepository = new CertificateRepository(application);
        preferences = PreferenceManager.getDefaultSharedPreferences(application);
    }

    @NonNull
    public LiveData<State> getState() {
        return state;
    }

    public void login(@NonNull String email, @NonNull String password) {
        State current = state.getValue();
        if (current != null && current.status == Status.LOADING) {
            return;
        }
        state.setValue(State.loading());
        certificateFailed = false;

        userRepository.login(new LoginRequest(email, password), new ApiCallback<DefaultResponse<LoginResponse>>() {
            @Override
            public void onSuccess(@NonNull DefaultResponse<LoginResponse> response) {
                LoginResponse data = response.getData();
                if (data == null) {
                    state.setValue(State.error(response.getMessage()));
                    return;
                }
                preferences.edit()
                        .putBoolean(Constants.PREF_IS_LOGIN, true)
                        .putString(Constants.PREF_TOKEN, data.getAccessToken())
                        .putString(Constants.PREF_REFRESH_TOKEN, data.getRefreshToken())
                        .putString(Constants.PREF_NAME, data.getName())
                        .putString(Constants.PREF_EMAIL, data.getEmail())
                        .apply();
                downloadCertificate(data.getEmail());
            }

            @Override
            public void onError(@NonNull ApiError error) {
                state.setValue(State.error(error.getMessage()));
            }
        });
    }

    private void downloadCertificate(String email) {
        AppExecutors.get().io().execute(() -> {
            // Whoever logs in must not inherit a previous user's certificate.
            certificateRepository.clear();
            try {
                certificateRepository.replaceAll(certificateRepository.download());
            } catch (Exception e) {
                certificateFailed = true;
            }
            AppExecutors.get().main().execute(() -> syncServers(email));
        });
    }

    private void syncServers(String email) {
        serverRepository.getServers(new ApiCallback<List<ServerApi>>() {
            @Override
            public void onSuccess(@NonNull List<ServerApi> servers) {
                AppExecutors.get().io().execute(() -> {
                    boolean failed = false;
                    try {
                        ServerSyncer.sync(getApplication(), servers, email);
                    } catch (RuntimeException e) {
                        failed = true;
                    }
                    State result = State.success(certificateFailed, failed);
                    AppExecutors.get().main().execute(() -> state.setValue(result));
                });
            }

            @Override
            public void onError(@NonNull ApiError error) {
                state.setValue(State.success(certificateFailed, true));
            }
        });
    }
}
