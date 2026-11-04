package com.uniguard.ptt_app.network;

import androidx.annotation.NonNull;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Enqueues a Retrofit call and maps every outcome onto {@link ApiCallback}. */
public final class ApiCall {
    private ApiCall() {
    }

    public static <T> void enqueue(@NonNull Call<T> call, @NonNull ApiCallback<T> callback) {
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<T> call, @NonNull Response<T> response) {
                if (!response.isSuccessful()) {
                    callback.onError(ApiError.fromResponse(response));
                    return;
                }
                T body = response.body();
                if (body == null) {
                    callback.onError(ApiError.emptyBody(response.code()));
                } else {
                    callback.onSuccess(body);
                }
            }

            @Override
            public void onFailure(@NonNull Call<T> call, @NonNull Throwable t) {
                // A call the caller cancelled (e.g. its screen went away) is not an error.
                if (call.isCanceled()) {
                    return;
                }
                callback.onError(ApiError.network(t));
            }
        });
    }
}
