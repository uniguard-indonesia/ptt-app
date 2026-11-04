package com.uniguard.ptt_app.util;

import android.util.Log;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

public final class NetworkUtils {
    private static final String TAG = "NetworkUtils";

    private NetworkUtils() {
    }

    /**
     * Tries to open a TCP connection to {@code host:port}. Blocks the calling thread for at most
     * about {@code timeoutMs}, so call it off the main thread where you can.
     */
    public static boolean isPortOpen(final String host, final int port, final int timeoutMs) {
        final AtomicBoolean open = new AtomicBoolean(false);
        try {
            Thread thread = new Thread(() -> {
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(host, port), timeoutMs);
                    open.set(true);
                } catch (Exception e) {
                    Log.d(TAG, "isPortOpen() run(): " + e);
                }
            });
            thread.start();
            thread.join();
            return open.get();
        } catch (Exception e) {
            Log.d(TAG, "isPortOpen(): " + e);
        }
        return false;
    }
}
