package com.uniguard.ptt_app.login;

import com.uniguard.ptt_app.login.viewmodel.LoginViewModel;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.app.MumlaActivity;
import com.uniguard.ptt_app.util.PreferenceLocationHelper;

public class LoginActivity extends AppCompatActivity {
    private static final int REQUEST_CODE = 1000;

    private LoginViewModel viewModel;
    private TextInputLayout usernameLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText usernameEditText;
    private TextInputEditText passwordEditText;
    private MaterialButton loginButton;
    private LinearProgressIndicator progress;
    private TextView errorText;
    private FusedLocationProviderClient fusedLocationClient;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        viewModel = new ViewModelProvider(this).get(LoginViewModel.class);

        usernameLayout = findViewById(R.id.login_username_layout);
        passwordLayout = findViewById(R.id.login_password_layout);
        usernameEditText = findViewById(R.id.login_username);
        passwordEditText = findViewById(R.id.login_password);
        loginButton = findViewById(R.id.login_button);
        progress = findViewById(R.id.login_progress);
        errorText = findViewById(R.id.login_error);

        loginButton.setOnClickListener(v -> submit());
        passwordEditText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit();
                return true;
            }
            return false;
        });

        viewModel.getState().observe(this, this::render);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        getDeviceLocation();
    }

    private void submit() {
        String email = textOf(usernameEditText);
        String password = textOf(passwordEditText);

        usernameLayout.setError(null);
        passwordLayout.setError(null);
        if (email.isEmpty()) {
            usernameLayout.setError(getString(R.string.login_email_required));
            usernameEditText.requestFocus();
        } else if (password.isEmpty()) {
            passwordLayout.setError(getString(R.string.login_password_required));
            passwordEditText.requestFocus();
        } else {
            viewModel.login(email, password);
        }
    }

    private static String textOf(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private void render(LoginViewModel.State state) {
        boolean loading = state.status == LoginViewModel.Status.LOADING;
        progress.setVisibility(loading ? android.view.View.VISIBLE : android.view.View.INVISIBLE);
        loginButton.setEnabled(!loading);
        usernameLayout.setEnabled(!loading);
        passwordLayout.setEnabled(!loading);

        if (state.status == LoginViewModel.Status.ERROR) {
            errorText.setText(state.errorMessage);
            errorText.setVisibility(android.view.View.VISIBLE);
        } else {
            errorText.setVisibility(android.view.View.GONE);
        }

        if (state.status == LoginViewModel.Status.SUCCESS) {
            if (state.certificateFailed) {
                Toast.makeText(this, R.string.login_certificate_failed, Toast.LENGTH_LONG).show();
            }
            if (state.serversFailed) {
                Toast.makeText(this, R.string.login_servers_failed, Toast.LENGTH_LONG).show();
            }
            startActivity(new Intent(this, MumlaActivity.class));
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        fusedLocationClient.removeLocationUpdates(locationCallback);
        super.onDestroy();
    }

    private void getDeviceLocation() {
        List<String> permissions = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && checkSelfPermission(Manifest.permission.FOREGROUND_SERVICE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.FOREGROUND_SERVICE_LOCATION);
            }
        }

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        if (!permissions.isEmpty()) {
            requestPermissions(permissions.toArray(new String[0]), REQUEST_CODE);
            return;
        }

        // If permissions are granted, request location updates
        fusedLocationClient.requestLocationUpdates(createLocationRequest(), locationCallback, null);
    }

    private LocationRequest createLocationRequest() {
        return new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                10_000L
        )
        .setMinUpdateIntervalMillis(5_000L)
        .build();
    }

    private final LocationCallback locationCallback = new LocationCallback() {
        @Override
        public void onLocationResult(@NonNull LocationResult locationResult) {
            Location location = locationResult.getLastLocation();
            if (location != null) {
                double latitude = location.getLatitude();
                double longitude = location.getLongitude();
                PreferenceLocationHelper.saveLocation(LoginActivity.this, latitude, longitude);
            } else {
                Toast.makeText(LoginActivity.this, getString(R.string.maps_location_unavailable), Toast.LENGTH_SHORT).show();
            }
        }
    };


    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE) {
            boolean allPermissionsGranted = true;
            for (int grantResult : grantResults) {
                if (grantResult != PackageManager.PERMISSION_GRANTED) {
                    allPermissionsGranted = false;
                    break;
                }
            }
            if (allPermissionsGranted) {
                getDeviceLocation();
            } else {
                Toast.makeText(this, getString(R.string.permission_denied), Toast.LENGTH_SHORT).show();
            }
        }
    }
}
