package com.uniguard.ptt_app.repository;

import com.uniguard.ptt_app.data.APIService;
import java.util.List;

import com.uniguard.ptt_app.data.models.User;
import com.uniguard.ptt_app.data.models.request.PositionRequest;
import com.uniguard.ptt_app.data.models.response.DefaultResponse;
import com.uniguard.ptt_app.data.models.response.PositionResponse;
import com.uniguard.ptt_app.network.ApiCall;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.RetrofitClient;

public class PositionRepository {
    private final APIService apiService = RetrofitClient.getApi();

    public void getPositions(ApiCallback<DefaultResponse<List<User>>> callback) {
        ApiCall.enqueue(apiService.getPositions(), callback);
    }

    public void updatePosition(PositionRequest request, ApiCallback<PositionResponse> callback) {
        ApiCall.enqueue(apiService.updatePosition(request.getLatitude(), request.getLongitude()), callback);
    }
}
