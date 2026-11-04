package com.uniguard.ptt_app.repository;

import java.io.File;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import com.uniguard.ptt_app.data.APIService;
import com.uniguard.ptt_app.data.models.request.LoginRequest;
import com.uniguard.ptt_app.data.models.response.ActivityResponse;
import com.uniguard.ptt_app.data.models.response.DefaultResponse;
import com.uniguard.ptt_app.data.models.response.LoginResponse;
import com.uniguard.ptt_app.data.models.response.LogoutResponse;
import com.uniguard.ptt_app.network.ApiCall;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.RetrofitClient;

public class UserRepository {
    private final APIService apiService = RetrofitClient.getApi();

    public void login(LoginRequest request, ApiCallback<DefaultResponse<LoginResponse>> callback) {
        ApiCall.enqueue(apiService.login(request), callback);
    }

    public void logout(ApiCallback<LogoutResponse> callback) {
        ApiCall.enqueue(apiService.logout(), callback);
    }

    public void postActivity(String activity, File file, ApiCallback<ActivityResponse> callback) {
        MediaType multipart = MediaType.parse("multipart/form-data");
        RequestBody activityPart = RequestBody.create(activity, multipart);
        RequestBody requestFile = RequestBody.create(file, multipart);
        MultipartBody.Part filePart = MultipartBody.Part.createFormData("attachment", file.getName(), requestFile);
        ApiCall.enqueue(apiService.postActivity(activityPart, filePart), callback);
    }
}
