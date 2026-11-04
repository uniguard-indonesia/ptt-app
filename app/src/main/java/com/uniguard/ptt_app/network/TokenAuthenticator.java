package com.uniguard.ptt_app.network;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;

import okhttp3.Authenticator;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.Route;

/**
 * Called by OkHttp when an authenticated request gets a 401. Trades the stored refresh token for a
 * new access token and retries the request once.
 * <ul>
 *   <li>If another call already refreshed the token meanwhile, the request is just retried with it.</li>
 *   <li>If the server rejects the refresh token (4xx), this returns null: the 401 goes on and
 *       {@link AuthInterceptor} ends the session.</li>
 *   <li>If the refresh itself fails for a reason that says nothing about the session (no network, 5xx),
 *       an {@link IOException} is thrown, so the user is not signed out because of a bad connection.</li>
 * </ul>
 */
public final class TokenAuthenticator implements Authenticator {
    private static final MediaType JSON = MediaType.get("application/json");

    public interface TokenStore {
        @Nullable
        String getAccessToken();

        @Nullable
        String getRefreshToken();

        void saveAccessToken(@NonNull String accessToken);
    }

    private final TokenStore store;
    private final OkHttpClient refreshClient;
    private final HttpUrl refreshUrl;
    private final Object lock = new Object();

    /**
     * @param refreshClient a client WITHOUT this authenticator or the auth interceptor
     */
    public TokenAuthenticator(@NonNull TokenStore store, @NonNull OkHttpClient refreshClient,
                              @NonNull HttpUrl refreshUrl) {
        this.store = store;
        this.refreshClient = refreshClient;
        this.refreshUrl = refreshUrl;
    }

    @Nullable
    @Override
    public Request authenticate(@Nullable Route route, @NonNull Response response) throws IOException {
        Request request = response.request();
        String header = request.header("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null; // not an authenticated call (e.g. login with wrong credentials)
        }
        if (request.url().equals(refreshUrl) || responseCount(response) >= 2) {
            return null; // never refresh the refresh call, and retry only once
        }
        String used = header.substring("Bearer ".length());

        synchronized (lock) {
            String current = store.getAccessToken();
            if (current != null && !current.equals(used)) {
                return withToken(request, current); // someone else refreshed already
            }
            String refreshToken = store.getRefreshToken();
            if (refreshToken == null || refreshToken.isEmpty()) {
                return null;
            }
            String fresh = fetchAccessToken(refreshToken);
            if (fresh == null) {
                return null;
            }
            store.saveAccessToken(fresh);
            return withToken(request, fresh);
        }
    }

    /** @return the new access token, or null if the server rejected the refresh token */
    @Nullable
    private String fetchAccessToken(String refreshToken) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("refresh_token", refreshToken);
        Request request = new Request.Builder()
                .url(refreshUrl)
                .header("Accept", "application/json") // Laravel redirects validation errors otherwise
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        try (Response response = refreshClient.newCall(request).execute()) {
            int code = response.code();
            if (code >= 500) {
                throw new IOException("Token refresh failed: HTTP " + code);
            }
            if (!response.isSuccessful()) {
                return null; // 401/403/422: the refresh token is no longer valid
            }
            String text = response.body() == null ? "" : response.body().string();
            return parseAccessToken(text);
        }
    }

    @Nullable
    static String parseAccessToken(String json) {
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) return null;
            JsonElement data = root.getAsJsonObject().get("data");
            if (data == null || !data.isJsonObject()) return null;
            JsonElement token = data.getAsJsonObject().get("access_token");
            if (token == null || !token.isJsonPrimitive()) return null;
            String value = token.getAsString();
            return value.isEmpty() ? null : value;
        } catch (JsonParseException e) {
            return null;
        }
    }

    private static Request withToken(Request request, String token) {
        return request.newBuilder().header("Authorization", "Bearer " + token).build();
    }

    private static int responseCount(Response response) {
        int count = 1;
        while ((response = response.priorResponse()) != null) {
            count++;
        }
        return count;
    }
}
