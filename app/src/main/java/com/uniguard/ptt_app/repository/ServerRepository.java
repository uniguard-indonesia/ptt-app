package com.uniguard.ptt_app.repository;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.ptt_app.data.APIService;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.data.models.response.DefaultResponse;
import com.uniguard.ptt_app.network.ApiCall;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.network.RetrofitClient;

public class ServerRepository {
    private final APIService apiService = RetrofitClient.getApi();

    /** Delivers the server list; an empty list when the backend returns none. */
    public void getServers(ApiCallback<List<ServerApi>> callback) {
        ApiCall.enqueue(apiService.getServers(), new ApiCallback<DefaultResponse<List<ServerApi>>>() {
            @Override
            public void onSuccess(@NonNull DefaultResponse<List<ServerApi>> result) {
                List<ServerApi> servers = result.getData();
                callback.onSuccess(servers != null ? servers : new ArrayList<>());
            }

            @Override
            public void onError(@NonNull ApiError error) {
                callback.onError(error);
            }
        });
    }
}
