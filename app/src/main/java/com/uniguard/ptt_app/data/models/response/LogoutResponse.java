package com.uniguard.ptt_app.data.models.response;

public class LogoutResponse {
    private String message;
    private boolean status;

    public LogoutResponse(boolean status, String message) {
        this.status = status;
        this.message = message;
    }

    public boolean isStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }
}
