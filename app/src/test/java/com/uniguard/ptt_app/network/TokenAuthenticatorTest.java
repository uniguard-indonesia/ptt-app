package com.uniguard.ptt_app.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class TokenAuthenticatorTest {
    private static class FakeStore implements TokenAuthenticator.TokenStore {
        String access;
        String refresh;

        FakeStore(String access, String refresh) {
            this.access = access;
            this.refresh = refresh;
        }

        @Nullable @Override public String getAccessToken() { return access; }
        @Nullable @Override public String getRefreshToken() { return refresh; }
        @Override public void saveAccessToken(@NonNull String accessToken) { access = accessToken; }
    }

    private static final String REFRESH_OK = "{\"success\":true,\"data\":{\"access_token\":\"fresh\",\"token_type\":\"Bearer\"}}";

    private MockWebServer server;
    private FakeStore store;
    private OkHttpClient client;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        store = new FakeStore("old", "refresh-1");
        HttpUrl refreshUrl = server.url("/auth/refresh-token");
        TokenAuthenticator authenticator = new TokenAuthenticator(store, new OkHttpClient(), refreshUrl);
        // Like the app: the interceptor adds the stored token; the authenticator handles the 401.
        client = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request r = chain.request();
                    if (store.access != null && r.header("Authorization") == null && r.header("No-Auth") == null) {
                        r = r.newBuilder().header("Authorization", "Bearer " + store.access).build();
                    }
                    return chain.proceed(r);
                })
                .authenticator(authenticator)
                .build();
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    private Response get(String path) throws IOException {
        return client.newCall(new Request.Builder().url(server.url(path)).build()).execute();
    }

    @Test
    public void expiredToken_isRefreshedAndTheRequestRetriedOnce() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setBody(REFRESH_OK));
        server.enqueue(new MockResponse().setBody("ok"));

        try (Response r = get("/servers")) {
            assertEquals(200, r.code());
        }

        RecordedRequest first = server.takeRequest();
        assertEquals("Bearer old", first.getHeader("Authorization"));
        RecordedRequest refresh = server.takeRequest();
        assertEquals("/auth/refresh-token", refresh.getPath());
        assertEquals("application/json", refresh.getHeader("Accept"));
        assertEquals("{\"refresh_token\":\"refresh-1\"}", refresh.getBody().readUtf8());
        assertNull(refresh.getHeader("Authorization"));
        RecordedRequest retry = server.takeRequest();
        assertEquals("Bearer fresh", retry.getHeader("Authorization"));
        assertEquals("fresh", store.access);
        assertEquals(3, server.getRequestCount());
    }

    @Test
    public void rejectedRefreshToken_leavesThe401AndTheStoredToken() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setResponseCode(401).setBody("{\"message\":\"Invalid refresh token\"}"));

        try (Response r = get("/servers")) {
            assertEquals(401, r.code());
        }
        assertEquals("old", store.access);
        assertEquals(2, server.getRequestCount()); // the call and one refresh attempt, no retry
    }

    @Test
    public void tokenAlreadyRefreshedByAnotherCall_isReusedWithoutRefreshing() throws Exception {
        store.access = "old";
        // The first call goes out with "old"; meanwhile another call saved "newer".
        server.enqueue(new MockResponse().setResponseCode(401).setBody("x"));
        server.enqueue(new MockResponse().setBody("ok"));
        // A network interceptor sees the 401 before the authenticator does, like a concurrent refresh would.
        client = client.newBuilder().addNetworkInterceptor(chain -> {
            Response response = chain.proceed(chain.request());
            if (response.code() == 401) store.access = "newer"; // simulates the concurrent refresh
            return response;
        }).build();

        try (Response r = get("/servers")) {
            assertEquals(200, r.code());
        }
        server.takeRequest();
        assertEquals("Bearer newer", server.takeRequest().getHeader("Authorization"));
        assertEquals(2, server.getRequestCount()); // no refresh call
    }

    @Test
    public void stillUnauthorizedAfterTheRetry_givesUpWithoutLooping() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setBody(REFRESH_OK));
        server.enqueue(new MockResponse().setResponseCode(401));

        try (Response r = get("/servers")) {
            assertEquals(401, r.code());
        }
        assertEquals(3, server.getRequestCount()); // call, refresh, retry; nothing more
    }

    @Test
    public void serverErrorWhileRefreshing_isANetworkFailureNotALogout() {
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setResponseCode(500));

        assertThrows(IOException.class, () -> get("/servers"));
        assertEquals("old", store.access);
    }

    @Test
    public void callsWithoutAToken_areNeverRefreshed() throws Exception {
        store.access = null;
        server.enqueue(new MockResponse().setResponseCode(401));

        try (Response r = get("/auth/login")) {
            assertEquals(401, r.code());
        }
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void noRefreshToken_meansNoRefresh() throws Exception {
        store.refresh = null;
        server.enqueue(new MockResponse().setResponseCode(401));

        try (Response r = get("/servers")) {
            assertEquals(401, r.code());
        }
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void parsesTheAccessTokenFromTheLaravelResponse() {
        assertEquals("fresh", TokenAuthenticator.parseAccessToken(REFRESH_OK));
        assertNull(TokenAuthenticator.parseAccessToken("{}"));
        assertNull(TokenAuthenticator.parseAccessToken("{\"data\":{}}"));
        assertNull(TokenAuthenticator.parseAccessToken("{\"data\":{\"access_token\":\"\"}}"));
        assertNull(TokenAuthenticator.parseAccessToken("not json"));
        assertNull(TokenAuthenticator.parseAccessToken("[1]"));
    }
}
