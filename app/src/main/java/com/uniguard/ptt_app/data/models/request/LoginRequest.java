package com.uniguard.ptt_app.data.models.request;

/** Credentials sent as the JSON body of the login call. */
public class LoginRequest {
    private final String email;
    private final String password;

    public LoginRequest(String email, String password) {
        this.email = email;
        this.password = password;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    @Override
    public String toString() {
        return "LoginRequest{email='" + email + "', password='***'}";
    }
}
