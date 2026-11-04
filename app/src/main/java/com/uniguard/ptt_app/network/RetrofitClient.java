package com.uniguard.ptt_app.network;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import com.uniguard.ptt_app.BuildConfig;
import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.app.MumlaApplication;
import com.uniguard.ptt_app.data.APIService;
import com.uniguard.ptt_app.session.SessionManager;

/** Holds the single shared HTTP client and API service. */
public final class RetrofitClient {
    private static final long TIMEOUT_SECONDS = 30;

    private static volatile OkHttpClient httpClient;
    private static volatile Retrofit retrofit;
    private static volatile APIService api;

    private RetrofitClient() {
    }

    @NonNull
    public static APIService getApi() {
        APIService result = api;
        if (result == null) {
            synchronized (RetrofitClient.class) {
                result = api;
                if (result == null) {
                    result = getClient().create(APIService.class);
                    api = result;
                }
            }
        }
        return result;
    }

    @NonNull
    public static Retrofit getClient() {
        Retrofit result = retrofit;
        if (result == null) {
            synchronized (RetrofitClient.class) {
                result = retrofit;
                if (result == null) {
                    result = new Retrofit.Builder()
                            .baseUrl(Constants.API_URL)
                            .addConverterFactory(GsonConverterFactory.create())
                            .client(getHttpClient())
                            .build();
                    retrofit = result;
                }
            }
        }
        return result;
    }

    /** The shared client, for callers that need streaming access (e.g. certificate download). */
    @NonNull
    public static OkHttpClient getHttpClient() {
        OkHttpClient result = httpClient;
        if (result == null) {
            synchronized (RetrofitClient.class) {
                result = httpClient;
                if (result == null) {
                    result = buildHttpClient();
                    httpClient = result;
                }
            }
        }
        return result;
    }

    private static OkHttpClient buildHttpClient() {
        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.redactHeader("Authorization");
        // BASIC (method, URL, status) only: bodies would contain passwords and tokens.
        logging.setLevel(BuildConfig.DEBUG
                ? HttpLoggingInterceptor.Level.BASIC
                : HttpLoggingInterceptor.Level.NONE);

        AuthInterceptor auth = new AuthInterceptor(
                () -> {
                    MumlaApplication app = MumlaApplication.getInstance();
                    return app == null ? null : PreferenceManager.getDefaultSharedPreferences(app)
                            .getString(Constants.PREF_TOKEN, null);
                },
                () -> {
                    MumlaApplication app = MumlaApplication.getInstance();
                    if (app != null) {
                        SessionManager.onUnauthorized(app);
                    }
                });

        return new OkHttpClient.Builder()
                .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                        .header("Accept", "application/json")
                        .build()))
                .addInterceptor(auth)
                .addInterceptor(logging)
                .build();
    }
}
