package com.uniguard.ptt_app.data.models.response;

import com.google.gson.annotations.SerializedName;

public class DefaultResponse<T> {

    private boolean status;
    private String message;

    @SerializedName("data")
    private T data;

    public DefaultResponse(boolean status, String message, T data) {
        this.status = status;
        this.message = message;
        this.data = data;
    }

    public boolean isStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    @Override
    public String toString() {
        return "DefaultResponse{" +
                "status=" + status +
                ", message='" + message + '\'' +
                ", data=" + data +
                '}';
    }
}

