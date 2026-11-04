package com.uniguard.ptt_app.data;

import java.util.List;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Headers;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;
import retrofit2.http.Query;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.data.models.User;
import com.uniguard.ptt_app.data.models.request.LoginRequest;
import com.uniguard.ptt_app.data.models.response.ActivityResponse;
import com.uniguard.ptt_app.data.models.response.DefaultListResponse;
import com.uniguard.ptt_app.data.models.response.DefaultResponse;
import com.uniguard.ptt_app.data.models.response.LoginResponse;
import com.uniguard.ptt_app.data.models.response.LogoutResponse;
import com.uniguard.ptt_app.data.models.response.PositionResponse;

/**
 * Backend API. The bearer token is added by {@link com.uniguard.ptt_app.network.AuthInterceptor}.
 */
public interface APIService {
    @GET("position")
    Call<DefaultListResponse<User>> getPositions();

    @GET("servers")
    Call<DefaultResponse<List<ServerApi>>> getServers();

    @Headers("No-Auth: true")
    @POST("auth/login")
    Call<DefaultResponse<LoginResponse>> login(@Body LoginRequest request);

    @POST("auth/logout")
    Call<LogoutResponse> logout();

    @POST("position")
    Call<PositionResponse> updatePosition(@Query("latitude") String latitude, @Query("longitude") String longitude);

    @POST("activity")
    @Multipart
    Call<ActivityResponse> postActivity(
            @Part("activity") RequestBody activity,
            @Part MultipartBody.Part attachment
    );
}
