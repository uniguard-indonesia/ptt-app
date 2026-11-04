package com.uniguard.ptt_app.network;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.io.Serial;

import retrofit2.Response;

import com.uniguard.ptt_app.util.ApiUtils;

/**
 * A failed API call, whatever the cause. Extends {@link IOException} so it can travel through
 * code that already deals with network failures.
 */
public class ApiError extends IOException {
    @Serial
    private static final long serialVersionUID = 1L;

    public enum Type {
        /** HTTP 401. */
        UNAUTHORIZED,
        /** Any other non-2xx HTTP response. */
        HTTP,
        /** No response (offline, timeout, TLS failure...). */
        NETWORK,
        /** A 2xx response whose body was empty or unreadable. */
        PARSE
    }

    private final Type type;
    private final int code;

    public ApiError(@NonNull Type type, int code, @Nullable String message, @Nullable Throwable cause) {
        super(message, cause);
        this.type = type;
        this.code = code;
    }

    @NonNull
    public static ApiError fromResponse(@NonNull Response<?> response) {
        int code = response.code();
        String message = ApiUtils.convertErrorMessage(response);
        return new ApiError(code == 401 ? Type.UNAUTHORIZED : Type.HTTP, code, message, null);
    }

    @NonNull
    public static ApiError network(@NonNull Throwable cause) {
        return new ApiError(Type.NETWORK, 0, cause.getMessage(), cause);
    }

    @NonNull
    public static ApiError emptyBody(int code) {
        return new ApiError(Type.PARSE, code, "Empty response from server", null);
    }

    @NonNull
    public Type getType() {
        return type;
    }

    /** HTTP status code, or 0 when there was no response. */
    public int getCode() {
        return code;
    }

    public boolean isUnauthorized() {
        return type == Type.UNAUTHORIZED;
    }
}
