package com.uniguard.ptt_app.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.GET;

public class ApiCallTest {
    interface TestApi {
        @GET("thing")
        Call<Thing> thing();
    }

    static class Thing {
        String name;
    }

    /** Collects the single result; Retrofit runs callbacks inline on the JVM, so no waiting is needed. */
    static class Capture implements ApiCallback<Thing> {
        final AtomicReference<Thing> result = new AtomicReference<>();
        final AtomicReference<ApiError> error = new AtomicReference<>();

        @Override
        public void onSuccess(@NonNull Thing thing) {
            result.set(thing);
        }

        @Override
        public void onError(@NonNull ApiError e) {
            error.set(e);
        }
    }

    private MockWebServer server;
    private TestApi api;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        api = new Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .client(new OkHttpClient())
                .build()
                .create(TestApi.class);
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    private Capture run() throws InterruptedException {
        Capture capture = new Capture();
        ApiCall.enqueue(api.thing(), capture);
        // The callback may come from an OkHttp thread; wait for the request to finish.
        long deadline = System.currentTimeMillis() + 5000;
        while (capture.result.get() == null && capture.error.get() == null
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        return capture;
    }

    @Test
    public void success_deliversBody() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"name\":\"x\"}"));
        Capture c = run();
        assertNull(c.error.get());
        assertEquals("x", c.result.get().name);
    }

    @Test
    public void unauthorized_mapsTo401WithServerMessage() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(401).setBody("{\"message\":\"Token expired\"}"));
        Capture c = run();
        ApiError e = c.error.get();
        assertNotNull(e);
        assertTrue(e.isUnauthorized());
        assertEquals(401, e.getCode());
        assertEquals("Token expired", e.getMessage());
    }

    @Test
    public void httpError_nonJsonBody_usesFallbackMessage() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(500).setBody("<html>oops</html>"));
        Capture c = run();
        ApiError e = c.error.get();
        assertEquals(ApiError.Type.HTTP, e.getType());
        assertEquals(500, e.getCode());
        assertEquals("Unknown error occurred", e.getMessage());
    }

    @Test
    public void httpError_emptyBody_doesNotThrow() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(404));
        Capture c = run();
        assertEquals(ApiError.Type.HTTP, c.error.get().getType());
    }

    @Test
    public void emptySuccessBody_isParseError() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setBody(""));
        Capture c = run();
        // An empty 200 body parses to null in Gson; either way it must be an error, not a crash.
        assertNotNull(c.error.get());
    }

    @Test
    public void connectionDropped_isNetworkError() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        Capture c = run();
        assertEquals(ApiError.Type.NETWORK, c.error.get().getType());
    }
}
