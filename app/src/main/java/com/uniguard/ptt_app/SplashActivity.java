package com.uniguard.ptt_app;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;
import androidx.preference.PreferenceManager;

import com.uniguard.ptt_app.app.MumlaActivity;
import com.uniguard.ptt_app.login.LoginActivity;

/**
 * Entry point: signed-in users go straight to the main screen, everyone else to login. The
 * system splash screen covers the start-up, so there is no artificial delay and no network call
 * here. An expired token is handled globally: the first API call that gets a 401 ends the session
 * and returns to login (see {@link com.uniguard.ptt_app.session.SessionManager}).
 */
@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Must be called before super.onCreate()
        SplashScreen.installSplashScreen(this);

        super.onCreate(savedInstanceState);

        String token = PreferenceManager.getDefaultSharedPreferences(this)
                .getString(Constants.PREF_TOKEN, null);
        Class<?> next = token != null ? MumlaActivity.class : LoginActivity.class;
        startActivity(new Intent(this, next));
        finish();
    }
}
