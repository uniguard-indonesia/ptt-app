package com.uniguard.ptt_app.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class AuthInterceptorTest {
    private MockWebServer server;
    private final AtomicInteger unauthorizedCalls = new AtomicInteger();
    private volatile String token;

    private OkHttpClient client() {
        return new OkHttpClient.Builder()
                .addInterceptor(new AuthInterceptor(() -> token, unauthorizedCalls::incrementAndGet))
                .build();
    }

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    private Response call(Request.Builder builder) throws IOException {
        return client().newCall(builder.url(server.url("/x")).build()).execute();
    }

    @Test
    public void addsBearerTokenWhenPresent() throws Exception {
        token = "abc";
        server.enqueue(new MockResponse());
        call(new Request.Builder()).close();
        RecordedRequest r = server.takeRequest();
        assertEquals("Bearer abc", r.getHeader("Authorization"));
    }

    @Test
    public void noTokenMeansNoHeader() throws Exception {
        token = null;
        server.enqueue(new MockResponse());
        call(new Request.Builder()).close();
        assertNull(server.takeRequest().getHeader("Authorization"));
    }

    @Test
    public void noAuthMarker_skipsTokenAndIsRemoved() throws Exception {
        token = "abc";
        server.enqueue(new MockResponse());
        call(new Request.Builder().header(AuthInterceptor.NO_AUTH_HEADER, "true")).close();
        RecordedRequest r = server.takeRequest();
        assertNull(r.getHeader("Authorization"));
        assertNull(r.getHeader(AuthInterceptor.NO_AUTH_HEADER));
    }

    @Test
    public void unauthorizedWithToken_notifiesListener() throws Exception {
        token = "abc";
        server.enqueue(new MockResponse().setResponseCode(401));
        call(new Request.Builder()).close();
        assertEquals(1, unauthorizedCalls.get());
    }

    @Test
    public void unauthorizedOnLogin_doesNotNotifyListener() throws Exception {
        token = "stale";
        server.enqueue(new MockResponse().setResponseCode(401));
        call(new Request.Builder().header(AuthInterceptor.NO_AUTH_HEADER, "true")).close();
        assertEquals(0, unauthorizedCalls.get());
    }

    @Test
    public void unauthorizedWithoutToken_doesNotNotifyListener() throws Exception {
        token = null;
        server.enqueue(new MockResponse().setResponseCode(401));
        call(new Request.Builder()).close();
        assertEquals(0, unauthorizedCalls.get());
    }
}
