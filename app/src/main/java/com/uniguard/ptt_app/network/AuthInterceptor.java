package com.uniguard.ptt_app.network;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Adds the bearer token to every request and reports 401s on authenticated requests.
 * Requests marked with {@link #NO_AUTH_HEADER} (e.g. login) are sent without a token and
 * their 401s are not treated as an expired session.
 */
public final class AuthInterceptor implements Interceptor {
    public static final String NO_AUTH_HEADER = "No-Auth";

    public interface TokenProvider {
        @Nullable
        String getToken();
    }

    public interface UnauthorizedListener {
        void onUnauthorized();
    }

    private final TokenProvider tokenProvider;
    private final UnauthorizedListener listener;

    public AuthInterceptor(@NonNull TokenProvider tokenProvider, @NonNull UnauthorizedListener listener) {
        this.tokenProvider = tokenProvider;
        this.listener = listener;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();

        if (request.header(NO_AUTH_HEADER) != null) {
            return chain.proceed(request.newBuilder().removeHeader(NO_AUTH_HEADER).build());
        }

        String token = tokenProvider.getToken();
        if (token != null && request.header("Authorization") == null) {
            request = request.newBuilder().header("Authorization", "Bearer " + token).build();
        }

        Response response = chain.proceed(request);
        if (response.code() == 401 && request.header("Authorization") != null) {
            listener.onUnauthorized();
        }
        return response;
    }
}
