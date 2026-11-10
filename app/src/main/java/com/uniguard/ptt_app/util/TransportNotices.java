package com.uniguard.ptt_app.util;

import androidx.annotation.Nullable;

/**
 * Recognises the library's notices about the voice transport switching between UDP and TCP. They
 * are only technical detail (voice keeps working over TCP when a network blocks UDP), so the chat
 * does not show them.
 */
public final class TransportNotices {
    private TransportNotices() {
    }

    /**
     * @return true for messages such as "UDP packets cannot be sent to or received from the server.
     * Switching to TCP mode.", "...Switching back to UDP mode." or "UDP connection thread failed.
     * Falling back to TCP."
     */
    public static boolean isUdpFallbackNotice(@Nullable String message) {
        return message != null && message.startsWith("UDP ")
                && (message.contains("TCP") || message.contains("UDP mode"));
    }
}
