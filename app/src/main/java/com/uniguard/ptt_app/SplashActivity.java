package com.uniguard.ptt_app;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;
import androidx.preference.PreferenceManager;

import java.util.List;

import com.uniguard.ptt_app.app.MumlaActivity;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.login.LoginActivity;
import com.uniguard.ptt_app.repository.ServerRepository;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_SCREEN_DELAY = 2000;

    private long startTime;
    private SharedPreferences preferences;
    private ServerRepository serverRepository;
    private Intent intent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        // Must be called before super.onCreate()
        SplashScreen.installSplashScreen(this);

        super.onCreate(savedInstanceState);

        serverRepository = new ServerRepository();
        preferences = PreferenceManager.getDefaultSharedPreferences(this);

        startTime = System.currentTimeMillis();

        checkTokenAndNavigate();
    }

    private void checkTokenAndNavigate() {
        String token = preferences.getString(Constants.PREF_TOKEN, null);

        if (token != null) {
            getServers(token);
        } else {
            intent = new Intent(this, LoginActivity.class);
            navigateToNextActivity();
        }
    }

    private void navigateToNextActivity() {
        long elapsedTime = System.currentTimeMillis() - startTime;
        long remainingTime = SPLASH_SCREEN_DELAY - elapsedTime;

        if (remainingTime > 0) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                startActivity(intent);
                finish();
            }, remainingTime);
        } else {
            startActivity(intent);
            finish();
        }
    }

    private void getServers(String token) {
        serverRepository.getServers(token, new ServerRepository.GetServerCallback() {

            @Override
            public void onSuccess(List<ServerApi> response) {
                intent = new Intent(
                        SplashActivity.this,
                        MumlaActivity.class
                );
                navigateToNextActivity();
            }

            @Override
            public void onError(Throwable t) {
                if (t instanceof ServerRepository.UnauthorizedException) {
                    if (!isFinishing()) {
                        finish();
                    }
                } else {
                    intent = new Intent(
                            SplashActivity.this,
                            MumlaActivity.class
                    );
                    navigateToNextActivity();
                }
            }
        });
    }
}
