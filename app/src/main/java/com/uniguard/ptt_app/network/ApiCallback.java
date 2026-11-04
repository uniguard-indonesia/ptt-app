package com.uniguard.ptt_app.network;

import androidx.annotation.NonNull;

/** Single callback shape for every API call. Delivered on the main thread. */
public interface ApiCallback<T> {
    void onSuccess(@NonNull T result);

    void onError(@NonNull ApiError error);
}
