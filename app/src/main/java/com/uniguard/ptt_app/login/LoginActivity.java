package com.uniguard.ptt_app.login;

import com.uniguard.ptt_app.app.AppUpdateController;
import com.uniguard.ptt_app.session.SessionManager;
import com.uniguard.ptt_app.login.viewmodel.LoginViewModel;
import android.content.Intent;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;


import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.app.MumlaActivity;
import com.uniguard.ptt_app.util.PermissionHelper;

public class LoginActivity extends AppCompatActivity {
    private LoginViewModel viewModel;
    private AppUpdateController appUpdates;
    private TextInputLayout usernameLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText usernameEditText;
    private TextInputEditText passwordEditText;
    private MaterialButton loginButton;
    private LinearProgressIndicator progress;
    private TextView errorText;
    private PermissionHelper.LocationRequester permissions;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        viewModel = new ViewModelProvider(this).get(LoginViewModel.class);

        // Offer a Play update here too: signed-out users never reach the main screen.
        appUpdates = new AppUpdateController(this);
        appUpdates.check();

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

        // Remember the last signed-in email so only the password needs typing.
        String savedEmail = PreferenceManager.getDefaultSharedPreferences(this)
                .getString(Constants.PREF_EMAIL, null);
        if (savedEmail != null && !savedEmail.isEmpty() && usernameEditText.getText() != null
                && usernameEditText.getText().length() == 0) {
            usernameEditText.setText(savedEmail);
            passwordEditText.requestFocus();
        }

        // Ask early so tracking can start as soon as the user is signed in.
        permissions = new PermissionHelper.LocationRequester(this);
        permissions.request(granted -> { });
    }

    @Override
    protected void onResume() {
        super.onResume();
        SessionManager.cancelExpiredNotice(this);
        appUpdates.onResume();
    }

    @Override
    protected void onPause() {
        appUpdates.onPause();
        super.onPause();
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

}
