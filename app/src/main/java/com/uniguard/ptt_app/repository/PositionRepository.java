package com.uniguard.ptt_app.repository;

import androidx.annotation.NonNull;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import com.uniguard.ptt_app.data.APIService;
import com.uniguard.ptt_app.data.models.User;
import com.uniguard.ptt_app.data.models.request.PositionRequest;
import com.uniguard.ptt_app.data.models.response.DefaultListResponse;
import com.uniguard.ptt_app.data.models.response.PositionResponse;
import com.uniguard.ptt_app.network.RetrofitClient;
import com.uniguard.ptt_app.util.ApiUtils;

public class PositionRepository {

    private final APIService apiService;

    public PositionRepository() {
        Retrofit retrofit = RetrofitClient.getClient();
        apiService = retrofit.create(APIService.class);
    }

    public void getPositions(String str, final GetPositionsCallback getPositionsCallback) {
        APIService apiService = this.apiService;
        apiService.getPositions("Bearer " + str).enqueue(new Callback<>() {
            public void onResponse(@NonNull Call<DefaultListResponse<User>> call, @NonNull Response<DefaultListResponse<User>> response) {
                if (response.isSuccessful()) {
                    getPositionsCallback.onSuccess(response.body());
                } else {
                    getPositionsCallback.onError(new Exception(ApiUtils.convertErrorMessage(response)));
                }
            }

            public void onFailure(@NonNull Call<DefaultListResponse<User>> call, @NonNull Throwable th) {
                getPositionsCallback.onError(th);
            }
        });
    }

    public void updatePosition(String str, PositionRequest positionRequest, final UpdatePositionCallback updatePositionCallback) {
        APIService apiService = this.apiService;
        apiService.updatePosition("Bearer " + str, positionRequest.getLatitude(), positionRequest.getLongitude()).enqueue(new Callback<>() {
            public void onResponse(@NonNull Call<PositionResponse> call, @NonNull Response<PositionResponse> response) {
                if (response.isSuccessful()) {
                    updatePositionCallback.onSuccess(response.body());
                } else {
                    updatePositionCallback.onError(new Exception(ApiUtils.convertErrorMessage(response)));
                }
            }

            public void onFailure(@NonNull Call<PositionResponse> call, @NonNull Throwable th) {
                updatePositionCallback.onError(th);
            }
        });
    }


    public interface GetPositionsCallback{
        void onSuccess(DefaultListResponse<User> response);
        void onError(Throwable t);
    }

    public interface UpdatePositionCallback{
        void onSuccess(PositionResponse response);
        void onError(Throwable t);
    }
}
