package com.uniguard.ptt_app.servers.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.preference.PreferenceManager;

import java.util.List;

import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.repository.CertificateRepository;
import com.uniguard.ptt_app.repository.ServerRepository;
import com.uniguard.ptt_app.servers.ServerSyncer;
import com.uniguard.ptt_app.util.AppExecutors;
import com.uniguard.ptt_app.util.Event;

/** Server refresh and certificate re-download for the server list screen. */
public class ServerListViewModel extends AndroidViewModel {
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> serversChanged = new MutableLiveData<>();

    private final ServerRepository serverRepository = new ServerRepository();
    private final CertificateRepository certificateRepository;

    public ServerListViewModel(@NonNull Application application) {
        super(application);
        certificateRepository = new CertificateRepository(application);
    }

    @NonNull public LiveData<Boolean> isLoading() { return loading; }

    /** A user-facing message to show once (toast). */
    @NonNull public LiveData<Event<String>> getMessage() { return message; }

    /** Fired when the local server list changed and the screen should reload it. */
    @NonNull public LiveData<Event<Boolean>> getServersChanged() { return serversChanged; }

    private boolean busy() {
        return Boolean.TRUE.equals(loading.getValue());
    }

    private String email() {
        return PreferenceManager.getDefaultSharedPreferences(getApplication())
                .getString(Constants.PREF_EMAIL, "");
    }

    private boolean hasToken() {
        return PreferenceManager.getDefaultSharedPreferences(getApplication())
                .getString(Constants.PREF_TOKEN, null) != null;
    }

    private void say(int resId, Object... args) {
        message.setValue(new Event<>(getApplication().getString(resId, args)));
    }

    public void refreshServers() {
        if (busy()) return;
        if (!hasToken()) {
            say(R.string.error_token_missing);
            return;
        }
        loading.setValue(true);
        String email = email();

        serverRepository.getServers(new ApiCallback<List<ServerApi>>() {
            @Override
            public void onSuccess(@NonNull List<ServerApi> servers) {
                AppExecutors.get().io().execute(() -> {
                    RuntimeException failure = null;
                    try {
                        ServerSyncer.sync(getApplication(), servers, email);
                    } catch (RuntimeException e) {
                        failure = e;
                    }
                    RuntimeException f = failure;
                    AppExecutors.get().main().execute(() -> {
                        loading.setValue(false);
                        if (f == null) {
                            serversChanged.setValue(new Event<>(true));
                            say(R.string.servers_refreshed);
                        } else {
                            say(R.string.servers_refresh_failed, f.getMessage());
                        }
                    });
                });
            }

            @Override
            public void onError(@NonNull ApiError error) {
                loading.setValue(false);
                if (!error.isUnauthorized()) { // 401 is handled globally (back to login)
                    say(R.string.servers_refresh_failed, error.getMessage());
                }
            }
        });
    }

    /** Downloads the certificate again; the current one is replaced only if that succeeds. */
    public void redownloadCertificate() {
        if (busy()) return;
        if (!hasToken()) {
            say(R.string.error_token_missing);
            return;
        }
        loading.setValue(true);

        AppExecutors.get().io().execute(() -> {
            Exception failure = null;
            try {
                certificateRepository.replaceAll(certificateRepository.download());
            } catch (Exception e) {
                failure = e;
            }
            Exception f = failure;
            AppExecutors.get().main().execute(() -> {
                loading.setValue(false);
                if (f == null) {
                    say(R.string.certificate_redownloaded);
                } else if (!(f instanceof ApiError && ((ApiError) f).isUnauthorized())) {
                    say(R.string.certificate_redownload_failed);
                }
            });
        });
    }
}
